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
import androidx.work.Data
import androidx.work.WorkManager
import androidx.work.OneTimeWorkRequestBuilder
import com.otakon.notifier.service.PollingWorker

import com.otakon.notifier.service.DshTaskSync
/**
 * WorkManager worker that runs periodically (every 15+ minutes on Android 8+).
 * Syncs Dsh tasks into Room DB and fires notifications.
 */
class PollingWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "PollingWorker"
        const val WORK_NAME = "polling_work"

        /**
         * Trigger an immediate poll from any context.
         */
        fun triggerPoll(context: Context) {
            val request = OneTimeWorkRequestBuilder<PollingWorker>()
                .addTag(WORK_NAME)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                androidx.work.ExistingWorkPolicy.REPLACE,
                request
            )
        }

        /**
         * Get the default polling interval in seconds (from preferences or default 900).
         */
        fun getPollingIntervalSeconds(context: Context): Int {
            return 900 // default 15 min — read actual value from AppPreferences via UI
        }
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

                        if (bluetoothConnected) {
                            speakViaVoiceBox(applicationContext, preferences, ttsText)
                        } else {
                            Log.d(TAG, "Bluetooth not connected, skipping audio for task: ${task.text}")
                        }

                        NotificationHelperUtils.showBriefTaskNotification(
                            applicationContext,
                            ttsText
                        )

                        preferences.markNotified(task.id)
                    }
                }
            }

            // ─── 2. Sync ALL Dsh tasks into Room ──────────────────────
            val dshServer = preferences.getDshServer()
            if (dshServer.isNotBlank()) {
                try {
                    val allApiTasks = DshTaskSync.getAllTasks(applicationContext, dshServer)
                    Log.d(TAG, "getAllTasks returned ${allApiTasks.size} tasks")
                    if (allApiTasks.isNotEmpty()) {
                        Log.d(TAG, "API task IDs: ${allApiTasks.map { it.id }.joinToString(", ")}")

                        // Filter out tasks with past deadlines — only process upcoming tasks
                        val now = System.currentTimeMillis()
                        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm", java.util.Locale.getDefault())
                        val upcomingTasks = allApiTasks.filter { task ->
                            if (task.deadline.isNullOrEmpty()) return@filter true
                            try {
                                val dueDate = sdf.parse(task.deadline)
                                dueDate != null && dueDate.time > now
                            } catch (_: Exception) {
                                true // on parse failure, keep the task
                            }
                        }
                        Log.d(TAG, "${upcomingTasks.size} of ${allApiTasks.size} Dsh tasks are upcoming (filtered ${allApiTasks.size - upcomingTasks.size} overdue)")

                        withContext(Dispatchers.IO) {
                            for (apiTask in upcomingTasks) {
                                var roomId = apiTask.id.toLongOrNull() ?: apiTask.id.hashCode().toLong().coerceAtLeast(1)
                                if (roomId < 1L) roomId = -roomId
                                Log.d(TAG, "Processing API task: id=${apiTask.id}, roomId=$roomId, title=${apiTask.text}, done=${apiTask.done}, deadline=${apiTask.deadline}")
                                val existing = dao.getTaskById(roomId)
                                Log.d(TAG, "Existing for roomId=$roomId: ${if (existing != null) "found(${existing.text}, done=${existing.done})" else "null"}")
                                if (existing == null) {
                                    dao.insertTask(
                                        TaskEntity(
                                            id = roomId,
                                            text = apiTask.text,
                                            description = apiTask.description ?: "",
                                            deadline = apiTask.deadline,
                                            categoryId = null,
                                            done = apiTask.done,
                                            notified = false,
                                            source = "dsh"
                                        )
                                    )
                                    Log.d(TAG, "INSERTED task roomId=$roomId, done=${apiTask.done}")
                                } else {
                                    dao.updateTask(
                                        existing.copy(
                                            done = apiTask.done,
                                            deadline = apiTask.deadline,
                                            description = apiTask.description ?: ""
                                        )
                                    )
                                    Log.d(TAG, "UPDATED task roomId=$roomId, done=${apiTask.done}")
                                }
                            }
                        }
                        Log.d(TAG, "Synced ${upcomingTasks.size} Dsh tasks to Room")

                        // Delete Dsh tasks that are no longer in the upcoming list (removed from Dsh or now overdue)
                        val allLocal = runBlocking { dao.getAllTasks().firstOrNull() ?: emptyList() }
                        for (local in allLocal) {
                            if (local.source == "dsh") {
                                val localApiTask = allApiTasks.find { it.id == local.text } // can't match by ID since Room ID differs
                                // Since we can't match Dsh API id to Room id, check by deadline — if overdue, mark done
                                if (!local.deadline.isNullOrEmpty() && local.deadline.isNotBlank()) {
                                    try {
                                        val dDate = sdf.parse(local.deadline)
                                        if (dDate != null && dDate.time <= now) {
                                            // Overdue — mark as done so it disappears from pending list
                                            dao.updateTask(local.copy(done = true))
                                            Log.d(TAG, "Marked overdue Dsh task as done: ${local.text}")
                                        }
                                    } catch (_: Exception) {}
                                }
                            }
                        }
                        Log.d(TAG, "Cleaned up overdue Dsh tasks from Room")

                        // Verify after sync
                        val afterSync = runBlocking { dao.getAllTasks().firstOrNull() ?: emptyList() }
                        Log.d(TAG, "After sync: ${afterSync.size} tasks in Room. IDs: ${afterSync.map { it.id }.joinToString(", ")}")
                        for (t in afterSync) {
                            Log.d(TAG, "  Room task: id=${t.id}, text=${t.text}, done=${t.done}, deadline=${t.deadline}, source=${t.source}")
                        }

                        // Now notify for any Dsh tasks that are upcoming
                        val syncedPending = runBlocking { dao.getPendingTasks().firstOrNull() ?: emptyList() }
                        Log.d(TAG, "getPendingTasks returned ${syncedPending.size} upcoming tasks after sync")

                        for (task in syncedPending) {
                            if (!task.done && !preferences.wasNotifiedDsh(task.id.toString())) {
                                val dueText = task.deadline?.let { " due $it." } ?: ""
                                val ttsText = "Dsh Reminder: ${task.text}$dueText"

                                if (bluetoothConnected) {
                                    speakViaVoiceBox(applicationContext, preferences, ttsText)
                                } else {
                                    Log.d(TAG, "Bluetooth not connected, skipping audio for Dsh: ${task.text}")
                                }

                                NotificationHelperUtils.showBriefTaskNotification(
                                    applicationContext,
                                    "Dsh: ${task.text}"
                                )

                                preferences.markNotifiedDsh(task.id.toString())
                                Log.d(TAG, "Notified Dsh task: ${task.text}")
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to sync Dsh tasks: ${e.message}", e)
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

            try {
                val result = withTimeout(45_000) {
                    var resultVal: Boolean? = null
                    val deferred = CompletableDeferred<Boolean>()

                    voiceBoxService.speak(text) { succeeded, msg ->
                        Log.d(TAG, "VoiceBox spoke: success=$succeeded msg=$msg")
                        resultVal = succeeded
                        if (succeeded) deferred.complete(true) else deferred.complete(false)
                    }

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
            }
        } catch (e: Exception) {
            Log.e(TAG, "VoiceBox speak failed, skipping audio: ${e.message}")
        }
    }
}