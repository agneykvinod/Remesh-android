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
import android.util.Log
import androidx.core.app.NotificationCompat
import java.text.Normalizer
import java.util.Locale

class VoiceAssistantService : Service(), TextToSpeech.OnInitListener {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var listening = false
    private var speaking = false
    private var retryMs = 900L
    private var awaitingCommandUntil = 0L

    override fun onCreate() {
        super.onCreate()
        createChannel()
        tts = TextToSpeech(this, this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_COMMAND) {
            val command = intent.getStringExtra(EXTRA_COMMAND).orEmpty()
            if (command.isNotBlank()) executeCommand(command)
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            stopListening()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!listening) {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(NOTIFICATION_ID, notification)
            listening = true
            startRecognition()
        }
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "REMESH hands-free assistant", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Persistent notification while REMESH uses the microphone"
            channel.setShowBadge(false)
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
            .setContentTitle("REMESH is listening")
            .setContentText("Say “Remesh ettoy” to give a voice command")
            .setContentIntent(open).setOngoing(true).setCategory(Notification.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Stop listening", stop).build()
    }

    private fun startRecognition() {
        if (!listening || speaking) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.e(TAG, "No speech recognition service available")
            handler.postDelayed({ startRecognition() }, 5000)
            return
        }
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { retryMs = 900L }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    Log.w(TAG, "Speech recognition error: $error")
                    scheduleRestart(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1800L else retryMs)
                    retryMs = (retryMs * 1.5).toLong().coerceAtMost(8000L)
                }
                override fun onResults(results: Bundle?) {
                    retryMs = 900L
                    val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (heard.isNotBlank()) processSpeech(heard)
                    if (!speaking) scheduleRestart(1000L)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                if (Build.VERSION.SDK_INT >= 34) {
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                    putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, arrayListOf("en-IN", "ml-IN"))
                }
            }
            recognizer?.startListening(speechIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Could not start recognition", e)
            scheduleRestart(2500L)
        }
    }

    private fun scheduleRestart(delay: Long) {
        if (!listening) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ startRecognition() }, delay)
    }

    private fun processSpeech(raw: String) {
        val text = normalize(raw)
        Log.i(TAG, "Recognized: $raw")
        val wake = listOf("remesh ettoy", "remesh ettai", "remesh etto", "hey remesh", "hi remesh", "remesh")
            .firstOrNull { text.contains(it) }
        val command = if (wake != null) text.substringAfter(wake).trim() else ""
        if (wake != null) {
            if (command.isBlank()) {
                awaitingCommandUntil = System.currentTimeMillis() + COMMAND_WINDOW_MS
                speak("Yes, I'm listening. പറയൂ.")
            } else {
                awaitingCommandUntil = 0L
                executeCommand(command)
            }
        } else if (System.currentTimeMillis() < awaitingCommandUntil) {
            awaitingCommandUntil = 0L
            executeCommand(text)
        }
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ").trim()

    private fun executeCommand(command: String) {
        val c = command.lowercase(Locale.ROOT)
        when {
            c.contains("stop listening") || c.contains("stop remesh") -> {
                speak("REMESH is stopping.")
                handler.postDelayed({ stopSelf() }, 1200L)
            }
            c.contains("play store") || c.contains("google play") -> launchPackage("com.android.vending", "Google Play")
            c.contains("spotify") -> launchPackage("com.spotify.music", "Spotify")
            c.contains("youtube") -> launchPackage("com.google.android.youtube", "YouTube")
            c.contains("chrome") || c.contains("browser") -> launchPackage("com.android.chrome", "Chrome")
            c.contains("settings") -> launchPackage("com.android.settings", "Settings")
            c.startsWith("open ") || c.startsWith("launch ") || c.startsWith("start ") || c.contains("തുറക്ക") -> {
                val name = c.removePrefix("open ").removePrefix("launch ").removePrefix("start ")
                    .replace("തുറക്കൂ", "").replace("തുറക്ക", "").trim()
                launchByLabel(name)
            }
            c.contains("time") -> speak("The time is " + java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(java.util.Date()))
            else -> speak("I heard you. Try open followed by an installed app name.")
        }
    }

    private fun launchPackage(packageName: String, label: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch == null) { speak("$label is not installed on this phone."); return }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { startActivity(launch); speak("Opening $label.") }
        catch (e: Exception) {
            Log.w(TAG, "Background launch blocked for $label", e)
            speak("$label is ready. Android may require you to unlock the phone or tap its notification.")
            showLaunchNotification(label, launch)
        }
    }

    private fun launchByLabel(name: String) {
        val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val match = apps.firstOrNull { it.loadLabel(packageManager).toString().lowercase(Locale.ROOT) == name }
            ?: apps.firstOrNull {
                val label = it.loadLabel(packageManager).toString().lowercase(Locale.ROOT)
                label.contains(name) || name.contains(label)
            }
        if (match == null) {
            val aliases = mapOf("play store" to "com.android.vending", "google play" to "com.android.vending",
                "phone" to "com.android.dialer", "camera" to "com.oplus.camera")
            val pkg = aliases[name]
            if (pkg != null) launchPackage(pkg, name) else speak("I couldn't find an installed app named $name.")
            return
        }
        val intent = packageManager.getLaunchIntentForPackage(match.activityInfo.packageName)
        if (intent == null) { speak("I couldn't launch $name."); return }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { startActivity(intent); speak("Opening " + match.loadLabel(packageManager).toString() + ".") }
        catch (e: Exception) {
            Log.w(TAG, "Background app launch blocked", e)
            showLaunchNotification(match.loadLabel(packageManager).toString(), intent)
        }
    }

    private fun showLaunchNotification(label: String, launchIntent: Intent) {
        val pending = PendingIntent.getActivity(this, label.hashCode(), launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Open $label")
            .setContentText("Tap to open this app").setContentIntent(pending).setAutoCancel(true).build()
        getSystemService(NotificationManager::class.java).notify(label.hashCode(), notification)
    }

    private fun speak(message: String) {
        speaking = true
        recognizer?.cancel()
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "remesh-response")
        handler.postDelayed({ speaking = false; startRecognition() }, 1800L)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val mlStatus = tts?.setLanguage(Locale("ml", "IN")) ?: TextToSpeech.LANG_MISSING_DATA
            if (mlStatus < TextToSpeech.LANG_AVAILABLE) tts?.language = Locale("en", "IN")
        }
    }

    private fun stopListening() {
        listening = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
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
        private const val CHANNEL_ID = "remesh_voice"
        private const val NOTIFICATION_ID = 2002
        private const val COMMAND_WINDOW_MS = 9000L
        private const val TAG = "REMESH"
    }
}
