package com.example.scheduling

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.core.di.JarvisContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmAlertReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
        val label = intent.getStringExtra(EXTRA_ALARM_LABEL) ?: "Jarvis Alarm"
        val timeText = intent.getStringExtra(EXTRA_ALARM_TIME) ?: ""

        when (intent.action) {
            ACTION_DISMISS -> {
                stopActiveRingtone()
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(NOTIFICATION_BASE_ID + alarmId.toInt())
                return
            }
            ACTION_SNOOZE -> {
                stopActiveRingtone()
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(NOTIFICATION_BASE_ID + alarmId.toInt())
                if (alarmId > 0) {
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            JarvisContainer.getInstance(context.applicationContext)
                                .alarmEngine.snoozeAlarm(alarmId, 10)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
                return
            }
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (alarmId > 0) {
                    JarvisContainer.getInstance(context.applicationContext)
                        .alarmEngine.handleAlarmFired(alarmId)
                }
                showAlarmNotification(context, alarmId, label, timeText)
                playAlarmSound(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showAlarmNotification(
        context: Context,
        alarmId: Long,
        label: String,
        timeText: String
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_alarms),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                description = "High-priority Jarvis alarm alerts"
            }
            nm.createNotificationChannel(channel)
        }

        val fullScreenIntent = Intent(context, AlarmAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_ALARM_LABEL, label)
            putExtra(EXTRA_ALARM_TIME, timeText)
        }
        val fullScreenPending = PendingIntent.getActivity(
            context,
            alarmId.toInt() + 20_000,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePending = PendingIntent.getBroadcast(
            context,
            alarmId.toInt() + 30_000,
            Intent(context, AlarmAlertReceiver::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_ALARM_LABEL, label)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPending = PendingIntent.getBroadcast(
            context,
            alarmId.toInt() + 40_000,
            Intent(context, AlarmAlertReceiver::class.java).apply {
                action = ACTION_DISMISS
                putExtra(EXTRA_ALARM_ID, alarmId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(label)
            .setContentText(if (timeText.isNotBlank()) "Alarm • $timeText" else "Jarvis alarm ringing")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(false)
            .setOngoing(true)
            .addAction(0, "Snooze 10m", snoozePending)
            .addAction(0, "Dismiss", dismissPending)
            .setContentIntent(fullScreenPending)

        if (JarvisContainer.getInstance(context.applicationContext).permissionManager.canUseFullScreenIntent()) {
            builder.setFullScreenIntent(fullScreenPending, true)
        }

        nm.notify(NOTIFICATION_BASE_ID + alarmId.toInt(), builder.build())
    }

    private fun playAlarmSound(context: Context) {
        stopActiveRingtone()
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            }
            ringtone.play()
            activeRingtone = ringtone
        }
    }

    companion object {
        const val CHANNEL_ID = "jarvis_alarms_channel"
        const val NOTIFICATION_BASE_ID = 5000
        const val ACTION_ALARM_FIRED = "com.example.jarvis.ALARM_FIRED"
        const val ACTION_SNOOZE = "com.example.jarvis.ALARM_SNOOZE"
        const val ACTION_DISMISS = "com.example.jarvis.ALARM_DISMISS"
        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_ALARM_LABEL = "alarm_label"
        const val EXTRA_ALARM_TIME = "alarm_time"

        @Volatile
        private var activeRingtone: Ringtone? = null

        fun stopActiveRingtone() {
            runCatching { activeRingtone?.stop() }
            activeRingtone = null
        }
    }
}
