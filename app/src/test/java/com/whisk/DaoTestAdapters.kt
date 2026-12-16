package com.whisk

import com.whisk.data.local.CanvasDao
import com.whisk.data.local.CanvasEntity
import com.whisk.data.local.FolderDao
import com.whisk.data.local.FolderEntity
import com.whisk.data.local.NoteDao
import com.whisk.data.local.NoteEntity
import com.whisk.data.local.TaskDao
import com.whisk.data.local.TaskEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Default no-op implementations keep focused fake DAOs aligned with production interfaces. */
abstract class NoteDaoTestAdapter : NoteDao {
    override fun getAllNotesByVaultId(vaultId: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override fun getAllNotes(): Flow<List<NoteEntity>> = flowOf(emptyList())
    override suspend fun getNoteById(id: String): NoteEntity? = null
    override suspend fun getNoteByTitle(title: String): NoteEntity? = null
    override fun getFavoriteNotes(): Flow<List<NoteEntity>> = flowOf(emptyList())
    override fun getArchivedNotes(): Flow<List<NoteEntity>> = flowOf(emptyList())
    override fun getNotesByFolder(folder: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override fun searchNotes(query: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override fun searchNotesFts(query: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override suspend fun insertNote(note: NoteEntity) {}
    override suspend fun updateNote(note: NoteEntity) {}
    override suspend fun deleteNoteById(id: String): Int = 0
    override suspend fun softDeleteNote(id: String, timestamp: Long): Int = 0
    override suspend fun restoreNote(id: String): Int = 0
    override fun getTrashedNotes(): Flow<List<NoteEntity>> = flowOf(emptyList())
    override suspend fun purgeOldTrashedNotes(olderThanTimestamp: Long): Int = 0
    override suspend fun togglePin(id: String, isPinned: Boolean): Int = 0
    override suspend fun updateAccentColor(id: String, accentColor: String?): Int = 0
    override suspend fun getNoteCount(): Int = 0
    override suspend fun getAllNotesDirect(): List<NoteEntity> = emptyList()
    override fun getNotesByTypeId(typeId: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override suspend fun getObjectsForPicker(query: String, typeId: String?, limit: Int): List<NoteEntity> = emptyList()
    override suspend fun updateObjectType(id: String, typeId: String): Int = 0
    override fun getFavoriteNotesByVaultId(vaultId: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override fun getArchivedNotesByVaultId(vaultId: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override fun getTrashedNotesByVaultId(vaultId: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override fun getNotesByFolderAndVaultId(folder: String, vaultId: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override fun searchNotesByVaultId(query: String, vaultId: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override fun searchNotesFtsByVaultId(query: String, vaultId: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override suspend fun getNoteByIdInVault(id: String, vaultId: String): NoteEntity? = null
    override suspend fun getNoteByTitleInVault(title: String, vaultId: String): NoteEntity? = null
    override suspend fun getAllNotesDirectByVaultId(vaultId: String): List<NoteEntity> = emptyList()
    override fun getNotesByTypeIdInVault(typeId: String, vaultId: String): Flow<List<NoteEntity>> = flowOf(emptyList())
    override suspend fun getObjectsForPickerInVault(query: String, typeId: String?, limit: Int, vaultId: String): List<NoteEntity> = emptyList()
    override suspend fun getNoteCountByVaultId(vaultId: String): Int = 0
    override suspend fun deleteNoteByIdInVault(id: String, vaultId: String): Int = 0
    override suspend fun softDeleteNoteInVault(id: String, timestamp: Long, vaultId: String): Int = 0
    override suspend fun restoreNoteInVault(id: String, vaultId: String): Int = 0
    override suspend fun purgeOldTrashedNotesByVaultId(olderThanTimestamp: Long, vaultId: String): Int = 0
    override suspend fun togglePinInVault(id: String, isPinned: Boolean, vaultId: String): Int = 0
    override suspend fun updateAccentColorInVault(id: String, accentColor: String?, vaultId: String): Int = 0
    override suspend fun updateObjectTypeInVault(id: String, typeId: String, vaultId: String): Int = 0
    override suspend fun deleteAllNotesInVault(vaultId: String): Int = 0
}

abstract class CanvasDaoTestAdapter : CanvasDao {
    override fun getAllCanvases(): Flow<List<CanvasEntity>> = flowOf(emptyList())
    override suspend fun getCanvasById(id: String): CanvasEntity? = null
    override suspend fun insertCanvas(canvas: CanvasEntity) {}
    override suspend fun deleteCanvas(id: String): Int = 0
    override fun getAllCanvasesByVaultId(vaultId: String): Flow<List<CanvasEntity>> = flowOf(emptyList())
    override suspend fun getCanvasByIdInVault(id: String, vaultId: String): CanvasEntity? = null
    override suspend fun deleteCanvasInVault(id: String, vaultId: String): Int = 0
    override suspend fun getAllCanvasesDirectByVaultId(vaultId: String): List<CanvasEntity> = emptyList()
    override suspend fun deleteCanvasesByVaultId(vaultId: String): Int = 0
}

abstract class FolderDaoTestAdapter : FolderDao {
    override fun getAllFolders(): Flow<List<FolderEntity>> = flowOf(emptyList())
    override fun getAllFoldersByVaultId(vaultId: String): Flow<List<FolderEntity>> = flowOf(emptyList())
    override suspend fun getAllFoldersDirectByVaultId(vaultId: String): List<FolderEntity> = emptyList()
    override suspend fun insertFolder(folder: FolderEntity) {}
    override suspend fun deleteFolder(id: String): Int = 0
    override suspend fun deleteFoldersByVaultId(vaultId: String): Int = 0
}

abstract class TaskDaoTestAdapter : TaskDao {
    override fun getAllTasks(): Flow<List<TaskEntity>> = flowOf(emptyList())
    override suspend fun getAllTasksDirect(): List<TaskEntity> = emptyList()
    override suspend fun getTasksForNote(noteId: String): List<TaskEntity> = emptyList()
    override suspend fun insertTasks(tasks: List<TaskEntity>) {}
    override suspend fun deleteTasksForNote(noteId: String): Int = 0
    override suspend fun getTaskById(id: String): TaskEntity? = null
    override suspend fun updateTaskStatus(id: String, isCompleted: Boolean): Int = 0
    override fun getAllTasksByVaultId(vaultId: String): Flow<List<TaskEntity>> = flowOf(emptyList())
    override suspend fun getTaskByIdInVault(id: String, vaultId: String): TaskEntity? = null
    override suspend fun deleteTasksByVaultId(vaultId: String): Int = 0
}
