package com.otakon.notifier.viewmodel

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.otakon.notifier.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*

class MainViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "MainViewModel"
    }

    private val app = application.applicationContext
    private val apiRepository = TaskApiRepository(app)
    private val preferences = AppPreferences(app)
    private val tts = TtsService(app)
    private val audioPlayer = AudioPlayer(app)

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState

    sealed class BluetoothState {
        object OFF : BluetoothState()
        object UNCONNECTED : BluetoothState()
        object CONNECTED : BluetoothState()
    }

    private val _btState = MutableStateFlow<BluetoothState>(BluetoothState.UNCONNECTED)
    val btState: StateFlow<BluetoothState> = _btState.asStateFlow()

    init {
        checkBluetoothState()

        tts.addOnTtsReadyListener(object : TtsService.OnTtsReadyListener {
            override fun onTtsReady() {
                Log.d(TAG, "TTS ready")
                _uiState.update { it.copy(ttsReady = true) }
            }
        })

        tts.addOnUtteranceDoneListener(object : TtsService.OnUtteranceDoneListener {
            override fun onUtteranceDone() {
                Log.d(TAG, "TTS utterance done")
            }
        })

        // Periodic task checking — launched properly in a coroutine scope
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                checkAndNotifyTasks()
                delay(900_000) // Check every 15 minutes
            }
        }
    }

    private fun checkBluetoothState() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val hasBt = audioManager.isBluetoothScoAvailableOffCall || audioManager.isBluetoothA2dpOn
                if (hasBt) {
                    _btState.value = BluetoothState.CONNECTED
                } else {
                    _btState.value = BluetoothState.UNCONNECTED
                }
            } else {
                val btAdapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
                if (btAdapter != null && btAdapter.isEnabled) {
                    _btState.value = BluetoothState.CONNECTED
                } else {
                    _btState.value = BluetoothState.OFF
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check Bluetooth: ${e.message}")
            _btState.value = BluetoothState.UNCONNECTED
        }
    }

    fun checkAndNotifyTasks() {
        viewModelScope.launch {
            if (preferences.isMuted()) {
                Log.d(TAG, "Muted — skipping task check")
                return@launch
            }

            val tasks = apiRepository.fetchPendingTasks()
            Log.d(TAG, "Fetched ${tasks.size} pending tasks")

            _uiState.update { it.copy(tasks = tasks, lastCheck = getCurrentTime()) }

            for (task in tasks) {
                if (preferences.isMuted()) break

                if (preferences.wasNotifiedToday(task.id)) {
                    Log.d(TAG, "Already notified for task $task.id")
                    continue
                }

                if (preferences.isDoNotDisturbActive()) {
                    Log.d(TAG, "DND active — skipping task $task.id")
                    continue
                }

                val ttsText = "Reminder: ${task.title}. ${task.description ?: ""}"
                tts.speak(ttsText)
                preferences.markNotified(task.id)
                NotificationHelperUtils.showBriefTaskNotification(app, task.title)
                Log.d(TAG, "Played reminder for task: ${task.title}")
            }
        }
    }

    fun toggleMute() {
        val newState = !preferences.isMuted()
        preferences.setMuted(newState)
        _uiState.update { it.copy(muted = newState) }
        Log.d(TAG, "Mute ${if (newState) "enabled" else "disabled"}")
    }

    fun updateBluetoothState(state: BluetoothState) {
        _btState.value = state
    }

    private fun getCurrentTime(): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
        return sdf.format(Date())
    }

    override fun onCleared() {
        super.onCleared()
        tts.shutdown()
        audioPlayer.release()
    }

    data class UiState(
        val tasks: List<Task> = emptyList(),
        val muted: Boolean = false,
        val lastCheck: String? = null,
        val ttsReady: Boolean = false,
        val pollingActive: Boolean = true
    )
}
