package com.unplugguard.app.ui

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import androidx.activity.result.ActivityResultLauncher
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Shared API 26-37 biometric + device credential authentication helper used by both
 * AlarmActivity (disarming ALARMING) and MainActivity (disarming ARMED/GRACE or disabling Max Protection).
 * Never bypasses auth on a secured device.
 */
class DeviceAuthHelper(
    private val activity: FragmentActivity,
    private val credentialFallbackLauncher: ActivityResultLauncher<Intent>
) {

    fun requestAuth(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancel: () -> Unit = {}
    ) {
        val keyguardManager = activity.getSystemService(KeyguardManager::class.java)
        if (keyguardManager?.isDeviceSecure == false) {
            onSuccess()
            return
        }

        val biometricManager = BiometricManager.from(activity)
        val canUseBiometricPrompt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            biometricManager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            biometricManager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        }

        if (!canUseBiometricPrompt) {
            launchDeviceCredentialFallback(keyguardManager, title, subtitle, onSuccess, onError)
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_CANCELED -> onCancel()

                    BiometricPrompt.ERROR_LOCKOUT,
                    BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
                    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                    BiometricPrompt.ERROR_NO_BIOMETRICS,
                    BiometricPrompt.ERROR_HW_NOT_PRESENT,
                    BiometricPrompt.ERROR_HW_UNAVAILABLE,
                    BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED -> {
                        if (keyguardManager?.isDeviceSecure == false) {
                            onSuccess()
                        } else {
                            launchDeviceCredentialFallback(keyguardManager, title, subtitle, onSuccess, onError)
                        }
                    }

                    else -> onError(errString.toString())
                }
            }

            override fun onAuthenticationFailed() {
                // System BiometricPrompt already displays inline retry feedback while keeping the prompt open.
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val promptInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                    .build()
            } else {
                @Suppress("DEPRECATION")
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setDeviceCredentialAllowed(true)
                    .build()
            }
        } catch (_: IllegalArgumentException) {
            null
        }

        if (promptInfo != null) {
            try {
                prompt.authenticate(promptInfo)
                return
            } catch (_: Exception) {
            }
        }

        launchDeviceCredentialFallback(keyguardManager, title, subtitle, onSuccess, onError)
    }

    private fun launchDeviceCredentialFallback(
        keyguardManager: KeyguardManager?,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (keyguardManager?.isDeviceSecure == false) {
            onSuccess()
            return
        }
        @Suppress("DEPRECATION")
        val confirmIntent = try {
            keyguardManager?.createConfirmDeviceCredentialIntent(title, subtitle)
        } catch (_: Exception) {
            null
        }
        if (confirmIntent != null) {
            try {
                credentialFallbackLauncher.launch(confirmIntent)
                return
            } catch (_: Exception) {
            }
        }
        onError("Verification prompt unavailable. Unlock your device and tap again.")
    }
}
