package com.whisk.security

import android.content.Context
import androidx.biometric.BiometricManager

object BiometricAuthHelper {
    var authenticator: BiometricAuthenticator = DefaultBiometricAuthenticator()

    fun isBiometricAvailable(
        context: Context,
        authenticators: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
    ): Boolean {
        return authenticator.isAvailable(context, authenticators)
    }

    fun promptBiometricAuth(
        context: Context,
        title: String = "Authenticate to unlock secret note",
        subtitle: String = "Use your enrolled biometric or device credential to unlock this note",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        authenticator.authenticate(
            context = context,
            title = title,
            subtitle = subtitle,
            onSuccess = onSuccess,
            onError = onError,
        )
    }
}
