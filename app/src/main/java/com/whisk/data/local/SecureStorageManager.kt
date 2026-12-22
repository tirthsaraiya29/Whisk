package com.whisk.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class KeyStoreCorruptedException(message: String, cause: Throwable? = null) : SecurityException(message, cause)

class SecureStorageManager(
    private val context: Context,
    private val customSharedPreferences: SharedPreferences? = null,
) {

    private var prefsInstance: SharedPreferences? = customSharedPreferences
    private var initError: Exception? = null
    var isStorageCorrupted: Boolean = false
        private set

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
            val created = createEncryptedSharedPreferences(context)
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

    private fun createEncryptedSharedPreferences(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            "whisk_secure_vault_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    @Synchronized
    fun saveSecret(key: String, value: String) {
        val prefs = getPrefs()
        try {
            prefs.edit { putString(key, value) }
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
            prefs.getString(key, defaultValue) ?: defaultValue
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
        context.deleteSharedPreferences("whisk_secure_vault_prefs")
        prefsInstance = null
        isStorageCorrupted = false
        initError = null
    }
}
