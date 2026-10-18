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
        private const val KEY_OMV_SERVER = "omv_server"
        private const val KEY_OMV_PAGE = "omv_page"
        private const val KEY_OMV_CATEGORY = "omv_category"
        private const val NOTIFIED_PREFIX = "notified_"
        private const val NOTIFIED_DATE_PREFIX = "notified_date_"
        private const val OMV_NOTIFIED_PREFIX = "omv_notified_"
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

    fun getOmvServer(): String {
        return preferences.getString(KEY_OMV_SERVER, "192.168.1.34") ?: "192.168.1.34"
    }

    fun setOmvServer(server: String) {
        preferences.edit { putString(KEY_OMV_SERVER, server) }
    }

    fun getOmvPage(): Int {
        return preferences.getInt(KEY_OMV_PAGE, 1)
    }

    fun setOmvPage(page: Int) {
        preferences.edit { putInt(KEY_OMV_PAGE, page) }
    }

    fun getOmvCategory(): String {
        return preferences.getString(KEY_OMV_CATEGORY, "ongoing_clipboard.txt") ?: "ongoing_clipboard.txt"
    }

    fun setOmvCategory(category: String) {
        preferences.edit { putString(KEY_OMV_CATEGORY, category) }
    }

    fun wasNotifiedOmv(taskId: String): Boolean {
        val today = getTodayDateString()
        val dateKey = OMV_NOTIFIED_PREFIX + taskId
        val lastDate = preferences.getString(dateKey, "")
        val notifiedKey = "omv_notified_" + taskId.hashCode()
        val isNotified = preferences.getBoolean(notifiedKey, false)
        return isNotified && lastDate == today
    }

    fun markNotifiedOmv(taskId: String) {
        val today = getTodayDateString()
        val dateKey = OMV_NOTIFIED_PREFIX + taskId
        val notifiedKey = "omv_notified_" + taskId.hashCode()
        preferences.edit {
            putBoolean(notifiedKey, true)
            putString(dateKey, today)
        }
        Log.d(TAG, "Marked OMV task $taskId as notified for today")
    }

    private fun getTodayDateString(): String {
        val calendar = Calendar.getInstance(TimeZone.getDefault())
        return "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.MONTH)}-${calendar.get(Calendar.DAY_OF_MONTH)}"
    }
}
