package com.remesh.assistant

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var transcript: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 36, 28, 36)
            setBackgroundColor(0xFF07111F.toInt())
        }
        root.addView(TextView(this).apply {
            text = "R E M E S H  2.1"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(0xFF65D9FF.toInt())
        })
        status = TextView(this).apply {
            text = "Tap the microphone and speak your command."
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 24, 0, 12)
        }
        root.addView(status)
        transcript = TextView(this).apply {
            text = "Your recognized command will appear here."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFF9FB2C8.toInt())
            setPadding(0, 8, 0, 20)
        }
        root.addView(transcript)

        root.addView(Button(this).apply {
            text = "🎙  TALK TO REMESH"
            textSize = 18f
            setOnClickListener { requestMicThenTalk() }
        })
        root.addView(Button(this).apply {
            text = "START HANDS-FREE MODE"
            setOnClickListener { requestMicThenStartService() }
        })
        root.addView(Button(this).apply {
            text = "STOP REMESH"
            setOnClickListener {
                stopService(Intent(this@MainActivity, VoiceAssistantService::class.java))
                status.text = "REMESH stopped."
            }
        })
        root.addView(Button(this).apply {
            text = "BATTERY SETTINGS"
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                } catch (_: Exception) {}
            }
        })
        root.addView(TextView(this).apply {
            text = "Talk mode uses Android's installed speech-recognition app. For continuous wake listening, start Hands-free mode separately."
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(0xFF9FB2C8.toInt())
            setPadding(0, 20, 0, 0)
        })
        setContentView(root)
    }

    private fun hasMicPermission(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestMicThenTalk() {
        if (!hasMicPermission()) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_TALK_PERMISSION)
        } else startTalkRecognition()
    }

    private fun requestMicThenStartService() {
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) needed += Manifest.permission.POST_NOTIFICATIONS
        val missing = needed.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQUEST_SERVICE_PERMISSIONS)
        else startAssistant()
    }

    private fun startTalkRecognition() {
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "No speech recognition provider is installed. Install or enable Google app speech services."
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a command for REMESH")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            status.text = "Listening… speak your command."
            startActivityForResult(intent, REQUEST_SPEECH)
        } catch (_: ActivityNotFoundException) {
            status.text = "The installed speech-recognition UI is unavailable. Enable Google voice typing or speech services."
        }
    }

    @Deprecated("Uses Android's activity-result speech UI for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_SPEECH) {
            val words = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (resultCode == RESULT_OK && !words.isNullOrBlank()) {
                transcript.text = "You said: $words"
                status.text = "Command received. Executing…"
                startService(Intent(this, VoiceAssistantService::class.java).apply {
                    action = VoiceAssistantService.ACTION_COMMAND
                    putExtra(VoiceAssistantService.EXTRA_COMMAND, words)
                })
                status.postDelayed({ status.text = "Ready. Tap the microphone to speak again." }, 1600L)
            } else {
                status.text = "No speech captured. Tap the microphone and try again."
            }
        }
    }

    private fun startAssistant() {
        val intent = Intent(this, VoiceAssistantService::class.java).setAction(VoiceAssistantService.ACTION_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        status.text = "Hands-free mode started. Keep its notification active."
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            when (requestCode) {
                REQUEST_TALK_PERMISSION -> startTalkRecognition()
                REQUEST_SERVICE_PERMISSIONS -> {
                    if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) startAssistant()
                    else status.text = "Allow notifications to use hands-free mode reliably."
                }
            }
        } else status.text = "Microphone permission is required."
    }

    companion object {
        private const val REQUEST_SPEECH = 501
        private const val REQUEST_TALK_PERMISSION = 502
        private const val REQUEST_SERVICE_PERMISSIONS = 503
    }
}
