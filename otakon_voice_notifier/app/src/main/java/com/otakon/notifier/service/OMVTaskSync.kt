package com.otakon.notifier.service

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "OMVTaskSync"
private const val CONNECTION_TIMEOUT = 5000
private const val READ_TIMEOUT = 10000

/**
 * Represents an OMV task with deadline info.
 */
data class OmvTask(
    val id: String,
    val text: String,
    val description: String?,
    val deadline: String?,
    val done: Boolean
)

/**
 * Handles fetching tasks from the OMV Task Manager API and checking for deadlines.
 * The OMV API structure:
 *   [{"name": "...", "filename": "...", "items": [
 *     {"text": "...", "done": false, "added": "", "deadline": "...", "description": "..."}
 *   ]}]
 */
object OMVTaskSync {

    /**
     * Fetch all categories with tasks from the OMV server for a given page.
     * @return List of OmvTask objects that have non-empty deadlines and are not done.
     */
    fun getDueTasks(context: Context): List<OmvTask> {
        val prefs = context.getSharedPreferences("otakon_prefs", Context.MODE_PRIVATE)
        val server = prefs.getString("omv_server", "192.168.1.34") ?: "192.168.1.34"
        val page = prefs.getInt("omv_page", 1)

        Log.d(TAG, "Fetching OMV tasks from http://$server:8080/api/categories?page_id=$page")

        return try {
            val url = "http://$server:8080/api/categories?page_id=$page"
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECTION_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
            connection.requestMethod = "GET"

            val reader = BufferedReader(InputStreamReader(connection.inputStream))
            val response = reader.readText()
            reader.close()
            connection.disconnect()

            Log.d(TAG, "OMV API returned ${response.length} bytes")

            parseTasksWithDeadlines(response)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch OMV tasks: ${e.message}", e)
            emptyList()
        }
    }

    /**
     * Parse JSON response and filter tasks that have deadlines.
     * OMV structure: categories are an array, each has "items" (not "tasks")
     */
    private fun parseTasksWithDeadlines(jsonResponse: String): List<OmvTask> {
        val tasks = mutableListOf<OmvTask>()

        try {
            val jsonArray = JSONArray(jsonResponse)
            var totalItems = 0
            var withDeadline = 0

            for (i in 0 until jsonArray.length()) {
                val categoryObj = jsonArray.getJSONObject(i)
                val catName = categoryObj.optString("name", "unknown")
                val itemsArray = categoryObj.optJSONArray("items") ?: continue
                totalItems += itemsArray.length()

                for (j in 0 until itemsArray.length()) {
                    val task = itemsArray.getJSONObject(j)
                    val text = task.optString("text", "").trim()
                    val done = task.optBoolean("done", false)
                    val deadline = task.optString("deadline", null)
                    val description = if (task.has("description") && !task.isNull("description")) task.getString("description") else null

                    // Build a stable task ID using category name + text
                    val taskId = "${catName}::${text.hashCode()}"

                    // Only include tasks that: have text, are not done, have a future deadline
                    if (!text.isEmpty() && !done) {
                        try {
                            val deadlineInstant = LocalDateTime.parse(deadline, java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")).toInstant(ZoneOffset.UTC)
                            if (deadlineInstant > Instant.now()) {
                                tasks.add(OmvTask(taskId, text, description, deadline, done))
                                withDeadline++
                            } else {
                                Log.d(TAG, "Skipping past deadline task: $taskId (deadline=$deadline)")
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to parse deadline '$deadline' for task '$text': ${e.message}")
                            // If we can't parse the deadline, skip the task to be safe
                        }
                    }
                }
            }

            Log.d(TAG, "Parsed $totalItems total items, $withDeadline tasks with deadlines")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse OMV JSON: ${e.message}", e)
        }

        return tasks
    }

    /**
     * Test fetching categories from OMV server (for settings test button).
     */
    fun fetchCategoriesForTest(serverUrl: String, page: Int): String {
        return try {
            val url = "http://$serverUrl:8080/api/categories?page_id=$page"
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECTION_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
            connection.requestMethod = "GET"

            val reader = BufferedReader(InputStreamReader(connection.inputStream))
            val response = reader.readText()
            reader.close()
            connection.disconnect()

            val categories = response.count { it == '{' }
            val totalItems = response.count { it == '"' } / 6 // rough estimate
            "OK (${response.length} bytes, $categories categories)"
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    /**
     * Add a task to the OMV task manager (for two-way sync).
     */
    fun addTaskToOmv(
        serverUrl: String,
        page: Int,
        text: String,
        category: String = "ongoing_clipboard.txt",
        deadline: String? = null
    ): String {
        return try {
            val url = "http://$serverUrl:8080/api/add-task?page_id=$page"
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECTION_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")

            val json = JSONObject().apply {
                put("text", text)
                put("category", category)
                if (!deadline.isNullOrEmpty()) put("deadline", deadline)
            }

            connection.outputStream.write(json.toString().toByteArray())
            connection.outputStream.close()

            val reader = BufferedReader(InputStreamReader(connection.inputStream))
            val response = reader.readText()
            reader.close()
            connection.disconnect()
            "OK: $response"
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }
}
