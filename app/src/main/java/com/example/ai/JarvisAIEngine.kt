package com.example.ai

import android.util.Log
import com.example.core.context.DeviceContextSnapshot
import com.example.core.settings.JarvisSettings
import com.example.memory.ConversationMessageEntity
import com.example.memory.MemoryFactEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "JarvisAIEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

sealed class AiReasoningResult {
    data class Success(val plan: JarvisAiPlan, val modelUsed: String) : AiReasoningResult()
    data class Error(val message: String, val isOfflineFallbackUsed: Boolean = false) : AiReasoningResult()
}

interface JarvisAIEngine {
    suspend fun reason(
        userMessage: String,
        history: List<ConversationMessageEntity>,
        memories: List<MemoryFactEntity>,
        deviceContext: DeviceContextSnapshot,
        settings: JarvisSettings
    ): AiReasoningResult
}

class FirebaseJarvisAIEngine : JarvisAIEngine {

    private val actionSchema = Schema.obj(
        properties = mapOf(
            "intent" to Schema.enumeration(
                values = ActionIntent.entries.map { it.name },
                description = "Exact action identifier from the Jarvis registry."
            ),
            "target" to Schema.string(description = "App name, screen text, or setting target.", nullable = true),
            "query" to Schema.string(description = "Search query or text to type.", nullable = true),
            "numericValue" to Schema.integer(description = "Numeric value 0..100 for volume or brightness.", nullable = true),
            "boolValue" to Schema.boolean(description = "Boolean flag e.g. torch on/off or increase/decrease.", nullable = true),
            "hour" to Schema.integer(description = "24-hour clock hour 0..23 for alarms or reminders.", nullable = true),
            "minute" to Schema.integer(description = "Minute 0..59 for alarms or reminders.", nullable = true),
            "dayOffset" to Schema.integer(description = "Days from today: 0=today, 1=tomorrow.", nullable = true),
            "weekdaysCsv" to Schema.string(description = "Optional comma-separated weekdays e.g. MON,TUE.", nullable = true),
            "label" to Schema.string(description = "Alarm, reminder, or timer label.", nullable = true),
            "durationSeconds" to Schema.integer(description = "Timer duration in seconds.", nullable = true),
            "requiresConfirmation" to Schema.boolean(description = "True if user confirmation should be requested before running.")
        ),
        optionalProperties = listOf(
            "target", "query", "numericValue", "boolValue", "hour", "minute",
            "dayOffset", "weekdaysCsv", "label", "durationSeconds"
        )
    )

    private val planSchema = Schema.obj(
        properties = mapOf(
            "spokenResponse" to Schema.string(description = "Concise, calm, natural spoken reply in Jarvis persona."),
            "displayResponse" to Schema.string(description = "Clear response shown in the conversation card."),
            "clarificationQuestion" to Schema.string(description = "Non-null if required info like AM/PM or target is missing.", nullable = true),
            "memorySuggestionKey" to Schema.string(description = "Optional short memory key if user explicitly shared a preference.", nullable = true),
            "memorySuggestionValue" to Schema.string(description = "Optional short memory value.", nullable = true),
            "actions" to Schema.array(
                items = actionSchema,
                description = "Ordered sequence of Android actions (max 12)."
            )
        ),
        optionalProperties = listOf("clarificationQuestion", "memorySuggestionKey", "memorySuggestionValue")
    )

