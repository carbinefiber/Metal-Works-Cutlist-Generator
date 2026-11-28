package com.otakon.notifier.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Build.VERSION
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.otakon.notifier.MainActivity
import com.otakon.notifier.R

object NotificationHelperUtils {

    private const val TAG = "NotificationHelperUtils"

    const val CHANNEL_ID_REMINDERS = "reminders"
    const val CHANNEL_ID_SERVICE = "service"
    const val CHANNEL_ID_BRIEF = "brief"

    fun createChannels(context: Context) {
        if (VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

        val remindersChannel = NotificationChannel(
            CHANNEL_ID_REMINDERS,
            "Voice Reminders",
            android.app.NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Reminders for upcoming tasks"
            setShowBadge(true)
            enableVibration(true)
            enableLights(true)
            vibrationPattern = longArrayOf(0, 500, 500, 500)
        }

        val serviceChannel = NotificationChannel(
            CHANNEL_ID_SERVICE,
            "Polling Service",
            android.app.NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Background polling service status"
            setShowBadge(false)
        }

        val briefChannel = NotificationChannel(
            CHANNEL_ID_BRIEF,
            "Brief Notifications",
            android.app.NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Task notifications with sound and vibration"
            setShowBadge(true)
            enableVibration(true)
            enableLights(true)
            vibrationPattern = longArrayOf(0, 500, 500, 500)
        }

        notificationManager.createNotificationChannel(remindersChannel)
        notificationManager.createNotificationChannel(serviceChannel)
        notificationManager.createNotificationChannel(briefChannel)

        Log.d(TAG, "Notification channels created")
    }

    fun createServiceNotification(context: Context): android.app.Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Android 13+ requires foreground service notification to use Notification.Builder
        // but we also need to set FLAG_FOREGROUND_SERVICE for startForeground to work
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val builder = android.app.Notification.Builder(context, CHANNEL_ID_SERVICE)
                .setContentTitle("Otakon Voice Notifier")
                .setContentText("Polling for tasks")
                .setSmallIcon(R.drawable.ic_notification)
                .setOngoing(true)
                .setContentIntent(pendingIntent)
                .setCategory(android.app.Notification.CATEGORY_SERVICE)
                .setWhen(0)
                .setShowWhen(false)
                .setPriority(android.app.Notification.PRIORITY_LOW)
                .build()
            builder.flags = android.app.Notification.FLAG_FOREGROUND_SERVICE
            return builder
        }

        // Fallback for all versions — use NotificationCompat
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_SERVICE)
            .setContentTitle("Otakon Voice Notifier")
            .setContentText("Polling for tasks")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        notification.flags = android.app.Notification.FLAG_FOREGROUND_SERVICE
        return notification
    }

    fun createReminderNotification(context: Context, title: String): android.app.Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri: Uri = Settings.System.DEFAULT_NOTIFICATION_URI
        val stream = android.media.AudioManager.STREAM_NOTIFICATION

        return NotificationCompat.Builder(context, CHANNEL_ID_REMINDERS)
            .setContentTitle("Reminder: $title")
            .setContentText("You have an upcoming task")
            .setSmallIcon(R.drawable.ic_notification)
            .setSound(soundUri, stream)
            .setVibrate(longArrayOf(0, 500, 500, 500))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
    }

    fun showBriefTaskNotification(context: Context, title: String) {
        if (!isNotificationPermissionGranted(context)) {
            Log.w(TAG, "NOTIFICATION PERMISSION DENIED — cannot show notification: $title")
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_BRIEF)
            .setContentTitle("Reminder: $title")
            .setContentText("You have an upcoming task")
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(Settings.System.DEFAULT_NOTIFICATION_URI, android.media.AudioManager.STREAM_NOTIFICATION)
            .setVibrate(longArrayOf(0, 500, 500, 500))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(System.currentTimeMillis().hashCode(), notification)
            Log.d(TAG, "Brief notification shown: $title")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show notification: ${e.message}", e)
        }
    }

    fun isNotificationPermissionGranted(context: Context): Boolean {
        return if (VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
