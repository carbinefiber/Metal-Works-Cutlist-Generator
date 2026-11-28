package com.otakon.notifier.data

import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Repository layer for task CRUD operations via Room.
 * Bridges Room entities to the public Task DTO.
 */
class TaskRepository(private val dao: TaskDao) {

    val pendingTasks: Flow<List<Task>> = dao.getPendingTasks()
        .map { entities ->
            entities.map { e ->
                Task(
                    id = e.id,
                    title = e.text,
                    description = e.description,
                    dueTime = e.deadline,
                    priority = 0,
                    status = "pending",
                    categoryId = e.categoryId
                )
            }
        }

    val doneTasks: Flow<List<Task>> = dao.getDoneTasks()
        .map { entities ->
            entities.map { e ->
                Task(
                    id = e.id,
                    title = e.text,
                    description = e.description,
                    dueTime = e.deadline,
                    priority = 0,
                    status = "done",
                    categoryId = e.categoryId
                )
            }
        }

    suspend fun addTask(
        text: String,
        description: String = "",
        deadline: String? = null,
        categoryId: String? = null
    ) {
        dao.insertTask(
            TaskEntity(
                id = System.currentTimeMillis(),
                text = text,
                description = description,
                deadline = deadline,
                categoryId = categoryId,
                done = false,
                notified = false
            )
        )
    }

    suspend fun markDone(id: Long) {
        val entity = dao.getTaskById(id)
        if (entity != null) {
            dao.updateTask(entity.copy(done = true))
        }
    }

    suspend fun unDone(id: Long) {
        val entity = dao.getTaskById(id)
        if (entity != null) {
            dao.updateTask(entity.copy(done = false))
        }
    }

    suspend fun deleteTask(id: Long) {
        dao.deleteTask(id)
    }

    suspend fun clearDoneTasks() {
        dao.clearDoneTasks()
    }

    suspend fun getTaskById(id: Long): Task? {
        return dao.getTaskById(id)?.let { e ->
            Task(
                id = e.id,
                title = e.text,
                description = e.description,
                dueTime = e.deadline,
                priority = 0,
                status = if (e.done) "done" else "pending",
                categoryId = e.categoryId
            )
        }
    }

}
