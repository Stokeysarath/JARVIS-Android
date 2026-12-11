package com.example.ai

import kotlinx.serialization.Serializable

enum class ActionIntent(val sensitiveByDefault: Boolean = false) {
    REPLY_ONLY,
    ASK_CLARIFICATION,

    // App discovery & UI automation
    OPEN_APP,
    OPEN_APP_SETTINGS,
    GO_HOME,
    GO_BACK,
    SWITCH_PREVIOUS_APP,
    CLICK_TEXT,
    TYPE_TEXT,
    SCROLL_DOWN,
    SCROLL_UP,
    READ_SCREEN,
    YOUTUBE_SEARCH,

    // System controls
    SET_MEDIA_VOLUME,
    ADJUST_MEDIA_VOLUME,
    SET_ALARM_VOLUME,
    SET_NOTIFICATION_VOLUME,
    MUTE_AUDIO,
    UNMUTE_AUDIO,
    SET_BRIGHTNESS,
    ADJUST_BRIGHTNESS,
    TOGGLE_TORCH,
    READ_WIFI_STATE,
    OPEN_WIFI_SETTINGS,
    READ_BLUETOOTH_STATE,
    OPEN_BLUETOOTH_SETTINGS,
    GET_BATTERY_STATUS,
    SET_RINGER_MODE,
    OPEN_DND_SETTINGS,
    OPEN_BATTERY_SAVER_SETTINGS,
    OPEN_AUTO_ROTATE_SETTINGS,
    OPEN_SCREEN_TIMEOUT_SETTINGS,
    OPEN_LOCATION_SETTINGS,
    OPEN_HOTSPOT_SETTINGS,
    OPEN_AIRPLANE_SETTINGS,
    OPEN_MOBILE_NETWORK_SETTINGS,
    OPEN_QUICK_SETTINGS,

    // Alarms, timers, reminders & memory
    CREATE_ALARM,
    CANCEL_ALARM(sensitiveByDefault = true),
    TOGGLE_ALARM,
    CREATE_REMINDER,
    START_TIMER,
    CANCEL_TIMER,
    SAVE_MEMORY,
    CLEAR_MEMORY(sensitiveByDefault = true);

    companion object {
        fun fromStringOrNull(raw: String): ActionIntent? =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
    }
}

@Serializable
data class ProposedAction(
    val intent: String,
    val target: String = "",
    val query: String = "",
    val numericValue: Int? = null,
    val boolValue: Boolean? = null,
    val hour: Int? = null,
    val minute: Int? = null,
    val dayOffset: Int? = null,
    val weekdaysCsv: String = "",
    val label: String = "",
    val durationSeconds: Int? = null,
    val requiresConfirmation: Boolean = false
)

@Serializable
data class JarvisAiPlan(
    val spokenResponse: String,
    val displayResponse: String,
    val clarificationQuestion: String? = null,
    val memorySuggestionKey: String? = null,
    val memorySuggestionValue: String? = null,
    val actions: List<ProposedAction> = emptyList()
)

object ActionRegistryValidator {
    const val MAX_ACTIONS_PER_TASK = 12

    fun validate(plan: JarvisAiPlan, enforceConfirmation: Boolean): JarvisAiPlan {
        val validActions = plan.actions
            .take(MAX_ACTIONS_PER_TASK)
            .mapNotNull { action ->
                val resolved = ActionIntent.fromStringOrNull(action.intent) ?: return@mapNotNull null
                val needsConfirm = if (enforceConfirmation && resolved.sensitiveByDefault) {
                    true
                } else {
                    action.requiresConfirmation
                }
                action.copy(
                    intent = resolved.name,
                    requiresConfirmation = needsConfirm
                )
            }
        return plan.copy(actions = validActions)
    }
}
