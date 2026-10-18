package com.otakon.notifier.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.otakon.notifier.data.*
import com.otakon.notifier.service.OMVTaskSync
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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

    val pendingTasks: Flow<List<Task>> = taskDao.getPendingTasks()
        .map { entities ->
            entities.map { e ->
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
        }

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
     * Sync OMV tasks with deadlines into local pending tasks.
     * Runs on a background thread, returns result string via callback.
     */
    fun syncOmvTasks(onResult: (String) -> Unit) {
        viewModelScope.launch {
            val omvTasks = OMVTaskSync.getDueTasks(context)
            var result = "No OMV tasks with deadlines found"
            if (omvTasks.isNotEmpty()) {
                val importPrefix = "OMV: "

                // Clear existing OMV tasks from pending
                val existingPending = taskDao.getPendingTasks().first()
                for (entity in existingPending) {
                    if (entity.text.startsWith(importPrefix)) {
                        taskDao.deleteTask(entity.id)
                    }
                }

                // Insert OMV tasks into Room DB as pending
                for (omvTask in omvTasks) {
                    taskDao.insertTask(
                        TaskEntity(
                            id = System.currentTimeMillis() + System.nanoTime().toInt(),
                            text = importPrefix + omvTask.text,
                            description = omvTask.description?.let { "Due: ${omvTask.deadline} - $it" }
                                ?: "Due: ${omvTask.deadline}",
                            deadline = null,
                            categoryId = null,
                            done = false,
                            notified = false
                        )
                    )
                    Log.d(TAG, "Synced OMV task to pending: ${omvTask.text}")
                }
                result = "Synced ${omvTasks.size} OMV task(s) to pending"
            }
            Log.d(TAG, "Sync result: $result")
            onResult(result)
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
