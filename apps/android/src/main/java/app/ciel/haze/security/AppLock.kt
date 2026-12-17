package app.ciel.haze.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import app.ciel.haze.auth.CielAccounts
import app.ciel.haze.data.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow

object AppLock {
    val locked = MutableStateFlow(false)

    @Volatile private var authenticating = false

    fun available(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun onLaunch(context: Context) {
        val accountRequiresLock = CielAccounts.session.value?.user?.appLockEnabled == true
        if ((AppSettings.appLock.value || accountRequiresLock) && available(context)) locked.value = true
    }

    fun onBackground(context: Context) {
        if (!authenticating) onLaunch(context)
    }

    fun authenticate(activity: Activity, title: String, legacy: (Intent) -> Unit, onResult: (Boolean) -> Unit) {
        if (authenticating || !available(activity)) {
            onResult(false)
            return
        }
        authenticating = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val builder = BiometricPrompt.Builder(activity).setTitle(title)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
            builder.build().authenticate(
                CancellationSignal(),
                activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        finish(true, onResult)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        finish(false, onResult)
                    }
                },
            )
        } else {
            val intent = activity.getSystemService(KeyguardManager::class.java)
                ?.createConfirmDeviceCredentialIntent(title, null)
            if (intent == null) finish(false, onResult) else {
                pendingLegacy = onResult
                legacy(intent)
            }
        }
    }

    private var pendingLegacy: ((Boolean) -> Unit)? = null

    fun onLegacyResult(ok: Boolean) {
        pendingLegacy?.let { finish(ok, it) }
        pendingLegacy = null
    }

    private fun finish(ok: Boolean, onResult: (Boolean) -> Unit) {
        authenticating = false
        if (ok) locked.value = false
        onResult(ok)
    }
}
