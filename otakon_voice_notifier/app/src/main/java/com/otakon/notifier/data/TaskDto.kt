package com.otakon.notifier.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Internal task format used by the UI.
 * Mapped from RawTask after API fetch.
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

/**
 * Raw API response from the Task Manager.
 * Endpoint: GET /api/toggle?done=false
 * Fields: id (Long), text (String), done (Boolean), deadline (String), description (String)
 */
@Serializable
data class RawTask(
    val id: Long,
    val text: String,
    val done: Boolean,
    val deadline: String? = null,
    val description: String = ""
)
