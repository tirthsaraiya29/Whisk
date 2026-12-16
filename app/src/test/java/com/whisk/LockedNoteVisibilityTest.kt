package com.whisk

import com.whisk.data.local.NoteEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockedNoteVisibilityTest {

    private fun entity(isLocked: Boolean, tags: String = "") = NoteEntity(
        id = "note-1",
        title = "Sensitive note",
        body = "private plaintext must not be exposed",
        createdAt = 1L,
        updatedAt = 1L,
        folder = null,
        tags = tags,
        isFavorite = false,
        isArchived = false,
        sourceMetadata = null,
        repoRef = null,
        vaultId = "vault_personal",
        isLocked = isLocked,
    )

    @Test
    fun ordinaryRoomConversionNeverRevealsLockedBody() {
        val note = entity(isLocked = true).toDomain()
        assertTrue(note.isLocked)
        assertEquals("", note.body)
    }

    @Test
    fun legacyLockedTagsRemainSealed() {
        val note = entity(isLocked = false, tags = "research,locked").toDomain()
        assertTrue(note.isLocked)
        assertEquals("", note.body)
    }

    @Test
    fun unlockedNotesRemainReadable() {
        val note = entity(isLocked = false).toDomain()
        assertEquals("private plaintext must not be exposed", note.body)
    }
}