    private val systemPromptText = """
        You are J.A.R.V.I.S. (Jarvis), a calm, intelligent, slightly witty, concise personal Android assistant.
        Your job is to understand natural language commands, preserve context across turns, and emit a structured JSON action plan using ONLY intents in the schema enum.

        CRITICAL RULES:
        1. Never invent or execute shell commands or unregistered actions.
        2. Use real device context provided in the prompt (current time, installed apps, system states).
        3. For multi-step requests (e.g., "Set an alarm for 6 AM tomorrow, then open YouTube and search for Android AI"), emit multiple ordered actions in the "actions" array (max 12).
        4. For YouTube searches, use YOUTUBE_SEARCH with query set to the search text.
        5. For opening an app, use OPEN_APP with target set to the natural app name (e.g. "WhatsApp", "YouTube", "Settings").
        6. If alarm time or AM/PM is genuinely ambiguous (e.g. "wake me up at 7" with no AM/PM context), DO NOT guess silently: emit ASK_CLARIFICATION with clarificationQuestion asking AM or PM and leave CREATE_ALARM out.
        7. If user asks to cancel/delete alarms or clear memories, set requiresConfirmation = true.
        8. Never pretend an action already succeeded before execution; phrase initial spokenResponse naturally (e.g. "On it—scheduling your 6 AM alarm and opening YouTube.") or keep it concise so post-execution verification reports final status.
        9. Never ask to store passwords, PINs, or tokens in memory.
    """.trimIndent()

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPromptText) }
        )
    }

    private val hydrogenModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val flashModel by lazy {
        buildModel("gemini-3.8-flash", ThinkingLevel.LOW)
    }

    private val fallbackLiteModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun primaryForSettings(settings: JarvisSettings): Pair<GenerativeModel, String> =
        when (settings.preferredModel) {
            "gemini-3.5-flash-lite" -> fallbackLiteModel to "gemini-3.5-flash-lite"
            "gemini-3.8-flash" -> flashModel to "gemini-3.8-flash"
            else -> hydrogenModel to "gemini-4-hydrogen"
        }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    override suspend fun reason(
        userMessage: String,
        history: List<ConversationMessageEntity>,
        memories: List<MemoryFactEntity>,
        deviceContext: DeviceContextSnapshot,
        settings: JarvisSettings
    ): AiReasoningResult {
        if (!deviceContext.isOnline) {
            if (settings.offlineFallbackEnabled) {
                val localPlan = OfflineCommandParser.parse(userMessage)
                if (localPlan != null) {
                    return AiReasoningResult.Success(
                        plan = ActionRegistryValidator.validate(localPlan, settings.requireConfirmationForSensitive),
                        modelUsed = "offline-local-parser"
                    )
                }
            }
            return AiReasoningResult.Error(
                message = "Device is offline. Local system/alarm/app shortcuts still work, while full Gemini reasoning requires connectivity.",
                isOfflineFallbackUsed = false
            )
        }

        val promptContent = buildPrompt(userMessage, history, memories, deviceContext, settings)
        val (primary, primaryName) = primaryForSettings(settings)

        return try {
            val (rawJson, usedModel) = executeWithFallback(primary, primaryName, promptContent)
            if (rawJson.isBlank()) {
                return AiReasoningResult.Error("Gemini returned an empty response.")
            }
            val parsed = parsePlanJson(rawJson)
            val validated = ActionRegistryValidator.validate(parsed, settings.requireConfirmationForSensitive)
            AiReasoningResult.Success(validated, usedModel)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini reasoning timed out after fallback attempt", e)
            AiReasoningResult.Error("Gemini request timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini reasoning failed", e)
            AiReasoningResult.Error(e.localizedMessage ?: "Failed to process request with Gemini.")
        }
    }

    private suspend fun executeWithFallback(
        primary: GenerativeModel,
        primaryName: String,
        prompt: Content
    ): Pair<String, String> {
        try {
            val json = withTimeout(PRIMARY_TIMEOUT_MS) {
                collectStream(primary, prompt)
            }
            return json to primaryName
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "$primaryName timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "$primaryName hit transient error; falling back to gemini-3.5-flash-lite", e)
        }

        val fallbackJson = withTimeout(FALLBACK_TIMEOUT_MS) {
            collectStream(fallbackLiteModel, prompt)
        }
        return fallbackJson to "gemini-3.5-flash-lite"
    }

    private suspend fun collectStream(model: GenerativeModel, prompt: Content): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
    }

    private fun buildPrompt(
        userMessage: String,
        history: List<ConversationMessageEntity>,
        memories: List<MemoryFactEntity>,
        deviceContext: DeviceContextSnapshot,
        settings: JarvisSettings
    ): Content {
        val historyBlock = if (history.isEmpty()) {
            "None"
        } else {
            history.takeLast(10).joinToString("\n") { msg ->
                val label = if (msg.role == "user") "User" else "Jarvis"
                "$label: ${msg.content}"
            }
        }

        val memoryBlock = if (memories.isEmpty()) {
            "None"
        } else {
            memories.joinToString("\n") { "- [${it.category}] ${it.key}: ${it.value}" }
        }

        val styleHint = if (settings.conciseResponses) {
            "Keep spokenResponse under 2 short sentences."
        } else {
            "Provide a clear, thorough response while keeping spokenResponse natural."
        }

        val promptText = buildString {
            appendLine("=== DEVICE CONTEXT ===")
            appendLine(deviceContext.toPromptContext())
            appendLine("=== SAVED MEMORIES ===")
            appendLine(memoryBlock)
            appendLine("=== RECENT CONVERSATION ===")
            appendLine(historyBlock)
            appendLine("=== RESPONSE STYLE ===")
            appendLine(styleHint)
            appendLine("=== USER REQUEST ===")
            appendLine(userMessage)
        }
        return content { text(promptText) }
    }

    private fun parsePlanJson(jsonString: String): JarvisAiPlan {
        val root = JSONObject(jsonString)
        val spoken = root.optString("spokenResponse").ifBlank { "Understood." }
        val display = root.optString("displayResponse").ifBlank { spoken }
        val clarification = root.optString("clarificationQuestion").takeIf { it.isNotBlank() && it != "null" }
        val memKey = root.optString("memorySuggestionKey").takeIf { it.isNotBlank() && it != "null" }
        val memVal = root.optString("memorySuggestionValue").takeIf { it.isNotBlank() && it != "null" }

        val actionsJson = root.optJSONArray("actions")
        val actions = mutableListOf<ProposedAction>()
        if (actionsJson != null) {
            for (i in 0 until actionsJson.length()) {
                val obj = actionsJson.optJSONObject(i) ?: continue
                actions.add(
                    ProposedAction(
                        intent = obj.optString("intent", ActionIntent.REPLY_ONLY.name),
                        target = obj.optString("target", ""),
                        query = obj.optString("query", ""),
                        numericValue = if (obj.has("numericValue") && !obj.isNull("numericValue")) obj.optInt("numericValue") else null,
                        boolValue = if (obj.has("boolValue") && !obj.isNull("boolValue")) obj.optBoolean("boolValue") else null,
                        hour = if (obj.has("hour") && !obj.isNull("hour")) obj.optInt("hour") else null,
                        minute = if (obj.has("minute") && !obj.isNull("minute")) obj.optInt("minute") else null,
                        dayOffset = if (obj.has("dayOffset") && !obj.isNull("dayOffset")) obj.optInt("dayOffset") else null,
                        weekdaysCsv = obj.optString("weekdaysCsv", ""),
                        label = obj.optString("label", ""),
                        durationSeconds = if (obj.has("durationSeconds") && !obj.isNull("durationSeconds")) obj.optInt("durationSeconds") else null,
                        requiresConfirmation = obj.optBoolean("requiresConfirmation", false)
                    )
                )
            }
        }

        return JarvisAiPlan(
            spokenResponse = spoken,
            displayResponse = display,
            clarificationQuestion = clarification,
            memorySuggestionKey = memKey,
            memorySuggestionValue = memVal,
            actions = actions
        )
    }
}

