package com.example.data.security

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricCapabilityStatus {
    BIOMETRIC_STRONG_READY,
    BIOMETRIC_WEAK_READY,
    DEVICE_CREDENTIAL_ONLY,
    NONE_ENROLLED,
    HARDWARE_UNAVAILABLE,
    NO_HARDWARE
}

data class BiometricCapability(
    val status: BiometricCapabilityStatus,
    val statusLabel: String
) {
    val canAuthenticateWithBiometric: Boolean
        get() = status == BiometricCapabilityStatus.BIOMETRIC_STRONG_READY ||
            status == BiometricCapabilityStatus.BIOMETRIC_WEAK_READY

    val canAuthenticateWithSystem: Boolean
        get() = canAuthenticateWithBiometric ||
            status == BiometricCapabilityStatus.DEVICE_CREDENTIAL_ONLY
}

sealed class BiometricAuthResult {
    data object Success : BiometricAuthResult()
    data object Cancelled : BiometricAuthResult()
    data object UseFallbackPin : BiometricAuthResult()
    data class FailedAttempt(val message: String) : BiometricAuthResult()
    data class Lockout(val permanent: Boolean, val message: String) : BiometricAuthResult()
    data class Error(val message: String) : BiometricAuthResult()
}

object BiometricAuthHelper {

    private fun biometricOnlyAuthenticators(): Int =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK

    /**
     * API-level safe authenticators that allow biometrics with automatic system screen-lock
     * (PIN/Pattern/Password) fallback.
     * Note: On Android 10 (API 29) and below, BIOMETRIC_STRONG | DEVICE_CREDENTIAL throws
     * IllegalArgumentException in PromptInfo.Builder; BIOMETRIC_WEAK | DEVICE_CREDENTIAL is safe.
     */
    private fun systemCredentialAuthenticators(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    fun checkCapability(context: Context): BiometricCapability {
        return runCatching {
            val manager = BiometricManager.from(context)

            val strongStatus = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            if (strongStatus == BiometricManager.BIOMETRIC_SUCCESS) {
                return BiometricCapability(
                    status = BiometricCapabilityStatus.BIOMETRIC_STRONG_READY,
                    statusLabel = "Fingerprint / Face ID Ready"
                )
            }

            val weakStatus = manager.canAuthenticate(biometricOnlyAuthenticators())
            if (weakStatus == BiometricManager.BIOMETRIC_SUCCESS) {
                return BiometricCapability(
                    status = BiometricCapabilityStatus.BIOMETRIC_WEAK_READY,
                    statusLabel = "Biometric Unlock Ready"
                )
            }

            val systemStatus = manager.canAuthenticate(systemCredentialAuthenticators())
            if (systemStatus == BiometricManager.BIOMETRIC_SUCCESS) {
                return BiometricCapability(
                    status = BiometricCapabilityStatus.DEVICE_CREDENTIAL_ONLY,
                    statusLabel = "Device Screen Lock Ready"
                )
            }

            when (weakStatus) {
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricCapability(
                    status = BiometricCapabilityStatus.NONE_ENROLLED,
                    statusLabel = "No Biometrics Enrolled"
                )
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricCapability(
                    status = BiometricCapabilityStatus.NO_HARDWARE,
                    statusLabel = "No Biometric Sensor"
                )
                else -> BiometricCapability(
                    status = BiometricCapabilityStatus.HARDWARE_UNAVAILABLE,
                    statusLabel = "Biometric Sensor Unavailable"
                )
            }
        }.getOrElse {
            BiometricCapability(
                status = BiometricCapabilityStatus.HARDWARE_UNAVAILABLE,
                statusLabel = "Biometric Check Unavailable"
            )
        }
    }

    fun isBiometricAvailable(context: Context): Boolean {
        return checkCapability(context).canAuthenticateWithSystem
    }

    /**
     * Launches Android's system BiometricPrompt.
     * - When [allowDeviceCredential] is true (default when no custom Vault PIN is required),
     *   Android automatically provides system PIN/Pattern/Password fallback.
     * - When [allowDeviceCredential] is false (when the user has configured an in-app Vault PIN),
     *   a "Use Vault PIN" negative button is shown so the user can drop back to the Vault PIN pad.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "Unlock Wealth Manager",
        subtitle: String = "Verify your identity to view sensitive balances",
        description: String = "Authentication is required to access your financial dashboard.",
        allowDeviceCredential: Boolean = true,
        negativeButtonText: String = "Use Vault PIN",
        onResult: (BiometricAuthResult) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onResult(BiometricAuthResult.Cancelled)
            return
        }

        val capability = checkCapability(activity)
        if (!capability.canAuthenticateWithSystem) {
            onResult(
                BiometricAuthResult.Error(
                    "No biometrics or screen lock enrolled on this device."
                )
            )
            return
        }

        runCatching {
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        onResult(BiometricAuthResult.Success)
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        onResult(
                            BiometricAuthResult.FailedAttempt(
                                "Biometric not recognized. Please try again."
                            )
                        )
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        when (errorCode) {
                            BiometricPrompt.ERROR_NEGATIVE_BUTTON -> {
                                onResult(BiometricAuthResult.UseFallbackPin)
                            }
                            BiometricPrompt.ERROR_USER_CANCELED,
                            BiometricPrompt.ERROR_CANCELED -> {
                                onResult(BiometricAuthResult.Cancelled)
                            }
                            BiometricPrompt.ERROR_LOCKOUT -> {
                                onResult(
                                    BiometricAuthResult.Lockout(
                                        permanent = false,
                                        message = "Too many biometric attempts. Wait 30 seconds or use your fallback PIN."
                                    )
                                )
                            }
                            BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> {
                                onResult(
                                    BiometricAuthResult.Lockout(
                                        permanent = true,
                                        message = "Biometrics temporarily locked by Android. Unlock your device or use your Vault PIN."
                                    )
                                )
                            }
                            else -> {
                                onResult(
                                    BiometricAuthResult.Error(
                                        errString.toString().ifBlank { "Biometric authentication failed." }
                                    )
                                )
                            }
                        }
                    }
                }
            )

            // If device only supports device credential (no enrolled biometric), always allow device credential.
            val useDeviceCred = allowDeviceCredential || !capability.canAuthenticateWithBiometric
            val builder = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setDescription(description)
                .setConfirmationRequired(false)

            if (useDeviceCred) {
                builder.setAllowedAuthenticators(systemCredentialAuthenticators())
            } else {
                builder.setAllowedAuthenticators(biometricOnlyAuthenticators())
                builder.setNegativeButtonText(negativeButtonText)
            }

            prompt.authenticate(builder.build())
        }.onFailure { err ->
            onResult(
                BiometricAuthResult.Error(
                    err.localizedMessage ?: "Biometric prompt unavailable on this device."
                )
            )
        }
    }

    /**
     * Backward-compatible convenience wrapper for simple confirmation flows.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "Unlock Wealth Manager",
        subtitle: String = "Use Fingerprint, Face, or Device Lock to access your financial dashboard",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        authenticate(
            activity = activity,
            title = title,
            subtitle = subtitle,
            allowDeviceCredential = true
        ) { result ->
            when (result) {
                is BiometricAuthResult.Success -> onSuccess()
                is BiometricAuthResult.Lockout -> onError(result.message)
                is BiometricAuthResult.Error -> onError(result.message)
                is BiometricAuthResult.FailedAttempt,
                is BiometricAuthResult.Cancelled,
                is BiometricAuthResult.UseFallbackPin -> Unit
            }
        }
    }

    fun buildEnrollBiometricsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                putExtra(
                    Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }
}
