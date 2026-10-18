package com.otakon.notifier.data

import kotlinx.serialization.Serializable

/**
 * Public data class representing a task in the app.
 * Used by UI layer for display and interaction.
 */
@Serializable
data class Task(
    val id: Long,
    val title: String,
    val description: String? = null,
    val dueTime: String? = null,
    val priority: Int = 0,
    val status: String = "pending",
    val categoryId: String? = null
)
