package com.example.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.core.permissions.PermissionManager
import com.example.memory.AlarmDao
import com.example.memory.AlarmEntity
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class AlarmScheduleResult(
    val success: Boolean,
    val alarm: AlarmEntity? = null,
    val message: String,
    val exactPermissionMissing: Boolean = false
)

class AlarmEngine(
    private val context: Context,
    private val alarmDao: AlarmDao,
    private val permissionManager: PermissionManager
) {
    val alarms: Flow<List<AlarmEntity>> = alarmDao.observeAll()

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    suspend fun createAlarm(
        hour: Int,
        minute: Int,
        label: String = "Jarvis Alarm",
        dayOffset: Int? = null,
        weekdaysMask: Int = 0
    ): AlarmScheduleResult {
        if (hour !in 0..23 || minute !in 0..59) {
            return AlarmScheduleResult(false, message = "Invalid alarm time ($hour:$minute).")
        }
        val triggerAt = computeNextTriggerMillis(
            hour = hour,
            minute = minute,
            dayOffset = dayOffset,
            weekdaysMask = weekdaysMask
        )
        val cleanLabel = label.ifBlank { "Jarvis Alarm" }
        val draft = AlarmEntity(
            label = cleanLabel,
            hour = hour,
            minute = minute,
            daysOfWeekMask = weekdaysMask,
            triggerAtMillis = triggerAt,
            enabled = true
        )
        val insertedId = alarmDao.insert(draft)
        val saved = draft.copy(id = insertedId)
        return scheduleSystemAlarm(saved)
    }

    suspend fun updateAlarm(alarm: AlarmEntity): AlarmScheduleResult {
        val nextTrigger = if (alarm.enabled) {
            computeNextTriggerMillis(alarm.hour, alarm.minute, null, alarm.daysOfWeekMask)
        } else {
            alarm.triggerAtMillis
        }
        val updated = alarm.copy(triggerAtMillis = nextTrigger, snoozedUntilMillis = null)
        alarmDao.update(updated)
        return if (updated.enabled) {
            scheduleSystemAlarm(updated)
        } else {
            cancelSystemAlarm(updated.id)
            AlarmScheduleResult(true, updated, "Alarm disabled.")
        }
    }

    suspend fun toggleAlarm(id: Long, enabled: Boolean): AlarmScheduleResult {
        val existing = alarmDao.getById(id) ?: return AlarmScheduleResult(false, message = "Alarm not found.")
        return updateAlarm(existing.copy(enabled = enabled))
    }

    suspend fun deleteAlarm(id: Long): AlarmScheduleResult {
        cancelSystemAlarm(id)
        alarmDao.deleteById(id)
        return AlarmScheduleResult(true, message = "Alarm deleted.")
    }

    suspend fun cancelMatchingAlarm(hour: Int?, minute: Int?, labelQuery: String?): AlarmScheduleResult {
        val enabledList = alarmDao.getEnabledAlarms()
        val match = enabledList.firstOrNull { alarm ->
            val timeMatch = hour != null && alarm.hour == hour && (minute == null || alarm.minute == minute)
            val labelMatch = !labelQuery.isNullOrBlank() && alarm.label.contains(labelQuery, ignoreCase = true)
            timeMatch || labelMatch
        } ?: return AlarmScheduleResult(false, message = "No matching active alarm was found.")

        cancelSystemAlarm(match.id)
        alarmDao.update(match.copy(enabled = false, snoozedUntilMillis = null))
        return AlarmScheduleResult(true, match, "Cancelled ${formatTime(match.hour, match.minute)} alarm (${match.label}).")
    }

    suspend fun snoozeAlarm(id: Long, minutes: Int = 10): AlarmScheduleResult {
        val existing = alarmDao.getById(id) ?: return AlarmScheduleResult(false, message = "Alarm not found.")
        val snoozeTime = System.currentTimeMillis() + minutes * 60_000L
        val updated = existing.copy(enabled = true, snoozedUntilMillis = snoozeTime, triggerAtMillis = snoozeTime)
        alarmDao.update(updated)
        return scheduleSystemAlarm(updated)
    }

    suspend fun handleAlarmFired(id: Long) {
        val existing = alarmDao.getById(id) ?: return
        if (existing.daysOfWeekMask == 0) {
            alarmDao.update(existing.copy(enabled = false, snoozedUntilMillis = null))
        } else {
            val next = computeNextTriggerMillis(
                hour = existing.hour,
                minute = existing.minute,
                dayOffset = 1,
                weekdaysMask = existing.daysOfWeekMask
            )
            val updated = existing.copy(triggerAtMillis = next, snoozedUntilMillis = null)
            alarmDao.update(updated)
            scheduleSystemAlarm(updated)
        }
    }

    suspend fun rescheduleAllEnabledAlarms() {
        val enabled = alarmDao.getEnabledAlarms()
        val now = System.currentTimeMillis()
        for (alarm in enabled) {
            val trigger = if (alarm.snoozedUntilMillis != null && alarm.snoozedUntilMillis > now) {
                alarm.snoozedUntilMillis
            } else if (alarm.triggerAtMillis > now) {
                alarm.triggerAtMillis
            } else {
                computeNextTriggerMillis(alarm.hour, alarm.minute, null, alarm.daysOfWeekMask)
            }
            val updated = alarm.copy(triggerAtMillis = trigger)
            alarmDao.update(updated)
            scheduleSystemAlarm(updated)
        }
    }

    private fun scheduleSystemAlarm(alarm: AlarmEntity): AlarmScheduleResult {
        val am = alarmManager ?: return AlarmScheduleResult(false, alarm, "AlarmManager unavailable.")
        val canExact = permissionManager.canScheduleExactAlarms()
        val fireIntent = PendingIntent.getBroadcast(
            context,
            alarm.id.toInt(),
            Intent(context, AlarmAlertReceiver::class.java).apply {
                action = AlarmAlertReceiver.ACTION_ALARM_FIRED
                putExtra(AlarmAlertReceiver.EXTRA_ALARM_ID, alarm.id)
                putExtra(AlarmAlertReceiver.EXTRA_ALARM_LABEL, alarm.label)
                putExtra(AlarmAlertReceiver.EXTRA_ALARM_TIME, formatTime(alarm.hour, alarm.minute))
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formattedDate = SimpleDateFormat("EEE, MMM d 'at' h:mm a", Locale.getDefault())
            .format(Date(alarm.triggerAtMillis))

        return if (canExact) {
            val showIntent = PendingIntent.getActivity(
                context,
                alarm.id.toInt() + 10_000,
                Intent(context, AlarmAlertActivity::class.java).apply {
                    putExtra(AlarmAlertReceiver.EXTRA_ALARM_ID, alarm.id)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val info = AlarmManager.AlarmClockInfo(alarm.triggerAtMillis, showIntent)
            am.setAlarmClock(info, fireIntent)
            AlarmScheduleResult(
                success = true,
                alarm = alarm,
                message = "Exact alarm \"${alarm.label}\" scheduled for $formattedDate."
            )
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.triggerAtMillis, fireIntent)
            AlarmScheduleResult(
                success = true,
                alarm = alarm,
                message = "Alarm \"${alarm.label}\" saved for $formattedDate (inexact until Exact Alarm permission is granted).",
                exactPermissionMissing = true
            )
        }
    }

    private fun cancelSystemAlarm(alarmId: Long) {
        val am = alarmManager ?: return
        val pending = PendingIntent.getBroadcast(
            context,
            alarmId.toInt(),
            Intent(context, AlarmAlertReceiver::class.java).apply {
                action = AlarmAlertReceiver.ACTION_ALARM_FIRED
            },
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            am.cancel(pending)
            pending.cancel()
        }
    }

    companion object {
        fun computeNextTriggerMillis(
            hour: Int,
            minute: Int,
            dayOffset: Int?,
            weekdaysMask: Int,
            nowMillis: Long = System.currentTimeMillis()
        ): Long {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            if (dayOffset != null && dayOffset > 0) {
                cal.add(Calendar.DAY_OF_YEAR, dayOffset)
                return cal.timeInMillis
            }

            if (weekdaysMask == 0) {
                if (cal.timeInMillis <= nowMillis) {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                }
                return cal.timeInMillis
            }

            // Repeating weekdays mask: Bit 0 = Mon ... Bit 6 = Sun
            for (offset in 0..7) {
                val candidate = (cal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, offset)
                }
                if (candidate.timeInMillis <= nowMillis) continue
                val bitIndex = when (candidate.get(Calendar.DAY_OF_WEEK)) {
                    Calendar.MONDAY -> 0
                    Calendar.TUESDAY -> 1
                    Calendar.WEDNESDAY -> 2
                    Calendar.THURSDAY -> 3
                    Calendar.FRIDAY -> 4
                    Calendar.SATURDAY -> 5
                    Calendar.SUNDAY -> 6
                    else -> 0
                }
                if ((weekdaysMask and (1 shl bitIndex)) != 0) {
                    return candidate.timeInMillis
                }
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
            return cal.timeInMillis
        }

        fun formatTime(hour: Int, minute: Int): String {
            val amPm = if (hour < 12) "AM" else "PM"
            val h12 = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            return String.format(Locale.US, "%d:%02d %s", h12, minute, amPm)
        }

        fun weekdaysMaskFromCsv(csv: String): Int {
            if (csv.isBlank()) return 0
            var mask = 0
            csv.split(",").map { it.trim().uppercase(Locale.US) }.forEach { token ->
                val bit = when {
                    token.startsWith("MON") -> 0
                    token.startsWith("TUE") -> 1
                    token.startsWith("WED") -> 2
                    token.startsWith("THU") -> 3
                    token.startsWith("FRI") -> 4
                    token.startsWith("SAT") -> 5
                    token.startsWith("SUN") -> 6
                    else -> -1
                }
                if (bit >= 0) mask = mask or (1 shl bit)
            }
            return mask
        }
    }
}
