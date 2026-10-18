package com.otakon.notifier.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.work.*
import com.otakon.notifier.R
import com.otakon.notifier.data.*
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

class PollingService : Service() {

    companion object {
        private const val TAG = "PollingService"
        private const val NOTIFICATION_ID = 1
        const val ACTION_START = "action_start"
        const val ACTION_STOP = "action_stop"
    }

    private val binder = LocalBinder()

    inner class LocalBinder : Binder() {
        fun getService(): PollingService = this@PollingService
    }

    private var isForegroundStarted = false

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "PollingService onCreate")
        // Create notification channels before calling startForeground
        com.otakon.notifier.data.NotificationHelperUtils.createChannels(this)
        setupWorkManager()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                Log.d(TAG, "Starting polling service")
            }
            ACTION_STOP -> {
                Log.d(TAG, "Stopping polling service")
                stopForeground(true)
                stopSelf()
                isForegroundStarted = false
                return START_NOT_STICKY
            }
        }

        // Ensure foreground is active for any start (including startForegroundService)
        if (!isForegroundStarted) {
            setupForeground(NOTIFICATION_ID, createNotification())
            isForegroundStarted = true
        }
        return START_STICKY
    }

    private fun setupForeground(id: Int, notification: android.app.Notification) {
        try {
            super.startForeground(id, notification)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground", e)
        }
    }

    private fun createNotification(): android.app.Notification {
        return NotificationHelperUtils.createServiceNotification(this)
    }

    private fun setupWorkManager() {
        // WorkManager already initialized in OtakonApp.onCreate() — just enqueue the work
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val workRequest = PeriodicWorkRequest.Builder(PollingWorker::class.java, 15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setInitialDelay(2, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
            "otakon_polling",
            ExistingPeriodicWorkPolicy.REPLACE,
            workRequest
        )
        Log.d(TAG, "WorkManager periodic polling set up (every 15 min)")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "PollingService onDestroy")
        try { stopForeground(true) } catch (e: Exception) {}
    }
}
