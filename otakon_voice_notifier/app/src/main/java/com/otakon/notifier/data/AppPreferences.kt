package com.otakon.notifier.data

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import java.util.Calendar
import java.util.TimeZone

/**
 * Preferences wrapper for managing app settings using SharedPreferences.
 */
class AppPreferences(private val context: Context) {

    private val preferences: SharedPreferences = context.getSharedPreferences(
        "otakon_prefs",
        Context.MODE_PRIVATE
    )

    private companion object {
        private const val TAG = "AppPreferences"
        private const val KEY_MUTED = "is_muted"
        private const val KEY_DND_ACTIVE = "is_dnd_active"
        private const val KEY_BT_CONNECTED = "is_bt_connected"
        private const val KEY_VOICEBOX_URL = "voicebox_url"
        private const val KEY_OUTPUT_SOURCE = "output_source"
        private const val KEY_DSH_SERVER = "dsh_server"
        private const val KEY_POLLING_INTERVAL = "polling_interval_minutes"
        private const val NOTIFIED_PREFIX = "notified_"
        private const val NOTIFIED_DATE_PREFIX = "notified_date_"
    }

    fun isMuted(): Boolean {
        return preferences.getBoolean(KEY_MUTED, false)
    }

    fun setMuted(muted: Boolean) {
        preferences.edit { putBoolean(KEY_MUTED, muted) }
        Log.d(TAG, "Mute ${if (muted) "enabled" else "disabled"}")
    }

    fun getVoiceBoxUrl(): String {
        return preferences.getString(KEY_VOICEBOX_URL, "http://100.123.174.17:17493")
                ?: "http://100.123.174.17:17493"
    }

    fun setVoiceBoxUrl(url: String) {
        preferences.edit { putString(KEY_VOICEBOX_URL, url) }
        Log.d(TAG, "VoiceBox URL set to: $url")
    }

    fun getOutputSource(): String {
        return preferences.getString(KEY_OUTPUT_SOURCE, "speaker") ?: "speaker"
    }

    fun setOutputSource(source: String) {
        preferences.edit { putString(KEY_OUTPUT_SOURCE, source) }
        Log.d(TAG, "Output source set to: $source")
    }

    fun isDoNotDisturbActive(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (!notificationManager.isNotificationPolicyAccessGranted) return false
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val dnd = android.provider.Settings.Global.getInt(
                context.contentResolver,
                "notification_policy"
            )
            return dnd != 0
        } catch (e: Exception) {
            Log.w(TAG, "Failed to check DND state", e)
            return false
        }
    }

    fun wasNotifiedToday(taskId: Long): Boolean {
        val today = getTodayDateString()
        val dateKey = NOTIFIED_DATE_PREFIX + taskId
        val lastDate = preferences.getString(dateKey, "")
        val notifiedKey = NOTIFIED_PREFIX + taskId
        val isNotified = preferences.getBoolean(notifiedKey, false)
        return isNotified && lastDate == today
    }

    fun markNotified(taskId: Long) {
        val today = getTodayDateString()
        val notifiedKey = NOTIFIED_PREFIX + taskId
        val dateKey = NOTIFIED_DATE_PREFIX + taskId
        preferences.edit {
            putBoolean(notifiedKey, true)
            putString(dateKey, today)
        }
        Log.d(TAG, "Marked task $taskId as notified for today")
    }

    fun clearNotificationHistory() {
        val editor = preferences.edit()
        val keys = preferences.all.keys.iterator()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key.startsWith(NOTIFIED_PREFIX) || key.startsWith(NOTIFIED_DATE_PREFIX)) {
                editor.remove(key)
            }
        }
        editor.apply()
        Log.d(TAG, "Cleared notification history")
    }

    fun isBluetoothConnected(): Boolean {
        return preferences.getBoolean(KEY_BT_CONNECTED, false)
    }

    fun setBluetoothConnected(connected: Boolean) {
        preferences.edit { putBoolean(KEY_BT_CONNECTED, connected) }
    }

    fun getDshServer(): String {
        return preferences.getString(KEY_DSH_SERVER, "100.123.174.17") ?: "100.123.174.17"
    }

    fun setDshServer(server: String) {
        preferences.edit { putString(KEY_DSH_SERVER, server) }
    }

    fun getPollingInterval(): Int {
        return preferences.getInt(KEY_POLLING_INTERVAL, 15) // default 15 minutes
    }

    fun setPollingInterval(minutes: Int) {
        preferences.edit { putInt(KEY_POLLING_INTERVAL, minutes) }
        Log.d(TAG, "Polling interval set to ${minutes} minutes")
    }

    fun wasNotifiedDsh(taskId: String): Boolean {
        val today = getTodayDateString()
        val dateKey = "dsh_notified_date_" + taskId.hashCode()
        val lastDate = preferences.getString(dateKey, "")
        val notifiedKey = "dsh_notified_" + taskId.hashCode()
        val isNotified = preferences.getBoolean(notifiedKey, false)
        return isNotified && lastDate == today
    }

    fun markNotifiedDsh(taskId: String) {
        val today = getTodayDateString()
        val dateKey = "dsh_notified_date_" + taskId.hashCode()
        val notifiedKey = "dsh_notified_" + taskId.hashCode()
        preferences.edit {
            putBoolean(notifiedKey, true)
            putString(dateKey, today)
        }
        Log.d(TAG, "Marked Dsh task $taskId as notified for today")
    }

    private fun getTodayDateString(): String {
        val calendar = Calendar.getInstance(TimeZone.getDefault())
        return "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.MONTH)}-${calendar.get(Calendar.DAY_OF_MONTH)}"
    }
}
