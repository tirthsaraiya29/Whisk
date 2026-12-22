package com.whisk

import com.whisk.domain.rag.intelligence.KnowledgeAnalysisEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeAnalysisEngineTest {

    @Test
    fun testDetectKnowledgeGaps() = runBlocking {
        val engine = KnowledgeAnalysisEngine(fakeNoteDao())
        val gaps = engine.detectKnowledgeGaps()
        assertTrue(gaps.isEmpty())
    }

    private fun fakeNoteDao(): com.whisk.data.local.NoteDao {
        return object : NoteDaoTestAdapter() {
            override fun getAllNotes(): kotlinx.coroutines.flow.Flow<List<com.whisk.data.local.NoteEntity>> = kotlinx.coroutines.flow.emptyFlow()
            override suspend fun getNoteById(id: String): com.whisk.data.local.NoteEntity? = null
            override suspend fun getNoteByTitle(title: String): com.whisk.data.local.NoteEntity? = null
            override fun getFavoriteNotes(): kotlinx.coroutines.flow.Flow<List<com.whisk.data.local.NoteEntity>> = kotlinx.coroutines.flow.emptyFlow()
            override fun getArchivedNotes(): kotlinx.coroutines.flow.Flow<List<com.whisk.data.local.NoteEntity>> = kotlinx.coroutines.flow.emptyFlow()
            override fun getNotesByFolder(folder: String): kotlinx.coroutines.flow.Flow<List<com.whisk.data.local.NoteEntity>> = kotlinx.coroutines.flow.emptyFlow()
            override fun getAllNotesByVaultId(vaultId: String): kotlinx.coroutines.flow.Flow<List<com.whisk.data.local.NoteEntity>> = kotlinx.coroutines.flow.emptyFlow()
            override fun searchNotes(query: String): kotlinx.coroutines.flow.Flow<List<com.whisk.data.local.NoteEntity>> = kotlinx.coroutines.flow.emptyFlow()
            override fun searchNotesFts(query: String): kotlinx.coroutines.flow.Flow<List<com.whisk.data.local.NoteEntity>> = kotlinx.coroutines.flow.emptyFlow()
            override suspend fun insertNote(note: com.whisk.data.local.NoteEntity) {}
            override suspend fun updateNote(note: com.whisk.data.local.NoteEntity) {}
            override suspend fun deleteNoteById(id: String): Int = 0
            override suspend fun getNoteCount(): Int = 0
            override suspend fun getAllNotesDirect(): List<com.whisk.data.local.NoteEntity> = emptyList()
            override suspend fun getAllNotesDirectByVaultId(vaultId: String): List<com.whisk.data.local.NoteEntity> = emptyList()
            override fun getNotesByTypeId(typeId: String): kotlinx.coroutines.flow.Flow<List<com.whisk.data.local.NoteEntity>> = kotlinx.coroutines.flow.emptyFlow()
            override suspend fun getObjectsForPicker(query: String, typeId: String?, limit: Int): List<com.whisk.data.local.NoteEntity> = emptyList()
            override suspend fun updateObjectType(id: String, typeId: String): Int = 0
            override suspend fun softDeleteNote(id: String, timestamp: Long): Int = 1
            override suspend fun restoreNote(id: String): Int = 1
            override fun getTrashedNotes(): kotlinx.coroutines.flow.Flow<List<com.whisk.data.local.NoteEntity>> = kotlinx.coroutines.flow.emptyFlow()
            override suspend fun purgeOldTrashedNotes(olderThanTimestamp: Long): Int = 0
            override suspend fun togglePin(id: String, isPinned: Boolean): Int = 1
            override suspend fun updateAccentColor(id: String, accentColor: String?): Int = 1
        }
    }
}
