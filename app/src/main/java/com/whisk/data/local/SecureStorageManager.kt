package com.whisk.data.local

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class KeyStoreCorruptedException(message: String, cause: Throwable? = null) : SecurityException(message, cause)

class SecureStorageManager(
    private val context: Context,
    private val customSharedPreferences: SharedPreferences? = null,
) {
    private var prefsInstance: SharedPreferences? = customSharedPreferences
    private var legacyPrefsInstance: SharedPreferences? = null
    private var initError: Exception? = null
    var isStorageCorrupted: Boolean = false
        private set

    companion object {
        private const val KEY_ALIAS = "whisk_secure_storage_aes_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE_BYTES = 12
        private const val TAG_SIZE_BITS = 128
        private const val V2_PREFS_NAME = "whisk_secure_vault_v2_prefs"
        private const val LEGACY_PREFS_NAME = "whisk_secure_vault_prefs"
    }

    @Synchronized
    private fun getPrefs(): SharedPreferences {
        if (isStorageCorrupted) {
            throw KeyStoreCorruptedException(
                "Secure key storage is in a corrupted state: ${initError?.message}. Perform explicit reset to recover storage.",
                initError
            )
        }
        prefsInstance?.let { return it }

        return try {
            val created = context.getSharedPreferences(V2_PREFS_NAME, Context.MODE_PRIVATE)
            prefsInstance = created
            created
        } catch (e: Exception) {
            isStorageCorrupted = true
            initError = e
            throw KeyStoreCorruptedException(
                "Secure key storage initialization failed: ${e.message}. Stored secrets were not deleted.",
                e
            )
        }
    }

    @Synchronized
    private fun getLegacyPrefs(): SharedPreferences? {
        if (legacyPrefsInstance != null) return legacyPrefsInstance
        return try {
            @Suppress("DEPRECATION")
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            @Suppress("DEPRECATION")
            val legacy = EncryptedSharedPreferences.create(
                context,
                LEGACY_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
            legacyPrefsInstance = legacy
            legacy
        } catch (_: Exception) {
            null
        }
    }

    private fun getSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
                ?: throw KeyStoreCorruptedException("Keystore key entry is unavailable")
        }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptValue(plaintext: String): String {
        if (customSharedPreferences != null) return plaintext
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = byteArrayOf(iv.size.toByte()) + iv + encrypted
        return Base64.getEncoder().encodeToString(combined)
    }

    private fun decryptValue(encodedCiphertext: String): String {
        if (customSharedPreferences != null) return encodedCiphertext
        val combined = Base64.getDecoder().decode(encodedCiphertext)
        if (combined.size <= 1 + IV_SIZE_BYTES) return ""
        val ivLength = combined[0].toInt() and 0xff
        val iv = combined.copyOfRange(1, 1 + ivLength)
        val ciphertext = combined.copyOfRange(1 + ivLength, combined.size)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), GCMParameterSpec(TAG_SIZE_BITS, iv))
        val plaintext = cipher.doFinal(ciphertext)
        return plaintext.toString(Charsets.UTF_8)
    }

    @Synchronized
    fun saveSecret(key: String, value: String) {
        val prefs = getPrefs()
        try {
            val encryptedValue = encryptValue(value)
            prefs.edit { putString(key, encryptedValue) }
        } catch (e: Exception) {
            isStorageCorrupted = true
            initError = e
            throw KeyStoreCorruptedException("Error saving secret to secure storage: ${e.message}", e)
        }
    }

    @Synchronized
    fun getSecret(key: String, defaultValue: String = ""): String {
        val prefs = getPrefs()
        return try {
            val raw = prefs.getString(key, null)
            if (raw != null) {
                decryptValue(raw)
            } else {
                // One-time safe migration from legacy EncryptedSharedPreferences without deleting legacy secret
                val legacy = getLegacyPrefs()
                val legacyValue = legacy?.getString(key, null)
                if (legacyValue != null) {
                    saveSecret(key, legacyValue)
                    legacyValue
                } else {
                    defaultValue
                }
            }
        } catch (e: Exception) {
            isStorageCorrupted = true
            initError = e
            throw KeyStoreCorruptedException("Error reading secret from secure storage: ${e.message}", e)
        }
    }

    @Synchronized
    fun removeSecret(key: String) {
        val prefs = getPrefs()
        try {
            prefs.edit { remove(key) }
        } catch (e: Exception) {
            isStorageCorrupted = true
            initError = e
            throw KeyStoreCorruptedException("Error removing secret from secure storage: ${e.message}", e)
        }
    }

    @Synchronized
    fun resetCorruptedStorage() {
        context.deleteSharedPreferences(V2_PREFS_NAME)
        context.deleteSharedPreferences(LEGACY_PREFS_NAME)
        prefsInstance = null
        legacyPrefsInstance = null
        isStorageCorrupted = false
        initError = null
    }
}
