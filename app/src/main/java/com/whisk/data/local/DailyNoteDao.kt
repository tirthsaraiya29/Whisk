package com.whisk.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyNoteDao {
    @Query("SELECT * FROM daily_note_metadata WHERE dateKey = :dateKey AND vaultId = :vaultId LIMIT 1")
    suspend fun getDailyNoteMetadata(dateKey: String, vaultId: String): DailyNoteMetadataEntity?

    @Query("SELECT notes.* FROM notes JOIN daily_note_metadata ON notes.id = daily_note_metadata.noteId WHERE daily_note_metadata.dateKey = :dateKey AND daily_note_metadata.vaultId = :vaultId AND notes.vaultId = :vaultId LIMIT 1")
    suspend fun getNoteForDateKey(dateKey: String, vaultId: String): NoteEntity?

    @Query("SELECT notes.* FROM notes JOIN daily_note_metadata ON notes.id = daily_note_metadata.noteId WHERE daily_note_metadata.dateKey = :dateKey AND daily_note_metadata.vaultId = :vaultId AND notes.vaultId = :vaultId LIMIT 1")
    fun observeNoteForDateKey(dateKey: String, vaultId: String): Flow<NoteEntity?>

    @Query("SELECT * FROM daily_note_metadata ORDER BY dateKey DESC")
    fun getAllDailyNotes(): Flow<List<DailyNoteMetadataEntity>>

    @Query("SELECT * FROM daily_note_metadata WHERE vaultId = :vaultId ORDER BY dateKey DESC")
    fun getAllDailyNotesByVaultId(vaultId: String): Flow<List<DailyNoteMetadataEntity>>

    @Query("SELECT * FROM daily_note_metadata")
    suspend fun getAllDailyNotesDirect(): List<DailyNoteMetadataEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDailyNoteMetadata(metadata: DailyNoteMetadataEntity): Long
    @Query("DELETE FROM daily_note_metadata WHERE noteId IN (SELECT id FROM notes WHERE vaultId = :vaultId)")
    suspend fun deleteDailyNotesByVaultId(vaultId: String): Int
}