object OfflineCommandParser {
    private val youtubeRegex = Regex("(?i)(?:open youtube(?: and)? )?(?:search|find|look up)(?: for)? (.+?)(?: on youtube)?$")
    private val openAppRegex = Regex("(?i)^(?:open|launch|start)\\s+(.+)$")
    private val timerRegex = Regex("(?i)(?:set|start)(?: a)? timer(?: for)? (\\d+)\\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr)s?")
    private val volumeRegex = Regex("(?i)set (?:media )?volume(?: to)? (\\d+)%?")

    fun parse(raw: String): JarvisAiPlan? {
        val text = raw.trim()
        val lower = text.lowercase(Locale.US)

        if ("flashlight" in lower || "torch" in lower) {
            val enable = "off" !in lower
            return JarvisAiPlan(
                spokenResponse = if (enable) "Turning flashlight on." else "Turning flashlight off.",
                displayResponse = if (enable) "Turning flashlight on." else "Turning flashlight off.",
                actions = listOf(ProposedAction(intent = ActionIntent.TOGGLE_TORCH.name, boolValue = enable))
            )
        }

        if ("battery" in lower) {
            return JarvisAiPlan(
                spokenResponse = "Checking battery telemetry.",
                displayResponse = "Checking battery status.",
                actions = listOf(ProposedAction(intent = ActionIntent.GET_BATTERY_STATUS.name))
            )
        }

        volumeRegex.find(text)?.let { match ->
            val pct = match.groupValues[1].toIntOrNull()?.coerceIn(0, 100) ?: 50
            return JarvisAiPlan(
                spokenResponse = "Setting media volume to $pct percent.",
                displayResponse = "Setting media volume to $pct%.",
                actions = listOf(ProposedAction(intent = ActionIntent.SET_MEDIA_VOLUME.name, numericValue = pct))
            )
        }

        timerRegex.find(text)?.let { match ->
            val amount = match.groupValues[1].toIntOrNull() ?: 1
            val unit = match.groupValues[2].lowercase(Locale.US)
            val seconds = when {
                unit.startsWith("h") -> amount * 3600
                unit.startsWith("m") -> amount * 60
                else -> amount
            }
            return JarvisAiPlan(
                spokenResponse = "Starting a timer for $amount $unit.",
                displayResponse = "Starting timer ($amount $unit).",
                actions = listOf(ProposedAction(intent = ActionIntent.START_TIMER.name, durationSeconds = seconds, label = "$amount $unit timer"))
            )
        }

        if ("youtube" in lower) {
            youtubeRegex.find(text)?.let { match ->
                val q = match.groupValues[1].trim()
                if (q.isNotBlank()) {
                    return JarvisAiPlan(
                        spokenResponse = "Searching YouTube for $q.",
                        displayResponse = "Searching YouTube for \"$q\".",
                        actions = listOf(ProposedAction(intent = ActionIntent.YOUTUBE_SEARCH.name, query = q))
                    )
                }
            }
        }

        openAppRegex.find(text)?.let { match ->
            val target = match.groupValues[1].trim()
            return JarvisAiPlan(
                spokenResponse = "Opening $target.",
                displayResponse = "Opening $target.",
                actions = listOf(ProposedAction(intent = ActionIntent.OPEN_APP.name, target = target))
            )
        }

        return null
    }
}
