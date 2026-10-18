package com.otakon.notifier

import android.app.Application
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "OtakonApp"

class OtakonApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // Global uncaught exception handler — writes crash to a file we can read from device
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e(TAG, "FATAL CRASH on $thread", throwable)
            try {
                val crashReport = buildString {
                    append("=== OtakonNotifier CRASH ===\n")
                    append("Date: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}\n")
                    append("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})\n")
                    append("Thread: $thread\n")
                    append("Exception: ${throwable.javaClass.name}: ${throwable.message}\n")
                    append("\nStack trace:\n")
                    val sw = StringWriter()
                    throwable.printStackTrace(PrintWriter(sw))
                    append(sw.toString())
                }
                val file = File(filesDir, "crash_log.txt")
                file.writeText(crashReport)
                Log.e(TAG, "Crash written to: ${file.absolutePath}")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to write crash file", e)
            }
        }

        // Initialize WorkManager since we disabled the manifest initializer
        try {
            val config = androidx.work.Configuration.Builder()
                .build()
            androidx.work.WorkManager.initialize(this, config)
        } catch (e: Exception) {
            Log.e(TAG, "WorkManager initialization failed", e)
        }

        // Create notification channels as early as possible
        com.otakon.notifier.data.NotificationHelperUtils.createChannels(this)

        Log.d(TAG, "OtakonApp created")
    }
}
