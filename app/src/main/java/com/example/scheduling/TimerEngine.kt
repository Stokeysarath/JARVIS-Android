package com.example.scheduling

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class JarvisTimerItem(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val isRunning: Boolean = true,
    val isCompleted: Boolean = false
)

class TimerEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerJob: Job? = null

    private val _timers = MutableStateFlow<List<JarvisTimerItem>>(emptyList())
    val timers: StateFlow<List<JarvisTimerItem>> = _timers.asStateFlow()

    fun startTimer(durationSeconds: Int, label: String = "Jarvis Timer"): JarvisTimerItem {
        val safeDuration = durationSeconds.coerceAtLeast(1)
        val item = JarvisTimerItem(
            label = label.ifBlank { "Jarvis Timer" },
            totalSeconds = safeDuration,
            remainingSeconds = safeDuration,
            isRunning = true
        )
        _timers.value = _timers.value + item
        ensureTickerRunning()
        return item
    }

    fun pauseOrResume(id: String) {
        _timers.value = _timers.value.map { timer ->
            if (timer.id == id && !timer.isCompleted) {
                timer.copy(isRunning = !timer.isRunning)
            } else timer
        }
        ensureTickerRunning()
    }

    fun resetTimer(id: String) {
        _timers.value = _timers.value.map { timer ->
            if (timer.id == id) {
                timer.copy(remainingSeconds = timer.totalSeconds, isRunning = false, isCompleted = false)
            } else timer
        }
    }

    fun cancelTimer(id: String) {
        _timers.value = _timers.value.filterNot { it.id == id }
    }

    fun cancelAllTimers(): Int {
        val count = _timers.value.size
        _timers.value = emptyList()
        return count
    }

    private fun ensureTickerRunning() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (_timers.value.any { it.isRunning && !it.isCompleted }) {
                delay(1000L)
                val completedNow = mutableListOf<JarvisTimerItem>()
                _timers.value = _timers.value.map { timer ->
                    if (timer.isRunning && !timer.isCompleted) {
                        val next = (timer.remainingSeconds - 1).coerceAtLeast(0)
                        if (next == 0) {
                            val done = timer.copy(remainingSeconds = 0, isRunning = false, isCompleted = true)
                            completedNow.add(done)
                            done
                        } else {
                            timer.copy(remainingSeconds = next)
                        }
                    } else timer
                }
                completedNow.forEach { notifyTimerDone(it) }
            }
        }
    }

    private fun notifyTimerDone(timer: JarvisTimerItem) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_timers),
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(ch)
        }
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Timer Complete")
            .setContentText("${timer.label} has finished.")
            .setSound(sound)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(timer.id.hashCode(), notif)
    }

    companion object {
        const val CHANNEL_ID = "jarvis_timers_reminders"

        fun formatSeconds(totalSec: Int): String {
            val h = totalSec / 3600
            val m = (totalSec % 3600) / 60
            val s = totalSec % 60
            return if (h > 0) {
                String.format("%02d:%02d:%02d", h, m, s)
            } else {
                String.format("%02d:%02d", m, s)
            }
        }
    }
}
