package com.otakon.notifier.data

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

/**
 * Preferences wrapper for managing app settings using SharedPreferences.
 */
class AppPreferences(private val context: Context) {

    private val preferences: SharedPreferences = context.getSharedPreferences(
        "otakon_prefs",
        Context.MODE_PRIVATE
    )

    companion object {
        private const val TAG = "AppPreferences"
        private const val KEY_MUTED = "is_muted"
        private const val KEY_DND_ACTIVE = "is_dnd_active"
        private const val KEY_BT_CONNECTED = "is_bt_connected"
        private const val KEY_VOICEBOX_URL = "voicebox_url"
        private const val KEY_OUTPUT_SOURCE = "output_source"
        private const val NOTIFIED_PREFIX = "notified_"
        private const val NOTIFIED_DATE_PREFIX = "notified_date_"
    }

    /**
     * Check if notifications are muted.
     * @return true if muted, false otherwise.
     */
    fun isMuted(): Boolean {
        return preferences.getBoolean(KEY_MUTED, false)
    }

    /**
     * Set mute state.
     * @param muted true to mute, false to unmute.
     */
    fun setMuted(muted: Boolean) {
        preferences.edit {
            putBoolean(KEY_MUTED, muted)
        }
        Log.d(TAG, "Mute ${if (muted) "enabled" else "disabled"}")
    }

    /**
     * Get VoiceBox API URL.
     * @return the full URL, defaults to Tailscale IP.
     */
    fun getVoiceBoxUrl(): String {
        return preferences.getString(KEY_VOICEBOX_URL, "http://100.123.174.17:17493")
                ?: "http://100.123.174.17:17493"
    }

    /**
     * Set VoiceBox API URL.
     * @param url the full URL including http/https.
     */
    fun setVoiceBoxUrl(url: String) {
        preferences.edit {
            putString(KEY_VOICEBOX_URL, url)
        }
        Log.d(TAG, "VoiceBox URL set to: $url")
    }

    /**
     * Audio output source constants.
     */
    fun getOutputSource(): String {
        return preferences.getString(KEY_OUTPUT_SOURCE, "speaker") ?: "speaker"
    }

    fun setOutputSource(source: String) {
        preferences.edit {
            putString(KEY_OUTPUT_SOURCE, source)
        }
        Log.d(TAG, "Output source set to: $source")
    }

    /**
     * Check if Do Not Disturb mode is active.
     * @return true if DND is active, false otherwise.
     */
    fun isDoNotDisturbActive(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (!notificationManager.isNotificationPolicyAccessGranted) return false
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            // Check if DND is active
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

    /**
     * Check if a task has been notified today.
     * @param taskId The task ID to check.
     * @return true if notified today, false otherwise.
     */
    fun wasNotifiedToday(taskId: Long): Boolean {
        val today = getTodayDateString()
        val dateKey = NOTIFIED_DATE_PREFIX + taskId
        val lastDate = preferences.getString(dateKey, "")
        val notifiedKey = NOTIFIED_PREFIX + taskId
        val isNotified = preferences.getBoolean(notifiedKey, false)

        if (isNotified && lastDate == today) {
            return true
        }
        return false
    }

    /**
     * Mark a task as notified today.
     * @param taskId The task ID to mark.
     */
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

    /**
     * Clear notification history for all tasks.
     */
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

    /**
     * Check if Bluetooth is connected.
     * @return true if Bluetooth is connected.
     */
    fun isBluetoothConnected(): Boolean {
        return preferences.getBoolean(KEY_BT_CONNECTED, false)
    }

    /**
     * Set Bluetooth connected state.
     * @param connected true if connected, false otherwise.
     */
    fun setBluetoothConnected(connected: Boolean) {
        preferences.edit {
            putBoolean(KEY_BT_CONNECTED, connected)
        }
    }

    /**
     * Get today's date as a string for comparison.
     */
    private fun getTodayDateString(): String {
        val calendar = Calendar.getInstance(TimeZone.getDefault())
        return "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.MONTH)}-${calendar.get(Calendar.DAY_OF_MONTH)}"
    }
}
