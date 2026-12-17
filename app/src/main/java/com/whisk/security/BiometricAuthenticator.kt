package com.whisk.security

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

interface BiometricAuthenticator {
    fun isAvailable(context: Context): Boolean
    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    )
}

class DefaultBiometricAuthenticator : BiometricAuthenticator {

    override fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS

    private fun findFragmentActivity(context: Context): FragmentActivity? {
        var currentContext = context
        while (currentContext is ContextWrapper) {
            if (currentContext is FragmentActivity) return currentContext
            currentContext = currentContext.baseContext
        }
        return null
    }

    override fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val activity = findFragmentActivity(context)
        if (activity == null) {
            onError("Biometric authentication failed: Host activity is not available.")
            return
        }
        if (!isAvailable(context)) {
            onError("Strong biometric authentication is not configured on this device.")
            return
        }

        // Authorize the same Android Keystore key that encrypts locked-note content.
        // A separate cosmetic biometric key would not protect the actual note ciphertext.
        val cryptoObject = try {
            BiometricPrompt.CryptoObject(WhiskVaultKeyStore.createAuthenticationCipher())
        } catch (e: Exception) {
            onError("Secure note key is unavailable: ${e.message ?: "unknown error"}")
            return
        }

        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    if (result.cryptoObject?.cipher == null) {
                        onError("Biometric authentication did not authorize the secure note key.")
                        return
                    }
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onError("Authentication failed. Please try again.")
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Cancel")
            .build()

        try {
            prompt.authenticate(promptInfo, cryptoObject)
        } catch (e: Exception) {
            onError("Failed to initiate secure biometric prompt: ${e.message}")
        }
    }
}
