package com.whisk

import com.whisk.data.local.CanvasDao
import com.whisk.data.local.CanvasEntity
import com.whisk.data.local.FolderDao
import com.whisk.data.local.FolderEntity
import com.whisk.data.local.NoteDao
import com.whisk.data.local.NoteEntity
import com.whisk.data.local.NotePropertyValueEntity
import com.whisk.data.local.PropertyDao
import com.whisk.data.local.PropertyDefinitionEntity
import com.whisk.data.local.TaskDao
import com.whisk.data.local.TaskEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

/** Default no-op implementations keep focused fake DAOs aligned with production interfaces. */
abstract class NoteDaoTestAdapter : NoteDao {
    override fun getAllNotesByVaultId(vaultId: String): Flow<List<NoteEntity>> = getAllNotes().map { notes -> notes.filter { it.vaultId == null || it.vaultId == vaultId } }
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
    override fun getFavoriteNotesByVaultId(vaultId: String): Flow<List<NoteEntity>> = getFavoriteNotes().map { notes -> notes.filter { it.vaultId == null || it.vaultId == vaultId } }
    override fun getArchivedNotesByVaultId(vaultId: String): Flow<List<NoteEntity>> = getArchivedNotes().map { notes -> notes.filter { it.vaultId == null || it.vaultId == vaultId } }
    override fun getTrashedNotesByVaultId(vaultId: String): Flow<List<NoteEntity>> = getTrashedNotes().map { notes -> notes.filter { it.vaultId == null || it.vaultId == vaultId } }
    override fun getNotesByFolderAndVaultId(folder: String, vaultId: String): Flow<List<NoteEntity>> = getNotesByFolder(folder).map { notes -> notes.filter { it.vaultId == null || it.vaultId == vaultId } }
    override fun searchNotesByVaultId(query: String, vaultId: String): Flow<List<NoteEntity>> = searchNotes(query).map { notes -> notes.filter { it.vaultId == null || it.vaultId == vaultId } }
    override fun searchNotesFtsByVaultId(query: String, vaultId: String): Flow<List<NoteEntity>> = searchNotesFts(query).map { notes -> notes.filter { it.vaultId == null || it.vaultId == vaultId } }
    override suspend fun getNoteByIdInVault(id: String, vaultId: String): NoteEntity? = getNoteById(id)?.takeIf { it.vaultId == null || it.vaultId == vaultId }
    override suspend fun getNoteByTitleInVault(title: String, vaultId: String): NoteEntity? = getNoteByTitle(title)?.takeIf { it.vaultId == null || it.vaultId == vaultId }
    override suspend fun getAllNotesDirectByVaultId(vaultId: String): List<NoteEntity> = getAllNotesDirect().filter { it.vaultId == null || it.vaultId == vaultId }
    override fun getNotesByTypeIdInVault(typeId: String, vaultId: String): Flow<List<NoteEntity>> = getNotesByTypeId(typeId).map { notes -> notes.filter { it.vaultId == null || it.vaultId == vaultId } }
    override suspend fun getObjectsForPickerInVault(query: String, typeId: String?, limit: Int, vaultId: String): List<NoteEntity> = getObjectsForPicker(query, typeId, limit).filter { it.vaultId == null || it.vaultId == vaultId }
    override suspend fun getNoteCountByVaultId(vaultId: String): Int = getAllNotesDirectByVaultId(vaultId).count { !it.isArchived && it.deletedAt == null }
    override suspend fun deleteNoteByIdInVault(id: String, vaultId: String): Int = if (getNoteByIdInVault(id, vaultId) != null) deleteNoteById(id) else 0
    override suspend fun softDeleteNoteInVault(id: String, timestamp: Long, vaultId: String): Int = if (getNoteByIdInVault(id, vaultId) != null) softDeleteNote(id, timestamp) else 0
    override suspend fun restoreNoteInVault(id: String, vaultId: String): Int = if (getNoteByIdInVault(id, vaultId) != null) restoreNote(id) else 0
    override suspend fun purgeOldTrashedNotesByVaultId(olderThanTimestamp: Long, vaultId: String): Int = getTrashedNotes().first().filter { (it.vaultId == null || it.vaultId == vaultId) && (it.deletedAt ?: Long.MAX_VALUE) < olderThanTimestamp }.sumOf { deleteNoteById(it.id) }
    override suspend fun togglePinInVault(id: String, isPinned: Boolean, vaultId: String): Int = if (getNoteByIdInVault(id, vaultId) != null) togglePin(id, isPinned) else 0
    override suspend fun updateAccentColorInVault(id: String, accentColor: String?, vaultId: String): Int = if (getNoteByIdInVault(id, vaultId) != null) updateAccentColor(id, accentColor) else 0
    override suspend fun updateObjectTypeInVault(id: String, typeId: String, vaultId: String): Int = if (getNoteByIdInVault(id, vaultId) != null) updateObjectType(id, typeId) else 0
    override suspend fun deleteAllNotesInVault(vaultId: String): Int = getAllNotesDirectByVaultId(vaultId).sumOf { deleteNoteById(it.id) }
}

