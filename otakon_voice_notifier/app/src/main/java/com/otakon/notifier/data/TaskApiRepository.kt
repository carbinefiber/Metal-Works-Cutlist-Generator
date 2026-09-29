package com.otakon.notifier.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL

/**
 * Repository for fetching tasks from the Task Manager API.
 * Uses simple HttpURLConnection for HTTP requests.
 *
 * Flexible architecture: this repository abstracts the API so we can swap
 * backends (Task Manager, VoiceBox, other services) without touching the rest of the app.
 * To add a new backend: implement a new Repository class here.
 */
class TaskApiRepository(private val context: Context) {

    companion object {
        private const val TAG = "TaskApiRepository"
        private const val API_BASE = "http://192.168.1.12:8080"
        private const val TIMEOUT = 5000 // 5 second timeout
    }

    /**
     * Fetch pending tasks from the Task Manager API.
     * Endpoint: GET /api/toggle?done=false
     * Returns only uncompleted tasks that have a deadline.
     */
    suspend fun fetchPendingTasks(): List<Task> {
        return withContext(Dispatchers.IO) {
            try {
                val url = URL("$API_BASE/api/toggle?done=false")
                val connection = url.openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = TIMEOUT
                    connection.readTimeout = TIMEOUT
                    connection.requestMethod = "GET"

                    val responseCode = connection.responseCode
                    if (responseCode != 200) {
                        Log.e(TAG, "API returned error: $responseCode")
                        return@withContext emptyList()
                    }

                    val body = connection.inputStream.bufferedReader().readText()
                    val json = Json { ignoreUnknownKeys = true }
                    val tasks = json.decodeFromString<List<RawTask>>(body)

                    // Map to expected format, filter only pending tasks with deadlines
                    val pending = tasks
                        .filter { !it.done && it.deadline != null && it.deadline!!.isNotBlank() }
                        .map { task ->
                            Task(
                                id = task.id,
                                title = task.text,
                                description = if (task.description.isBlank()) null else task.description,
                                dueTime = task.deadline,
                                priority = 0,
                                status = "pending",
                                categoryId = null
                            )
                        }

                    Log.d(TAG, "Fetched ${tasks.size} tasks from API, ${pending.size} pending tasks with deadlines")
                    pending
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch tasks: ${e.message}", e)
                emptyList()
            }
        }
    }

    /**
     * Fetch a single task by ID (not used currently, kept for future use).
     */
    suspend fun fetchTaskById(id: Long): Task? {
        return withContext(Dispatchers.IO) {
            try {
                // Task Manager doesn't have /api/tasks/{id} endpoint
                // This returns null - task fetching uses fetchPendingTasks()
                Log.d(TAG, "fetchTaskById not supported by Task Manager API, returning null")
                null
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch task $id: ${e.message}", e)
                null
            }
        }
    }
}
