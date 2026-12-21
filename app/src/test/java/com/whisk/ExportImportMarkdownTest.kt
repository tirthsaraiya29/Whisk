package com.whisk

import android.content.ContextWrapper
import com.whisk.data.repository.ExportImportRepository
import com.whisk.data.repository.NotesRepository
import com.whisk.domain.model.Note
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class ExportImportMarkdownTest {

    @Test
    fun testExportNoteToMarkdown() = runBlocking {
        val note = Note(
            id = "note_123",
            title = "Test Note Title",
            body = "This is the body content of the note.\n- Item 1\n- Item 2",
            tags = listOf("android", "markdown"),
        )

        val outputStream = ByteArrayOutputStream()
        val repo = ExportImportRepository(
            context = ContextWrapper(null),
            database = FakeWhiskDatabaseForMarkdownTest(),
            notesRepository = NotesRepository(
                noteDao = FakeNoteDaoForMarkdownTest(),
                folderDao = FakeFolderDaoForMarkdownTest(),
                taskDao = FakeTaskDaoForMarkdownTest(),
            ),
        )

        repo.exportNoteToMarkdown(note, outputStream)

        val markdownOutput = outputStream.toString(StandardCharsets.UTF_8.name())
        assertTrue(markdownOutput.contains("# Test Note Title"))
        assertTrue(markdownOutput.contains("Tags: #android, #markdown"))
        assertTrue(markdownOutput.contains("This is the body content of the note."))
    }

    @Test
    fun testExportContentToStream() = runBlocking {
        val title = "Sample Spec"
        val body = "Detailed markdown spec content here."
        val outputStream = ByteArrayOutputStream()

        val repo = ExportImportRepository(
            context = ContextWrapper(null),
            database = FakeWhiskDatabaseForMarkdownTest(),
            notesRepository = NotesRepository(
                noteDao = FakeNoteDaoForMarkdownTest(),
                folderDao = FakeFolderDaoForMarkdownTest(),
                taskDao = FakeTaskDaoForMarkdownTest(),
            ),
        )

        repo.exportContentToStream(title, body, outputStream)

        val result = outputStream.toString(StandardCharsets.UTF_8.name())
        assertEquals("# Sample Spec\n\nDetailed markdown spec content here.", result)
    }

    @Test
    fun testExportContentToStreamAlreadyHasHeader() = runBlocking {
        val title = "Existing Header"
        val body = "# Existing Header\n\nAlready starts with header."
        val outputStream = ByteArrayOutputStream()

        val repo = ExportImportRepository(
            context = ContextWrapper(null),
            database = FakeWhiskDatabaseForMarkdownTest(),
            notesRepository = NotesRepository(
                noteDao = FakeNoteDaoForMarkdownTest(),
                folderDao = FakeFolderDaoForMarkdownTest(),
                taskDao = FakeTaskDaoForMarkdownTest(),
            ),
        )

        repo.exportContentToStream(title, body, outputStream)

        val result = outputStream.toString(StandardCharsets.UTF_8.name())
        assertEquals("# Existing Header\n\nAlready starts with header.", result)
    }
}

private class FakeWhiskDatabaseForMarkdownTest : com.whisk.data.local.WhiskDatabase() {
    override fun createOpenHelper(config: androidx.room.DatabaseConfiguration): androidx.sqlite.db.SupportSQLiteOpenHelper {
        throw UnsupportedOperationException()
    }
    override fun createInvalidationTracker(): androidx.room.InvalidationTracker {
        throw UnsupportedOperationException()
    }
    override fun clearAllTables() {}
    override fun noteDao(): com.whisk.data.local.NoteDao = FakeNoteDaoForMarkdownTest()
    override fun propertyDao(): com.whisk.data.local.PropertyDao { throw UnsupportedOperationException() }
    override fun objectTypeDao(): com.whisk.data.local.ObjectTypeDao { throw UnsupportedOperationException() }
    override fun relationshipDao(): com.whisk.data.local.RelationshipDao { throw UnsupportedOperationException() }
    override fun canvasDao(): com.whisk.data.local.CanvasDao { throw UnsupportedOperationException() }
    override fun chatDao(): com.whisk.data.local.ChatDao { throw UnsupportedOperationException() }
    override fun databaseViewDao(): com.whisk.data.local.DatabaseViewDao { throw UnsupportedOperationException() }
    override fun dailyNoteDao(): com.whisk.data.local.DailyNoteDao { throw UnsupportedOperationException() }
    override fun activityEventDao(): com.whisk.data.local.ActivityEventDao { throw UnsupportedOperationException() }
    override fun folderDao(): com.whisk.data.local.FolderDao { throw UnsupportedOperationException() }
    override fun taskDao(): com.whisk.data.local.TaskDao { throw UnsupportedOperationException() }
    override fun documentChunkDao(): com.whisk.data.local.rag.DocumentChunkDao { throw UnsupportedOperationException() }
    override fun embeddingVectorDao(): com.whisk.data.local.rag.EmbeddingVectorDao { throw UnsupportedOperationException() }
    override fun indexingStateDao(): com.whisk.data.local.rag.IndexingStateDao { throw UnsupportedOperationException() }
}

private class FakeNoteDaoForMarkdownTest : NoteDaoTestAdapter()
private class FakeFolderDaoForMarkdownTest : FolderDaoTestAdapter()
private class FakeTaskDaoForMarkdownTest : TaskDaoTestAdapter()
