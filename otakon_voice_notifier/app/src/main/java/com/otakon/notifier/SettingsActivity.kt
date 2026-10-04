package com.otakon.notifier

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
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
import com.otakon.notifier.service.OMVTaskSync

private const val TAG = "SettingsActivity"

class SettingsActivity : AppCompatActivity() {

    private lateinit var preferences: AppPreferences
    private lateinit var etVoiceboxUrl: EditText
    private lateinit var btnBack: Button
    private lateinit var btnSaveUrl: Button
    private lateinit var spinnerOutputSource: Spinner
    private lateinit var etOmvServer: EditText
    private lateinit var btnSaveOmvServer: Button
    private lateinit var etOmvPage: EditText
    private lateinit var btnSaveOmvPage: Button
    private lateinit var etOmvCategory: EditText
    private lateinit var btnSaveOmvCategory: Button
    private lateinit var btnTestOmvConnection: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        preferences = AppPreferences(applicationContext)

        // Bind UI
        etVoiceboxUrl = findViewById(R.id.etVoiceboxUrl)
        btnBack = findViewById(R.id.btnBack)
        btnSaveUrl = findViewById(R.id.btnSaveUrl)
        spinnerOutputSource = findViewById(R.id.spinnerOutputSource)
        etOmvServer = findViewById(R.id.etOmvServer)
        btnSaveOmvServer = findViewById(R.id.btnSaveOmvServer)
        etOmvPage = findViewById(R.id.etOmvPage)
        btnSaveOmvPage = findViewById(R.id.btnSaveOmvPage)
        etOmvCategory = findViewById(R.id.etOmvCategory)
        btnSaveOmvCategory = findViewById(R.id.btnSaveOmvCategory)
        btnTestOmvConnection = findViewById(R.id.btnTestOmvConnection)

        // Load current settings
        etVoiceboxUrl.setText(preferences.getVoiceBoxUrl())
        etOmvServer.setText(preferences.getOmvServer())
        etOmvPage.setText(preferences.getOmvPage().toString())
        etOmvCategory.setText(preferences.getOmvCategory())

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

        // ─── OMV Task Manager Save Buttons ───────────────────────────

        btnSaveOmvServer.setOnClickListener {
            val server = etOmvServer.text.toString().trim()
            if (server.isNotEmpty()) {
                preferences.setOmvServer(server)
                Log.d(TAG, "OMV server saved: $server")
                etOmvServer.error = null
            } else {
                etOmvServer.error = "Server address cannot be empty"
            }
        }

        btnSaveOmvPage.setOnClickListener {
            val page = etOmvPage.text.toString().trim()
            if (page.isNotEmpty()) {
                try {
                    val pageNum = page.toInt()
                    preferences.setOmvPage(pageNum)
                    Log.d(TAG, "OMV page saved: $pageNum")
                    etOmvPage.error = null
                } catch (e: NumberFormatException) {
                    etOmvPage.error = "Must be a number"
                }
            } else {
                etOmvPage.error = "Page cannot be empty"
            }
        }

        btnSaveOmvCategory.setOnClickListener {
            val category = etOmvCategory.text.toString().trim()
            if (category.isNotEmpty()) {
                preferences.setOmvCategory(category)
                Log.d(TAG, "OMV category saved: $category")
                etOmvCategory.error = null
            } else {
                etOmvCategory.error = "Category cannot be empty"
            }
        }

        btnTestOmvConnection.setOnClickListener {
            val server = preferences.getOmvServer()
            val page = preferences.getOmvPage()
            if (server.isBlank()) {
                Log.w(TAG, "OMV server not configured")
                return@setOnClickListener
            }

            btnTestOmvConnection.isEnabled = false
            btnTestOmvConnection.text = "Testing..."

            // Run test in background
            Thread({
                try {
                    val response = OMVTaskSync.fetchCategoriesForTest(server, page)
                    val isOk = response.startsWith("OK")
                    runOnUiThread {
                        btnTestOmvConnection.isEnabled = true
                        btnTestOmvConnection.text = "Test Connection"
                        if (isOk) {
                            Log.d(TAG, "OMV connection successful")
                            btnTestOmvConnection.setBackgroundColor(0xFFA6E3A1.toInt())
                        } else {
                            Log.w(TAG, "OMV connection failed: $response")
                            btnTestOmvConnection.setBackgroundColor(0xFFFABD2B.toInt())
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "OMV connection error: ${e.message}", e)
                    runOnUiThread {
                        btnTestOmvConnection.isEnabled = true
                        btnTestOmvConnection.text = "Test Connection"
                    }
                }
            }).start()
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