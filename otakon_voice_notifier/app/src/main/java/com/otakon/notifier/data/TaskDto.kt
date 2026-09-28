package com.otakon.notifier.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Data class matching the Task Manager API response.
 * Endpoint: GET http://192.168.1.12:8080/api/tasks
 */
@Serializable
data class Task(
    @SerialName("id") val id: Long,
    @SerialName("title") val title: String,
    @SerialName("description") val description: String?,
    @SerialName("due_time") val dueTime: String?,
    @SerialName("priority") val priority: Int,
    @SerialName("status") val status: String,
    @SerialName("category_id") val categoryId: Long? = null
)
