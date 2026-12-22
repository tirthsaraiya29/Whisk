package com.whisk.ui.screens.notes

import com.whisk.FolderDaoTestAdapter
import com.whisk.NoteDaoTestAdapter
import com.whisk.PropertyDaoTestAdapter
import com.whisk.TaskDaoTestAdapter
import com.whisk.data.local.NoteEntity
import com.whisk.data.repository.NotesRepository
import com.whisk.data.repository.PropertyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class NoteDetailViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var fakeNoteDao: FakeNoteDaoForVmTest
    private lateinit var notesRepository: NotesRepository
    private lateinit var propertyRepository: PropertyRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeNoteDao = FakeNoteDaoForVmTest()
        val folderDao = object : FolderDaoTestAdapter() {}
        val taskDao = object : TaskDaoTestAdapter() {}
        notesRepository = NotesRepository(
            noteDao = fakeNoteDao,
            folderDao = folderDao,
            taskDao = taskDao,
        )
        val propertyDao = object : PropertyDaoTestAdapter() {}
        propertyRepository = PropertyRepository(propertyDao = propertyDao, noteDao = fakeNoteDao)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testAutosaveErrorTransitionsToErrorAndRetrySaveRecoversState() = runTest(testDispatcher) {
        val noteId = "note_vm_123"
        fakeNoteDao.notes[noteId] = NoteEntity(
            id = noteId,
            title = "Original Title",
            body = "Original Body",
            createdAt = 1000L,
            updatedAt = 1000L,
            folder = null,
            tags = "",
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
            vaultId = "vault_personal",
            isLocked = false,
        )

        val viewModel = NoteDetailViewModel(
            notesRepository = notesRepository,
            propertyRepository = propertyRepository,
            noteId = noteId,
        )

        assertEquals("Original Title", viewModel.uiState.value.note?.title)

        // Make save fail
        fakeNoteDao.shouldThrowOnInsert = true
        viewModel.updateContent("Updated Title", "Updated Body")
        assertEquals(SaveState.SAVING, viewModel.uiState.value.saveState)

        // Advance past 500ms delay
        testScheduler.advanceTimeBy(600.milliseconds)

        // Wait for background IO thread to catch exception and set SaveState.ERROR
        var retries = 0
        while (viewModel.uiState.value.saveState != SaveState.ERROR && retries < 50) {
            Thread.sleep(20)
            retries++
        }

        // Verify state is ERROR after exception
        assertEquals(SaveState.ERROR, viewModel.uiState.value.saveState)

        // Fix save condition and retry
        fakeNoteDao.shouldThrowOnInsert = false
        viewModel.retrySave()

        retries = 0
        while (viewModel.uiState.value.saveState != SaveState.SAVED && retries < 50) {
            Thread.sleep(20)
            retries++
        }

        assertEquals(SaveState.SAVED, viewModel.uiState.value.saveState)
        assertEquals("Updated Title", fakeNoteDao.notes[noteId]?.title)
    }

    @Test
    fun testFlushPendingSaveExecutesImmediateSaveWhenInSavingState() = runTest(testDispatcher) {
        val noteId = "note_vm_456"
        fakeNoteDao.notes[noteId] = NoteEntity(
            id = noteId,
            title = "Initial Title",
            body = "Initial Body",
            createdAt = 1000L,
            updatedAt = 1000L,
            folder = null,
            tags = "",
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
            vaultId = "vault_personal",
            isLocked = false,
        )

        val viewModel = NoteDetailViewModel(
            notesRepository = notesRepository,
            propertyRepository = propertyRepository,
            noteId = noteId,
        )

        assertEquals("Initial Title", viewModel.uiState.value.note?.title)

        // Update content (starts autosave timer, state = SAVING)
        viewModel.updateContent("Flushed Title", "Flushed Body")
        assertEquals(SaveState.SAVING, viewModel.uiState.value.saveState)

        // Immediately flush pending save before 500ms timer expires
        viewModel.flushPendingSave()

        // Give background IO thread time to write to fake DAO
        var retries = 0
        while (fakeNoteDao.notes[noteId]?.title != "Flushed Title" && retries < 50) {
            Thread.sleep(20)
            retries++
        }

        assertEquals("Flushed Title", fakeNoteDao.notes[noteId]?.title)
    }

    private class FakeNoteDaoForVmTest : NoteDaoTestAdapter() {
        val notes = mutableMapOf<String, NoteEntity>()
        var shouldThrowOnInsert = false

        override suspend fun getNoteById(id: String): NoteEntity? = notes[id]
        override suspend fun getNoteByIdInVault(id: String, vaultId: String): NoteEntity? {
            return notes[id]?.takeIf { it.vaultId == null || it.vaultId == vaultId }
        }

        override suspend fun insertNote(note: NoteEntity) {
            if (shouldThrowOnInsert) {
                throw IllegalStateException("Simulated DB Insert Failure")
            }
            notes[note.id] = note
        }
    }
}
