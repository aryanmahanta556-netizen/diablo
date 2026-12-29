package com.example.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.PreferencesRepository
import com.example.security.CryptoManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class WakeWordState {
    OFF,
    LISTENING_ON_DEVICE,
    UNAVAILABLE,
    ERROR
}

data class WakeWordStatus(
    val state: WakeWordState = WakeWordState.OFF,
    val detail: String = "Off"
)

/**
 * On-device "Hey Diablo" microphone foreground service.
 *
 * PRIVACY & SECURITY GUARANTEES:
 * - Strictly requires Android's guaranteed on-device SpeechRecognizer
 *   (`SpeechRecognizer.createOnDeviceSpeechRecognizer`, API 31+). It NEVER falls back
 *   to cloud speech recognition, so ZERO audio leaves the phone before the wake word.
 * - Shows a permanent ongoing notification with an immediate "Turn Off" action.
 * - Started only while the app is open/visible (Android 14+ foreground microphone rule).
 * - Waking DIABLO opens MainActivity normally and NEVER bypasses App Lock or approvals.
 */
class WakeWordService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isStopping = false
    private var lastTriggerMs = 0L
    private var serviceStartedAtMs = 0L
    private var lastWakeLockRenewMs = 0L

    private val restartRunnable = Runnable {
        if (!isStopping) startListeningCycle()
    }

    private val wakeLockRenewRunnable = object : Runnable {
        override fun run() {
            if (isStopping) return
            renewWakeLock(force = true)
            updateListeningStatus()
            mainHandler.postDelayed(this, WAKELOCK_RENEW_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            isStopping = true
            serviceScope.launch {
                runCatching {
                    PreferencesRepository(applicationContext, CryptoManager())
                        .setWakeWordEnabled(false)
                }
            }
            shutdownAndStopSelf("Turned off from notification")
            return START_NOT_STICKY
        }

        if (intent == null || intent.action != ACTION_START) {
            // System restart or missing explicit foreground start — never start mic from background.
            Log.i(TAG, "Ignoring non-explicit/system restart (action=${intent?.action}); prompting user to reopen DIABLO.")
            showResumeNotification("Wake word listening paused. Open DIABLO to resume \"Hey Diablo\".")
            _status.value = WakeWordStatus(
                WakeWordState.OFF,
                "Paused — open DIABLO to resume listening"
            )
            stopSelf()
            return START_NOT_STICKY
        }

        // Verify microphone permission before calling startForeground(MICROPHONE).
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
            _status.value = WakeWordStatus(WakeWordState.ERROR, "Microphone permission is required.")
            stopSelf()
            return START_NOT_STICKY
        }

        // Verify guaranteed ON-DEVICE recognition (Android 12+ / API 31+).
        if (!isOnDeviceAvailable(this)) {
            _status.value = WakeWordStatus(
                WakeWordState.UNAVAILABLE,
                "On-device speech recognition is not installed on this phone. No cloud fallback is used for privacy."
            )
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification("Listening locally for \"Hey Diablo\"...")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    } else {
                        0
                    }
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            // Catches ForegroundServiceStartNotAllowedException, SecurityException, etc. on Android 12+.
            Log.w(TAG, "Blocked from starting microphone foreground service", e)
            showResumeNotification("Open DIABLO to resume \"Hey Diablo\" listening.")
            _status.value = WakeWordStatus(
                WakeWordState.OFF,
                "Paused — open DIABLO to resume listening"
            )
            stopSelf()
            return START_NOT_STICKY
        }

        clearResumeNotification(this)
        if (serviceStartedAtMs == 0L) {
            serviceStartedAtMs = System.currentTimeMillis()
        }
        renewWakeLock(force = true)
        mainHandler.removeCallbacks(wakeLockRenewRunnable)
        mainHandler.postDelayed(wakeLockRenewRunnable, WAKELOCK_RENEW_INTERVAL_MS)
        isStopping = false
        updateListeningStatus()
        mainHandler.post { startListeningCycle() }
        return START_NOT_STICKY
    }

    private fun renewWakeLock(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && lastWakeLockRenewMs > 0L && now - lastWakeLockRenewMs < WAKELOCK_MIN_REFRESH_GAP_MS) {
            return
        }
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            if (wakeLock == null) {
                wakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "DIABLO:OnDeviceWakeWordLock"
                )?.apply { setReferenceCounted(false) }
            }
            // Re-acquire before the 60m safety cap so listening continues past one hour indefinitely.
            wakeLock?.acquire(WAKELOCK_TIMEOUT_MS)
            lastWakeLockRenewMs = now
        }.onFailure { err ->
            Log.w(TAG, "Failed to renew wake lock", err)
        }
    }

    private fun updateListeningStatus() {
        val elapsedMin = ((System.currentTimeMillis() - serviceStartedAtMs) / 60_000L).coerceAtLeast(0L)
        val duration = when {
            elapsedMin >= 60L -> " • ${elapsedMin / 60L}h ${elapsedMin % 60L}m"
            elapsedMin >= 1L -> " • ${elapsedMin}m"
            else -> ""
        }
        _status.value = WakeWordStatus(
            WakeWordState.LISTENING_ON_DEVICE,
            "Active on-device$duration • no audio leaves phone"
        )
    }

    private fun startListeningCycle() {
        if (isStopping) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        renewWakeLock(force = false)
        try {
            destroyRecognizer()
            val sr = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    if (isStopping) return
                    val delayMs = when (error) {
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1200L
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            _status.value = WakeWordStatus(WakeWordState.ERROR, "Microphone permission revoked.")
                            shutdownAndStopSelf("Permission revoked")
                            return
                        }
                        else -> 650L
                    }
                    scheduleRestart(delayMs)
                }

                override fun onResults(results: Bundle?) {
                    handleMatches(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
                    scheduleRestart(350L)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    handleMatches(partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            recognizer = sr
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            sr.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "On-device wake word recognizer failed", e)
            _status.value = WakeWordStatus(
                WakeWordState.ERROR,
                e.localizedMessage ?: "On-device wake word error."
            )
            scheduleRestart(2500L)
        }
    }

    private fun handleMatches(matches: ArrayList<String>?) {
        if (matches.isNullOrEmpty() || isStopping) return
        val matched = matches.any { raw ->
            val norm = raw.lowercase().replace(Regex("[^a-z0-9\\s\\u0900-\\u09ff]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            WAKE_PHRASES.any { phrase -> norm.contains(phrase) }
        }
        if (matched) {
            val now = System.currentTimeMillis()
            if (now - lastTriggerMs < TRIGGER_COOLDOWN_MS) return
            lastTriggerMs = now
            Log.i(TAG, "On-device wake word detected")
            onWakeWordDetected()
        }
    }

    private fun onWakeWordDetected() {
        // Bring DIABLO forward; MainActivity ALWAYS enforces App Lock & approvals.
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            putExtra(EXTRA_WAKE_WORD_TRIGGERED, true)
        }
        val pending = PendingIntent.getActivity(
            this,
            101,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Post a high-priority full-screen wake alert so screen-off wake works reliably on Android 10+.
        val wakeNotification = NotificationCompat.Builder(this, WAKE_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_diablo_tile)
            .setContentTitle("DIABLO heard \"Hey Diablo\"")
            .setContentText("Tap or unlock to speak with DIABLO")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(15_000L)
            .setContentIntent(pending)
            .setFullScreenIntent(pending, true)
            .build()

        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(WAKE_ALERT_NOTIFICATION_ID, wakeNotification)

        // Also attempt direct launch when screen is already on or allowed by the OS.
        val pm = getSystemService(PowerManager::class.java)
        if (pm?.isInteractive == true) {
            runCatching { startActivity(launchIntent) }
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        if (!isStopping) mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun destroyRecognizer() {
        runCatching {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun shutdownAndStopSelf(reason: String) {
        isStopping = true
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.removeCallbacks(wakeLockRenewRunnable)
        serviceStartedAtMs = 0L
        lastWakeLockRenewMs = 0L
        mainHandler.post { destroyRecognizer() }
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        _status.value = WakeWordStatus(WakeWordState.OFF, reason)
        clearResumeNotification(this)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        isStopping = true
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.removeCallbacks(wakeLockRenewRunnable)
        serviceStartedAtMs = 0L
        lastWakeLockRenewMs = 0L
        destroyRecognizer()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        if (_status.value.state == WakeWordState.LISTENING_ON_DEVICE) {
            _status.value = WakeWordStatus(WakeWordState.OFF, "Off")
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ongoingChannel = NotificationChannel(
                CHANNEL_ID,
                "DIABLO Wake Word",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Permanent notification while on-device 'Hey Diablo' wake word listening is active."
                setShowBadge(false)
            }
            val wakeAlertChannel = NotificationChannel(
                WAKE_ALERT_CHANNEL_ID,
                "DIABLO Wake Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen alert when 'Hey Diablo' is heard with the screen off. Never bypasses App Lock."
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
            }
            nm?.createNotificationChannel(ongoingChannel)
            nm?.createNotificationChannel(wakeAlertChannel)
        }
    }

    private fun buildNotification(
        text: String,
        contentIntent: PendingIntent? = null
    ): Notification {
        val openApp = contentIntent ?: PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, WakeWordService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_diablo_tile)
            .setContentTitle("DIABLO Wake Word Active")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openApp)
            .addAction(0, "Turn Off", stopPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun showResumeNotification(message: String) {
        val openApp = PendingIntent.getActivity(
            this,
            102,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_diablo_tile)
            .setContentTitle("Open DIABLO to resume listening")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            getSystemService(NotificationManager::class.java)
                ?.notify(RESUME_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val TAG = "WakeWordService"
        private const val CHANNEL_ID = "diablo_wake_word"
        private const val WAKE_ALERT_CHANNEL_ID = "diablo_wake_alert"
        private const val NOTIFICATION_ID = 4201
        const val WAKE_ALERT_NOTIFICATION_ID = 4202
        const val RESUME_NOTIFICATION_ID = 4203
        private const val TRIGGER_COOLDOWN_MS = 4_000L
        private const val WAKELOCK_TIMEOUT_MS = 60L * 60L * 1000L
        private const val WAKELOCK_RENEW_INTERVAL_MS = 40L * 60L * 1000L
        private const val WAKELOCK_MIN_REFRESH_GAP_MS = 20L * 60L * 1000L

        const val ACTION_START = "com.example.action.WAKE_WORD_START"
        const val ACTION_STOP = "com.example.action.WAKE_WORD_STOP"
        const val EXTRA_WAKE_WORD_TRIGGERED = "diablo_wake_word_triggered"

        private val WAKE_PHRASES = listOf(
            "hey diablo", "hi diablo", "hello diablo", "ok diablo", "okay diablo",
            "hey diavolo", "hey deablo",
            "हे डियाब्लो", "হে ডায়াব্লো"
        )

        private val _status = MutableStateFlow(WakeWordStatus())
        val status: StateFlow<WakeWordStatus> = _status.asStateFlow()

        fun isOnDeviceAvailable(context: Context): Boolean {
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        }

        fun canUseFullScreenIntent(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true
            } else {
                true
            }
        }

        fun isIgnoringBatteryOptimizations(context: Context): Boolean {
            return context.getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(context.packageName) == true
        }

        fun openFullScreenIntentSettings(context: Context) {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            } else {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openBatteryOptimizationSettings(context: Context) {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openDefaultAssistantSettings(context: Context) {
            val intent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun clearWakeAlert(context: Context) {
            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm?.cancel(WAKE_ALERT_NOTIFICATION_ID)
                nm?.cancel(RESUME_NOTIFICATION_ID)
            }
        }

        fun clearResumeNotification(context: Context) {
            runCatching {
                context.getSystemService(NotificationManager::class.java)
                    ?.cancel(RESUME_NOTIFICATION_ID)
            }
        }

        fun start(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_START }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
