package com.remesh.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private lateinit var status: TextView
    private lateinit var transcript: TextView
    private var listening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 36, 28, 36)
            setBackgroundColor(0xFF07111F.toInt())
        }
        root.addView(TextView(this).apply {
            text = "R E M E S H"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(0xFF65D9FF.toInt())
        })
        status = TextView(this).apply {
            text = "Your phone assistant is ready."
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 28, 0, 18)
        }
        transcript = TextView(this).apply {
            text = "Tap Start voice mode, then say: Hey Remesh, open Spotify."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFFB8C7D9.toInt())
            setPadding(0, 12, 0, 24)
        }
        root.addView(status)
        root.addView(transcript)
        root.addView(Button(this).apply {
            text = "START VOICE MODE"
            setOnClickListener { startVoiceMode() }
        })
        root.addView(Button(this).apply {
            text = "STOP LISTENING"
            setOnClickListener { stopVoiceMode(); status.text = "Voice mode stopped." }
        })
        root.addView(Button(this).apply {
            text = "OPEN SPOTIFY"
            setOnClickListener { openSpotify() }
        })
        root.addView(Button(this).apply {
            text = "OPEN GOOGLE PLAY"
            setOnClickListener { openPlayStore() }
        })
        setContentView(root)
    }

    private fun startVoiceMode() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Speech recognition is unavailable on this device."
            return
        }
        listening = true
        listenOnce()
    }

    private fun listenOnce() {
        if (!listening || isFinishing) return
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { status.text = "Listening… say Hey Remesh." }
            override fun onBeginningOfSpeech() { status.text = "Hearing you…" }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { status.text = "Processing your command…" }
            override fun onError(error: Int) { scheduleNextListen() }
            override fun onResults(results: Bundle?) {
                val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                transcript.text = phrase
                if (phrase.contains("remesh", ignoreCase = true)) {
                    val command = phrase.replace(Regex("(?i).*?hey\\s+remesh"), "")
                        .replace(Regex("(?i)^remesh"), "").trim()
                    if (command.isBlank()) say("I'm listening. What should I do?")
                    else handleCommand(command)
                }
                scheduleNextListen()
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try { recognizer?.startListening(intent) }
        catch (_: Exception) { status.text = "Unable to start voice recognition." }
    }

    private fun scheduleNextListen() {
        if (listening) status.postDelayed({ listenOnce() }, 900)
    }

    private fun handleCommand(raw: String) {
        val command = raw.lowercase(Locale.ROOT).trim()
        when {
            command.contains("spotify") -> openSpotify()
            command.contains("google play") || command.contains("play store") -> openPlayStore()
            command.startsWith("call ") -> dialContact(raw.substringAfter(" ", "").trim())
            command.startsWith("open ") -> openApp(command.removePrefix("open ").trim())
            else -> say("Try open Spotify, open Google Play, open YouTube, open Chrome, or call followed by a contact name.")
        }
    }

    private fun openSpotify() {
        val launch = packageManager.getLaunchIntentForPackage("com.spotify.music")
        if (launch != null) {
            startActivity(launch)
            say("Opening Spotify.")
        } else {
            say("Spotify is not installed. Opening its Play Store listing.")
            openStoreListing("com.spotify.music")
        }
    }

    private fun openPlayStore() {
        val launch = packageManager.getLaunchIntentForPackage("com.android.vending")
        if (launch != null) startActivity(launch)
        else startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store")))
        say("Opening Google Play.")
    }

    private fun openStoreListing(packageName: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")))
        } catch (_: Exception) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName")))
        }
    }

    private fun openApp(name: String) {
        val packageName = when {
            name.contains("youtube") -> "com.google.android.youtube"
            name.contains("chrome") -> "com.android.chrome"
            name.contains("settings") -> "com.android.settings"
            name.contains("spotify") -> "com.spotify.music"
            name.contains("play") -> "com.android.vending"
            else -> null
        }
        val launch = packageName?.let { packageManager.getLaunchIntentForPackage(it) }
        if (launch != null) {
            startActivity(launch)
            say("Opening $name.")
        } else if (name.contains("spotify")) {
            openSpotify()
        } else {
            say("I couldn't open $name. It may not be installed or supported yet.")
        }
    }

    private fun dialContact(name: String) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS)
            say("Please grant contacts permission, then repeat your command.")
            return
        }
        val lookupUri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(name))
        var contactId: String? = null
        contentResolver.query(lookupUri, arrayOf(ContactsContract.Contacts._ID), null, null, null)?.use {
            if (it.moveToFirst()) contactId = it.getString(0)
        }
        if (contactId == null) { say("I couldn't find $name in your contacts."); return }

        var phone: String? = null
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?",
            arrayOf(contactId), null
        )?.use { if (it.moveToFirst()) phone = it.getString(0) }

        if (phone.isNullOrBlank()) { say("No phone number is saved for $name."); return }
        say("Opening the dialler for $name. Review and tap call to confirm.")
        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
    }

    private fun say(message: String) {
        status.text = message
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "remesh-response")
    }

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault()
    }

    private fun stopVoiceMode() {
        listening = false
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            when (requestCode) {
                REQUEST_AUDIO -> startVoiceMode()
                REQUEST_CONTACTS -> say("Contacts permission granted. Repeat your call command.")
            }
        }
    }

    override fun onDestroy() {
        stopVoiceMode()
        tts?.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_AUDIO = 10
        private const val REQUEST_CONTACTS = 11
    }
}
