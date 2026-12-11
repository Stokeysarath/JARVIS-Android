package com.example.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

enum class CloudMemoryCategory {
    preference,
    context,
    shortcut,
    routine;

    companion object {
        fun fromRaw(raw: String?): CloudMemoryCategory =
            entries.firstOrNull { it.name == raw } ?: preference
    }
}

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val preferredWakePhrase: String? = null,
    val preferredModel: String? = null,
    @ServerTimestampFallback
    @com.google.firebase.firestore.ServerTimestamp
    val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp
    val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> {
        val raw = mapOf<String, Any?>(
            "userId" to uid,
            "displayName" to displayName.trim().ifBlank { "Jarvis Operator" }.take(80),
            "preferredWakePhrase" to preferredWakePhrase?.trim()?.takeIf { it.length >= 2 }?.take(60),
            "preferredModel" to preferredModel?.trim()?.takeIf { it.length >= 3 }?.take(80),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class CloudMemory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = CloudMemoryCategory.preference.name,
    val memoryKey: String = "",
    val memoryValue: String = "",
    @com.google.firebase.firestore.ServerTimestamp
    val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp
    val updatedAt: Timestamp? = null
) {
    val safeCategory: CloudMemoryCategory
        get() = CloudMemoryCategory.fromRaw(category)

    fun toCreateMap(uid: String): Map<String, Any> {
        val normalizedCategory = CloudMemoryCategory.fromRaw(category).name
        return mapOf(
            "userId" to uid,
            "category" to normalizedCategory,
            "memoryKey" to memoryKey.trim().take(80),
            "memoryValue" to memoryValue.trim().take(500),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudReminder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String? = null,
    val completed: Boolean = false,
    val triggerAtMs: Long = 0L,
    @com.google.firebase.firestore.ServerTimestamp
    val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp
    val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> {
        val raw = mapOf<String, Any?>(
            "userId" to uid,
            "title" to title.trim().take(160),
            "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
            "completed" to completed,
            "triggerAtMs" to triggerAtMs.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

// Marker annotation placeholder avoids unused import issues; actual ServerTimestamp is applied on fields directly.
private annotation class ServerTimestampFallback
