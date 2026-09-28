package com.otakon.notifier.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class TtsService(val context: Context) {

    interface OnTtsReadyListener {
        fun onTtsReady()
    }

    interface OnUtteranceDoneListener {
        fun onUtteranceDone()
    }

    private var onTtsReadyListener: OnTtsReadyListener? = null
    private var onUtteranceDoneListener: OnUtteranceDoneListener? = null

    private var tts: TextToSpeech? = null

    fun initTts() {
        if (tts != null) return
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setLanguage(Locale.US)
                onTtsReadyListener?.onTtsReady()
            } else {
                Log.e(TAG, "Failed to initialize TTS: status=$status")
            }
        }
    }

    fun addOnTtsReadyListener(listener: OnTtsReadyListener) {
        this.onTtsReadyListener = listener
    }

    fun addOnUtteranceDoneListener(listener: OnUtteranceDoneListener) {
        this.onUtteranceDoneListener = listener
    }

    fun isBluetoothAvailable(): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            if (audioManager.isBluetoothA2dpOn) return true
            if (audioManager.isBluetoothScoOn) return true
        }
        return false
    }

    fun speak(text: String, priority: Int = 2) {
        try {
            if (tts == null) initTts()
            if (tts == null) return

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .build()
            tts?.setAudioAttributes(audioAttributes)

            if (priority >= 2) {
                tts?.stop()
            }

            val params = HashMap<String, String>().apply {
                put(TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_MUSIC.toString())
            }

            if (priority == 3) {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params)
            } else {
                tts?.speak(text, TextToSpeech.QUEUE_ADD, params)
            }

            Log.d(TAG, "Speaking: '$text' (priority=$priority)")
        } catch (e: Exception) {
            Log.e(TAG, "TTS speak failed", e)
        }
    }

    fun cancel() {
        tts?.stop()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }

    companion object {
        private const val TAG = "TtsService"
    }
}
