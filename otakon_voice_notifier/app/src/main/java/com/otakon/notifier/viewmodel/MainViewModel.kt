package com.otakon.notifier.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.otakon.notifier.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import java.io.File

/**
 * Main ViewModel for the merged Otakon Notifier + Task Manager app.
 * Manages local Room data, VoiceBox audio, mute/DND/Bluetooth features.
 */
class MainViewModel(private val context: Context) : ViewModel() {

    companion object {
        private const val TAG = "MainViewModel"
    }

    // ─── Database ──────────────────────────────────────────────────
    private val database: OtakonDatabase = OtakonDatabase.getInstance(context)
    private val taskDao: TaskDao = database.taskDao()

    private val _pendingTasks = MutableSharedFlow<List<Task>>(extraBufferCapacity = 10)

    val pendingTasks: Flow<List<Task>> = _pendingTasks

    val doneTasks: Flow<List<Task>> = taskDao.getDoneTasks()
        .map { entities ->
            entities.map { e ->
                Task(
                    id = e.id,
                    title = e.text,
                    description = e.description.ifBlank { null },
                    dueTime = e.deadline,
                    priority = 0,
                    status = "done",
                    categoryId = e.categoryId
                )
            }
        }

    init {
        // Initial load from Room
        viewModelScope.launch {
            try {
                val entities = taskDao.getPendingTasks().firstOrNull() ?: emptyList()
                val tasks = entities.map { e ->
                    Task(
                        id = e.id,
                        title = e.text,
                        description = e.description.ifBlank { null },
                        dueTime = e.deadline,
                        priority = 0,
                        status = "pending",
                        categoryId = e.categoryId
                    )
                }
                Log.d(TAG, "Initial pending tasks: ${tasks.size}")
                if (_pendingTasks.tryEmit(tasks)) {
                    Log.d(TAG, "Emitted initial tasks to Flow")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Initial load failed: ${e.message}", e)
            }
        }

        // Watch Room DB for changes
        viewModelScope.launch {
            taskDao.getPendingTasks().collect { entities ->
                val tasks = entities.map { e ->
                    Task(
                        id = e.id,
                        title = e.text,
                        description = e.description.ifBlank { null },
                        dueTime = e.deadline,
                        priority = 0,
                        status = "pending",
                        categoryId = e.categoryId
                    )
                }
                Log.d(TAG, "Room change: ${tasks.size} pending tasks")
                _pendingTasks.tryEmit(tasks)
            }
        }
    }

    // ─── Features ──────────────────────────────────────────────────
    private val preferences = AppPreferences(context.applicationContext)
    private val voiceBoxService = VoiceBoxService(
        context.applicationContext,
        preferences
    )

    private val _uiState = MutableStateFlow(UiState())

    val uiState: StateFlow<UiState> = _uiState

    val bluetoothState: StateFlow<BluetoothState> = flow {
        while (true) {
            emit(if (bluetoothConnected) BluetoothState.CONNECTED else BluetoothState.DISCONNECTED)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Lazily,
        BluetoothState.DISCONNECTED
    )

    // Alias for AppScreen compatibility
    val btState: StateFlow<BluetoothState> = bluetoothState

    val isMuted: Boolean get() = preferences.isMuted()

    val isDoNotDisturbActive: Boolean get() = preferences.isDoNotDisturbActive()

    val bluetoothConnected: Boolean
        get() = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            try {
                val m = android.media.AudioManager::class.java.getMethod("isBluetoothScoAvailableFromCallSource")
                val btSco = m.invoke(am) as? Boolean ?: false
                btSco || am.isBluetoothA2dpOn
            } catch (_: NoSuchMethodException) {
                am.isBluetoothA2dpOn
            }
        } else {
            val bt = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
            bt != null && bt.isEnabled
        }

    // ─── Task Operations ───────────────────────────────────────────

    /**
     * Add a new task to the local database.
     */
    fun addTask(text: String, description: String = "", deadline: String? = null) {
        viewModelScope.launch {
            taskDao.insertTask(
                TaskEntity(
                    id = System.currentTimeMillis(),
                    text = text,
                    description = description,
                    deadline = deadline,
                    categoryId = null,
                    done = false,
                    notified = false
                )
            )
            Log.d(TAG, "Added task: $text")
        }
    }

    /**
     * Mark a task as done.
     */
    fun markDone(id: Long) {
        viewModelScope.launch {
            val entity = taskDao.getTaskById(id)
            if (entity != null && !entity.done) {
                taskDao.updateTask(entity.copy(done = true))
                Log.d(TAG, "Marked task $id as done")
            }
        }
    }

    /**
     * Un-mark a task (move back to pending).
     */
    fun unDone(id: Long) {
        viewModelScope.launch {
            val entity = taskDao.getTaskById(id)
            if (entity != null && entity.done) {
                taskDao.updateTask(entity.copy(done = false))
                Log.d(TAG, "Marked task $id as pending")
            }
        }
    }

    /**
     * Delete a task permanently.
     */
    fun deleteTask(id: Long) {
        viewModelScope.launch {
            taskDao.deleteTask(id)
            Log.d(TAG, "Deleted task $id")
        }
    }

    /**
     * Clear all done tasks.
     */
    fun clearDoneTasks() {
        viewModelScope.launch {
            taskDao.clearDoneTasks()
            Log.d(TAG, "Cleared done tasks")
        }
    }

    /**
     * Force re-read Room DB and emit current pending tasks.
     * Use this after syncing Dsh tasks to refresh the UI.
     */
    fun syncNow() {
        viewModelScope.launch {
            try {
                val entities = taskDao.getPendingTasks().firstOrNull() ?: emptyList()
                val tasks = entities.map { e ->
                    Task(
                        id = e.id,
                        title = e.text,
                        description = e.description.ifBlank { null },
                        dueTime = e.deadline,
                        priority = 0,
                        status = "pending",
                        categoryId = e.categoryId
                    )
                }
                Log.d(TAG, "syncNow: ${tasks.size} pending tasks in Room")
                _pendingTasks.tryEmit(tasks)
            } catch (e: Exception) {
                Log.e(TAG, "syncNow failed: ${e.message}", e)
            }
        }
    }

    /**
     * Write Room DB contents to a debug file for inspection.
     */
    fun debugTasks() {
        viewModelScope.launch {
            try {
                val all = runBlocking { taskDao.getAllTasks().firstOrNull() ?: emptyList() }
                val pending = runBlocking { taskDao.getPendingTasks().firstOrNull() ?: emptyList() }
                val done = runBlocking { taskDao.getDoneTasks().firstOrNull() ?: emptyList() }
                val msg = buildString {
                    append("Room DB debug:\n")
                    append("  All tasks: ${all.size}\n")
                    append("  Pending: ${pending.size}\n")
                    append("  Done: ${done.size}\n")
                    append("  All IDs: ${all.map { it.id }.joinToString(", ")}\n")
                    append("  Pending IDs: ${pending.map { it.id }.joinToString(", ")}\n")
                    for (t in all) {
                        append("    ${t.id} | ${t.text} | done=${t.done} | deadline=${t.deadline}\n")
                    }
                }
                Log.d(TAG, msg)
                val file = File(context.filesDir, "debug_tasks.txt")
                file.writeText(msg)
            } catch (e: Exception) {
                Log.e(TAG, "debugTasks failed: ${e.message}", e)
            }
        }
    }

    /**
     * Clear all pending tasks.
     */
    fun clearPendingTasks() {
        viewModelScope.launch {
            taskDao.clearPendingTasks()
            Log.d(TAG, "Cleared pending tasks")
        }
    }

    // ─── VoiceBox / Audio ──────────────────────────────────────────

    /**
     * Speak text via VoiceBox (network) or TTS fallback.
     */
    fun playVoiceBox(text: String, onComplete: ((Boolean, String?) -> Unit)? = null) {
        if (!isNetworkAvailable()) {
            Log.w(TAG, "No network, falling back to TTS")
            speakViaTts(text, onComplete)
            return
        }
        viewModelScope.launch {
            voiceBoxService.speak(text, onComplete)
        }
    }

    /**
     * Speak text via local TTS fallback.
     */
    fun speakViaTts(text: String, onComplete: ((Boolean, String?) -> Unit)? = null) {
        voiceBoxService.speakViaTts(text, onComplete)
    }

    // ─── Mute / DND ────────────────────────────────────────────────

    fun toggleMute() {
        val newMuted = !isMuted
        preferences.setMuted(newMuted)
        Log.d(TAG, "Mute ${if (newMuted) "enabled" else "disabled"}")
    }

    fun setMuted(muted: Boolean) {
        preferences.setMuted(muted)
    }

    // ─── Settings ──────────────────────────────────────────────────

    fun getVoiceBoxUrl(): String = preferences.getVoiceBoxUrl()

    fun setVoiceBoxUrl(url: String) {
        preferences.setVoiceBoxUrl(url)
    }

    fun getOutputSource(): String = preferences.getOutputSource()

    fun setOutputSource(source: String) {
        preferences.setOutputSource(source)
    }

    fun clearNotificationHistory() {
        preferences.clearNotificationHistory()
    }

    /**
     * Check DSH server connectivity by making a test request.
     */
    fun fetchDshTasks(onResult: (Boolean, String?) -> Unit) {
        val server = preferences.getDshServer()
        if (server.isBlank()) {
            onResult(false, "No server set")
            return
        }

        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val url = "http://$server:3471/api/health"
                    val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                    connection.requestMethod = "GET"
                    connection.connectTimeout = 5000
                    connection.readTimeout = 5000
                    val responseCode = connection.responseCode
                    connection.disconnect()

                    if (responseCode == 200) {
                        onResult(true, null)
                    } else {
                        onResult(false, "HTTP $responseCode")
                    }
                }
            } catch (e: Exception) {
                onResult(false, e.message)
            }
        }
    }

    // ─── Helpers ───────────────────────────────────────────────────

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val network = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(network)
        return caps != null && (
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
            )
    }

    // ─── Data Classes ──────────────────────────────────────────────

    data class UiState(
        val muted: Boolean = false,
        val lastCheck: String? = null
    )

    enum class BluetoothState {
        CONNECTED, DISCONNECTED, UNKNOWN
    }
}
