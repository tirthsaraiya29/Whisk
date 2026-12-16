package com.whisk

import com.whisk.vault.VaultPasswordHasher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultPasswordHasherTest {

    @Test
    fun passwordVerifierUsesUniqueSaltAndRejectsWrongPasswords() {
        val first = VaultPasswordHasher.create("correct horse battery")
        val second = VaultPasswordHasher.create("correct horse battery")

        assertNotEquals(first.first, second.first)
        assertTrue(VaultPasswordHasher.verify("correct horse battery", first.first, first.second))
        assertFalse(VaultPasswordHasher.verify("incorrect password", first.first, first.second))
        assertFalse(VaultPasswordHasher.verify("correct horse battery", null, first.second))
    }

    @Test(expected = IllegalArgumentException::class)
    fun passwordMustMeetMinimumLength() {
        VaultPasswordHasher.create("short")
    }
}
