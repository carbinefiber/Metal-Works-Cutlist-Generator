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
 */
class TaskApiRepository(private val context: Context) {

    companion object {
        private const val TAG = "TaskApiRepository"
        private const val API_BASE = "http://192.168.1.12:8080/api/tasks"
        private const val TIMEOUT = 5000 // 5 second timeout
    }

    /**
     * Fetch pending tasks from the Task Manager API.
     * Returns a list of Task objects.
     */
    suspend fun fetchPendingTasks(): List<Task> {
        return withContext(Dispatchers.IO) {
            try {
                val url = URL(API_BASE)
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
                    val tasks = json.decodeFromString<List<Task>>(body)

                    Log.d(TAG, "Fetched ${tasks.size} tasks from API")
                    tasks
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
     * Fetch a single task by ID.
     */
    suspend fun fetchTaskById(id: Long): Task? {
        return withContext(Dispatchers.IO) {
            try {
                val url = URL("$API_BASE/$id")
                val connection = url.openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = TIMEOUT
                    connection.readTimeout = TIMEOUT
                    connection.requestMethod = "GET"

                    val responseCode = connection.responseCode
                    if (responseCode != 200) {
                        Log.e(TAG, "API returned error for task $id: $responseCode")
                        return@withContext null
                    }

                    val body = connection.inputStream.bufferedReader().readText()
                    val json = Json { ignoreUnknownKeys = true }
                    val task = json.decodeFromString<Task>(body)
                    Log.d(TAG, "Fetched task: ${task.title}")
                    task
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch task $id: ${e.message}", e)
                null
            }
        }
    }
}
