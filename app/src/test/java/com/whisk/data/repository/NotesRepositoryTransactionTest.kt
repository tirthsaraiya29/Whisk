package com.whisk.data.repository

import com.whisk.FolderDaoTestAdapter
import com.whisk.NoteDaoTestAdapter
import com.whisk.TaskDaoTestAdapter
import com.whisk.data.local.NoteEntity
import com.whisk.domain.model.Note
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotesRepositoryTransactionTest {

    @Test
    fun testDuplicateNoteRejectsLockedNotes() = runTest {
        val noteDao = FakeNoteDaoForTransactionTest()
        val folderDao = object : FolderDaoTestAdapter() {}
        val taskDao = object : TaskDaoTestAdapter() {}

        val repository = NotesRepository(
            noteDao = noteDao,
            folderDao = folderDao,
            taskDao = taskDao,
            multiVaultManager = null,
        )

        val activeVaultId = "vault_personal"

        // Add a locked note
        val lockedNoteId = "locked_note_123"
        noteDao.notes[lockedNoteId] = NoteEntity(
            id = lockedNoteId,
            title = "Secret Vault Note",
            body = "",
            createdAt = 1000L,
            updatedAt = 1000L,
            folder = null,
            tags = "locked",
            isFavorite = false,
            isArchived = false,
            sourceMetadata = null,
            repoRef = null,
            aliases = "",
            status = "DRAFT",
            typeId = "note",
            description = null,
            icon = null,
            coverImage = null,
            isPinned = false,
            deletedAt = null,
            accentColor = null,
            vaultId = activeVaultId,
            isLocked = true,
        )

        val duplicateResult = repository.duplicateNote(lockedNoteId)
        assertNull("Duplicating a locked note must return null", duplicateResult)
    }

    @Test
    fun testDuplicateNoteSucceedsForUnlockedNotes() = runTest {
        val noteDao = FakeNoteDaoForTransactionTest()
        val folderDao = object : FolderDaoTestAdapter() {}
        val taskDao = object : TaskDaoTestAdapter() {}

        val repository = NotesRepository(
            noteDao = noteDao,
            folderDao = folderDao,
            taskDao = taskDao,
            multiVaultManager = null,
        )

        val activeVaultId = "vault_personal"

        val unlockedNoteId = "unlocked_note_456"
        val entity = NoteEntity(
            id = unlockedNoteId,
            title = "Public Note",
            body = "Public Content",
            createdAt = 1000L,
            updatedAt = 1000L,
            folder = null,
            tags = "public",
            isFavorite = false,
            isArchived = false,
            sourceMetadata = null,
            repoRef = null,
            aliases = "",
            status = "DRAFT",
            typeId = "note",
            description = null,
            icon = null,
            coverImage = null,
            isPinned = false,
            deletedAt = null,
            accentColor = null,
            vaultId = activeVaultId,
            isLocked = false,
        )
        noteDao.notes[unlockedNoteId] = entity

        val directFetch = repository.getNoteById(unlockedNoteId)
        assertNotNull("Direct fetch must succeed", directFetch)

        val unlockedDuplicate = repository.duplicateNote(unlockedNoteId)
        assertNotNull("Duplicating an unlocked note must succeed", unlockedDuplicate)
        assertEquals("Public Note (Copy)", unlockedDuplicate?.title)
    }

    @Test
    fun testSaveNoteRejectsNoteFromAnotherVault() = runTest {
        val noteDao = FakeNoteDaoForTransactionTest()
        val folderDao = object : FolderDaoTestAdapter() {}
        val taskDao = object : TaskDaoTestAdapter() {}

        val repository = NotesRepository(
            noteDao = noteDao,
            folderDao = folderDao,
            taskDao = taskDao,
            multiVaultManager = null,
        )

        val foreignVaultNote = Note(
            id = "foreign_note_789",
            title = "Foreign Note",
            body = "Foreign Body",
            vaultId = "vault_B_different",
        )

        try {
            repository.saveNote(foreignVaultNote)
            fail("Expected IllegalArgumentException when saving note from another vault")
        } catch (e: IllegalArgumentException) {
            assertEquals("Cannot write a note from another vault into the active vault", e.message)
        }
    }

    private class FakeNoteDaoForTransactionTest : NoteDaoTestAdapter() {
        val notes = mutableMapOf<String, NoteEntity>()

        override suspend fun getNoteById(id: String): NoteEntity? = notes[id]
        override suspend fun getNoteByIdInVault(id: String, vaultId: String): NoteEntity? {
            val found = notes[id]
            return found?.takeIf { it.vaultId == null || it.vaultId == vaultId }
        }

        override suspend fun insertNote(note: NoteEntity) {
            notes[note.id] = note
        }
    }
}
