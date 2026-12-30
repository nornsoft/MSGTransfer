package com.example.msgtransfer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.msgtransfer.security.OwnerAuth
import com.example.msgtransfer.security.hasSmsPermission
import com.example.msgtransfer.security.isDeviceSecure
import com.example.msgtransfer.ui.AppViewModel
import com.example.msgtransfer.ui.BindScreen
import com.example.msgtransfer.ui.ConsentScreen
import com.example.msgtransfer.ui.MainScreen
import com.example.msgtransfer.ui.SettingsScreen
import com.example.msgtransfer.ui.UpdateState
import com.example.msgtransfer.ui.theme.MSGTransferTheme

/** FragmentActivity is required by BiometricPrompt. */
class MainActivity : FragmentActivity() {

    private enum class Dialog(
        @param:StringRes val title: Int,
        @param:StringRes val text: Int,
        @param:StringRes val confirm: Int,
        val showCancel: Boolean = true,
    ) {
        SMS_RATIONALE(
            R.string.sms_rationale_title, R.string.sms_rationale_text, R.string.action_continue,
        ),
        SMS_DENIED(
            R.string.sms_denied_title, R.string.sms_denied_text, R.string.action_ok,
            showCancel = false,
        ),
        SMS_DENIED_PERMANENTLY(
            R.string.sms_denied_title, R.string.sms_denied_permanently_text,
            R.string.sms_denied_open_settings,
        ),
        NO_LOCK(
            R.string.no_lock_title, R.string.no_lock_text, R.string.action_ok,
            showCancel = false,
        ),
        UNBIND(R.string.unbind_title, R.string.unbind_text, R.string.unbind_confirm),
        INSTALL_FAILED(
            R.string.update_install_failed_title, R.string.update_install_failed_text,
            R.string.action_ok,
            showCancel = false,
        ),
    }

    private val viewModel: AppViewModel by viewModels()
    private val ownerAuth = OwnerAuth(this)

    private var dialog by mutableStateOf<Dialog?>(null)
    private var smsGranted by mutableStateOf(false)
    private var batteryExempt by mutableStateOf(true)

