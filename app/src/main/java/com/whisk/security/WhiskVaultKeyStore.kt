package com.whisk.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.os.Build
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android-Keystore-backed encryption for locked note bodies.
 *
 * New values use a versioned envelope and authenticate the owning note and vault.
 * Legacy v1 values are decryptable for migration, but malformed/legacy plaintext values
 * fail closed: ciphertext is never returned as if it were plaintext.
 */
object WhiskVaultKeyStore {
    private const val KEY_ALIAS = "whisk_locked_notes_key_v2"
    private const val LEGACY_KEY_ALIAS = "whisk_vault_locked_notes_key"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding" // nosemgrep: kotlin.lang.security.gcm-detection.gcm-detection
    private const val V2_PREFIX = "WHISK2:"
    private const val IV_SIZE_BYTES = 12
    private const val TAG_SIZE_BITS = 128
    // Keystore authorization is deliberately short-lived; the UI prompts again for every reveal.
    private const val AUTH_VALIDITY_SECONDS = 30

    private fun getSecretKey(alias: String = KEY_ALIAS, requireAuthentication: Boolean = alias == KEY_ALIAS): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(alias)) {
            return (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey
                ?: throw GeneralSecurityException("Locked-note key entry is unavailable")
        }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
        if (requireAuthentication) {
            builder.setUserAuthenticationRequired(true)
            // Invalidate the key if the enrolled biometric set changes; do not silently
            // preserve access after a new fingerprint/face is enrolled.
            builder.setInvalidatedByBiometricEnrollment(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(AUTH_VALIDITY_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG)
            } else {
                @Suppress("DEPRECATION")
                builder.setUserAuthenticationValidityDurationSeconds(AUTH_VALIDITY_SECONDS)
            }
        }
        generator.init(builder.build())
        return generator.generateKey()
    }

    /** Cipher used by BiometricPrompt to authorize use of the actual note-encryption key. */
    @Throws(GeneralSecurityException::class)
    fun createAuthenticationCipher(): Cipher =
        // Android Keystore generates a fresh random 96-bit GCM IV for each ENCRYPT_MODE init.
        // nosemgrep: kotlin.lang.security.gcm-detection.gcm-detection
        Cipher.getInstance(TRANSFORMATION)
            .apply { init(Cipher.ENCRYPT_MODE, getSecretKey()) }

    private fun aad(noteId: String, vaultId: String): ByteArray =
        "whisk:locked-note:v2:$vaultId:$noteId".toByteArray(Charsets.UTF_8)

    /**
     * Encryption failures are propagated. Callers must not persist the original plaintext
     * when this method fails.
     */
    @Throws(GeneralSecurityException::class)
    fun encryptLockedContent(
        plaintext: String,
        noteId: String = "",
        vaultId: String = "",
    ): String {
        if (plaintext.isEmpty()) return ""
        // Android Keystore generates a fresh random 96-bit GCM IV for each ENCRYPT_MODE init.
        // nosemgrep: kotlin.lang.security.gcm-detection.gcm-detection
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
        cipher.updateAAD(aad(noteId, vaultId))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        require(iv.size == IV_SIZE_BYTES) { "Unexpected AES-GCM IV length" }
        val envelope = byteArrayOf(iv.size.toByte()) + iv + encrypted
        return V2_PREFIX + Base64.getEncoder().encodeToString(envelope)
    }

    /**
     * Decrypts v2 values only for their original note/vault identity. Unprefixed values are
     * treated as legacy v1 envelopes (no AAD) to permit an explicit migration path.
     * Any invalid, truncated, unauthenticated or plaintext legacy value throws.
     */
    @Throws(GeneralSecurityException::class, IllegalArgumentException::class)
    fun decryptLockedContent(
        cipherText: String,
        noteId: String = "",
        vaultId: String = "",
    ): String {
        if (cipherText.isEmpty()) return ""
        val isV2 = cipherText.startsWith(V2_PREFIX)
        val encoded = if (isV2) cipherText.removePrefix(V2_PREFIX) else cipherText
        val envelope = try {
            Base64.getDecoder().decode(encoded)
        } catch (e: IllegalArgumentException) {
            throw GeneralSecurityException("Locked-note ciphertext is not valid Base64", e)
        }
        if (envelope.size < 1 + IV_SIZE_BYTES + TAG_SIZE_BITS / 8) {
            throw GeneralSecurityException("Locked-note ciphertext is truncated")
        }
        val ivLength = envelope[0].toInt() and 0xff
        if (ivLength != IV_SIZE_BYTES || envelope.size <= 1 + ivLength + TAG_SIZE_BITS / 8) {
            throw GeneralSecurityException("Locked-note ciphertext has an invalid envelope")
        }

        val iv = envelope.copyOfRange(1, 1 + ivLength)
        val encrypted = envelope.copyOfRange(1 + ivLength, envelope.size)
        val key = if (isV2) getSecretKey() else getSecretKey(LEGACY_KEY_ALIAS, requireAuthentication = false)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_SIZE_BITS, iv)) // nosemgrep: kotlin.lang.security.gcm-detection.gcm-detection
        if (isV2) cipher.updateAAD(aad(noteId, vaultId))
        val plaintext = cipher.doFinal(encrypted) // AuthenticationTagException must propagate.
        return plaintext.toString(Charsets.UTF_8)
    }
}
