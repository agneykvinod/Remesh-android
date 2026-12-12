package com.remesh.assistant
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 40, 28, 40)
            setBackgroundColor(0xFF07111F.toInt())
        }
        root.addView(TextView(this).apply {
            text = "R E M E S H  2.0"; textSize = 29f; gravity = Gravity.CENTER
            setTextColor(0xFF65D9FF.toInt())
        })
        status = TextView(this).apply {
            text = "Hands-free voice service\nSay: “Remesh ettoy, open YouTube”"
            textSize = 16f; gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt()); setPadding(0, 28, 0, 24)
        }
        root.addView(status)
        root.addView(Button(this).apply { text = "START HANDS-FREE MODE"; setOnClickListener { requestAndStart() } })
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
                try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
                catch (_: Exception) {}
            }
        })
        root.addView(TextView(this).apply {
            text = "Keep the persistent REMESH notification active.\nAllow microphone and notifications. For reliable screen-off operation, set battery usage to Unrestricted in OPPO settings."
            textSize = 12f; gravity = Gravity.CENTER
            setTextColor(0xFF9FB2C8.toInt()); setPadding(0, 22, 0, 0)
        })
        setContentView(root)
    }
    private fun requestAndStart() {
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) needed += Manifest.permission.POST_NOTIFICATIONS
        val missing = needed.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQUEST_PERMISSIONS)
        else startAssistant()
    }
    private fun startAssistant() {
        val intent = Intent(this, VoiceAssistantService::class.java).setAction(VoiceAssistantService.ACTION_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        status.text = "REMESH is active. Say “Remesh ettoy” followed by a command.\nUse the notification to stop listening."
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS && grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) startAssistant()
        else status.text = "Microphone permission is required. Notifications are recommended."
    }
    companion object { private const val REQUEST_PERMISSIONS = 40 }
}