abstract class CanvasDaoTestAdapter : CanvasDao {
    override fun getAllCanvases(): Flow<List<CanvasEntity>> = flowOf(emptyList())
    override suspend fun getCanvasById(id: String): CanvasEntity? = null
    override suspend fun insertCanvas(canvas: CanvasEntity) {}
    override suspend fun deleteCanvas(id: String): Int = 0
    override fun getAllCanvasesByVaultId(vaultId: String): Flow<List<CanvasEntity>> = getAllCanvases().map { canvases -> canvases.filter { it.vaultId == vaultId } }
    override suspend fun getCanvasByIdInVault(id: String, vaultId: String): CanvasEntity? = getCanvasById(id)?.takeIf { it.vaultId == vaultId }
    override suspend fun deleteCanvasInVault(id: String, vaultId: String): Int = if (getCanvasByIdInVault(id, vaultId) != null) deleteCanvas(id) else 0
    override suspend fun getAllCanvasesDirectByVaultId(vaultId: String): List<CanvasEntity> = getAllCanvases().first().filter { it.vaultId == vaultId }
    override suspend fun deleteCanvasesByVaultId(vaultId: String): Int = getAllCanvasesDirectByVaultId(vaultId).sumOf { deleteCanvas(it.id) }
}

abstract class FolderDaoTestAdapter : FolderDao {
    override fun getAllFolders(): Flow<List<FolderEntity>> = flowOf(emptyList())
    override fun getAllFoldersByVaultId(vaultId: String): Flow<List<FolderEntity>> = getAllFolders().map { folders -> folders.filter { it.vaultId == vaultId } }
    override suspend fun getAllFoldersDirectByVaultId(vaultId: String): List<FolderEntity> = getAllFolders().first().filter { it.vaultId == vaultId }
    override suspend fun insertFolder(folder: FolderEntity) {}
    override suspend fun deleteFolder(id: String): Int = 0
    override suspend fun deleteFoldersByVaultId(vaultId: String): Int = getAllFoldersDirectByVaultId(vaultId).sumOf { deleteFolder(it.id) }
}

abstract class TaskDaoTestAdapter : TaskDao {
    override fun getAllTasks(): Flow<List<TaskEntity>> = flowOf(emptyList())
    override suspend fun getAllTasksDirect(): List<TaskEntity> = emptyList()
    override suspend fun getTasksForNote(noteId: String): List<TaskEntity> = emptyList()
    override suspend fun insertTasks(tasks: List<TaskEntity>) {}
    override suspend fun deleteTasksForNote(noteId: String): Int = 0
    override suspend fun getTaskById(id: String): TaskEntity? = null
    override suspend fun updateTaskStatus(id: String, isCompleted: Boolean): Int = 0
    override fun getAllTasksByVaultId(vaultId: String): Flow<List<TaskEntity>> = getAllTasks()
    override suspend fun getTaskByIdInVault(id: String, vaultId: String): TaskEntity? = getTaskById(id)
    override suspend fun deleteTasksByVaultId(vaultId: String): Int = 0
}

