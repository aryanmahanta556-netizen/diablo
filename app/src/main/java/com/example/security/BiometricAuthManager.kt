package com.example.security

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

sealed interface AuthAvailability {
    data object Available : AuthAvailability
    data class Unavailable(val reason: String) : AuthAvailability
}

object BiometricAuthManager {

    private fun authenticators(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        } else {
            BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        }
    }

    fun checkAvailability(context: Context): AuthAvailability {
        val manager = BiometricManager.from(context)
        return when (manager.canAuthenticate(authenticators())) {
            BiometricManager.BIOMETRIC_SUCCESS -> AuthAvailability.Available
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
                AuthAvailability.Unavailable("No biometric hardware found. Set a device PIN/pattern to enable lock.")
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                AuthAvailability.Unavailable("Biometric sensor temporarily unavailable.")
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                AuthAvailability.Unavailable("No fingerprint or screen lock enrolled on this device.")
            else ->
                AuthAvailability.Unavailable("Device authentication is currently unavailable.")
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String = "Unlock DIABLO",
        subtitle: String = "Verify your identity to access encrypted data",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ): () -> Unit {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onError(errString.toString())
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                // Prompt remains open for retry
            }
        }

        if (activity.isFinishing || activity.isDestroyed) {
            onError("Screen is not active. Reopen DIABLO and try again.")
            return {}
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val infoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators())

        return try {
            prompt.authenticate(infoBuilder.build())
            val cancel: () -> Unit = {
                executor.execute {
                    runCatching { prompt.cancelAuthentication() }
                }
            }
            cancel
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Unable to start device authentication.")
            ({})
        }
    }
}
