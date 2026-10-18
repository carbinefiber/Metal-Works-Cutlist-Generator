package com.otakon.notifier.data

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Service for generating and playing audio via VoiceBox.
 * Handles the full workflow: POST /speak → poll /generate/{id}/status → GET /audio/{id} → write + play.
 */
class VoiceBoxService(
    private val context: Context,
    private val preferences: AppPreferences
) {

    companion object {
        private const val TAG = "VoiceBoxService"
        private const val AUDIO_DIR = "voicebox_audio"
    }

    /**
     * Generate and play audio for the given text via VoiceBox.
     * Returns true if playback started successfully, false otherwise.
     */
    suspend fun speak(text: String, onComplete: ((Boolean, String?) -> Unit)? = null): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val vbUrl = preferences.getVoiceBoxUrl()
                Log.d(TAG, "VoiceBox: generating audio — URL=$vbUrl, text=$text")

                val phoneticText = text.replace(Regex("otakon", RegexOption.IGNORE_CASE), "awtu-kon")

                val jsonBody = """{"text":"$phoneticText","profile":"Otakon"}"""
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val body = jsonBody.toRequestBody(mediaType)

                val okHttpClient = OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .build()

                // Step 1: POST /speak
                val request = Request.Builder()
                    .url("$vbUrl/speak")
                    .post(body)
                    .header("User-Agent", "OtakonNotifier/1.0")
                    .build()

                val response = okHttpClient.newCall(request).execute()
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: "unknown"
                    Log.e(TAG, "Speak failed: HTTP ${response.code}, error: $err")
                    response.close()
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke(false, "VoiceBox error: HTTP ${response.code}\nError: $err")
                    }
                    return@withContext false
                }

                val responseText = response.body?.string()
                response.close()

                // Parse generation ID
                val genId = parseGenerationId(responseText!!)
                if (genId.isNullOrEmpty()) {
                    Log.e(TAG, "Failed to parse generation ID from: $responseText")
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke(false, "Failed to parse VoiceBox response")
                    }
                    return@withContext false
                }

                // Step 2: Poll /generate/{genId}/status
                var statusOk = false
                for (i in 1..30) {
                    delay(1000)
                    val statusRequest = Request.Builder()
                        .url("$vbUrl/generate/$genId/status")
                        .get()
                        .build()

                    val statusResponse = okHttpClient.newCall(statusRequest).execute()
                    val statusText = statusResponse.body?.string() ?: "unknown"
                    statusResponse.close()

                    if (statusText.contains("\"status\":\"completed\"") || statusText.contains("\"status\": \"completed\"")) {
                        statusOk = true
                        break
                    }
                    if (statusText.contains("\"status\":\"error\"") || statusText.contains("\"status\": \"error\"")) {
                        Log.e(TAG, "Generation failed: $statusText")
                        withContext(Dispatchers.Main) {
                            onComplete?.invoke(false, "Generation failed")
                        }
                        return@withContext false
                    }
                }

                if (!statusOk) {
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke(false, "VoiceBox generation timed out")
                    }
                    return@withContext false
                }

                // Step 3: GET /audio/{genId}
                val audioRequest = Request.Builder()
                    .url("$vbUrl/audio/$genId")
                    .get()
                    .build()

                val audioResponse = okHttpClient.newCall(audioRequest).execute()
                if (!audioResponse.isSuccessful) {
                    Log.e(TAG, "Audio download failed: HTTP ${audioResponse.code}")
                    audioResponse.close()
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke(false, "Audio download failed")
                    }
                    return@withContext false
                }

                val audioBody = audioResponse.body!!
                val wavBytes = audioBody.bytes()
                audioResponse.close()

                if (wavBytes.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke(false, "Audio file is empty")
                    }
                    return@withContext false
                }

                // Step 4: Write and play
                val audioDir = File(context.filesDir, AUDIO_DIR).apply { mkdirs() }
                val tempFile = File(audioDir, "voicebox_${genId}.wav")
                FileOutputStream(tempFile).use { it.write(wavBytes) }

                // Route audio
                routeAudio()

                // Play with MediaPlayer
                try {
                    val player = MediaPlayer().apply {
                        setDataSource(tempFile.absolutePath)
                        setAudioAttributes(
                            android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        prepare()
                        start()
                    }
                    player.setOnCompletionListener {
                        tempFile.delete()
                        player.release()
                        Log.d(TAG, "VoiceBox audio completed")
                    }
                    player.setOnErrorListener { _, error, extra ->
                        Log.e(TAG, "MediaPlayer error: $error, extra: $extra")
                        tempFile.delete()
                        player.release()
                        false
                    }
                    Log.d(TAG, "Audio playback started")
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke(true, null)
                    }
                    return@withContext true
                } catch (e: Exception) {
                    Log.e(TAG, "Error playing audio", e)
                    tempFile.delete()
                    withContext(Dispatchers.Main) {
                        onComplete?.invoke(false, "Play error: ${e.message}")
                    }
                    return@withContext false
                }

            } catch (e: Exception) {
                Log.e(TAG, "VoiceBox error", e)
                withContext(Dispatchers.Main) {
                    onComplete?.invoke(false, "VoiceBox error: ${e.message}")
                }
                return@withContext false
            }
        }
    }

    /**
     * Play text via fallback TTS.
     */
    fun speakViaTts(text: String, onComplete: ((Boolean, String?) -> Unit)? = null) {
        try {
            val phoneticText = text.replace(Regex("otakon", RegexOption.IGNORE_CASE), "awtu-kon")
            var tts: android.speech.tts.TextToSpeech? = null
            tts = android.speech.tts.TextToSpeech(context) { status ->
                if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                    tts?.speak(phoneticText, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null)
                    tts?.shutdown()
                    Log.d(TAG, "Speaking via TTS: $phoneticText")
                    onComplete?.invoke(true, "Playing via TTS")
                } else {
                    Log.e(TAG, "TTS initialization failed: status=$status")
                    onComplete?.invoke(false, "TTS not ready")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "TTS speak failed", e)
            onComplete?.invoke(false, "TTS error: ${e.message}")
        }
    }

    private fun routeAudio() {
        val source = preferences.getOutputSource()
        val audioManager = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        Log.d(TAG, "Routing audio to: $source")
        when (source) {
            "bluetooth" -> {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    try {
                        val available = audioManager.javaClass
                            .getMethod("isBluetoothScoAvailableFromCallSource")
                            .invoke(audioManager) as Boolean
                        if (available) {
                            audioManager.startBluetoothSco()
                            audioManager.setBluetoothScoOn(true)
                        } else {
                            audioManager.setSpeakerphoneOn(true)
                        }
                    } catch (e: Exception) {
                        audioManager.setSpeakerphoneOn(true)
                    }
                } else {
                    audioManager.setSpeakerphoneOn(true)
                }
            }
            "headset" -> {
                audioManager.setSpeakerphoneOn(false)
                audioManager.setMode(android.media.AudioManager.MODE_IN_CALL)
            }
            "default" -> {
                audioManager.setSpeakerphoneOn(true)
                audioManager.setMode(android.media.AudioManager.MODE_NORMAL)
            }
            else -> {
                audioManager.setSpeakerphoneOn(true)
                audioManager.setMode(android.media.AudioManager.MODE_NORMAL)
            }
        }
    }

    private fun parseGenerationId(response: String): String? {
        val uuidRegex = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        return uuidRegex.find(response)?.value
    }
}
