package com.otakon.notifier.service

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeout
import com.otakon.notifier.data.*

/**
 * WorkManager worker that runs periodically (every 15+ minutes on Android 8+).
 * Reads tasks from Room DB instead of remote API.
 */
class PollingWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "PollingWorker"
    }

    override suspend fun doWork(): Result {
        Log.d(TAG, "PollingWorker: Checking for tasks")

        try {
            val preferences = AppPreferences(applicationContext)

            if (preferences.isMuted()) {
                Log.d(TAG, "PollingWorker: Muted")
                return Result.success()
            }

            if (preferences.isDoNotDisturbActive()) {
                Log.d(TAG, "PollingWorker: DND active")
                return Result.success()
            }

            val bluetoothConnected = isBluetoothConnected()

            // ─── 1. Read pending tasks from local Room DB ──────────────
            val db = OtakonDatabase.getInstance(applicationContext)
            val dao = db.taskDao()
            val tasks: List<TaskEntity> = runBlocking { dao.getPendingTasks().firstOrNull() ?: emptyList() }

            if (tasks.isNotEmpty()) {
                for (task in tasks) {
                    if (!task.done && !preferences.wasNotifiedToday(task.id)) {
                        val ttsText = "Reminder: ${task.text}. ${task.description.ifBlank { " " }}".trim()

                        // Play voice only if Bluetooth is connected, otherwise just show notification
                        if (bluetoothConnected) {
                            speakViaVoiceBox(applicationContext, preferences, ttsText)
                        } else {
                            Log.d(TAG, "Bluetooth not connected, skipping audio for task: ${task.text}")
                        }

                        // Always show notification
                        NotificationHelperUtils.showBriefTaskNotification(
                            applicationContext,
                            ttsText
                        )

                        preferences.markNotified(task.id)
                    }
                }
            }

            // ─── 2. Sync OMV tasks with deadlines ──────────────────────
            val omvDueTasks = OMVTaskSync.getDueTasks(applicationContext)

            if (omvDueTasks.isNotEmpty()) {
                for (omvTask in omvDueTasks) {
                    val dueText = omvTask.deadline?.let { " due $it." } ?: ""
                    val ttsText = "OMV Reminder: ${omvTask.text}$dueText"

                    // Play voice only if Bluetooth is connected
                    if (bluetoothConnected) {
                        speakViaVoiceBox(applicationContext, preferences, ttsText)
                    } else {
                        Log.d(TAG, "Bluetooth not connected, skipping audio for OMV: ${omvTask.text}")
                    }

                    // Always show notification
                    NotificationHelperUtils.showBriefTaskNotification(
                        applicationContext,
                        "OMV: ${omvTask.text}"
                    )

                    preferences.markNotifiedOmv(omvTask.id)
                    Log.d(TAG, "Notified OMV task: ${omvTask.text}")
                }
            }

            return Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "PollingWorker error: ${e.message}", e)
            return Result.retry()
        }
    }

    /**
     * Check if Bluetooth A2DP is connected.
     */
    private fun isBluetoothConnected(): Boolean {
        try {
            val am = applicationContext.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                return am.isBluetoothA2dpOn
            } else {
                val bt = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
                return bt != null && bt.isEnabled
            }
        } catch (e: Exception) {
            Log.w(TAG, "Bluetooth check failed: ${e.message}", e)
            return false
        }
    }

    /**
     * Generate and play audio via VoiceBox ONLY.
     * Calls the VoiceBox API → polls for completion → downloads audio → plays via MediaPlayer.
     * No TTS fallback — if VoiceBox fails, audio is simply not played.
     */
    private suspend fun speakViaVoiceBox(context: Context, preferences: AppPreferences, text: String) {
        try {
            // Check if network is available
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val network = cm.activeNetwork
            val caps = cm.getNetworkCapabilities(network)
            val hasNetwork = caps != null && (
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
                )

            if (!hasNetwork) {
                Log.w(TAG, "No network, skipping audio for: $text")
                return
            }

            val voiceBoxService = VoiceBoxService(context, preferences)

            // Use a coroutine with timeout for the full VoiceBox workflow
            try {
                val result = withTimeout(45_000) {
                    var resultVal: Boolean? = null
                    val deferred = CompletableDeferred<Boolean>()

                    voiceBoxService.speak(text) { succeeded, msg ->
                        Log.d(TAG, "VoiceBox spoke: success=$succeeded msg=$msg")
                        resultVal = succeeded
                        if (succeeded) deferred.complete(true) else deferred.complete(false)
                    }

                    // Wait for callback
                    try {
                        deferred.await()
                    } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                        Log.w(TAG, "VoiceBox speak timed out")
                        false
                    } ?: false
                }

                Log.d(TAG, "VoiceBox speak completed: success=$result")
            } catch (e: Exception) {
                Log.w(TAG, "VoiceBox failed, skipping audio: ${e.message}")
                // No TTS fallback — only VoiceBox should play
            }
        } catch (e: Exception) {
            Log.e(TAG, "VoiceBox speak failed, skipping audio: ${e.message}")
            // No TTS fallback — only VoiceBox should play
        }
    }
}
