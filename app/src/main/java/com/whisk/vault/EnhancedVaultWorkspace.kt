package com.whisk.vault

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import java.util.UUID

@kotlinx.serialization.Serializable
data class VaultPermissions(
    val read: Boolean = true,
    val write: Boolean = true,
    val delete: Boolean = false,
    val share: Boolean = false,
    val export: Boolean = true,
    val import: Boolean = true,
    val manageUsers: Boolean = false,
    val manageSettings: Boolean = true,
)

sealed class PermissionType {
    object READ : PermissionType()
    object WRITE : PermissionType()
    object DELETE : PermissionType()
    object SHARE : PermissionType()
    object EXPORT : PermissionType()
    object IMPORT : PermissionType()
    object MANAGE_USERS : PermissionType()
    object MANAGE_SETTINGS : PermissionType()
}

@kotlinx.serialization.Serializable
data class EnhancedVaultWorkspace(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val icon: String = "📁",
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isLocked: Boolean = false,
    @kotlinx.serialization.Transient val password: String? = null,
    val passwordSalt: String? = null,
    val passwordVerifier: String? = null,
    val maxNotes: Int = -1,
    val isReadOnly: Boolean = false,
    val tags: List<String> = emptyList(),
    val color: String = "#FFFFFF",
    val isDefault: Boolean = false,
    val noteCount: Int = 0,
    val sizeBytes: Long = 0,
    val lastAccessed: Long = 0,
    val syncEnabled: Boolean = false,
    val sharedWith: List<String> = emptyList(),
    val permissions: VaultPermissions = VaultPermissions(),
    val metadata: Map<String, String> = emptyMap(),
) {
    fun canCreateNote(): Boolean = !isReadOnly && (maxNotes < 0 || noteCount < maxNotes)

    fun canAccess(password: String?): Boolean =
        !isLocked || (!password.isNullOrEmpty() && VaultPasswordHasher.verify(password, passwordSalt, passwordVerifier))

    fun canShare(): Boolean = permissions.share

    fun updateAccess() {
        // Use a mutable version for updating
    }
}

/** Salted PBKDF2 verifier. The user's password is never part of the serialized vault record. */
internal object VaultPasswordHasher {
    private const val ITERATIONS = 210_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LENGTH_BYTES = 16

    fun create(password: String): Pair<String, String> {
        require(password.length >= 8) { "Vault password must contain at least 8 characters" }
        val salt = ByteArray(SALT_LENGTH_BYTES)
        SecureRandom().nextBytes(salt)
        return encode(salt) to encode(derive(password, salt))
    }

    fun verify(password: String, saltBase64: String?, verifierBase64: String?): Boolean {
        if (saltBase64.isNullOrBlank() || verifierBase64.isNullOrBlank()) return false
        return try {
            val salt = Base64.getDecoder().decode(saltBase64)
            val expected = Base64.getDecoder().decode(verifierBase64)
            if (salt.size != SALT_LENGTH_BYTES || expected.size != KEY_LENGTH_BITS / 8) return false
            MessageDigest.isEqual(expected, derive(password, salt))
        } catch (_: Exception) {
            false
        }
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
}
