package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.di.JarvisContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class JarvisForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeCollectorJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopWakeService()
                return START_NOT_STICKY
            }
            ACTION_TRIGGER_COMMAND -> {
                val container = JarvisContainer.getInstance(applicationContext)
                container.voiceEngine.beginCommandListening()
                return START_STICKY
            }
        }

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMic) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification("Listening for wake phrase...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val container = JarvisContainer.getInstance(applicationContext)
        serviceScope.launch {
            val settings = container.settingsStore.current()
            container.voiceEngine.wakeWordEngine.configure(
                phrase = settings.wakePhrase,
                newSensitivity = settings.wakeWordSensitivity
            )
            container.voiceEngine.wakeWordEngine.startListening()
        }

        wakeCollectorJob?.cancel()
        wakeCollectorJob = serviceScope.launch {
            container.voiceEngine.wakeWordEngine.wakeDetections.collectLatest { phrase ->
                updateNotification("Wake phrase \"$phrase\" detected — activating mic")
                container.voiceEngine.speakAndMaybeResumeWake(
                    text = "Yes, I'm listening.",
                    voiceOutputEnabled = container.settingsStore.current().voiceOutputEnabled,
                    shouldResumeWakeWord = false
                )
                container.voiceEngine.beginCommandListening()
            }
        }

        return START_STICKY
    }

    private fun stopWakeService() {
        val container = JarvisContainer.getInstance(applicationContext)
        container.voiceEngine.wakeWordEngine.stopListening()
        serviceScope.launch {
            container.settingsStore.setWakeWordEnabled(false)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateNotification(statusText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    private fun buildNotification(statusText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JarvisForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val listenNowIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, JarvisForegroundService::class.java).setAction(ACTION_TRIGGER_COMMAND),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Jarvis Wake-Word Active")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "Listen Now", listenNowIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_wakeword),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent indicator while Jarvis wake-word microphone service is active."
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        wakeCollectorJob?.cancel()
        JarvisContainer.getInstance(applicationContext).voiceEngine.wakeWordEngine.stopListening()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "jarvis_wake_word_channel"
        const val NOTIFICATION_ID = 4101
        const val ACTION_START = "com.example.jarvis.ACTION_START_WAKE"
        const val ACTION_STOP = "com.example.jarvis.ACTION_STOP_WAKE"
        const val ACTION_TRIGGER_COMMAND = "com.example.jarvis.ACTION_TRIGGER_CMD"

        fun start(context: Context) {
            val intent = Intent(context, JarvisForegroundService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, JarvisForegroundService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
