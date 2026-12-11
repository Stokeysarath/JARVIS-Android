package com.example.memory

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversation_messages")
data class ConversationMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String = "default",
    val role: String, // "user", "jarvis", "system"
    val content: String,
    val actionSummary: String? = null,
    val verified: Boolean? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "memory_facts")
data class MemoryFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // "preference", "context", "habit"
    val key: String,
    val value: String,
    val approvedByUser: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val hour: Int,
    val minute: Int,
    val daysOfWeekMask: Int = 0, // Bit 0 = Mon ... Bit 6 = Sun; 0 = one-shot
    val triggerAtMillis: Long,
    val enabled: Boolean = true,
    val snoozedUntilMillis: Long? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    val triggerAtMillis: Long,
    val completed: Boolean = false,
    val workRequestId: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goal: String,
    val stepsSummary: String,
    val succeeded: Boolean,
    val verificationNote: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_usage")
data class AppUsageEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val launchCount: Int = 0,
    val lastLaunchedMs: Long = System.currentTimeMillis()
)
