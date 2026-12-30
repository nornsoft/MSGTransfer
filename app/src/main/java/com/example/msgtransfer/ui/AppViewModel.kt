package com.example.msgtransfer.ui

import android.app.Application
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.msgtransfer.MsgTransferApp
import com.example.msgtransfer.data.api.BindCode
import com.example.msgtransfer.data.api.BindOutcome
import com.example.msgtransfer.data.queue.DeliveryEventEntity
import com.example.msgtransfer.data.queue.EventCode
import com.example.msgtransfer.data.queue.OutboxDao
import com.example.msgtransfer.data.queue.log
import com.example.msgtransfer.data.settings.AppSettings
import com.example.msgtransfer.data.settings.Notice
import com.example.msgtransfer.security.OwnerSession
import com.example.msgtransfer.security.hasSmsPermission
import com.example.msgtransfer.security.isDeviceSecure
import com.example.msgtransfer.update.UpdateManifest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class UiState(
    val loading: Boolean = true,
    /** The settings or the queue could not be read. */
    val storageError: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val queueSize: Int = 0,
    val events: List<DeliveryEventEntity> = emptyList(),
)

sealed interface BindError {
    data object Format : BindError
    data object InvalidCode : BindError
    data class RateLimited(val retryAfterSeconds: Long?) : BindError
    data object Network : BindError
    data object Server : BindError
    data object Client : BindError
    data object Storage : BindError
}

