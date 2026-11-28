package com.otakon.notifier

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.otakon.notifier.data.AppPreferences
import com.otakon.notifier.service.DshTaskSync

private const val TAG = "SettingsActivity"

class SettingsActivity : AppCompatActivity() {

    private lateinit var preferences: AppPreferences
    private lateinit var etVoiceboxUrl: EditText
    private lateinit var btnBack: Button
    private lateinit var btnSaveUrl: Button
    private lateinit var spinnerOutputSource: Spinner
    private lateinit var etDshServer: EditText
    private lateinit var btnSaveDshServer: Button
    private lateinit var btnTestDshConnection: Button
    private lateinit var etPollingInterval: EditText
    private lateinit var btnSavePollingInterval: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        preferences = AppPreferences(applicationContext)

        // Bind UI
        etVoiceboxUrl = findViewById(R.id.etVoiceboxUrl)
        btnBack = findViewById(R.id.btnBack)
        btnSaveUrl = findViewById(R.id.btnSaveUrl)
        spinnerOutputSource = findViewById(R.id.spinnerOutputSource)
        etDshServer = findViewById(R.id.etDshServer)
        btnSaveDshServer = findViewById(R.id.btnSaveDshServer)
        btnTestDshConnection = findViewById(R.id.btnTestDshConnection)
        etPollingInterval = findViewById(R.id.etPollingInterval)
        btnSavePollingInterval = findViewById(R.id.btnSavePollingInterval)

        // Load current settings
        etVoiceboxUrl.setText(preferences.getVoiceBoxUrl())
        etDshServer.setText(preferences.getDshServer())
        etPollingInterval.setText(preferences.getPollingInterval().toString())

        // Setup output source spinner
        val outputSource = preferences.getOutputSource()
        val sourceOptions = listOf("Speaker", "Bluetooth", "Headset", "Default")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, sourceOptions)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerOutputSource.adapter = adapter

        val normalizedCurrent = outputSource.lowercase().replace("-", "").replace(" ", "")
        val matchIndex = sourceOptions.map { it.lowercase().replace("-", "").replace(" ", "") }
            .indexOf(normalizedCurrent)
        if (matchIndex >= 0) {
            spinnerOutputSource.setSelection(matchIndex)
        } else {
            spinnerOutputSource.setSelection(0)
        }

        // Back button
        btnBack.setOnClickListener {
            finish()
        }

        // Save URL button
        btnSaveUrl.setOnClickListener {
            val url = etVoiceboxUrl.text.toString().trim()
            if (url.isNotEmpty()) {
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    etVoiceboxUrl.error = "Must start with http:// or https://"
                    Log.w(TAG, "URL must include protocol")
                    return@setOnClickListener
                }
                preferences.setVoiceBoxUrl(url)
                Log.d(TAG, "VoiceBox URL saved: $url")
                etVoiceboxUrl.error = null
            } else {
                etVoiceboxUrl.error = "URL cannot be empty"
            }
        }

        // Output source spinner listener
        spinnerOutputSource.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val selected = sourceOptions[position].lowercase().replace("-", "").replace(" ", "")
                val normalized = when (selected) {
                    "bluetooth" -> "bluetooth"
                    "headset" -> "headset"
                    "default" -> "default"
                    else -> "speaker"
                }
                preferences.setOutputSource(normalized)
                Log.d(TAG, "Output source changed to: $normalized")
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Dsh Todo App Save Button
        btnSaveDshServer.setOnClickListener {
            val server = etDshServer.text.toString().trim()
            if (server.isNotEmpty()) {
                preferences.setDshServer(server)
                Log.d(TAG, "Dsh server saved: $server")
                etDshServer.error = null
            } else {
                etDshServer.error = "Server address cannot be empty"
            }
        }

        btnTestDshConnection.setOnClickListener {
            val server = preferences.getDshServer()
            if (server.isBlank()) {
                Log.w(TAG, "Dsh server not configured")
                return@setOnClickListener
            }

            btnTestDshConnection.isEnabled = false
            btnTestDshConnection.text = "Testing..."

            Thread({
                try {
                    val response = DshTaskSync.fetchAllTasks(this@SettingsActivity, server)
                    val isOk = response.startsWith("OK")
                    runOnUiThread {
                        btnTestDshConnection.isEnabled = true
                        btnTestDshConnection.text = "Test Connection"
                        if (isOk) {
                            Log.d(TAG, "Dsh connection successful")
                            btnTestDshConnection.setBackgroundColor(0xFFA6E3A1.toInt())
                        } else {
                            Log.w(TAG, "Dsh connection failed: $response")
                            btnTestDshConnection.setBackgroundColor(0xFFFABD2B.toInt())
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Dsh connection error: ${e.message}", e)
                    runOnUiThread {
                        btnTestDshConnection.isEnabled = true
                        btnTestDshConnection.text = "Test Connection"
                    }
                }
            }).start()
        }

        // Polling Interval
        btnSavePollingInterval.setOnClickListener {
            val interval = etPollingInterval.text.toString().trim()
            if (interval.isNotEmpty()) {
                try {
                    val minutes = interval.toInt()
                    if (minutes < 5) {
                        etPollingInterval.error = "Minimum 5 minutes"
                        return@setOnClickListener
                    }
                    preferences.setPollingInterval(minutes)
                    Log.d(TAG, "Polling interval saved: $minutes minutes")
                    etPollingInterval.error = null
                } catch (e: NumberFormatException) {
                    etPollingInterval.error = "Must be a number"
                }
            } else {
                etPollingInterval.error = "Interval cannot be empty"
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val sourceOptions = listOf("Speaker", "Bluetooth", "Headset", "Default")
        val normalizedCurrent = preferences.getOutputSource()
        val matchIndex = sourceOptions.map { it.lowercase().replace("-", "").replace(" ", "") }
            .indexOf(normalizedCurrent)
        if (matchIndex >= 0) {
            spinnerOutputSource.setSelection(matchIndex)
        }
    }
}
