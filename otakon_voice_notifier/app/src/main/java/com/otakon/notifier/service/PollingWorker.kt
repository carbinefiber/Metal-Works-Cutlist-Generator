package com.otakon.notifier.service

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.otakon.notifier.data.AppPreferences
import com.otakon.notifier.data.NotificationHelperUtils
import com.otakon.notifier.data.TaskApiRepository

/**
 * WorkManager worker that runs periodically (every 15+ minutes on Android 8+).
 * Uses CoroutineWorker so we can call suspend functions.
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

            val repository = TaskApiRepository(applicationContext)
            val tasks = repository.fetchPendingTasks()

            if (tasks.isNotEmpty()) {
                for (task in tasks) {
                    if (!preferences.wasNotifiedToday(task.id)) {
                        val ttsText = "Reminder: ${task.title}. ${task.description ?: ""}"

                        // Quick TTS
                        try {
                            var ttsLocal: android.speech.tts.TextToSpeech? = null
                            ttsLocal = android.speech.tts.TextToSpeech(applicationContext) { status ->
                                if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                                    ttsLocal?.speak(ttsText, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null)
                                    ttsLocal?.shutdown()
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "TTS failed", e)
                        }

                        preferences.markNotified(task.id)

                        NotificationHelperUtils.showBriefTaskNotification(
                            applicationContext,
                            task.title
                        )
                    }
                }
            }

            return Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "PollingWorker error: ${e.message}", e)
            return Result.retry()
        }
    }
}
