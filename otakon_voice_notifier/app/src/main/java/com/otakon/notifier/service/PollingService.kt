package com.otakon.notifier.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.otakon.notifier.R
import com.otakon.notifier.data.AppPreferences
import com.otakon.notifier.data.NotificationHelperUtils
import com.otakon.notifier.data.TaskApiRepository
import kotlinx.coroutines.*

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

    override fun onBind(intent: Intent?): IBinder = binder

    private var job: Job? = null

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "PollingService onCreate")
        job = MainScope().launch {
            try {
                startServiceInternally()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start service", e)
                stopSelf()
            }
        }
    }

    private suspend fun startServiceInternally() {
        withContext(Dispatchers.IO) {
            try {
                NotificationHelperUtils.createChannels(this@PollingService)
                val notification = NotificationHelperUtils.createServiceNotification(this@PollingService)
                startForeground(NOTIFICATION_ID, notification)
                Log.d(TAG, "Foreground started")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start foreground", e)
            }
        }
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
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "PollingService onDestroy")
        job?.cancel()
        try { stopForeground(true) } catch (e: Exception) {}
    }
}
