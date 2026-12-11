package com.example.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

data class JarvisSettings(
    val wakeWordEnabled: Boolean = false,
    val wakePhrase: String = "Hey Jarvis",
    val wakeWordSensitivity: Float = 0.60f,
    val bootRecoveryOptIn: Boolean = false,
    val voiceOutputEnabled: Boolean = true,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 0.96f,
    val preferredModel: String = "gemini-4-hydrogen",
    val conciseResponses: Boolean = true,
    val requireConfirmationForSensitive: Boolean = true,
    val saveConversationsToMemory: Boolean = true,
    val autoVerifyActions: Boolean = true,
    val privacyRedactionEnabled: Boolean = true,
    val offlineFallbackEnabled: Boolean = true
)

class JarvisSettingsStore(private val context: Context) {

    private object Keys {
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val WAKE_WORD_SENSITIVITY = floatPreferencesKey("wake_word_sensitivity")
        val BOOT_RECOVERY_OPT_IN = booleanPreferencesKey("boot_recovery_opt_in")
        val VOICE_OUTPUT_ENABLED = booleanPreferencesKey("voice_output_enabled")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val PREFERRED_MODEL = stringPreferencesKey("preferred_model")
        val CONCISE_RESPONSES = booleanPreferencesKey("concise_responses")
        val REQUIRE_CONFIRMATION = booleanPreferencesKey("require_confirmation_sensitive")
        val SAVE_CONVERSATIONS = booleanPreferencesKey("save_conversations_memory")
        val AUTO_VERIFY = booleanPreferencesKey("auto_verify_actions")
        val PRIVACY_REDACTION = booleanPreferencesKey("privacy_redaction_enabled")
        val OFFLINE_FALLBACK = booleanPreferencesKey("offline_fallback_enabled")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        JarvisSettings(
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            wakePhrase = prefs[Keys.WAKE_PHRASE] ?: "Hey Jarvis",
            wakeWordSensitivity = prefs[Keys.WAKE_WORD_SENSITIVITY] ?: 0.60f,
            bootRecoveryOptIn = prefs[Keys.BOOT_RECOVERY_OPT_IN] ?: false,
            voiceOutputEnabled = prefs[Keys.VOICE_OUTPUT_ENABLED] ?: true,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            speechPitch = prefs[Keys.SPEECH_PITCH] ?: 0.96f,
            preferredModel = prefs[Keys.PREFERRED_MODEL] ?: "gemini-4-hydrogen",
            conciseResponses = prefs[Keys.CONCISE_RESPONSES] ?: true,
            requireConfirmationForSensitive = prefs[Keys.REQUIRE_CONFIRMATION] ?: true,
            saveConversationsToMemory = prefs[Keys.SAVE_CONVERSATIONS] ?: true,
            autoVerifyActions = prefs[Keys.AUTO_VERIFY] ?: true,
            privacyRedactionEnabled = prefs[Keys.PRIVACY_REDACTION] ?: true,
            offlineFallbackEnabled = prefs[Keys.OFFLINE_FALLBACK] ?: true
        )
    }

    suspend fun current(): JarvisSettings = settingsFlow.first()

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setWakePhrase(phrase: String) {
        context.jarvisDataStore.edit { it[Keys.WAKE_PHRASE] = phrase.ifBlank { "Hey Jarvis" } }
    }

    suspend fun setWakeWordSensitivity(sensitivity: Float) {
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD_SENSITIVITY] = sensitivity.coerceIn(0.2f, 0.95f) }
    }

    suspend fun setBootRecoveryOptIn(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.BOOT_RECOVERY_OPT_IN] = enabled }
    }

    suspend fun setVoiceOutputEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.VOICE_OUTPUT_ENABLED] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.jarvisDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.6f) }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        context.jarvisDataStore.edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.7f, 1.4f) }
    }

    suspend fun setPreferredModel(model: String) {
        context.jarvisDataStore.edit { it[Keys.PREFERRED_MODEL] = model }
    }

    suspend fun setConciseResponses(concise: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CONCISE_RESPONSES] = concise }
    }

    suspend fun setRequireConfirmation(require: Boolean) {
        context.jarvisDataStore.edit { it[Keys.REQUIRE_CONFIRMATION] = require }
    }

    suspend fun setSaveConversations(save: Boolean) {
        context.jarvisDataStore.edit { it[Keys.SAVE_CONVERSATIONS] = save }
    }

    suspend fun setAutoVerify(verify: Boolean) {
        context.jarvisDataStore.edit { it[Keys.AUTO_VERIFY] = verify }
    }

    suspend fun setPrivacyRedaction(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.PRIVACY_REDACTION] = enabled }
    }

    suspend fun setOfflineFallback(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.OFFLINE_FALLBACK] = enabled }
    }
}
