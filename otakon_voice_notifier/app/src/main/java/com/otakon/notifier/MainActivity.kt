package com.otakon.notifier

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.otakon.notifier.data.*
import com.otakon.notifier.service.PollingService
import com.otakon.notifier.service.PollingWorker
import com.otakon.notifier.viewmodel.MainViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

private const val TAG = "OtakonNotifier"

// Debug log file
private var debugLogFile: File? = null

fun initDebugLog(context: Context): File? {
    try {
        val dir = context.filesDir
        val log = File(dir, "debug_log.txt")
        log.writeText("=== DEBUG LOG START ===\n")
        return log
    } catch (e: Exception) {
        return null
    }
}

fun writeDebugLog(msg: String) {
    try {
        if (debugLogFile == null) return
        val line = "${SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())}: $msg\n"
        debugLogFile!!.appendText(line)
        Log.d(TAG, "DEBUG: $msg")
    } catch (e: Exception) {
    }
}

class MainActivity : AppCompatActivity() {

    private var currentPlayer: MediaPlayer? = null
    private var isMuted = false
    private val handler = Handler(Looper.getMainLooper())

    private var viewModel: MainViewModel? = null
    private var preferences: AppPreferences? = null
    private var audioManager: AudioManager? = null

    // UI refs
    private lateinit var statusBadge: TextView
    private lateinit var bluetoothIcon: TextView
    private lateinit var bluetoothStatus: TextView
    private lateinit var btnMute: Button
    private lateinit var tasksContainer: LinearLayout
    private lateinit var tasksEmpty: TextView
    private lateinit var lastCheckText: TextView
    private lateinit var btnSettings: Button
    private lateinit var btnTestVoice: Button
    private lateinit var btnPoll: Button
    private lateinit var btnSyncNow: Button

    // Countdown management
    private val countdownViews = mutableMapOf<Long, TextView>()
    private val countdownRunnables = mutableMapOf<Long, Runnable>()

