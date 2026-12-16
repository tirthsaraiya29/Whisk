package com.whisk.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, id DESC")
    fun getAllTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, id DESC")
    suspend fun getAllTasksDirect(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE noteId = :noteId")
    suspend fun getTasksForNote(noteId: String): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<TaskEntity>)

    @Query("DELETE FROM tasks WHERE noteId = :noteId")
    suspend fun deleteTasksForNote(noteId: String): Int

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getTaskById(id: String): TaskEntity?

    @Query("UPDATE tasks SET isCompleted = :isCompleted WHERE id = :id")
    suspend fun updateTaskStatus(id: String, isCompleted: Boolean): Int

    @Query("SELECT tasks.* FROM tasks INNER JOIN notes ON notes.id = tasks.noteId WHERE notes.vaultId = :vaultId ORDER BY tasks.isCompleted ASC, tasks.id DESC")
    fun getAllTasksByVaultId(vaultId: String): Flow<List<TaskEntity>>

    @Query("SELECT tasks.* FROM tasks INNER JOIN notes ON notes.id = tasks.noteId WHERE tasks.id = :id AND notes.vaultId = :vaultId LIMIT 1")
    suspend fun getTaskByIdInVault(id: String, vaultId: String): TaskEntity?
    @Query("DELETE FROM tasks WHERE noteId IN (SELECT id FROM notes WHERE vaultId = :vaultId)")
    suspend fun deleteTasksByVaultId(vaultId: String): Int
}
