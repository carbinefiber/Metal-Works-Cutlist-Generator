package com.otakon.notifier

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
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
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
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

class MainActivity : AppCompatActivity() {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentPlayer: MediaPlayer? = null
    private var pollingActive = false
    private var isMuted = false
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var apiRepo: TaskApiRepository
    private lateinit var preferences: AppPreferences
    private lateinit var audioManager: AudioManager

    // UI refs
    private lateinit var statusBadge: TextView
    private lateinit var bluetoothIcon: TextView
    private lateinit var bluetoothStatus: TextView
    private lateinit var btnMute: Button
    private lateinit var tasksContainer: LinearLayout
    private lateinit var tasksEmpty: TextView
    private lateinit var lastCheckText: TextView
    private lateinit var btnSettings: Button
    private var tasks: List<Task> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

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
        btnSettings = findViewById(R.id.btnSettings)

        // Mute toggle
        isMuted = preferences.isMuted()
        updateMuteUI()
        btnMute.setOnClickListener {
            isMuted = !isMuted
            preferences.setMuted(isMuted)
            updateMuteUI()
            Toast.makeText(this, if (isMuted) "Muted" else "Unmuted", Toast.LENGTH_SHORT).show()
        }

        // VoiceBox test — uses phonetic pronunciation
        findViewById<Button>(R.id.btnTestVoicebox)?.setOnClickListener {
            playVoiceBox("This is a test of the Otakon voice")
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

        // Settings button
        btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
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
            // Phonetically spell "Otakon" as "awtu-kon"
            val speechText = "Reminder: ${task.title}. ${task.description ?: ""}"
                    .replace(Regex("otakon", RegexOption.IGNORE_CASE), "awtu-kon")
            playVoiceBox(speechText)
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

        // Phonetically spell "Otakon" as "awtu-kon" in the speech text
        val phoneticText = text.replace(Regex("otakon", RegexOption.IGNORE_CASE), "awtu-kon")

        Log.d(TAG, "playVoiceBox: generating audio via VoiceBox API — \"$phoneticText\"")
        Toast.makeText(this, "Generating audio...", Toast.LENGTH_SHORT).show()

        Thread {
            try {
                // Get URL from preferences (not hardcoded)
                val vbUrl = preferences.getVoiceBoxUrl()
                Log.d(TAG, "Using VoiceBox URL: $vbUrl")

                // Create OkHttp client with timeouts
                val okHttpClient = OkHttpClient.Builder()
                    .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .build()

                val profile = when (preferences.getOutputSource()) {
                    "bluetooth" -> "Otakon-BT"
                    "headset" -> "Otakon-Headset"
                    "default" -> "Otakon-Default"
                    else -> "Otakon"
                }

                val jsonBody = """{"text":"$phoneticText","profile":"$profile"}"""
                Log.d(TAG, "Sending request to: $vbUrl/speak with JSON: $jsonBody")
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val body = jsonBody.toRequestBody(mediaType)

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
                    handler.post {
                        Toast.makeText(this@MainActivity, "VoiceBox error: HTTP ${response.code}\nURL: $vbUrl/speak\nError: $err", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                val responseText = response.body?.string()
                Log.d(TAG, "Speak response: $responseText")
                response.close()

                // Parse the generation ID
                val genId = parseGenerationId(responseText!!)
                if (genId.isNullOrEmpty()) {
                    Log.e(TAG, "Failed to parse generation ID from: $responseText")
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

                    val statusRequest = Request.Builder()
                        .url("$vbUrl/generate/$genId/status")
                        .get()
                        .build()

                    val statusResponse = okHttpClient.newCall(statusRequest).execute()
                    val statusText = statusResponse.body?.string() ?: "unknown"
                    statusResponse.close()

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
                val audioRequest = Request.Builder()
                    .url("$vbUrl/audio/$genId")
                    .get()
                    .build()

                val audioResponse = okHttpClient.newCall(audioRequest).execute()
                if (!audioResponse.isSuccessful) {
                    val err = audioResponse.body?.string() ?: "unknown"
                    Log.e(TAG, "Audio download failed: HTTP ${audioResponse.code}, error: $err")
                    audioResponse.close()
                    handler.post {
                        Toast.makeText(this, "Audio download failed", Toast.LENGTH_LONG).show()
                    }
                    return@Thread
                }

                val audioBody = audioResponse.body!!
                val wavBytes = audioBody.bytes()
                audioResponse.close()
                Log.d(TAG, "Downloaded ${wavBytes.size} bytes of audio")

                if (wavBytes.isEmpty()) {
                    handler.post {
                        Toast.makeText(this, "Audio file is empty", Toast.LENGTH_SHORT).show()
                    }
                    return@Thread
                }

                // Step 4: Write and play with correct audio routing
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

                    // Route audio based on output source preference
                    routeAudioBySource()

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

    /**
     * Route audio output based on user preference.
     * Works on Android 8+ for speaker/Bluetooth/headset routing.
     */
    private fun routeAudioBySource() {
        val source = preferences.getOutputSource()
        Log.d(TAG, "Routing audio to: $source")

        when (source) {
            "bluetooth" -> {
                // Request Bluetooth SCO
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        val available = audioManager::class.java.getMethod("isBluetoothScoAvailableFromCallSource").invoke(audioManager) as Boolean
                        if (available) {
                            audioManager.startBluetoothSco()
                            audioManager.setBluetoothScoOn(true)
                            Log.d(TAG, "Started Bluetooth SCO audio")
                        } else {
                            Log.w(TAG, "Bluetooth SCO not available, falling back to speaker")
                            audioManager.setSpeakerphoneOn(true)
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to check Bluetooth SCO availability", e)
                        audioManager.setSpeakerphoneOn(true)
                    }
                } else {
                    audioManager.setSpeakerphoneOn(true)
                }
            }
            "headset" -> {
                // Route to wired headset or Bluetooth headset
                audioManager.setSpeakerphoneOn(false)
                audioManager.setMode(AudioManager.MODE_IN_CALL)
                Log.d(TAG, "Routed to headset")
            }
            "default" -> {
                audioManager.setSpeakerphoneOn(true)
                audioManager.setMode(AudioManager.MODE_NORMAL)
                Log.d(TAG, "Routed to default (speakerphone)")
            }
            else -> {
                // Speaker (default)
                audioManager.setSpeakerphoneOn(true)
                audioManager.setMode(AudioManager.MODE_NORMAL)
                Log.d(TAG, "Routed to speaker")
            }
        }
    }

    private fun parseGenerationId(response: String): String? {
        val uuidRegex = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        return uuidRegex.find(response)?.value
    }

    // ─── TTS Fallback ──────────────────────────────────────────────
    private fun speakViaTts(text: String) {
        if (tts != null && ttsReady) {
            // Phonetically spell Otakon
            val phoneticText = text.replace(Regex("otakon", RegexOption.IGNORE_CASE), "awtu-kon")
            tts!!.speak(phoneticText, TextToSpeech.QUEUE_FLUSH, null)
            Log.d(TAG, "Speaking via TTS: $phoneticText")
            Toast.makeText(this, "Playing via default TTS", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "TTS not ready yet", Toast.LENGTH_SHORT).show()
        }
    }

    // ─── Bluetooth UI ──────────────────────────────────────────────
    private fun updateBluetoothUI() {
        try {
            val bt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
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
