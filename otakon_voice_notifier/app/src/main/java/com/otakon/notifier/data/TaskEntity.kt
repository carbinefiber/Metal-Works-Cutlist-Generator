package com.otakon.notifier.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity for local task storage.
 * source = "dsh" for tasks synced from Dsh API, null for local tasks.
 */
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: Long,
    val text: String,
    val description: String = "",
    val deadline: String? = null,
    val categoryId: String? = null,
    val done: Boolean = false,
    val notified: Boolean = false,
    val source: String? = null
)
