package com.whisk.ui.screens.viewer

import android.content.ContextWrapper
import com.whisk.data.repository.ExportImportRepository
import com.whisk.data.repository.NotesRepository
import com.whisk.FolderDaoTestAdapter
import com.whisk.NoteDaoTestAdapter
import com.whisk.TaskDaoTestAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class MarkdownViewerViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var noteDao: FakeNoteDaoForViewerTest
    private lateinit var notesRepository: NotesRepository
    private lateinit var exportImportRepository: ExportImportRepository
    private lateinit var viewModel: MarkdownViewerViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        noteDao = FakeNoteDaoForViewerTest()
        val folderDao = FakeFolderDaoForViewerTest()
        val taskDao = FakeTaskDaoForViewerTest()
        notesRepository = NotesRepository(
            noteDao = noteDao,
            folderDao = folderDao,
            taskDao = taskDao,
        )
        exportImportRepository = ExportImportRepository(
            context = ContextWrapper(null),
            database = FakeWhiskDatabaseForViewerTest(noteDao, folderDao, taskDao),
            notesRepository = notesRepository,
        )
        viewModel = MarkdownViewerViewModel(exportImportRepository, notesRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testLoadFromRawContentCalculatesWordAndLineCount() {
        val title = "Architecture Overview"
        val content = "# Architecture Overview\nWhisk uses Clean Architecture and Jetpack Compose.\n- UI\n- Domain\n- Data"

        viewModel.loadFromRawContent(title, content)

        val state = viewModel.uiState.value
        assertEquals("Architecture Overview", state.title)
        assertEquals(content, state.content)
        assertFalse(state.isEditing)
        assertTrue(state.wordCount > 0)
        assertEquals(5, state.lineCount)
    }

    @Test
    fun testUpdateContentAndToggleEditMode() {
        viewModel.loadFromRawContent("Doc", "Initial body")
        assertFalse(viewModel.uiState.value.isEditing)

        viewModel.toggleEditMode()
        assertTrue(viewModel.uiState.value.isEditing)

        viewModel.updateContent("Updated body content with more words")
        val state = viewModel.uiState.value
        assertEquals("Updated body content with more words", state.content)
        assertEquals(6, state.wordCount)
    }

    @Test
    fun testImportToVaultSavesNewNote() = runTest {
        viewModel.loadFromRawContent("Shared Note", "This was shared via intent.")

        var createdId: String? = null
        viewModel.importToVault { id ->
            createdId = id
        }
        testDispatcher.scheduler.advanceUntilIdle()

        var count = 0
        while (!viewModel.uiState.value.isImportedToVault && count++ < 50) {
            Thread.sleep(20)
        }

        val state = viewModel.uiState.value
        assertTrue(state.isImportedToVault)
        assertNotNull(state.importedNoteId)
        assertEquals(createdId, state.importedNoteId)

        val savedNote = noteDao.insertedNotes.find { it.id == createdId }
        assertNotNull(savedNote)
        assertEquals("Shared Note", savedNote?.title)
        assertEquals("This was shared via intent.", savedNote?.body)
    }
}

private class FakeNoteDaoForViewerTest : NoteDaoTestAdapter() {
    val insertedNotes = mutableListOf<com.whisk.data.local.NoteEntity>()

    override suspend fun insertNote(note: com.whisk.data.local.NoteEntity) {
        insertedNotes.add(note)
    }

    override suspend fun getNoteById(id: String): com.whisk.data.local.NoteEntity? {
        return insertedNotes.find { it.id == id }
    }

    override suspend fun getNoteByIdInVault(id: String, vaultId: String): com.whisk.data.local.NoteEntity? {
        return insertedNotes.find { it.id == id }
    }
}

private class FakeFolderDaoForViewerTest : FolderDaoTestAdapter()
private class FakeTaskDaoForViewerTest : TaskDaoTestAdapter()

private class FakeWhiskDatabaseForViewerTest(
    private val noteDaoInstance: com.whisk.data.local.NoteDao = FakeNoteDaoForViewerTest(),
    private val folderDaoInstance: com.whisk.data.local.FolderDao = FakeFolderDaoForViewerTest(),
    private val taskDaoInstance: com.whisk.data.local.TaskDao = FakeTaskDaoForViewerTest(),
) : com.whisk.data.local.WhiskDatabase() {
    override fun createOpenHelper(config: androidx.room.DatabaseConfiguration): androidx.sqlite.db.SupportSQLiteOpenHelper {
        throw UnsupportedOperationException()
    }
    override fun createInvalidationTracker(): androidx.room.InvalidationTracker {
        throw UnsupportedOperationException()
    }
    override fun clearAllTables() {}
    override fun noteDao(): com.whisk.data.local.NoteDao = noteDaoInstance
    override fun propertyDao(): com.whisk.data.local.PropertyDao { throw UnsupportedOperationException() }
    override fun objectTypeDao(): com.whisk.data.local.ObjectTypeDao { throw UnsupportedOperationException() }
    override fun relationshipDao(): com.whisk.data.local.RelationshipDao { throw UnsupportedOperationException() }
    override fun canvasDao(): com.whisk.data.local.CanvasDao { throw UnsupportedOperationException() }
    override fun chatDao(): com.whisk.data.local.ChatDao { throw UnsupportedOperationException() }
    override fun databaseViewDao(): com.whisk.data.local.DatabaseViewDao { throw UnsupportedOperationException() }
    override fun dailyNoteDao(): com.whisk.data.local.DailyNoteDao { throw UnsupportedOperationException() }
    override fun activityEventDao(): com.whisk.data.local.ActivityEventDao { throw UnsupportedOperationException() }
    override fun folderDao(): com.whisk.data.local.FolderDao = folderDaoInstance
    override fun taskDao(): com.whisk.data.local.TaskDao = taskDaoInstance
    override fun documentChunkDao(): com.whisk.data.local.rag.DocumentChunkDao { throw UnsupportedOperationException() }
    override fun embeddingVectorDao(): com.whisk.data.local.rag.EmbeddingVectorDao { throw UnsupportedOperationException() }
    override fun indexingStateDao(): com.whisk.data.local.rag.IndexingStateDao { throw UnsupportedOperationException() }
}
