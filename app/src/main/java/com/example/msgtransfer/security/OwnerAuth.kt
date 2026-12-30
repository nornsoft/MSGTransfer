package com.example.msgtransfer.security

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.msgtransfer.R

/** Remembers a successful owner check for [VALID_MS]. Kept in memory only. */
class OwnerSession {

    @Volatile
    private var authenticatedAt = NEVER

    fun markAuthenticated() {
        authenticatedAt = SystemClock.elapsedRealtime()
    }

    fun isFresh(): Boolean {
        val at = authenticatedAt
        return at != NEVER && SystemClock.elapsedRealtime() - at < VALID_MS
    }

    private companion object {
        const val NEVER = -1L
        const val VALID_MS = 60_000L
    }
}

/**
 * Asks the owner to confirm with biometrics or the screen lock.
 *
 * Must be created before the activity is started: it registers an activity result launcher.
 */
class OwnerAuth(private val activity: FragmentActivity) {

    private var pending: ((Boolean) -> Unit)? = null

    private val credentialLauncher = activity.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result -> finish(result.resultCode == Activity.RESULT_OK) }

    /** [onResult] receives true only after a successful check. */
    fun authenticate(onResult: (Boolean) -> Unit) {
        if (!activity.isDeviceSecure()) {
            onResult(false)
            return
        }
        pending = onResult
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) showPrompt() else showKeyguard()
        } catch (e: Exception) {
            finish(false)
        }
    }

    private fun showPrompt() {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                finish(true)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                finish(false)
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(R.string.auth_title))
            .setSubtitle(activity.getString(R.string.auth_subtitle))
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }

    /**
     * Before Android 10 the biometric library may use FingerprintManager, which needs the
     * USE_FINGERPRINT permission. This app does not request it, so on those versions the system
     * screen-lock confirmation (PIN, pattern or password) is used instead.
     */
    private fun showKeyguard() {
        val keyguard = activity.getSystemService(KeyguardManager::class.java)
        @Suppress("DEPRECATION")
        val intent = keyguard?.createConfirmDeviceCredentialIntent(
            activity.getString(R.string.auth_title),
            activity.getString(R.string.auth_subtitle),
        )
        if (intent == null) finish(false) else credentialLauncher.launch(intent)
    }

    private fun finish(success: Boolean) {
        val callback = pending
        pending = null
        callback?.invoke(success)
    }
}
