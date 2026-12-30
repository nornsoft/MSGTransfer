package com.example.msgtransfer.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.msgtransfer.data.crypto.KeystoreCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** Status shown to the owner after the binding or forwarding was stopped without their action. */
enum class Notice {
    NONE,

    /** The server answered 401 or 403 `device_inactive`. */
    TOKEN_RESET,

    /** The stored token can no longer be decrypted on this device. */
    KEY_LOST,

    /** The server answered 403 `forwarding_disabled`. */
    STOPPED_IN_BOT,
}

enum class Counter { SENT, FILTERED, SKIPPED, DROPPED }

data class AppSettings(
    val consentGiven: Boolean = false,
    val bound: Boolean = false,
    val forwardingEnabled: Boolean = true,
    val forwardSensitive: Boolean = true,
    val maskSender: Boolean = false,
    val sent: Long = 0,
    val filtered: Long = 0,
    val skipped: Long = 0,
    val dropped: Long = 0,
    val lastSentAt: Long = 0,
    val notice: Notice = Notice.NONE,
) {
    /** SMS are accepted and sent only when all three conditions hold. */
    val active: Boolean get() = consentGiven && bound && forwardingEnabled
}

/**
 * Consent, flags, the encrypted device token and counters. No message content is stored here.
 *
 * Read errors are not turned into default values: a caller that cannot read the settings must
 * not conclude that forwarding is switched off.
 */
class SettingsStore(context: Context, private val cipher: KeystoreCipher) {

    private val store = context.applicationContext.settingsDataStore

    val flow: Flow<AppSettings> = store.data.map { it.toSettings() }.distinctUntilChanged()

    suspend fun current(): AppSettings = flow.first()

    suspend fun setConsentGiven() {
        store.edit { it[CONSENT] = true }
    }

    suspend fun setForwardingEnabled(enabled: Boolean, notice: Notice) {
        store.edit {
            it[FORWARDING] = enabled
            it[NOTICE] = notice.name
        }
    }

    suspend fun setForwardSensitive(enabled: Boolean) {
        store.edit { it[FORWARD_SENSITIVE] = enabled }
    }

    suspend fun setMaskSender(enabled: Boolean) {
        store.edit { it[MASK_SENDER] = enabled }
    }

    /**
     * Stores the token encrypted and switches forwarding on.
     * Returns false if the Keystore refused to encrypt it.
     */
    suspend fun saveToken(token: String): Boolean {
        val encrypted = try {
            cipher.encrypt(token)
        } catch (e: Exception) {
            return false
        }
        store.edit {
            it[TOKEN] = encrypted
            it[FORWARDING] = true
            it[NOTICE] = Notice.NONE.name
        }
        return true
    }

    /** Returns the decrypted token, or null if there is none or it can no longer be decrypted. */
    suspend fun readToken(): String? {
        val encrypted = store.data.first()[TOKEN] ?: return null
        return cipher.decrypt(encrypted)
    }

    /** Removes the token and switches forwarding off. */
    suspend fun clearBinding(notice: Notice) {
        store.edit {
            it.remove(TOKEN)
            it[FORWARDING] = false
            it[NOTICE] = notice.name
        }
    }

    suspend fun increment(counter: Counter, by: Int = 1, sentAt: Long? = null) {
        val key = when (counter) {
            Counter.SENT -> COUNT_SENT
            Counter.FILTERED -> COUNT_FILTERED
            Counter.SKIPPED -> COUNT_SKIPPED
            Counter.DROPPED -> COUNT_DROPPED
        }
        store.edit {
            it[key] = (it[key] ?: 0L) + by
            if (sentAt != null) it[LAST_SENT_AT] = sentAt
        }
    }

    private fun Preferences.toSettings() = AppSettings(
        consentGiven = this[CONSENT] ?: false,
        bound = !this[TOKEN].isNullOrEmpty(),
        forwardingEnabled = this[FORWARDING] ?: true,
        forwardSensitive = this[FORWARD_SENSITIVE] ?: true,
        maskSender = this[MASK_SENDER] ?: false,
        sent = this[COUNT_SENT] ?: 0L,
        filtered = this[COUNT_FILTERED] ?: 0L,
        skipped = this[COUNT_SKIPPED] ?: 0L,
        dropped = this[COUNT_DROPPED] ?: 0L,
        lastSentAt = this[LAST_SENT_AT] ?: 0L,
        notice = Notice.entries.firstOrNull { it.name == this[NOTICE] } ?: Notice.NONE,
    )

    private companion object {
        val CONSENT = booleanPreferencesKey("consent_given")
        val FORWARDING = booleanPreferencesKey("forwarding_enabled")
        val FORWARD_SENSITIVE = booleanPreferencesKey("forward_sensitive")
        val MASK_SENDER = booleanPreferencesKey("mask_sender")
        val TOKEN = stringPreferencesKey("device_token_enc")
        val NOTICE = stringPreferencesKey("notice")
        val COUNT_SENT = longPreferencesKey("count_sent")
        val COUNT_FILTERED = longPreferencesKey("count_filtered")
        val COUNT_SKIPPED = longPreferencesKey("count_skipped")
        val COUNT_DROPPED = longPreferencesKey("count_dropped")
        val LAST_SENT_AT = longPreferencesKey("last_sent_at")
    }
}
