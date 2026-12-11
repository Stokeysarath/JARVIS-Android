package com.example.scheduling

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.core.di.JarvisContainer
import com.example.memory.ReminderDao
import com.example.memory.ReminderEntity
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val reminderId = inputData.getLong(KEY_REMINDER_ID, -1L)
        val title = inputData.getString(KEY_TITLE) ?: "Jarvis Reminder"
        val notes = inputData.getString(KEY_NOTES) ?: ""

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(
                    TimerEngine.CHANNEL_ID,
                    applicationContext.getString(R.string.notification_channel_timers),
                    NotificationManager.IMPORTANCE_HIGH
                )
                nm.createNotificationChannel(ch)
            }
            val notification = NotificationCompat.Builder(applicationContext, TimerEngine.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Reminder: $title")
                .setContentText(notes.ifBlank { "Scheduled reminder from Jarvis." })
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            nm.notify(reminderId.toInt() + 7000, notification)
        }

        if (reminderId > 0) {
            val container = JarvisContainer.getInstance(applicationContext)
            container.reminderEngine.markCompleted(reminderId)
        }
        return Result.success()
    }

    companion object {
        const val KEY_REMINDER_ID = "reminder_id"
        const val KEY_TITLE = "title"
        const val KEY_NOTES = "notes"
    }
}

class ReminderEngine(
    private val context: Context,
    private val reminderDao: ReminderDao
) {
    val reminders: Flow<List<ReminderEntity>> = reminderDao.observeAll()

    suspend fun createReminder(
        title: String,
        triggerAtMillis: Long,
        notes: String = ""
    ): Pair<ReminderEntity, String> {
        val cleanTitle = title.ifBlank { "Reminder" }
        val delayMs = (triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(1000L)

        val entity = ReminderEntity(
            title = cleanTitle,
            notes = notes,
            triggerAtMillis = triggerAtMillis
        )
        val id = reminderDao.insert(entity)

        val input = Data.Builder()
            .putLong(ReminderWorker.KEY_REMINDER_ID, id)
            .putString(ReminderWorker.KEY_TITLE, cleanTitle)
            .putString(ReminderWorker.KEY_NOTES, notes)
            .build()

        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(input)
            .build()

        WorkManager.getInstance(context).enqueue(request)
        val updated = entity.copy(id = id, workRequestId = request.id.toString())
        reminderDao.update(updated)

        val formatted = SimpleDateFormat("EEE, MMM d 'at' h:mm a", Locale.getDefault())
            .format(Date(triggerAtMillis))
        return updated to "Reminder \"$cleanTitle\" scheduled for $formatted."
    }

    suspend fun markCompleted(id: Long) {
        val existing = reminderDao.getById(id) ?: return
        existing.workRequestId?.let { uuidStr ->
            runCatching { WorkManager.getInstance(context).cancelWorkById(UUID.fromString(uuidStr)) }
        }
        reminderDao.update(existing.copy(completed = true))
    }

    suspend fun deleteReminder(id: Long) {
        val existing = reminderDao.getById(id)
        existing?.workRequestId?.let { uuidStr ->
            runCatching { WorkManager.getInstance(context).cancelWorkById(UUID.fromString(uuidStr)) }
        }
        reminderDao.deleteById(id)
    }
}
