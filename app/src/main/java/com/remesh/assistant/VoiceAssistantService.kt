package com.remesh.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.Locale

class VoiceAssistantService : Service(), TextToSpeech.OnInitListener {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var listening = false
    private var speaking = false
    private var awaitingCommandUntil = 0L
    private val history = mutableListOf<JSONObject>()

    override fun onCreate() {
        super.onCreate()
        createChannel()
        tts = TextToSpeech(this, this).also { engine ->
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { handler.post { speaking = false; startRecognition() } }
                @Deprecated("Deprecated by Android")
                override fun onError(id: String?) { handler.post { speaking = false; startRecognition() } }
            })
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopListening()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_COMMAND -> {
                val command = intent.getStringExtra(EXTRA_COMMAND).orEmpty()
                if (command.isNotBlank()) handleCommand(command)
                return START_NOT_STICKY
            }
        }
        if (!listening) {
            if (Build.VERSION.SDK_INT >= 29) startForeground(
                NOTIFICATION_ID, buildNotification(),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            ) else startForeground(NOTIFICATION_ID, buildNotification())
            listening = true
            startRecognition()
        }
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "REMESH background voice", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Visible notification while REMESH listens for its wake phrase"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 2, Intent(this, VoiceAssistantService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("REMESH is active")
            .setContentText("Listening for “Remesh ettoy” — tap to open settings")
            .setContentIntent(open).setOngoing(true).setCategory(Notification.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stop).build()
    }

    private fun startRecognition() {
        if (!listening || speaking) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            handler.postDelayed({ startRecognition() }, 5000)
            return
        }
        try {
            recognizer?.destroy()
            recognizer = if (Build.VERSION.SDK_INT >= 31)
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            else SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) { scheduleRestart(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1800L else 700L) }
                override fun onResults(results: Bundle?) {
                    val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (heard.isNotBlank()) processSpeech(heard)
                    if (!speaking) scheduleRestart(350L)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ml-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ml-IN")
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                if (Build.VERSION.SDK_INT >= 34) {
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                    putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, arrayListOf("ml-IN", "en-IN"))
                }
            }
            recognizer?.startListening(request)
        } catch (e: Exception) {
            Log.e(TAG, "Recognition start failed", e)
            scheduleRestart(1800L)
        }
    }

    private fun scheduleRestart(delay: Long) {
        if (!listening) return
        handler.removeCallbacks(restartRecognition)
        handler.postDelayed(restartRecognition, delay)
    }
    private val restartRecognition = Runnable { startRecognition() }

    private fun processSpeech(raw: String) {
        Log.i(TAG, "Speech: $raw")
        val text = normalize(raw)
        val wakeFound = listOf("remesh ettoy", "remesh ettai", "remesh etto", "hey remesh", "hi remesh",
            "റെമേഷ് എട്ടോയ്", "റെമേഷ് എട്ടായി", "റെമേഷ്").any { text.contains(normalize(it)) }
        if (wakeFound) {
            val wakeTokens = listOf("remesh ettoy", "remesh ettai", "remesh etto", "hey remesh", "hi remesh", "remesh",
                "റെമേഷ് എട്ടോയ്", "റെമേഷ് എട്ടായി", "റെമേഷ്")
            var command = text
            wakeTokens.forEach { token -> command = command.replace(normalize(token), "").trim() }
            awaitingCommandUntil = System.currentTimeMillis() + COMMAND_WINDOW_MS
            if (command.isBlank()) speak("അതെ, ഞാൻ കേൾക്കുന്നുണ്ട്. പറയൂ.")
            else handleCommand(command)
        } else if (System.currentTimeMillis() < awaitingCommandUntil) {
            awaitingCommandUntil = 0L
            handleCommand(raw)
        }
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ").trim()

    private fun handleCommand(command: String) {
        val c = normalize(command)
        if (c.contains("stop remesh") || c.contains("നിർത്തുക")) {
            speak("ശരി, REMESH ഇപ്പോൾ നിർത്തുന്നു.")
            handler.postDelayed({ stopSelf() }, 1800L)
            return
        }
        when {
            c.contains("spotify") -> { launchPackage("com.spotify.music", "Spotify"); return }
            c.contains("youtube") -> { launchPackage("com.google.android.youtube", "YouTube"); return }
            c.contains("play store") || c.contains("google play") -> { launchPackage("com.android.vending", "Google Play"); return }
            c.contains("chrome") || c.contains("browser") -> { launchPackage("com.android.chrome", "Chrome"); return }
            c.contains("settings") -> { launchPackage("com.android.settings", "Settings"); return }
        }
        askFreeAI(command)
    }

    private fun askFreeAI(userText: String) {
        val endpoint = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_ENDPOINT, "").orEmpty().trim()
        if (!endpoint.startsWith("https://")) {
            speak("REMESH-ന്റെ സൗജന്യ AI കണക്ഷൻ ഇതുവരെ സജ്ജമാക്കിയിട്ടില്ല. ആപ്പിലെ ക്രമീകരണത്തിൽ AI വിലാസം ചേർക്കണം.")
            return
        }
        speaking = true
        recognizer?.cancel()
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12000
                    readTimeout = 25000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val messages = org.json.JSONArray()
                synchronized(history) { history.forEach { messages.put(it) } }
                messages.put(JSONObject().put("role", "user").put("content", userText))
                val body = JSONObject().put("messages", messages).put("language", "Malayalam").toString()
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
                val responseText = stream.bufferedReader().use { it.readText() }
                if (connection.responseCode !in 200..299) throw IllegalStateException("AI service error")
                val json = JSONObject(responseText)
                val reply = json.optString("reply", "ക്ഷമിക്കണം, മറുപടി ലഭിച്ചില്ല.")
                synchronized(history) {
                    history.add(JSONObject().put("role", "user").put("content", userText))
                    history.add(JSONObject().put("role", "assistant").put("content", reply))
                    while (history.size > 12) history.removeAt(0)
                }
                handler.post { speak(reply) }
            } catch (e: Exception) {
                Log.e(TAG, "AI request failed", e)
                handler.post { speak("ഇപ്പോൾ AI സേവനവുമായി ബന്ധപ്പെടാൻ കഴിയുന്നില്ല. ഇന്റർനെറ്റ് കണക്ഷൻ പരിശോധിക്കൂ.") }
            } finally { connection?.disconnect() }
        }.start()
    }

    private fun launchPackage(packageName: String, label: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent == null) { speak("$label ഈ ഫോണിൽ ഇൻസ്റ്റാൾ ചെയ്തിട്ടില്ല."); return }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { startActivity(intent); speak("$label തുറക്കുന്നു.") }
        catch (_: Exception) { speak("$label തുറക്കാൻ ഫോണിന്റെ അനുമതി ആവശ്യമാണ്.") }
    }

    private fun speak(message: String) {
        speaking = true
        recognizer?.cancel()
        val result = tts?.speak(message, TextToSpeech.QUEUE_FLUSH, Bundle(), "remesh-${System.currentTimeMillis()}")
        if (result == TextToSpeech.ERROR) {
            speaking = false
            scheduleRestart(500L)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("ml", "IN")) ?: TextToSpeech.LANG_MISSING_DATA
            if (result < TextToSpeech.LANG_AVAILABLE) {
                Log.w(TAG, "Malayalam voice unavailable in installed TTS engine")
                speak("മലയാളം ശബ്ദം ലഭ്യമല്ല. ഫോണിലെ Text to speech ക്രമീകരണത്തിൽ Malayalam voice ഇൻസ്റ്റാൾ ചെയ്യുക.")
            }
        }
    }

    private fun stopListening() {
        listening = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        speaking = false
    }

    override fun onDestroy() {
        stopListening()
        tts?.shutdown()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.remesh.assistant.START"
        const val ACTION_COMMAND = "com.remesh.assistant.COMMAND"
        const val EXTRA_COMMAND = "command_text"
        const val ACTION_STOP = "com.remesh.assistant.STOP"
        private const val PREFS = "remesh_settings"
        private const val KEY_ENDPOINT = "ai_endpoint"
        private const val CHANNEL_ID = "remesh_voice"
        private const val NOTIFICATION_ID = 2002
        private const val COMMAND_WINDOW_MS = 12000L
        private const val TAG = "REMESH"
    }
}