    private val smsPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshSystemState()
        when {
            // Forwarding may already be on when the permission was revoked in system settings.
            granted -> if (!viewModel.state.value.settings.forwardingEnabled) onForwardingChange(true)
            shouldShowRequestPermissionRationale(Manifest.permission.RECEIVE_SMS) ->
                dialog = Dialog.SMS_DENIED

            else -> dialog = Dialog.SMS_DENIED_PERMANENTLY
        }
    }

    private val batteryRequest = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshSystemState() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshSystemState()
        setContent {
            MSGTransferTheme {
                AppContent()
                AppDialogs()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Permissions and the battery exemption can be changed in system settings.
        refreshSystemState()
    }

    @Composable
    private fun AppContent() {
        // Lifecycle-aware: the database and settings are not observed while the app is hidden.
        val state by viewModel.state.collectAsStateWithLifecycle()
        val bind by viewModel.bind.collectAsStateWithLifecycle()
        val actionFailed by viewModel.actionFailed.collectAsStateWithLifecycle()
        val update by viewModel.update.collectAsStateWithLifecycle()
        val consentGiven = state.settings.consentGiven
        LifecycleResumeEffect(consentGiven) {
            if (consentGiven) viewModel.checkForUpdateIfDue()
            onPauseOrDispose {}
        }
        var showSettings by rememberSaveable { mutableStateOf(false) }
        val bound = state.settings.bound
        LaunchedEffect(bound) { if (!bound) showSettings = false }
        BackHandler(enabled = showSettings && bound) { showSettings = false }

        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            val modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
            when {
                state.loading -> Box(modifier.fillMaxSize())
                state.storageError -> Text(
                    text = stringResource(R.string.error_storage),
                    modifier = modifier.padding(24.dp),
                )

                !state.settings.consentGiven -> ConsentScreen(
                    onAccept = viewModel::acceptConsent,
                    modifier = modifier,
                )

                !bound -> BindScreen(
                    state = bind,
                    notice = state.settings.notice,
                    onCodeChange = viewModel::onCodeChange,
                    onBind = { if (viewModel.validateBindCode()) withOwner { viewModel.bind() } },
                    modifier = modifier,
                )

                showSettings -> SettingsScreen(
                    settings = state.settings,
                    versionName = viewModel.versionName,
                    update = update,
                    onCheckUpdate = { viewModel.checkForUpdate() },
                    onDownloadUpdate = viewModel::downloadUpdate,
                    onInstallUpdate = ::installUpdate,
                    onForwardSensitiveChange = { withOwner { viewModel.setForwardSensitive(it) } },
                    onMaskSenderChange = { withOwner { viewModel.setMaskSender(it) } },
                    onBack = { showSettings = false },
                    modifier = modifier,
                )

                else -> MainScreen(
                    settings = state.settings,
                    queueSize = state.queueSize,
                    events = state.events,
                    smsGranted = smsGranted,
                    batteryExempt = batteryExempt,
                    actionFailed = actionFailed,
                    update = update,
                    onDownloadUpdate = viewModel::downloadUpdate,
                    onInstallUpdate = ::installUpdate,
                    onForwardingChange = ::onForwardingChange,
                    onGrantSms = { dialog = Dialog.SMS_RATIONALE },
                    onRequestBatteryExemption = ::requestBatteryExemption,
                    onOpenSettings = { showSettings = true },
                    onUnbind = { dialog = Dialog.UNBIND },
                    modifier = modifier,
                )
            }
        }
    }

    @Composable
    private fun AppDialogs() {
        val shown = dialog ?: return
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(shown.title)) },
            text = { Text(stringResource(shown.text)) },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    onDialogConfirmed(shown)
                }) { Text(stringResource(shown.confirm)) }
            },
            dismissButton = if (shown.showCancel) {
                {
                    TextButton(onClick = { dialog = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            } else {
                null
            },
        )
    }

    private fun onDialogConfirmed(confirmed: Dialog) = when (confirmed) {
        Dialog.SMS_RATIONALE -> launchSmsPermissionRequest()
        Dialog.SMS_DENIED_PERMANENTLY -> openAppSettings()
        Dialog.UNBIND -> withOwner { viewModel.unbind() }
        Dialog.SMS_DENIED, Dialog.NO_LOCK, Dialog.INSTALL_FAILED -> Unit
    }

    /** Switching off needs nothing; switching on needs the SMS permission and the owner. */
    private fun onForwardingChange(enable: Boolean) {
        if (!enable) {
            viewModel.disableForwarding()
            return
        }
        if (!hasSmsPermission()) {
            dialog = Dialog.SMS_RATIONALE
            return
        }
        withOwner {
            viewModel.enableForwarding()
            if (!isBatteryExempt()) requestBatteryExemption()
        }
    }

    /** Runs [action] only after the owner is confirmed. Without a screen lock nothing runs. */
    private fun withOwner(action: () -> Unit) {
        when {
            !isDeviceSecure() -> dialog = Dialog.NO_LOCK
            viewModel.ownerSession.isFresh() -> action()
            else -> ownerAuth.authenticate { confirmed ->
                if (confirmed) {
                    viewModel.ownerSession.markAuthenticated()
                    action()
                }
            }
        }
    }

    private fun launchSmsPermissionRequest() {
        try {
            smsPermissionRequest.launch(Manifest.permission.RECEIVE_SMS)
        } catch (e: Exception) {
            dialog = Dialog.SMS_DENIED_PERMANENTLY
        }
    }

    /** The app is installed as a personal APK, so the direct system request is acceptable. */
    @SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        try {
            batteryRequest.launch(
                packageIntent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            )
        } catch (e: Exception) {
            // No system screen for this request: the warning stays on the main screen.
        }
    }

    /** The system installer asks for confirmation and for the permission to install apps. */
    private fun installUpdate() {
        val ready = viewModel.update.value as? UpdateState.Ready ?: return
        try {
            startActivity((application as MsgTransferApp).updates.installIntent(ready.apk))
        } catch (e: Exception) {
            dialog = Dialog.INSTALL_FAILED
        }
    }

    private fun openAppSettings() {
        try {
            startActivity(packageIntent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS))
        } catch (e: Exception) {
            // Nothing to open on this device.
        }
    }

    private fun packageIntent(action: String) =
        Intent(action, Uri.fromParts("package", packageName, null))

    private fun refreshSystemState() {
        smsGranted = hasSmsPermission()
        batteryExempt = isBatteryExempt()
    }

    private fun isBatteryExempt(): Boolean =
        getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true
}