    private var pollingService: PollingService? = null

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: android.content.ComponentName?, service: android.os.IBinder?) {
            pollingService = (service as PollingService.LocalBinder).getService()
            updateStatusBadge("🟢 Running")
            Log.d(TAG, "PollingService connected")
        }
        override fun onServiceDisconnected(name: android.content.ComponentName?) {
            pollingService = null
            updateStatusBadge("⚫ Stopped")
            Log.d(TAG, "PollingService disconnected")
        }
    }

    private fun updateStatusBadge(text: String) {
        try {
            statusBadge.text = text
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update status badge", e)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Initialize debug log file FIRST
        debugLogFile = initDebugLog(this)
        writeDebugLog("onCreate started")
        
        setContentView(R.layout.activity_main)
        writeDebugLog("setContentView done")

        // ── Initialize dependencies ──
        try {
            preferences = AppPreferences(this)
            Log.d(TAG, "Preferences loaded")
        } catch (e: Exception) {
            Log.e(TAG, "Preferences failed", e)
        }

        try {
            try {
                viewModel = MainViewModel(this)
                Log.d(TAG, "ViewModel created successfully")
            } catch (e: RuntimeException) {
                Log.e(TAG, "ViewModel RuntimeException: ${e.message}", e)
            } catch (e: Error) {
                Log.e(TAG, "ViewModel Error: ${e.javaClass.name}", e)
            } catch (e: Exception) {
                Log.e(TAG, "ViewModel Exception: ${e.javaClass.name}: ${e.message}", e)
            }
        } catch (e: Exception) {
            Log.e(TAG, "ViewModel block failed", e)
        }

        try {
            audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            Log.d(TAG, "AudioManager ready")
        } catch (e: Exception) {
            Log.e(TAG, "AudioManager failed", e)
        }

        try {
            bindUI()
            Log.d(TAG, "UI bound")
        } catch (e: Exception) {
            Log.e(TAG, "UI bind failed", e)
        }

        try {
            setupListeners()
            Log.d(TAG, "Listeners set")
        } catch (e: Exception) {
            Log.e(TAG, "Setup listeners failed", e)
        }

        try {
            isMuted = preferences?.isMuted() ?: false
            preferences?.setMuted(isMuted)
            updateMuteUI()
            updateBluetoothUI()
            Log.d(TAG, "State restored")
        } catch (e: Exception) {
            Log.e(TAG, "State restore failed", e)
        }

        try {
            if (viewModel !== null) {
                fetchTasks()
            }
            Log.d(TAG, "Task polling started")
        } catch (e: Exception) {
            Log.e(TAG, "Task polling failed", e)
        }

        try {
            // Bind to PollingService to track running state
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                bindService(Intent(this, PollingService::class.java), serviceConnection, Context.BIND_AUTO_CREATE)
                Log.d(TAG, "Bound to PollingService")
            } else {
                startService(Intent(this, PollingService::class.java))
                Log.d(TAG, "Started PollingService (pre-O)")
                handler.postDelayed({ updateStatusBadge("🟢 Running") }, 2000)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Service bind failed", e)
        }
    }

    private fun bindUI() {
        statusBadge = findViewById(R.id.statusBadge)
        bluetoothIcon = findViewById(R.id.bluetoothIcon)
        bluetoothStatus = findViewById(R.id.bluetoothStatus)
        btnMute = findViewById(R.id.btnMute)
        tasksContainer = findViewById(R.id.tasksContainer)
        tasksEmpty = findViewById(R.id.tasksEmpty)
        lastCheckText = findViewById(R.id.lastCheckText)
        btnSettings = findViewById(R.id.btnSettings)
        btnTestVoice = findViewById(R.id.btnTestVoicebox)
        btnPoll = findViewById(R.id.btnPoll)
        btnSyncNow = findViewById(R.id.btnSyncNow)
        Log.d(TAG, "UI refs bound")
    }

    private fun setupListeners() {
        btnMute.setOnClickListener {
            isMuted = !isMuted
            preferences?.setMuted(isMuted)
            updateMuteUI()
            Log.d(TAG, "Mute toggled: $isMuted")
        }

        btnSettings.setOnClickListener {
            val intent = Intent(this, SettingsActivity::class.java)
            startActivity(intent)
        }

        btnTestVoice.setOnClickListener {
            Log.d(TAG, "Test voice button pressed")
            viewModel?.playVoiceBox("Otakon voice test") { success, msg ->
                handler.post {
                    Log.d(TAG, "Voice test result: success=$success msg=$msg")
                    Toast.makeText(this, "Voice: $msg", Toast.LENGTH_LONG).show()
                }
            }
        }

        btnPoll.setOnClickListener {
            Log.d(TAG, "Poll button pressed")
            PollingWorker.triggerPoll(this)
            btnPoll.text = "⏳ Polling..."
            btnPoll.isEnabled = false
            handler.postDelayed({
                btnPoll.text = "🔔 Poll"
                btnPoll.isEnabled = true
            }, 3000)
            Toast.makeText(this, "Poll triggered", Toast.LENGTH_SHORT).show()
        }

        btnSyncNow.setOnClickListener {
            Log.d(TAG, "Sync button pressed")
            viewModel?.syncNow()
            Toast.makeText(this, "Syncing tasks...", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, Intent(this, PollingService::class.java))
            } else {
                startService(Intent(this, PollingService::class.java))
            }
            Log.d(TAG, "PollingService started")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start PollingService", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Cancel all countdowns
        for (entry in countdownRunnables.entries) {
            handler.removeCallbacks(entry.value)
        }
        countdownViews.clear()
        countdownRunnables.clear()
        
        currentPlayer?.stop()
        currentPlayer?.release()
        handler.removeCallbacksAndMessages(null)
        try { unbindService(serviceConnection) } catch (e: Exception) {}
        pollingService = null
        Log.d(TAG, "MainActivity destroyed, service unbound")
    }

    private fun fetchTasks() {
        val vm = viewModel
        if (vm == null) {
            Log.d(TAG, "fetchTasks: ViewModel not available, skipping")
            tasksEmpty.visibility = View.VISIBLE
            clearTaskRows()
            lastCheckText.text = "Room DB unavailable"
            return
        }
        lifecycleScope.launch {
            try {
                vm.pendingTasks.collect { newTasks ->
                    Log.d(TAG, "Tasks collected: ${newTasks.size} items")
                    if (newTasks.isEmpty()) {
                        tasksEmpty.visibility = View.VISIBLE
                        clearTaskRows()
                    } else {
                        tasksEmpty.visibility = View.GONE
                        clearTaskRows()
                        for (task in newTasks) {
                            addTaskView(task)
                        }
                    }
                    lastCheckText.text = "Last check: ${getCurrentTime()}"
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch tasks", e)
            }
        }
    }

    private fun clearTaskRows() {
        if (!::tasksContainer.isInitialized) {
            Log.d(TAG, "clearTaskRows: tasksContainer not bound, skipping")
            return
        }
        val count = tasksContainer.childCount
        var i = count - 1
        while (i >= 0) {
            val v = tasksContainer.getChildAt(i)
            if (v !== tasksEmpty) tasksContainer.removeView(v)
            i--
        }
    }

    private fun addTaskView(task: Task) {
        // Cancel any existing countdown for this task
        countdownRunnables[task.id]?.let {
            handler.removeCallbacks(it)
            countdownRunnables.remove(task.id)
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
            setBackgroundColor(0xFF28283E.toInt())
            setPadding(16, 16, 16, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 8
                bottomMargin = 8
            }
            this.tag = task
        }

        val title = TextView(this).apply {
            text = task.title
            setTextColor(0xFFCDD6F4.toInt())
            textSize = 16f
            setPadding(0, 0, 0, 8)
        }
        row.addView(title)

        // Deadline + countdown line (keep reference for live update)
        var countdownTv: TextView? = null
        if (!task.dueTime.isNullOrEmpty()) {
            countdownTv = TextView(this).apply {
                text = "⏰ ${task.dueTime}  →  ${formatCountdown(task.dueTime)}"
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 14f
                setPadding(0, 4, 0, 4)
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            row.addView(countdownTv)
        }

        if (!task.description.isNullOrEmpty()) {
            val desc = TextView(this).apply {
                text = task.description
                setTextColor(0xFF89B4FA.toInt())
                textSize = 13f
                setPadding(0, 0, 0, 8)
            }
            row.addView(desc)
        }

        // Live countdown updater
        if (countdownTv != null && !task.dueTime.isNullOrEmpty()) {
            val updater = object : Runnable {
                override fun run() {
                    countdownTv?.text = "⏰ ${task.dueTime}  →  ${formatCountdown(task.dueTime)}"
                    handler.postDelayed(this, 1000)
                }
            }
            countdownRunnables[task.id] = updater
            countdownViews[task.id] = countdownTv
            handler.postDelayed(updater, 0)
        }

        val speakBtn = Button(this).apply {
            text = "🔊 Speak"
            setTextColor(0xFFCDD6F4.toInt())
            setBackgroundColor(0xFF4A4E69.toInt())
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 8, 0, 0)
            }
            setOnClickListener {
                val row = this@apply.parent as? LinearLayout
                val task = row?.tag as? Task
                if (task != null) {
                    speakTask(task, this)
                }
            }
        }
        row.addView(speakBtn)

        tasksContainer.addView(row)
    }

    /**
     * Formats a countdown string from a deadline.
     * Returns strings like "in 3d 22h", "in 15m", "in 2s", "now", or "expired".
     */
    private fun formatCountdown(deadline: String): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.getDefault())
            val dueDate = sdf.parse(deadline) ?: return "error"
            val now = Date()
            
            if (dueDate.before(now)) {
                val diff = now.time - dueDate.time
                val minutesAgo = diff / 60000
                if (minutesAgo < 60) "expired ${minutesAgo}m ago"
                else "expired ${minutesAgo / 60}h ago"
            } else {
                val diff = dueDate.time - now.time
                val totalSeconds = diff / 1000
                val totalMinutes = diff / 60000
                val totalHours = diff / 3600000
                val days = totalSeconds / 86400
                val hours = (totalSeconds % 86400) / 3600
                val minutes = (totalSeconds % 3600) / 60
                val seconds = totalSeconds % 60
                
                when {
                    days > 0 -> "in ${days}d ${hours}h"
                    hours > 0 -> "in ${hours}h ${minutes}m"
                    minutes > 0 -> "in ${minutes}m"
                    else -> "in ${seconds}s"
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to format countdown: $deadline", e)
            "unknown"
        }
    }

    private fun speakTask(task: Task, btn: Button) {
        if (isMuted) {
            Toast.makeText(this, "Muted", Toast.LENGTH_SHORT).show()
            return
        }
        
        val voiceText = "New task: ${task.title}"
        viewModel?.playVoiceBox(voiceText) { success, msg ->
            handler.post {
                if (success) {
                    Toast.makeText(this, "Speaking: $msg", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Speak failed: $msg", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun playVoiceBox(text: String) {
        if (!isNetworkAvailable()) {
            speakViaTts(text)
            return
        }
        Log.d(TAG, "playVoiceBox: generating audio via VoiceBox API")
        viewModel?.playVoiceBox(text) { success, msg ->
            handler.post {
                Log.d(TAG, "VoiceBox result: success=$success msg=$msg")
            }
        }
    }

    private fun speakViaTts(text: String) {
        Log.d(TAG, "TTS fallback: $text")
    }

    private fun updateBluetoothUI() {
        try {
            val bt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                try {
                    val m = AudioManager::class.java.getMethod("isBluetoothScoAvailableFromCallSource")
                    val btSco = m.invoke(am) as? Boolean ?: false
                    btSco || am.isBluetoothA2dpOn
                } catch (_: NoSuchMethodException) {
                    am.isBluetoothA2dpOn
                }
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

    private fun updateMuteUI() {
        if (isMuted) {
            btnMute.text = "🔇 MUTED"
            btnMute.setBackgroundColor(0xFFD20F39.toInt())
        } else {
            btnMute.text = "🔊 UNMUTED"
            btnMute.setBackgroundColor(0xFF40A02B.toInt())
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork
        val capabilities = connectivityManager.getNetworkCapabilities(network)
        return capabilities != null && (
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            )
        }

    private fun getCurrentTime(): String {
        val sdf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        return sdf.format(java.util.Date())
    }
}
