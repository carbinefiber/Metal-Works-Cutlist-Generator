package com.otakon.notifier

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.Log
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

import com.otakon.notifier.data.NotificationHelperUtils

private const val TAG = "OtakonNotifer"
private const val VOICEBOX_URL = "http://100.123.174.17:17493"
private var currentPlayer: MediaPlayer? = null

class MainActivity : AppCompatActivity() {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize TTS (fallback only)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                Log.d(TAG, "TTS engine initialized successfully")
            } else {
                Log.e(TAG, "TTS engine initialization failed")
            }
        }

        // Set up buttons
        val btnTestNotification = findViewById<Button>(R.id.btnTest)
        val btnTestTts = findViewById<Button>(R.id.btnTts)

        btnTestNotification?.text = "TEST NOTIFICATION"
        btnTestTts?.text = "TEST OTAKON VOICE"

        btnTestNotification?.setOnClickListener {
            showNotification("Test", "This is a test notification")
        }

        btnTestTts?.setOnClickListener {
            // Test VoiceBox Otakon voice via API
            playVoiceBox("This is a test of Otakon VoiceBox voice")
        }
    }

    private fun speak(text: String) {
        if (tts != null && ttsReady) {
            tts!!.speak(text, TextToSpeech.QUEUE_FLUSH, null)
            Log.d(TAG, "Speaking via TTS: $text")
        } else {
            Handler(Looper.getMainLooper()).postDelayed({
                speak(text)
            }, 1000)
        }
    }

    /**
     * Play text-to-speech audio via the local VoiceBox API.
     * 1. POST /speak to get a generation ID
     * 2. Poll /generate/{id}/status until completed
     * 3. GET /audio/{id} to download WAV
     * 4. Play via MediaPlayer
     */
    private fun playVoiceBox(text: String) {
        if (!isNetworkAvailable()) {
            Toast.makeText(this, "No network available", Toast.LENGTH_LONG).show()
            return
        }

        Log.d(TAG, "playVoiceBox: generating audio via VoiceBox API")
        Toast.makeText(this, "Generating audio...", Toast.LENGTH_SHORT).show()

        // Run in a background thread to avoid blocking the UI
        Thread {
            try {
                // Step 1: POST /speak
                val speakUrl = URL("$VOICEBOX_URL/speak")
                val conn = speakUrl.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")

                val json = """
                    {"text":"$text","profile":"Otakon"}
                """.trimIndent()
                conn.outputStream?.write(json.toByteArray(Charsets.UTF_8))

                val responseCode = conn.responseCode
                if (responseCode != 200) {
                    val errStream = conn.errorStream
                    val err = if (errStream != null) errStream.bufferedReader().readText() else "unknown"
                    conn.disconnect()
                    Log.e(TAG, "Speak failed: HTTP $responseCode, error: $err")
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(this, "VoiceBox speak failed: $err", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                val response = conn.inputStream.bufferedReader().readText()
                conn.disconnect()
                Log.d(TAG, "Speak response: $response")

                // Parse the generation ID from the response
                val genId = parseGenerationId(response)
                if (genId.isNullOrEmpty()) {
                    Log.e(TAG, "Failed to parse generation ID from: $response")
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(this, "Failed to parse generation ID", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                Log.d(TAG, "Generation ID: $genId")

                // Step 2: Poll /generate/{id}/status until completed
                var statusOk = false
                var statusText = ""
                for (i in 1..30) {
                    Thread.sleep(1000) // wait 1s between polls

                    val statusUrl = URL("$VOICEBOX_URL/generate/$genId/status")
                    val statusConn = statusUrl.openConnection() as HttpURLConnection
                    statusConn.requestMethod = "GET"

                    val statusResponseCode = statusConn.responseCode
                    statusText = if (statusResponseCode == 200) {
                        statusConn.inputStream.bufferedReader().readText()
                    } else {
                        statusConn.errorStream?.bufferedReader()?.readText() ?: "unknown"
                    }
                    statusConn.disconnect()

                    Log.d(TAG, "Status poll #$i: $statusText")

                    if (statusText.contains("\"status\":\"completed\"") || statusText.contains("\"status\": \"completed\"")) {
                        statusOk = true
                        break
                    }
                    if (statusText.contains("\"status\":\"error\"") || statusText.contains("\"status\": \"error\"")) {
                        Log.e(TAG, "Generation failed: $statusText")
                        break
                    }
                }

                if (!statusOk) {
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(this, "VoiceBox generation timed out", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                // Step 3: GET /audio/{id} to download WAV
                val audioUrl = URL("$VOICEBOX_URL/audio/$genId")
                val audioConn = audioUrl.openConnection() as HttpURLConnection
                audioConn.requestMethod = "GET"

                if (audioConn.responseCode != 200) {
                    val err = audioConn.errorStream?.bufferedReader()?.readText() ?: "unknown"
                    audioConn.disconnect()
                    Log.e(TAG, "Audio download failed: HTTP ${audioConn.responseCode}, error: $err")
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(this, "Audio download failed: $err", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                val wavBytes = audioConn.inputStream.readBytes()
                audioConn.disconnect()
                Log.d(TAG, "Downloaded ${wavBytes.size} bytes of audio")

                if (wavBytes.isEmpty()) {
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(this, "Audio file is empty", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                // Step 4: Write to temp file and play
                val tempFile = File(filesDir, "voicebox_audio_${genId}.wav")
                FileOutputStream(tempFile).use { it.write(wavBytes) }
                Log.d(TAG, "Wrote audio to: ${tempFile.absolutePath} (${tempFile.length()} bytes)")

                // Play the audio
                try {
                    currentPlayer?.stop()
                    currentPlayer?.release()
                    currentPlayer = MediaPlayer()
                    currentPlayer?.setDataSource(tempFile.absolutePath)
                    currentPlayer?.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    currentPlayer?.setOnCompletionListener {
                        Log.d(TAG, "Audio playback completed")
                        tempFile.delete()
                        Handler(Looper.getMainLooper()).post {
                            Toast.makeText(this, "VoiceBox audio played!", Toast.LENGTH_SHORT).show()
                        }
                    }
                    currentPlayer?.setOnErrorListener { mp, error, extra ->
                        Log.e(TAG, "MediaPlayer error: $error, extra: $extra")
                        tempFile.delete()
                        Handler(Looper.getMainLooper()).post {
                            Toast.makeText(this, "Playback error: $error", Toast.LENGTH_LONG).show()
                        }
                        false
                    }
                    currentPlayer?.prepare()
                    currentPlayer?.start()
                    Log.d(TAG, "Audio playback started")
                } catch (e: Exception) {
                    Log.e(TAG, "Error playing audio", e)
                    tempFile.delete()
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(this, "Play error: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }

            } catch (e: Exception) {
                Log.e(TAG, "VoiceBox error", e)
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(this, "VoiceBox error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun parseGenerationId(response: String): String? {
        // Try to find the UUID in the response
        val uuidRegex = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        return uuidRegex.find(response)?.value
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork
        val capabilities = connectivityManager.getNetworkCapabilities(network)
        return capabilities != null && (
            capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
        )
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume called")

        // Start PollingService
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, Intent(this, com.otakon.notifier.service.PollingService::class.java))
            } else {
                startService(Intent(this, com.otakon.notifier.service.PollingService::class.java))
            }
            Log.d(TAG, "PollingService started")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start PollingService", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        tts?.shutdown()
        currentPlayer?.stop()
        currentPlayer?.release()
        Log.d(TAG, "MainActivity destroyed")
    }

    private fun showNotification(title: String, content: String) {
        try {
            NotificationHelperUtils.showBriefTaskNotification(this, title)
            Log.d(TAG, "Notification shown: $title")
            Toast.makeText(this, "Notification shown!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show notification", e)
            Toast.makeText(this, "Notification failed", Toast.LENGTH_SHORT).show()
        }
    }
}
