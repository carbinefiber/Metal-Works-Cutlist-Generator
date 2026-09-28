package com.otakon.notifier.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.util.Log
import com.otakon.notifier.R

/**
 * Lightweight audio player for playing notification sounds.
 * Uses SoundPool for quick sounds.
 */
class AudioPlayer(private val context: Context) {

    companion object {
        private const val TAG = "AudioPlayer"
    }

    private var soundPool: SoundPool? = null
    private var audioFocusRequest: android.media.AudioFocusRequest? = null

    /**
     * Initialize the sound pool.
     */
    fun initialize() {
        soundPool = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val builder = SoundPool.Builder().apply {
                setMaxStreams(5)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            }
            builder.build()
        } else {
            @Suppress("DEPRECATION")
            SoundPool(5, AudioManager.STREAM_NOTIFICATION, 0)
        }
        Log.d(TAG, "SoundPool initialized")
    }

    /**
     * Request audio focus for playing.
     */
    private fun requestAudioFocus(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioFocusRequest = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).apply {
                setOnAudioFocusChangeListener { _ -> }
            }.build()
            val result = audioManager.requestAudioFocus(audioFocusRequest!!)
            return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val result = audioManager.requestAudioFocus(
                null,
                android.media.AudioManager.STREAM_NOTIFICATION,
                AudioManager.AUDIOFOCUS_GAIN
            )
            return result == AudioManager.AUDIOFOCUS_GAIN
        }
    }

    /**
     * Release audio focus.
     */
    private fun abandonAudioFocus() {
        if (audioFocusRequest != null) {
            try {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.abandonAudioFocusRequest(audioFocusRequest!!)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to abandon audio focus", e)
            }
        }
    }

    /**
     * Play a notification sound.
     */
    fun playNotificationSound() {
        try {
            if (requestAudioFocus()) {
                soundPool?.play(1, 1f, 1f, 0, 0, 1f)
                abandonAudioFocus()
                Log.d(TAG, "Played notification sound")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play sound: ${e.message}", e)
        }
    }

    /**
     * Release all resources.
     */
    fun release() {
        soundPool?.release()
        soundPool = null
        abandonAudioFocus()
        Log.d(TAG, "AudioPlayer released")
    }
}
