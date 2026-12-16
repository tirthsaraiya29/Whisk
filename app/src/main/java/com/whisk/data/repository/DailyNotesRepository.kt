package com.whisk.data.repository

import androidx.room.withTransaction
import com.whisk.data.local.ActivityEventDao
import com.whisk.data.local.ActivityEventEntity
import com.whisk.data.local.DailyNoteDao
import com.whisk.data.local.DailyNoteMetadataEntity
import com.whisk.data.local.NoteDao
import com.whisk.data.local.NoteEntity
import com.whisk.data.local.TaskDao
import com.whisk.data.local.WhiskDatabase
import com.whisk.domain.model.ActivityEvent
import com.whisk.domain.model.ActivityType
import com.whisk.domain.model.Note
import com.whisk.domain.model.TaskItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class DailyNotesRepository(
    private val database: WhiskDatabase,
    private val dailyNoteDao: DailyNoteDao,
    private val activityEventDao: ActivityEventDao,
    private val noteDao: NoteDao,
    private val taskDao: TaskDao,
    private val activeVaultId: Flow<String> = flowOf("vault_personal"),
) {

    val defaultTemplate = """
# Daily Journal

## Goals

## Notes and Ideas

## Tasks

## What I Learned

## Reflection
    """.trimIndent()

    fun getTodayDateKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return sdf.format(Date())
    }

    suspend fun getOrCreateDailyNote(
        dateKey: String = getTodayDateKey(),
        templateMarkdown: String = defaultTemplate,
    ): Note {
        val vaultId = activeVaultId.first()
        require(vaultId != "__vault_locked__") { "Cannot access daily notes while the vault is locked" }

        val existingNote = dailyNoteDao.getNoteForDateKey(dateKey, vaultId)
        if (existingNote != null) return existingNote.toDomain()

        return database.withTransaction {
            val doubleCheck = dailyNoteDao.getNoteForDateKey(dateKey, vaultId)
            if (doubleCheck != null) return@withTransaction doubleCheck.toDomain()

            val newNoteId = "daily_note_${vaultId}_$dateKey"
            val title = formatDailyNoteTitle(dateKey)
            val now = System.currentTimeMillis()
            val noteEntity = NoteEntity(
                id = newNoteId,
                title = title,
                body = templateMarkdown,
                createdAt = now,
                updatedAt = now,
                folder = "DAILY",
                tags = "daily-note",
                isFavorite = false,
                isArchived = false,
                sourceMetadata = null,
                repoRef = null,
                aliases = dateKey,
                status = "DONE",
                typeId = "note",
                vaultId = vaultId,
            )
            noteDao.insertNote(noteEntity)
            dailyNoteDao.insertDailyNoteMetadata(
                DailyNoteMetadataEntity(
                    noteId = newNoteId,
                    dateKey = dateKey,
                    timezone = TimeZone.getDefault().id,
                    createdAt = now,
                    vaultId = vaultId,
                ),
            )
            logActivity(
                eventType = ActivityType.NOTE_CREATED,
                dateKey = dateKey,
                relatedObjectId = newNoteId,
                relatedObjectTitle = title,
                metadata = "Created canonical daily note for $dateKey",
            )
            noteEntity.toDomain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDailyNote(dateKey: String): Flow<Note?> =
        activeVaultId.flatMapLatest { vaultId ->
            if (vaultId == "__vault_locked__") flowOf(null)
            else dailyNoteDao.observeNoteForDateKey(dateKey, vaultId).map { it?.toDomain() }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getDailyActivityEvents(dateKey: String): Flow<List<ActivityEvent>> =
        activeVaultId.flatMapLatest { vaultId ->
            if (vaultId == "__vault_locked__") flowOf(emptyList())
            else activityEventDao.getEventsForDateAndVault(dateKey, vaultId)
                .map { entities -> entities.map { it.toDomain() } }
        }

    suspend fun getDailyTasks(): List<TaskItem> {
        val vaultId = activeVaultId.first()
        if (vaultId == "__vault_locked__") return emptyList()
        return taskDao.getAllTasksByVaultId(vaultId).first().map { it.toDomain() }
    }

    suspend fun logActivity(
        eventType: ActivityType,
        dateKey: String = getTodayDateKey(),
        relatedObjectId: String? = null,
        relatedObjectTitle: String? = null,
        metadata: String? = null,
    ) {
        val vaultId = activeVaultId.first()
        if (vaultId == "__vault_locked__") return
        if (relatedObjectId != null && noteDao.getNoteByIdInVault(relatedObjectId, vaultId) == null) return

        activityEventDao.insertEvent(
            ActivityEventEntity(
                id = UUID.randomUUID().toString(),
                eventType = eventType.name,
                timestamp = System.currentTimeMillis(),
                dateKey = dateKey,
                relatedObjectId = relatedObjectId,
                relatedObjectTitle = relatedObjectTitle,
                metadata = metadata,
            ),
        )
    }

    private fun formatDailyNoteTitle(dateKey: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = parser.parse(dateKey) ?: return dateKey
            val formatter = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
            formatter.format(date)
        } catch (_: Exception) {
            dateKey
        }
    }
}
