package com.remesh.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.net.Uri
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var endpoint: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
            setBackgroundColor(0xFF07111F.toInt())
        }
        root.addView(TextView(this).apply {
            text = "R E M E S H  3.0"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(0xFF65D9FF.toInt())
        })
        root.addView(TextView(this).apply {
            text = "നിങ്ങളുടെ മലയാളം AI സഹായി"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 12, 0, 18)
        })
        status = TextView(this).apply {
            text = "AI സേവനം സജ്ജമാക്കി Hands-free ആരംഭിക്കുക."
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 8, 0, 16)
        }
        root.addView(status)
        root.addView(TextView(this).apply {
            text = "Free AI endpoint (Cloudflare Worker URL)"
            textSize = 13f
            setTextColor(0xFF9FB2C8.toInt())
        })
        endpoint = EditText(this).apply {
            hint = "https://your-remesh-worker.workers.dev"
            setSingleLine(true)
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF718096.toInt())
            setPadding(14, 12, 14, 12)
            setText(getSharedPreferences("remesh_settings", MODE_PRIVATE).getString("ai_endpoint", ""))
        }
        root.addView(endpoint)
        root.addView(Button(this).apply {
            text = "SAVE AI CONNECTION"
            setOnClickListener {
                val value = endpoint.text.toString().trim()
                if (!value.startsWith("https://")) status.text = "ദയവായി സാധുവായ HTTPS Worker URL നൽകുക."
                else {
                    getSharedPreferences("remesh_settings", MODE_PRIVATE).edit().putString("ai_endpoint", value).apply()
                    status.text = "AI URL സേവ് ചെയ്തു."
                }
            }
        })
        root.addView(Button(this).apply {
            text = "START REMESH — BACKGROUND"
            textSize = 16f
            setOnClickListener { requestMicThenStart() }
        })
        root.addView(Button(this).apply {
            text = "STOP REMESH"
            setOnClickListener {
                stopService(Intent(this@MainActivity, VoiceAssistantService::class.java))
                status.text = "REMESH നിർത്തി."
            }
        })
        root.addView(Button(this).apply {
            text = "BATTERY / APP SETTINGS"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        })
        root.addView(TextView(this).apply {
            text = "Wake phrase: “Remesh ettoy”. REMESH തുടർച്ചയായി കേൾക്കാൻ notification active ആയി വെക്കുക. Malayalam speech recognition, voice availability, background operation എന്നിവ നിങ്ങളുടെ ഫോണിൽ പരിശോധിക്കണം."
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(0xFF9FB2C8.toInt())
            setPadding(0, 18, 0, 0)
        })
        setContentView(root)
    }

    private fun requestMicThenStart() {
        val required = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) required += Manifest.permission.POST_NOTIFICATIONS
        val missing = required.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 90) else startAssistant()
    }

    private fun startAssistant() {
        val intent = Intent(this, VoiceAssistantService::class.java).setAction(VoiceAssistantService.ACTION_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        status.text = "REMESH പശ്ചാത്തലത്തിൽ പ്രവർത്തിക്കുന്നു. “Remesh ettoy” എന്ന് വിളിക്കൂ."
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 90 && grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) startAssistant()
        else status.text = "Microphone, notification അനുമതികൾ അനുവദിക്കണം."
    }
}
