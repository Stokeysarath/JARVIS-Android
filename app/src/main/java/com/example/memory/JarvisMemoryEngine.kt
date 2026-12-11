package com.example.memory

import kotlinx.coroutines.flow.Flow

interface JarvisMemoryEngine {
    val conversations: Flow<List<ConversationMessageEntity>>
    val memoryFacts: Flow<List<MemoryFactEntity>>
    val actionLogs: Flow<List<ActionLogEntity>>
    val frequentApps: Flow<List<AppUsageEntity>>

    fun searchConversations(query: String): Flow<List<ConversationMessageEntity>>
    suspend fun getRecentHistory(limit: Int = 14): List<ConversationMessageEntity>
    suspend fun saveMessage(
        role: String,
        content: String,
        actionSummary: String? = null,
        verified: Boolean? = null
    ): Long
    suspend fun deleteMessage(id: Long)
    suspend fun clearConversations()

    suspend fun getRelevantMemories(query: String, limit: Int = 8): List<MemoryFactEntity>
    suspend fun saveMemoryFact(category: String, key: String, value: String, approvedByUser: Boolean = true): Long
    suspend fun updateMemoryFact(fact: MemoryFactEntity)
    suspend fun deleteMemoryFact(id: Long)
    suspend fun clearAllMemories()

    suspend fun logActionExecution(goal: String, stepsSummary: String, succeeded: Boolean, verificationNote: String)
    suspend fun clearActionLogs()

    suspend fun recordAppLaunch(packageName: String, appLabel: String)
}

class RoomJarvisMemoryEngine(
    private val db: JarvisDatabase
) : JarvisMemoryEngine {

    private val sensitivePatterns = listOf(
        Regex("(?i)(password|passcode|pin|secret|token|api[_-]?key|bearer|ssn|cvv)\\s*[:=]?\\s*\\S+")
    )

    private fun redactIfNeeded(text: String): String {
        var result = text
        sensitivePatterns.forEach { regex ->
            result = regex.replace(result) { match ->
                val prefix = match.groupValues.getOrNull(1)?.ifBlank { "credential" } ?: "credential"
                "$prefix=[REDACTED]"
            }
        }
        return result
    }

    override val conversations: Flow<List<ConversationMessageEntity>> = db.conversationDao().observeAll()
    override val memoryFacts: Flow<List<MemoryFactEntity>> = db.memoryFactDao().observeAll()
    override val actionLogs: Flow<List<ActionLogEntity>> = db.actionLogDao().observeRecent()
    override val frequentApps: Flow<List<AppUsageEntity>> = db.appUsageDao().observeFrequent()

    override fun searchConversations(query: String): Flow<List<ConversationMessageEntity>> =
        db.conversationDao().searchMessages(query.trim())

    override suspend fun getRecentHistory(limit: Int): List<ConversationMessageEntity> =
        db.conversationDao().getRecent(limit).reversed()

    override suspend fun saveMessage(
        role: String,
        content: String,
        actionSummary: String?,
        verified: Boolean?
    ): Long {
        val sanitized = redactIfNeeded(content)
        return db.conversationDao().insert(
            ConversationMessageEntity(
                role = role,
                content = sanitized,
                actionSummary = actionSummary?.let(::redactIfNeeded),
                verified = verified
            )
        )
    }

    override suspend fun deleteMessage(id: Long) = db.conversationDao().deleteById(id)

    override suspend fun clearConversations() = db.conversationDao().clearAll()

    override suspend fun getRelevantMemories(query: String, limit: Int): List<MemoryFactEntity> {
        val tokens = query.lowercase().split(Regex("\\s+")).filter { it.length >= 3 }
        val matches = if (tokens.isEmpty()) {
            emptyList()
        } else {
            tokens.flatMap { token -> db.memoryFactDao().search(token) }
                .distinctBy { it.id }
        }
        val top = db.memoryFactDao().getTopFacts(limit)
        return (matches + top).distinctBy { it.id }.take(limit)
    }

    override suspend fun saveMemoryFact(
        category: String,
        key: String,
        value: String,
        approvedByUser: Boolean
    ): Long {
        val safeValue = redactIfNeeded(value)
        return db.memoryFactDao().upsert(
            MemoryFactEntity(
                category = category,
                key = key.trim(),
                value = safeValue.trim(),
                approvedByUser = approvedByUser
            )
        )
    }

    override suspend fun updateMemoryFact(fact: MemoryFactEntity) {
        db.memoryFactDao().update(
            fact.copy(
                value = redactIfNeeded(fact.value),
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun deleteMemoryFact(id: Long) = db.memoryFactDao().deleteById(id)

    override suspend fun clearAllMemories() {
        db.memoryFactDao().clearAll()
        db.appUsageDao().clearAll()
    }

    override suspend fun logActionExecution(
        goal: String,
        stepsSummary: String,
        succeeded: Boolean,
        verificationNote: String
    ) {
        db.actionLogDao().insert(
            ActionLogEntity(
                goal = redactIfNeeded(goal),
                stepsSummary = redactIfNeeded(stepsSummary),
                succeeded = succeeded,
                verificationNote = redactIfNeeded(verificationNote)
            )
        )
    }

    override suspend fun clearActionLogs() = db.actionLogDao().clearAll()

    override suspend fun recordAppLaunch(packageName: String, appLabel: String) {
        val existing = db.appUsageDao().getByPackage(packageName)
        val count = (existing?.launchCount ?: 0) + 1
        db.appUsageDao().upsert(
            AppUsageEntity(
                packageName = packageName,
                appLabel = appLabel,
                launchCount = count,
                lastLaunchedMs = System.currentTimeMillis()
            )
        )
    }
}
