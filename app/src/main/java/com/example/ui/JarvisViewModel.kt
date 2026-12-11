package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiReasoningResult
import com.example.ai.JarvisAiPlan
import com.example.ai.ProposedAction
import com.example.automation.InstalledAppInfo
import com.example.automation.JarvisAccessibilityService
import com.example.core.context.DeviceContextSnapshot
import com.example.core.di.JarvisContainer
import com.example.core.permissions.PermissionStatusSnapshot
import com.example.core.settings.JarvisSettings
import com.example.memory.ActionLogEntity
import com.example.memory.AlarmEntity
import com.example.memory.AppUsageEntity
import com.example.memory.ConversationMessageEntity
import com.example.memory.MemoryFactEntity
import com.example.memory.ReminderEntity
import com.example.scheduling.AlarmEngine
import com.example.scheduling.JarvisTimerItem
import com.example.service.JarvisForegroundService
import com.example.voice.AssistantActivityState
import com.example.voice.SpeechEvent
import com.example.voice.WakeWordStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingConfirmation(
    val goal: String,
    val plan: JarvisAiPlan,
    val sensitiveActions: List<ProposedAction>
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val container = JarvisContainer.getInstance(application)
    val permissionManager = container.permissionManager

    val settings: StateFlow<JarvisSettings> = container.settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), JarvisSettings())

    val conversations: StateFlow<List<ConversationMessageEntity>> = container.memoryEngine.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memoryFacts: StateFlow<List<MemoryFactEntity>> = container.memoryEngine.memoryFacts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val actionLogs: StateFlow<List<ActionLogEntity>> = container.memoryEngine.actionLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val frequentApps: StateFlow<List<AppUsageEntity>> = container.memoryEngine.frequentApps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alarms: StateFlow<List<AlarmEntity>> = container.alarmEngine.alarms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reminders: StateFlow<List<ReminderEntity>> = container.reminderEngine.reminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val timers: StateFlow<List<JarvisTimerItem>> = container.timerEngine.timers

    val wakeStatus: StateFlow<WakeWordStatus> = container.voiceEngine.wakeStatus
    val isAccessibilityConnected: StateFlow<Boolean> = JarvisAccessibilityService.isConnected
    val activeStepLabel: StateFlow<String?> = container.actionEngine.currentStepLabel

    private val _isThinking = MutableStateFlow(false)
    private val _partialSpeech = MutableStateFlow("")
    val partialSpeech: StateFlow<String> = _partialSpeech.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _lastModelUsed = MutableStateFlow("gemini-4-hydrogen")
    val lastModelUsed: StateFlow<String> = _lastModelUsed.asStateFlow()

    private val _permissionSnapshot = MutableStateFlow(container.permissionManager.snapshot())
    val permissionSnapshot: StateFlow<PermissionStatusSnapshot> = _permissionSnapshot.asStateFlow()

    private val _deviceContext = MutableStateFlow(container.systemContextProvider.capture())
    val deviceContext: StateFlow<DeviceContextSnapshot> = _deviceContext.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _pendingMemoryPrompt = MutableStateFlow<Pair<String, String>?>(null)
    val pendingMemoryPrompt: StateFlow<Pair<String, String>?> = _pendingMemoryPrompt.asStateFlow()

    private val _torchEnabled = MutableStateFlow(false)
    val torchEnabled: StateFlow<Boolean> = _torchEnabled.asStateFlow()

    val activityState: StateFlow<AssistantActivityState> = combine(
        container.voiceEngine.isRecognizingSpeech,
        _isThinking,
        container.actionEngine.isExecuting,
        container.voiceEngine.isSpeaking,
        container.voiceEngine.wakeStatus
    ) { recognizing, thinking, executing, speaking, wake ->
        when {
            recognizing -> AssistantActivityState.LISTENING
            thinking -> AssistantActivityState.THINKING
            executing -> AssistantActivityState.EXECUTING
            speaking -> AssistantActivityState.SPEAKING
            wake == WakeWordStatus.LISTENING -> AssistantActivityState.WAKE_LISTENING
            else -> AssistantActivityState.IDLE
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantActivityState.IDLE)

    val waveformLevels: StateFlow<List<Float>> = combine(
        activityState,
        container.voiceEngine.wakeWaveform,
        container.voiceEngine.speechRms
    ) { state, wakeBars, speechRms ->
        when (state) {
            AssistantActivityState.WAKE_LISTENING -> wakeBars
            AssistantActivityState.LISTENING -> List(24) { idx ->
                val phase = ((idx % 5) / 5f) * 0.25f
                (speechRms + phase).coerceIn(0.08f, 1.0f)
            }
            AssistantActivityState.SPEAKING -> List(24) { idx ->
                if (idx % 2 == 0) 0.65f else 0.35f
            }
            AssistantActivityState.THINKING, AssistantActivityState.EXECUTING -> List(24) { idx ->
                0.22f + ((idx % 4) * 0.12f)
            }
            AssistantActivityState.IDLE -> List(24) { 0.08f }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), List(24) { 0.08f })

    init {
        refreshSystemState()
        observeSpeechEvents()
        observeWakeEvents()
        viewModelScope.launch {
            settings.collect { s ->
                container.voiceEngine.textToSpeechEngine.configure(s.speechRate, s.speechPitch)
                container.voiceEngine.wakeWordEngine.configure(s.wakePhrase, s.wakeWordSensitivity)
            }
        }
    }

    private fun observeSpeechEvents() {
        viewModelScope.launch {
            container.voiceEngine.speechRecognitionEngine.events.collect { event ->
                when (event) {
                    is SpeechEvent.PartialText -> _partialSpeech.value = event.text
                    is SpeechEvent.FinalText -> {
                        _partialSpeech.value = ""
                        submitCommand(event.text)
                    }
                    is SpeechEvent.Error -> {
                        _partialSpeech.value = ""
                        _errorBanner.value = event.message
                        if (settings.value.wakeWordEnabled) {
                            container.voiceEngine.wakeWordEngine.resumeAfterCommandRecognition()
                        }
                    }
                }
            }
        }
    }

    private fun observeWakeEvents() {
        viewModelScope.launch {
            container.voiceEngine.wakeWordEngine.wakeDetections.collect {
                val s = settings.value
                if (!s.wakeWordEnabled) return@collect
                container.voiceEngine.speakAndMaybeResumeWake(
                    text = "Yes, I'm listening.",
                    voiceOutputEnabled = s.voiceOutputEnabled,
                    shouldResumeWakeWord = false
                )
                container.voiceEngine.beginCommandListening()
            }
        }
    }

    fun refreshSystemState() {
        _permissionSnapshot.value = container.permissionManager.snapshot()
        _installedApps.value = container.appDiscoveryEngine.getInstalledLaunchableApps(forceRefresh = true)
        _deviceContext.value = container.systemContextProvider.capture()
    }

    fun dismissError() {
        _errorBanner.value = null
    }

    fun startVoiceCommand() {
        _errorBanner.value = null
        container.voiceEngine.beginCommandListening()
    }

    fun emergencyStop() {
        container.actionEngine.cancelActiveExecution()
        container.voiceEngine.emergencyStopAll()
        JarvisForegroundService.stop(getApplication())
        viewModelScope.launch {
            container.settingsStore.setWakeWordEnabled(false)
        }
        _isThinking.value = false
        _partialSpeech.value = ""
    }

    fun submitCommand(rawText: String) {
        val text = rawText.trim()
        if (text.isBlank()) return
        _errorBanner.value = null

        val job = viewModelScope.launch {
            val currentSettings = settings.value
            if (currentSettings.saveConversationsToMemory) {
                container.memoryEngine.saveMessage(role = "user", content = text)
            }

            _isThinking.value = true
            try {
                val history = container.memoryEngine.getRecentHistory(12)
                val memories = container.memoryEngine.getRelevantMemories(text, 8)
                val contextSnap = container.systemContextProvider.capture().also {
                    _deviceContext.value = it
                }

                when (val aiResult = container.aiEngine.reason(text, history, memories, contextSnap, currentSettings)) {
                    is AiReasoningResult.Error -> {
                        _errorBanner.value = aiResult.message
                        container.memoryEngine.saveMessage(
                            role = "jarvis",
                            content = aiResult.message,
                            actionSummary = "AI error",
                            verified = false
                        )
                        container.voiceEngine.speakAndMaybeResumeWake(
                            text = aiResult.message,
                            voiceOutputEnabled = currentSettings.voiceOutputEnabled,
                            shouldResumeWakeWord = currentSettings.wakeWordEnabled
                        )
                    }

                    is AiReasoningResult.Success -> {
                        _lastModelUsed.value = aiResult.modelUsed
                        val plan = aiResult.plan

                        if (!plan.memorySuggestionKey.isNullOrBlank() && !plan.memorySuggestionValue.isNullOrBlank()) {
                            _pendingMemoryPrompt.value = plan.memorySuggestionKey to plan.memorySuggestionValue
                        }

                        if (!plan.clarificationQuestion.isNullOrBlank()) {
                            val q = plan.clarificationQuestion
                            if (currentSettings.saveConversationsToMemory) {
                                container.memoryEngine.saveMessage(role = "jarvis", content = q)
                            }
                            container.voiceEngine.speakAndMaybeResumeWake(
                                text = q,
                                voiceOutputEnabled = currentSettings.voiceOutputEnabled,
                                shouldResumeWakeWord = currentSettings.wakeWordEnabled
                            )
                            return@launch
                        }

                        val needsConfirm = plan.actions.filter { it.requiresConfirmation }
                        if (needsConfirm.isNotEmpty() && currentSettings.requireConfirmationForSensitive) {
                            _pendingConfirmation.value = PendingConfirmation(text, plan, needsConfirm)
                            val promptMsg = "Please confirm before I execute: ${needsConfirm.joinToString { it.intent.lowercase().replace('_', ' ') }}."
                            if (currentSettings.saveConversationsToMemory) {
                                container.memoryEngine.saveMessage(role = "jarvis", content = promptMsg)
                            }
                            container.voiceEngine.speakAndMaybeResumeWake(
                                text = promptMsg,
                                voiceOutputEnabled = currentSettings.voiceOutputEnabled,
                                shouldResumeWakeWord = currentSettings.wakeWordEnabled
                            )
                            return@launch
                        }

                        executePlanActions(text, plan, currentSettings)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isThinking.value = false
            }
        }
        container.actionEngine.attachExecutionJob(job)
    }

    fun confirmPendingActions() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        val job = viewModelScope.launch {
            executePlanActions(pending.goal, pending.plan, settings.value)
        }
        container.actionEngine.attachExecutionJob(job)
    }

    fun dismissPendingActions() {
        _pendingConfirmation.value = null
        viewModelScope.launch {
            container.memoryEngine.saveMessage(role = "jarvis", content = "Understood. Action cancelled.")
        }
    }

    private suspend fun executePlanActions(
        goal: String,
        plan: JarvisAiPlan,
        currentSettings: JarvisSettings
    ) {
        _isThinking.value = false
        val report = container.actionEngine.executeActions(
            goal = goal,
            actions = plan.actions,
            autoVerify = currentSettings.autoVerifyActions
        )

        val finalDisplay = if (report.stepLogs.isEmpty()) {
            plan.displayResponse
        } else {
            val statusLine = report.stepLogs.joinToString("\n") { step ->
                val badge = if (step.succeeded) if (step.verified) "[VERIFIED]" else "[DONE]" else "[FAILED]"
                "$badge ${step.detail}".trim()
            }
            "${plan.displayResponse}\n\n$statusLine".trim()
        }

        val finalSpoken = if (report.stepLogs.isEmpty()) {
            plan.spokenResponse
        } else if (report.allSucceeded) {
            report.summaryMessage.ifBlank { plan.spokenResponse }
        } else {
            val failed = report.stepLogs.firstOrNull { !it.succeeded }?.detail ?: "One step could not be completed."
            failed
        }

        if (currentSettings.saveConversationsToMemory) {
            container.memoryEngine.saveMessage(
                role = "jarvis",
                content = finalDisplay,
                actionSummary = if (report.stepLogs.isNotEmpty()) "${report.stepLogs.size} action(s)" else null,
                verified = if (report.stepLogs.isNotEmpty()) report.allVerified else null
            )
        }

        _torchEnabled.value = container.systemControlEngine.currentTorchState()
        _deviceContext.value = container.systemContextProvider.capture()

        container.voiceEngine.speakAndMaybeResumeWake(
            text = finalSpoken,
            voiceOutputEnabled = currentSettings.voiceOutputEnabled,
            shouldResumeWakeWord = currentSettings.wakeWordEnabled
        )
    }

    fun approveMemorySuggestion() {
        val pair = _pendingMemoryPrompt.value ?: return
        _pendingMemoryPrompt.value = null
        viewModelScope.launch {
            container.memoryEngine.saveMemoryFact("context", pair.first, pair.second, approvedByUser = true)
        }
    }

    fun dismissMemorySuggestion() {
        _pendingMemoryPrompt.value = null
    }

    // --- Quick / Direct Actions ---

    fun toggleTorchShortcut() {
        val next = !container.systemControlEngine.currentTorchState()
        val res = container.systemControlEngine.setTorch(next)
        _torchEnabled.value = container.systemControlEngine.currentTorchState()
        if (!res.success) _errorBanner.value = res.message
    }

    fun launchInstalledApp(app: InstalledAppInfo) {
        val res = container.appDiscoveryEngine.launchApp(app.packageName)
        if (res.isSuccess) {
            viewModelScope.launch { container.memoryEngine.recordAppLaunch(app.packageName, app.label) }
        } else {
            _errorBanner.value = "Failed to launch ${app.label}."
        }
    }

    fun openAppSettings(app: InstalledAppInfo) {
        container.appDiscoveryEngine.openAppSettings(app.packageName)
    }

    fun runYouTubeAutomation(query: String) {
        val job = viewModelScope.launch {
            val res = container.youTubeAutomationHandler.searchOnYouTube(query)
            container.memoryEngine.logActionExecution(
                goal = "YouTube search: $query",
                stepsSummary = "YOUTUBE_SEARCH",
                succeeded = res.success,
                verificationNote = res.message
            )
            if (!res.success) _errorBanner.value = res.message
        }
        container.actionEngine.attachExecutionJob(job)
    }

    // --- Alarms, Timers & Reminders ---

    fun createAlarm(hour: Int, minute: Int, label: String, weekdaysMask: Int = 0) {
        viewModelScope.launch {
            val res = container.alarmEngine.createAlarm(hour, minute, label, dayOffset = null, weekdaysMask = weekdaysMask)
            if (!res.success || res.exactPermissionMissing) {
                _errorBanner.value = res.message
            }
        }
    }

    fun toggleAlarm(id: Long, enabled: Boolean) {
        viewModelScope.launch { container.alarmEngine.toggleAlarm(id, enabled) }
    }

    fun deleteAlarm(id: Long) {
        viewModelScope.launch { container.alarmEngine.deleteAlarm(id) }
    }

    fun createReminder(title: String, delayMinutes: Int, notes: String = "") {
        viewModelScope.launch {
            val trigger = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
            container.reminderEngine.createReminder(title, trigger, notes)
        }
    }

    fun completeReminder(id: Long) {
        viewModelScope.launch { container.reminderEngine.markCompleted(id) }
    }

    fun deleteReminder(id: Long) {
        viewModelScope.launch { container.reminderEngine.deleteReminder(id) }
    }

    fun startTimer(seconds: Int, label: String) {
        container.timerEngine.startTimer(seconds, label)
    }

    fun toggleTimer(id: String) = container.timerEngine.pauseOrResume(id)
    fun resetTimer(id: String) = container.timerEngine.resetTimer(id)
    fun cancelTimer(id: String) = container.timerEngine.cancelTimer(id)

    // --- Memory & History ---

    fun deleteConversationMessage(id: Long) {
        viewModelScope.launch { container.memoryEngine.deleteMessage(id) }
    }

    fun clearConversationHistory() {
        viewModelScope.launch { container.memoryEngine.clearConversations() }
    }

    fun addMemoryFact(category: String, key: String, value: String) {
        viewModelScope.launch { container.memoryEngine.saveMemoryFact(category, key, value, approvedByUser = true) }
    }

    fun updateMemoryFact(fact: MemoryFactEntity) {
        viewModelScope.launch { container.memoryEngine.updateMemoryFact(fact) }
    }

    fun deleteMemoryFact(id: Long) {
        viewModelScope.launch { container.memoryEngine.deleteMemoryFact(id) }
    }

    fun clearAllMemories() {
        viewModelScope.launch { container.memoryEngine.clearAllMemories() }
    }

    fun clearActionLogs() {
        viewModelScope.launch { container.memoryEngine.clearActionLogs() }
    }

    // --- Settings & Wake-Word Service ---

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !container.permissionManager.snapshot().microphoneGranted) {
                _errorBanner.value = "Grant Microphone permission before enabling wake-word listening."
                return@launch
            }
            container.settingsStore.setWakeWordEnabled(enabled)
            if (enabled) {
                JarvisForegroundService.start(getApplication())
            } else {
                JarvisForegroundService.stop(getApplication())
            }
        }
    }

    fun setWakePhrase(phrase: String) {
        viewModelScope.launch { container.settingsStore.setWakePhrase(phrase) }
    }

    fun setWakeSensitivity(value: Float) {
        viewModelScope.launch { container.settingsStore.setWakeWordSensitivity(value) }
    }

    fun setBootRecoveryOptIn(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setBootRecoveryOptIn(enabled) }
    }

    fun setVoiceOutputEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setVoiceOutputEnabled(enabled) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { container.settingsStore.setSpeechRate(rate) }
    }

    fun setSpeechPitch(pitch: Float) {
        viewModelScope.launch { container.settingsStore.setSpeechPitch(pitch) }
    }

    fun testVoiceOutput() {
        container.voiceEngine.textToSpeechEngine.speak("Jarvis voice synthesis online. All systems nominal.")
    }

    fun triggerTestWake() {
        container.voiceEngine.wakeWordEngine.triggerManualWake()
    }

    fun setPreferredModel(model: String) {
        viewModelScope.launch { container.settingsStore.setPreferredModel(model) }
    }

    fun setConciseResponses(concise: Boolean) {
        viewModelScope.launch { container.settingsStore.setConciseResponses(concise) }
    }

    fun setRequireConfirmation(require: Boolean) {
        viewModelScope.launch { container.settingsStore.setRequireConfirmation(require) }
    }

    fun setSaveConversations(save: Boolean) {
        viewModelScope.launch { container.settingsStore.setSaveConversations(save) }
    }

    fun setAutoVerify(verify: Boolean) {
        viewModelScope.launch { container.settingsStore.setAutoVerify(verify) }
    }

    fun setPrivacyRedaction(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setPrivacyRedaction(enabled) }
    }

    fun setOfflineFallback(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setOfflineFallback(enabled) }
    }

    fun launchSettingsIntent(intent: Intent) {
        runCatching { getApplication<Application>().startActivity(intent) }
            .onFailure { _errorBanner.value = "Unable to open system settings screen." }
    }

    fun formatAlarmTime(hour: Int, minute: Int): String = AlarmEngine.formatTime(hour, minute)
}
