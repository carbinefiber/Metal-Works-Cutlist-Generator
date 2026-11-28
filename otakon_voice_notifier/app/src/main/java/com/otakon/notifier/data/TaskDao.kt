package com.otakon.notifier.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {

    @Query("SELECT * FROM tasks WHERE done = 0")
    fun getPendingTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE done = 0")
    fun getPendingTasksRaw(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE done = 1")
    fun getDoneTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY deadline ASC")
    fun getAllTasks(): Flow<List<TaskEntity>>

    @Insert
    suspend fun insertTask(task: TaskEntity)

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTask(id: Long)

    @Query("DELETE FROM tasks WHERE done = 1")
    suspend fun clearDoneTasks()

    @Query("DELETE FROM tasks WHERE done = 0")
    suspend fun clearPendingTasks()

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getTaskById(id: Long): TaskEntity?
}
