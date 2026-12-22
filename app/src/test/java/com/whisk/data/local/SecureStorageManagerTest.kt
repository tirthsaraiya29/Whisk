package com.whisk.data.local

import android.content.ContextWrapper
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureStorageManagerTest {

    @Test
    fun testSecureStorageInitializationFailsNonDestructively() {
        val dummyContext = ContextWrapper(null)
        val secureStorageManager = SecureStorageManager(dummyContext)

        val ex = assertThrows(KeyStoreCorruptedException::class.java) {
            secureStorageManager.saveSecret("test_key", "test_value")
        }

        assertTrue(secureStorageManager.isStorageCorrupted)
        assertTrue(ex.message!!.contains("Secure key storage"))
    }

    @Test
    fun testCorruptedStorageThrowsOnSubsequentCalls() {
        val dummyContext = ContextWrapper(null)
        val secureStorageManager = SecureStorageManager(dummyContext)

        assertThrows(KeyStoreCorruptedException::class.java) {
            secureStorageManager.saveSecret("key1", "val1")
        }

        assertTrue(secureStorageManager.isStorageCorrupted)

        assertThrows(KeyStoreCorruptedException::class.java) {
            secureStorageManager.getSecret("key1")
        }
    }

    @Test
    fun testCustomSharedPreferencesSavesAndRetrievesSecrets() {
        val dummyContext = ContextWrapper(null)
        val fakePrefs = FakeSharedPreferences()
        val secureStorageManager = SecureStorageManager(dummyContext, customSharedPreferences = fakePrefs)

        secureStorageManager.saveSecret("api_key", "sk-test-12345")
        val retrieved = secureStorageManager.getSecret("api_key")

        assertEquals("sk-test-12345", retrieved)
        assertFalse(secureStorageManager.isStorageCorrupted)
    }

    @Test
    fun testResetCorruptedStorageResetsState() {
        val dummyContext = ContextWrapper(null)
        val secureStorageManager = SecureStorageManager(dummyContext)

        assertThrows(KeyStoreCorruptedException::class.java) {
            secureStorageManager.getSecret("key")
        }
        assertTrue(secureStorageManager.isStorageCorrupted)

        secureStorageManager.resetCorruptedStorage()
        assertFalse(secureStorageManager.isStorageCorrupted)
    }

    private class FakeSharedPreferences : SharedPreferences {
        private val map = mutableMapOf<String, Any?>()

        override fun getAll(): Map<String, *> = map
        override fun getString(key: String, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? = @Suppress("UNCHECKED_CAST") (map[key] as? Set<String> ?: defValues)
        override fun getInt(key: String, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String): Boolean = map.containsKey(key)
        override fun edit(): SharedPreferences.Editor = FakeEditor(map)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        private class FakeEditor(private val map: MutableMap<String, Any?>) : SharedPreferences.Editor {
            override fun putString(key: String, value: String?): SharedPreferences.Editor { map[key] = value; return this }
            override fun putStringSet(key: String, values: Set<String>?): SharedPreferences.Editor { map[key] = values; return this }
            override fun putInt(key: String, value: Int): SharedPreferences.Editor { map[key] = value; return this }
            override fun putLong(key: String, value: Long): SharedPreferences.Editor { map[key] = value; return this }
            override fun putFloat(key: String, value: Float): SharedPreferences.Editor { map[key] = value; return this }
            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor { map[key] = value; return this }
            override fun remove(key: String): SharedPreferences.Editor { map.remove(key); return this }
            override fun clear(): SharedPreferences.Editor { map.clear(); return this }
            override fun commit(): Boolean = true
            override fun apply() {}
        }
    }
}