/** The code is kept in memory only: it is never saved with the instance state. */
data class BindState(
    val code: String = "",
    val inProgress: Boolean = false,
    val error: BindError? = null,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(
        val manifest: UpdateManifest,
        val downloadFailed: Boolean = false,
    ) : UpdateState

    data class Downloading(val percent: Int) : UpdateState
    data class Ready(val versionName: String, val apk: File) : UpdateState
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MsgTransferApp

    /** Marked by the activity after a successful biometric or screen-lock check. */
    val ownerSession = OwnerSession()

    val state: StateFlow<UiState> = combine(
        app.settings.flow,
        app.outbox.countFlow(),
        app.outbox.latestEvents(OutboxDao.MAX_EVENTS),
    ) { settings, queueSize, events ->
        UiState(loading = false, settings = settings, queueSize = queueSize, events = events)
    }
        .catch { emit(UiState(loading = false, storageError = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    private val _bind = MutableStateFlow(BindState())
    val bind: StateFlow<BindState> = _bind.asStateFlow()

    private val _actionFailed = MutableStateFlow(false)

    /** True when the last change could not be saved. */
    val actionFailed: StateFlow<Boolean> = _actionFailed.asStateFlow()

    private val _update = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val update: StateFlow<UpdateState> = _update.asStateFlow()

    val versionName: String = app.updates.installedVersionName
    private var lastUpdateCheckAt: Long? = null

    /** Silent check when the app is opened: a failure is not shown and is retried next time. */
    fun checkForUpdateIfDue() {
        val last = lastUpdateCheckAt
        if (last == null || SystemClock.elapsedRealtime() - last >= UPDATE_CHECK_INTERVAL_MS) {
            checkForUpdate(silent = true)
        }
    }

    fun checkForUpdate(silent: Boolean = false) {
        when (_update.value) {
            UpdateState.Checking, is UpdateState.Downloading, is UpdateState.Ready -> return
            else -> Unit
        }
        _update.value = UpdateState.Checking
        viewModelScope.launch {
            _update.value = guarded<UpdateState>({
                if (silent) UpdateState.Idle else UpdateState.CheckFailed
            }) {
                val manifest = withContext(Dispatchers.IO) { app.updates.findUpdate() }
                lastUpdateCheckAt = SystemClock.elapsedRealtime()
                when {
                    manifest != null -> UpdateState.Available(manifest)
                    silent -> UpdateState.Idle
                    else -> UpdateState.UpToDate
                }
            }
        }
    }

    fun downloadUpdate() {
        val manifest = (_update.value as? UpdateState.Available)?.manifest ?: return
        _update.value = UpdateState.Downloading(0)
        viewModelScope.launch {
            _update.value = guarded<UpdateState>({
                UpdateState.Available(manifest, downloadFailed = true)
            }) {
                val apk = withContext(Dispatchers.IO) {
                    app.updates.download(manifest) { percent ->
                        ensureActive()
                        _update.value = UpdateState.Downloading(percent)
                    }
                }
                UpdateState.Ready(manifest.versionName, apk)
            }
        }
    }

    fun acceptConsent() = change { app.settings.setConsentGiven() }

    fun onCodeChange(input: String) {
        if (_bind.value.inProgress) return
        _bind.update { it.copy(code = BindCode.sanitize(input), error = null) }
    }

    /** Checks the code format before the owner is asked to authenticate. */
    fun validateBindCode(): Boolean {
        val valid = BindCode.isValid(_bind.value.code)
        if (!valid) _bind.update { it.copy(error = BindError.Format) }
        return valid
    }

    /**
     * Exchanges the code for a device token. The request is made once and is never repeated
     * automatically: every attempt counts against the server limit.
     */
    fun bind() {
        val current = _bind.value
        if (current.inProgress || !BindCode.isValid(current.code) || !ownerConfirmed()) return
        _bind.update { it.copy(inProgress = true, error = null) }
        // The token is returned only once, so the request must outlive the screen.
        app.appScope.launch {
            val error = guarded<BindError?>({ BindError.Storage }) { requestBinding(current.code) }
            _bind.value = if (error == null) BindState() else BindState(code = current.code, error = error)
        }
    }

    private suspend fun requestBinding(code: String): BindError? {
        val outcome = withContext(Dispatchers.IO) { app.api.bind(code, deviceName()) }
        return when (outcome) {
            is BindOutcome.Success -> {
                // Nothing queued under a previous binding may reach the new recipient.
                app.outbox.clearOutbox()
                if (app.settings.saveToken(outcome.token)) {
                    logQuietly(EventCode.BOUND)
                    null
                } else {
                    BindError.Storage
                }
            }

            BindOutcome.InvalidCode -> BindError.InvalidCode
            is BindOutcome.RateLimited -> BindError.RateLimited(outcome.retryAfterSeconds)
            BindOutcome.ClientError -> BindError.Client
            BindOutcome.ServerError -> BindError.Server
            BindOutcome.NetworkError -> BindError.Network
        }
    }

    fun enableForwarding() {
        if (!app.hasSmsPermission()) return
        changeAsOwner {
            val settings = app.settings.current()
            if (settings.consentGiven && settings.bound) {
                app.settings.setForwardingEnabled(true, Notice.NONE)
                logQuietly(EventCode.FORWARDING_ON)
            }
        }
    }

    /** Needs no owner check: switching forwarding off only reduces what leaves the device. */
    fun disableForwarding() = change {
        app.settings.setForwardingEnabled(false, Notice.NONE)
        app.scheduler.cancel()
        app.outbox.clearOutbox()
        logQuietly(EventCode.FORWARDING_OFF)
    }

    /** Removes the token and the queue from this device. The server is not contacted. */
    fun unbind() = changeAsOwner {
        app.settings.clearBinding(Notice.NONE)
        app.scheduler.cancel()
        app.outbox.clearOutbox()
        logQuietly(EventCode.UNBOUND)
    }

    fun setForwardSensitive(enabled: Boolean) =
        changeAsOwner { app.settings.setForwardSensitive(enabled) }

    fun setMaskSender(enabled: Boolean) = changeAsOwner { app.settings.setMaskSender(enabled) }

    /** Does nothing unless the owner has just been confirmed. */
    private fun changeAsOwner(block: suspend () -> Unit) {
        if (ownerConfirmed()) change(block)
    }

    /** Runs a state change to the end even if the screen is closed, and reports a failure. */
    private fun change(block: suspend () -> Unit) {
        _actionFailed.value = false
        app.appScope.launch {
            guarded({ _actionFailed.value = true }) { block() }
        }
    }

    /** The delivery log is informational: a failure to write it does not fail the change. */
    private suspend fun logQuietly(code: EventCode) = guarded({}) { app.outbox.log(code) }

    /** Runs [block]. Any failure except cancellation is replaced with the result of [onError]. */
    private inline fun <T> guarded(onError: () -> T, block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError()
    }

    private fun ownerConfirmed(): Boolean = app.isDeviceSecure() && ownerSession.isFresh()

    private fun deviceName(): String =
        Build.MODEL.orEmpty().trim().take(MAX_DEVICE_NAME_CHARS).ifEmpty { "Android" }

    private companion object {
        const val MAX_DEVICE_NAME_CHARS = 191
        const val UPDATE_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
    }
}
