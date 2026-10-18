package com.otakon.notifier.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity for local task storage.
 * Maps to the "tasks" table in the Otakon database.
 */
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = System.currentTimeMillis(),
    val text: String,
    val description: String = "",
    val deadline: String? = null,
    val categoryId: String? = null,
    val done: Boolean = false,
    val notified: Boolean = false
)
