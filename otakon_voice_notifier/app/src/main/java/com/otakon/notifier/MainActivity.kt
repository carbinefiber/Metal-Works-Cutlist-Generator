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
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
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

import com.otakon.notifier.data.AppPreferences
import com.otakon.notifier.data.NotificationHelperUtils
import com.otakon.notifier.data.Task
import com.otakon.notifier.data.TaskApiRepository
import com.otakon.notifier.service.PollingService

private const val TAG = "OtakonNotifer"
private const val VOICEBOX_URL = "http://100.123.174.17:17493"

class MainActivity : AppCompatActivity() {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentPlayer: MediaPlayer? = null
    private var pollingActive = false
    private var isMuted = false
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var apiRepo: TaskApiRepository
    private lateinit var preferences: AppPreferences

    // UI refs
    private lateinit var statusBadge: TextView
    private lateinit var bluetoothIcon: TextView
    private lateinit var bluetoothStatus: TextView
    private lateinit var btnMute: Button
    private lateinit var tasksContainer: LinearLayout
    private lateinit var tasksEmpty: TextView
    private lateinit var lastCheckText: TextView
    private var tasks: List<Task> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Init data layer
        apiRepo = TaskApiRepository(applicationContext)
        preferences = AppPreferences(applicationContext)

        // Init TTS (fallback only)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                Log.d(TAG, "TTS engine initialized successfully")
            } else {
                Log.e(TAG, "TTS engine initialization failed")
            }
        }

        // Bind UI
        statusBadge = findViewById(R.id.statusBadge)
        bluetoothIcon = findViewById(R.id.bluetoothIcon)
        bluetoothStatus = findViewById(R.id.bluetoothStatus)
        btnMute = findViewById(R.id.btnMute)
        tasksContainer = findViewById(R.id.tasksContainer)
        tasksEmpty = findViewById(R.id.tasksEmpty)
        lastCheckText = findViewById(R.id.lastCheckText)

        // Mute toggle
        isMuted = preferences.isMuted()
        updateMuteUI()
        btnMute.setOnClickListener {
            isMuted = !isMuted
            preferences.setMuted(isMuted)
            updateMuteUI()
            Toast.makeText(this, if (isMuted) "Muted" else "Unmuted", Toast.LENGTH_SHORT).show()
        }

        // VoiceBox test
        findViewById<Button>(R.id.btnTestVoicebox)?.setOnClickListener {
            playVoiceBox("This is a test of Otakon VoiceBox voice")
        }

        // Speak last notification (uses TTS fallback)
        findViewById<Button>(R.id.btnSpeakLast)?.setOnClickListener {
            speakViaTts("Here are your current tasks")
        }

        // Refresh tasks
        findViewById<Button>(R.id.btnRefresh)?.setOnClickListener {
            fetchTasks()
        }

        // Clear history
        findViewById<Button>(R.id.btnClearHistory)?.setOnClickListener {
            preferences.clearNotificationHistory()
            Toast.makeText(this, "History cleared", Toast.LENGTH_SHORT).show()
        }

        // Check Bluetooth
        updateBluetoothUI()

        // Load tasks
        fetchTasks()
    }

    // ─── Task Fetching ──────────────────────────────────────────────
    private fun fetchTasks() {
        Thread {
            try {
                val newTasks = runBlocking(Dispatchers.IO) {
                    apiRepo.fetchPendingTasks()
                }
                tasks = newTasks
                handler.post {
                    if (newTasks.isEmpty()) {
                        tasksEmpty.visibility = View.VISIBLE
                        val childCount = tasksContainer.childCount
                        var i = childCount - 1
                        while (i >= 0) {
                            val v = tasksContainer.getChildAt(i)
                            if (v !== tasksEmpty) tasksContainer.removeView(v)
                            i--
                        }
                    } else {
                        tasksEmpty.visibility = View.GONE
                        val childCount = tasksContainer.childCount
                        var i = childCount - 1
                        while (i >= 0) {
                            val v = tasksContainer.getChildAt(i)
                            if (v !== tasksEmpty) tasksContainer.removeView(v)
                            i--
                        }
                        for (task in newTasks) {
                            addTaskView(task)
                        }
                    }
                    lastCheckText.text = "Last check: ${getCurrentTime()}"
                    Log.d(TAG, "Fetched ${newTasks.size} pending tasks")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch tasks", e)
            }
        }.start()
    }

    private fun addTaskView(task: Task) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 10, 12, 10)
            setBackgroundResource(android.R.drawable.dialog_frame)
            setBackgroundColor(0xFF28283E.toInt())
            setPadding(12, 10, 12, 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_height) / 4
            }
        }

        val title = TextView(this).apply {
            text = task.title
            setTextColor(0xFFCDD6F4.toInt())
            textSize = 14f
            setPadding(0, 0, 0, 4)
        }
        row.addView(title)

        if (!task.description.isNullOrEmpty()) {
            val desc = TextView(this).apply {
                text = task.description
                setTextColor(0xFF6C7086.toInt())
                textSize = 12f
                setPadding(0, 0, 0, 8)
            }
            row.addView(desc)
        }

        val speakBtn = Button(this).apply {
            text = "🔊 Speak"
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF454B5E.toInt())
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 6, 0, 0)
            }
        }
        speakBtn.setOnClickListener {
            playVoiceBox("Reminder: ${task.title}. ${task.description ?: ""}")
        }
        row.addView(speakBtn)

        tasksContainer.addView(row)
    }

    // ─── VoiceBox Integration ───────────────────────────────────────
    private fun playVoiceBox(text: String) {
        if (!isNetworkAvailable()) {
            Toast.makeText(this, "No network available", Toast.LENGTH_LONG).show()
            return
        }

        Log.d(TAG, "playVoiceBox: generating audio via VoiceBox API")
        Toast.makeText(this, "Generating audio...", Toast.LENGTH_SHORT).show()

        Thread {
            try {
                // Step 1: POST /speak
                val speakUrl = URL("$VOICEBOX_URL/speak")
                val conn = speakUrl.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")

                val json = """{"text":"$text","profile":"Otakon"}""".trimIndent()
                conn.outputStream?.write(json.toByteArray(Charsets.UTF_8))

                val responseCode = conn.responseCode
                if (responseCode != 200) {
                    val errStream = conn.errorStream
                    val err = if (errStream != null) errStream.bufferedReader().readText() else "unknown"
                    conn.disconnect()
                    Log.e(TAG, "Speak failed: HTTP $responseCode, error: $err")
                    handler.post {
                        Toast.makeText(this, "VoiceBox error: HTTP $responseCode", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                val response = conn.inputStream.bufferedReader().readText()
                conn.disconnect()
                Log.d(TAG, "Speak response: $response")

                // Parse the generation ID
                val genId = parseGenerationId(response)
                if (genId.isNullOrEmpty()) {
                    Log.e(TAG, "Failed to parse generation ID from: $response")
                    handler.post {
                        Toast.makeText(this, "Failed to parse response", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                Log.d(TAG, "Generation ID: $genId")

                // Step 2: Poll /generate/{id}/status
                var statusOk = false
                for (i in 1..30) {
                    Thread.sleep(1000)

                    val statusUrl = URL("$VOICEBOX_URL/generate/$genId/status")
                    val statusConn = statusUrl.openConnection() as HttpURLConnection
                    statusConn.requestMethod = "GET"

                    val statusResponseCode = statusConn.responseCode
                    val statusText = if (statusResponseCode == 200) {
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
                        handler.post {
                            Toast.makeText(this, "Generation failed", Toast.LENGTH_LONG).show()
                        }
                        return@Thread
                    }
                }

                if (!statusOk) {
                    handler.post {
                        Toast.makeText(this, "VoiceBox generation timed out", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                // Step 3: GET /audio/{id}
                val audioUrl = URL("$VOICEBOX_URL/audio/$genId")
                val audioConn = audioUrl.openConnection() as HttpURLConnection
                audioConn.requestMethod = "GET"

                if (audioConn.responseCode != 200) {
                    val err = audioConn.errorStream?.bufferedReader()?.readText() ?: "unknown"
                    audioConn.disconnect()
                    Log.e(TAG, "Audio download failed: HTTP ${audioConn.responseCode}, error: $err")
                    handler.post {
                        Toast.makeText(this, "Audio download failed", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                val wavBytes = audioConn.inputStream.readBytes()
                audioConn.disconnect()
                Log.d(TAG, "Downloaded ${wavBytes.size} bytes of audio")

                if (wavBytes.isEmpty()) {
                    handler.post {
                        Toast.makeText(this, "Audio file is empty", Toast.LENGTH_SHORT).show()
                    }
                    return@Thread
                }

                // Step 4: Write and play
                val tempFile = File(filesDir, "voicebox_audio_${genId}.wav")
                FileOutputStream(tempFile).use { it.write(wavBytes) }
                Log.d(TAG, "Wrote audio to: ${tempFile.absolutePath} (${tempFile.length()} bytes)")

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
                        handler.post {
                            Toast.makeText(this, "VoiceBox audio played!", Toast.LENGTH_SHORT).show()
                        }
                    }
                    currentPlayer?.setOnErrorListener { _, error, extra ->
                        Log.e(TAG, "MediaPlayer error: $error, extra: $extra")
                        tempFile.delete()
                        handler.post {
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
                    handler.post {
                        Toast.makeText(this, "Play error: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }

            } catch (e: Exception) {
                Log.e(TAG, "VoiceBox error", e)
                handler.post {
                    Toast.makeText(this, "VoiceBox error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun parseGenerationId(response: String): String? {
        val uuidRegex = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        return uuidRegex.find(response)?.value
    }

    // ─── TTS Fallback ──────────────────────────────────────────────
    private fun speakViaTts(text: String) {
        if (tts != null && ttsReady) {
            tts!!.speak(text, TextToSpeech.QUEUE_FLUSH, null)
            Log.d(TAG, "Speaking via TTS: $text")
            Toast.makeText(this, "Playing via default TTS", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "TTS not ready yet", Toast.LENGTH_SHORT).show()
        }
    }

    // ─── Bluetooth UI ──────────────────────────────────────────────
    private fun updateBluetoothUI() {
        try {
            val bt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                audioManager.isBluetoothScoAvailableOffCall || audioManager.isBluetoothA2dpOn
            } else {
                val btAdapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
                btAdapter != null && btAdapter.isEnabled
            }
            if (bt) {
                bluetoothIcon.text = "🔵"
                bluetoothStatus.text = "Bluetooth: Connected"
            } else {
                bluetoothIcon.text = "⚪"
                bluetoothStatus.text = "Bluetooth: Not connected"
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check Bluetooth", e)
            bluetoothIcon.text = "❓"
            bluetoothStatus.text = "Bluetooth: Unknown"
        }
    }

    // ─── Mute UI ───────────────────────────────────────────────────
    private fun updateMuteUI() {
        if (isMuted) {
            btnMute.text = "🔇 MUTED"
            btnMute.setBackgroundColor(0xFFD20F39.toInt())
        } else {
            btnMute.text = "🔊 UNMUTED"
            btnMute.setBackgroundColor(0xFF40A02B.toInt())
        }
    }

    // ─── Network Check ─────────────────────────────────────────────
    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork
        val capabilities = connectivityManager.getNetworkCapabilities(network)
        return capabilities != null && (
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        )
    }

    // ─── Lifecycle ─────────────────────────────────────────────────
    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume called")

        // Start PollingService
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(
                    this,
                    Intent(this, PollingService::class.java)
                )
            } else {
                startService(Intent(this, PollingService::class.java))
            }
            pollingActive = true
            statusBadge.text = "🟢 Running"
            statusBadge.setTextColor(0xFFA6E3A1.toInt())
            Log.d(TAG, "PollingService started")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start PollingService", e)
        }

        // Refresh UI state
        updateBluetoothUI()
        isMuted = preferences.isMuted()
        updateMuteUI()
    }

    override fun onDestroy() {
        super.onDestroy()
        tts?.shutdown()
        currentPlayer?.stop()
        currentPlayer?.release()
        handler.removeCallbacksAndMessages(null)
        Log.d(TAG, "MainActivity destroyed")
    }

    private fun getCurrentTime(): String {
        val sdf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        return sdf.format(java.util.Date())
    }
}