abstract class PropertyDaoTestAdapter : PropertyDao {
    override fun getAllPropertyDefinitions(): Flow<List<PropertyDefinitionEntity>> = flowOf(emptyList())
    override fun getNonArchivedPropertyDefinitions(): Flow<List<PropertyDefinitionEntity>> = flowOf(emptyList())
    override suspend fun getPropertyDefinitionById(id: String): PropertyDefinitionEntity? = null
    override suspend fun getPropertyDefinitionByName(name: String): PropertyDefinitionEntity? = null
    override suspend fun getAllPropertyDefinitionsDirect(): List<PropertyDefinitionEntity> = emptyList()
    override suspend fun insertPropertyDefinition(entity: PropertyDefinitionEntity) {}
    override suspend fun updatePropertyDefinition(entity: PropertyDefinitionEntity) {}
    override suspend fun deletePropertyDefinitionById(id: String): Int = 0
    override fun getPropertyValuesForNote(noteId: String): Flow<List<NotePropertyValueEntity>> = flowOf(emptyList())
    override suspend fun getPropertyValuesForNoteDirect(noteId: String): List<NotePropertyValueEntity> = emptyList()
    override suspend fun getNotePropertyValue(noteId: String, propertyDefinitionId: String): NotePropertyValueEntity? = null
    override suspend fun getAllNotePropertyValuesDirect(): List<NotePropertyValueEntity> = emptyList()
    override suspend fun insertNotePropertyValue(entity: NotePropertyValueEntity) {}
    override suspend fun deleteNotePropertyValue(noteId: String, propertyDefinitionId: String): Int = 0
    override suspend fun deletePropertyValuesForProperty(propertyDefinitionId: String): Int = 0
    override suspend fun getNoteIdsMatchingTextEquals(propId: String, targetValue: String): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingTextNotEquals(propId: String, targetValue: String): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingTextContains(propId: String, targetValue: String): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingDateBefore(propId: String, targetValue: String): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingDateAfter(propId: String, targetValue: String): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingNumberEquals(propId: String, targetValue: Double): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingNumberNotEquals(propId: String, targetValue: Double): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingNumberGreaterThan(propId: String, targetValue: Double): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingNumberLessThan(propId: String, targetValue: Double): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingBooleanEquals(propId: String, targetValue: Boolean): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingMultiSelectContains(propId: String, targetValue: String): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingIsNotEmpty(propId: String): List<String> = emptyList()
    override suspend fun getNoteIdsMatchingIsEmpty(propId: String): List<String> = emptyList()
    override suspend fun deletePropertyValuesByVaultId(vaultId: String): Int = 0
}

abstract class ChatDaoTestAdapter : com.whisk.data.local.ChatDao {
    override fun getAllSessions(): Flow<List<com.whisk.data.local.ChatSessionEntity>> = flowOf(emptyList())
    override suspend fun getSessionById(id: String): com.whisk.data.local.ChatSessionEntity? = null
    override suspend fun insertSession(session: com.whisk.data.local.ChatSessionEntity) {}
    override suspend fun deleteSessionById(id: String): Int = 0
    override suspend fun deleteAllSessions(): Int = 0
    override fun getMessagesForSession(sessionId: String): Flow<List<com.whisk.data.local.ChatMessageEntity>> = flowOf(emptyList())
    override suspend fun getMessagesForSessionPaginated(sessionId: String, limit: Int, offset: Int): List<com.whisk.data.local.ChatMessageEntity> = emptyList()
    override suspend fun getAllMessagesDirect(): List<com.whisk.data.local.ChatMessageEntity> = emptyList()
    override suspend fun insertMessage(message: com.whisk.data.local.ChatMessageEntity) {}
    override suspend fun insertMessages(messages: List<com.whisk.data.local.ChatMessageEntity>) {}
    override suspend fun sanitizeInterruptedMessages(): Int = 0
    override suspend fun updateMessageContentAndStatus(messageId: String, content: String, status: String): Int = 0
    override suspend fun deleteMessagesForSession(sessionId: String): Int = 0
}
