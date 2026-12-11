package com.example.execution

import android.media.AudioManager
import com.example.ai.ActionIntent
import com.example.ai.ActionRegistryValidator
import com.example.ai.ProposedAction
import com.example.automation.AppDiscoveryEngine
import com.example.automation.JarvisAccessibilityService
import com.example.automation.YouTubeAutomationHandler
import com.example.memory.JarvisMemoryEngine
import com.example.scheduling.AlarmEngine
import com.example.scheduling.ReminderEngine
import com.example.scheduling.TimerEngine
import com.example.system.SystemControlEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout

data class StepExecutionLog(
    val index: Int,
    val intentName: String,
    val succeeded: Boolean,
    val detail: String,
    val verified: Boolean
)

data class TaskExecutionReport(
    val goal: String,
    val allSucceeded: Boolean,
    val allVerified: Boolean,
    val stepLogs: List<StepExecutionLog>,
    val summaryMessage: String
)

class JarvisActionEngine(
    private val appDiscoveryEngine: AppDiscoveryEngine,
    private val youTubeAutomationHandler: YouTubeAutomationHandler,
    private val systemControlEngine: SystemControlEngine,
    private val alarmEngine: AlarmEngine,
    private val timerEngine: TimerEngine,
    private val reminderEngine: ReminderEngine,
    private val memoryEngine: JarvisMemoryEngine,
    private val verificationEngine: JarvisVerificationEngine
) {
    private val _isExecuting = MutableStateFlow(false)
    val isExecuting: StateFlow<Boolean> = _isExecuting.asStateFlow()

    private val _currentStepLabel = MutableStateFlow<String?>(null)
    val currentStepLabel: StateFlow<String?> = _currentStepLabel.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    fun attachExecutionJob(job: Job) {
        activeJob = job
    }

    fun cancelActiveExecution() {
        activeJob?.cancel()
        activeJob = null
        _isExecuting.value = false
        _currentStepLabel.value = null
    }

    suspend fun executeActions(
        goal: String,
        actions: List<ProposedAction>,
        autoVerify: Boolean
    ): TaskExecutionReport {
        val capped = actions.take(ActionRegistryValidator.MAX_ACTIONS_PER_TASK)
        if (capped.isEmpty()) {
            return TaskExecutionReport(
                goal = goal,
                allSucceeded = true,
                allVerified = true,
                stepLogs = emptyList(),
                summaryMessage = ""
            )
        }

        _isExecuting.value = true
        val logs = mutableListOf<StepExecutionLog>()

        try {
            for ((idx, action) in capped.withIndex()) {
                val resolved = ActionIntent.fromStringOrNull(action.intent)
                if (resolved == null) {
                    logs.add(StepExecutionLog(idx + 1, action.intent, false, "Rejected unregistered action.", false))
                    continue
                }

                _currentStepLabel.value = "Step ${idx + 1}/${capped.size}: ${resolved.name}"

                val stepResult = runStepWithRetry(action, resolved, autoVerify)
                logs.add(
                    StepExecutionLog(
                        index = idx + 1,
                        intentName = resolved.name,
                        succeeded = stepResult.succeeded,
                        detail = stepResult.detail,
                        verified = stepResult.verified
                    )
                )
            }
        } catch (e: CancellationException) {
            logs.add(StepExecutionLog(logs.size + 1, "CANCELLED", false, "Task cancelled by user.", false))
            throw e
        } finally {
            _isExecuting.value = false
            _currentStepLabel.value = null
        }

        val allSucceeded = logs.all { it.succeeded }
        val allVerified = logs.all { it.verified }
        val summary = logs.joinToString(" ") { it.detail }
        val stepsListSummary = logs.joinToString(" | ") { "${it.index}. ${it.intentName}: ${if (it.succeeded) "OK" else "FAIL"}" }

        memoryEngine.logActionExecution(
            goal = goal,
            stepsSummary = stepsListSummary,
            succeeded = allSucceeded,
            verificationNote = if (allVerified) "All steps verified." else "One or more steps unverified or failed."
        )

        return TaskExecutionReport(
            goal = goal,
            allSucceeded = allSucceeded,
            allVerified = allVerified,
            stepLogs = logs,
            summaryMessage = summary
        )
    }

    private data class SingleStepOutcome(
        val succeeded: Boolean,
        val detail: String,
        val verified: Boolean
    )

    private suspend fun runStepWithRetry(
        action: ProposedAction,
        intent: ActionIntent,
        autoVerify: Boolean
    ): SingleStepOutcome {
        val maxAttempts = if (intent == ActionIntent.CLICK_TEXT || intent == ActionIntent.TYPE_TEXT) 2 else 1
        var lastOutcome = SingleStepOutcome(false, "Not run", false)
        repeat(maxAttempts) { attempt ->
            lastOutcome = withTimeout(15_000L) {
                executeSingleStep(action, intent, autoVerify)
            }
            if (lastOutcome.succeeded) return lastOutcome
            if (attempt + 1 < maxAttempts) delay(350L)
        }
        return lastOutcome
    }

    private suspend fun executeSingleStep(
        action: ProposedAction,
        intent: ActionIntent,
        autoVerify: Boolean
    ): SingleStepOutcome {
        val a11y = JarvisAccessibilityService.instance

        return when (intent) {
            ActionIntent.REPLY_ONLY, ActionIntent.ASK_CLARIFICATION ->
                SingleStepOutcome(true, "", true)

            ActionIntent.OPEN_APP -> {
                val app = appDiscoveryEngine.findAppByQuery(action.target)
                    ?: return SingleStepOutcome(false, "Could not find an installed app matching \"${action.target}\".", true)
                val launch = appDiscoveryEngine.launchApp(app.packageName)
                if (launch.isFailure) {
                    return SingleStepOutcome(false, "Failed to open ${app.label}.", true)
                }
                memoryEngine.recordAppLaunch(app.packageName, app.label)
                val v = if (autoVerify) verificationEngine.verifyAction(action, expectedPackage = app.packageName) else VerificationOutcome(true, "")
                SingleStepOutcome(true, "${app.label} is open.", v.verified)
            }

            ActionIntent.OPEN_APP_SETTINGS -> {
                val app = appDiscoveryEngine.findAppByQuery(action.target)
                    ?: return SingleStepOutcome(false, "Could not find app \"${action.target}\".", true)
                val res = appDiscoveryEngine.openAppSettings(app.packageName)
                SingleStepOutcome(res.isSuccess, if (res.isSuccess) "Opened settings for ${app.label}." else "Failed to open app settings.", true)
            }

            ActionIntent.GO_HOME -> {
                val ok = a11y?.goHome() == true
                SingleStepOutcome(ok, if (ok) "Navigated Home." else "Accessibility Service required to navigate Home.", ok)
            }

            ActionIntent.GO_BACK -> {
                val ok = a11y?.goBack() == true
                SingleStepOutcome(ok, if (ok) "Navigated Back." else "Accessibility Service required to navigate Back.", ok)
            }

            ActionIntent.SWITCH_PREVIOUS_APP -> {
                val prevPkg = a11y?.previousNonJarvisPackage()
                if (prevPkg != null) {
                    val res = appDiscoveryEngine.launchApp(prevPkg)
                    SingleStepOutcome(res.isSuccess, if (res.isSuccess) "Returned to previous app." else "Failed to switch app.", res.isSuccess)
                } else {
                    val ok = a11y?.openRecents() == true
                    SingleStepOutcome(ok, if (ok) "Opened app switcher." else "Accessibility Service required to switch apps.", ok)
                }
            }

            ActionIntent.CLICK_TEXT -> {
                if (a11y == null) return SingleStepOutcome(false, "Accessibility Service is not enabled.", true)
                val ok = a11y.clickNodeByTextOrDesc(action.target.ifBlank { action.query })
                SingleStepOutcome(ok, if (ok) "Clicked \"${action.target.ifBlank { action.query }}\"." else "Could not find clickable element \"${action.target}\".", ok)
            }

            ActionIntent.TYPE_TEXT -> {
                if (a11y == null) return SingleStepOutcome(false, "Accessibility Service is not enabled.", true)
                val ok = a11y.enterTextInFocusedOrEditable(action.query, action.target.ifBlank { null })
                SingleStepOutcome(ok, if (ok) "Entered text." else "No editable input field found on screen.", ok)
            }

            ActionIntent.SCROLL_DOWN -> {
                if (a11y == null) return SingleStepOutcome(false, "Accessibility Service is not enabled.", true)
                val ok = a11y.scrollScreen(forward = true)
                SingleStepOutcome(ok, if (ok) "Scrolled down." else "No scrollable view found.", ok)
            }

            ActionIntent.SCROLL_UP -> {
                if (a11y == null) return SingleStepOutcome(false, "Accessibility Service is not enabled.", true)
                val ok = a11y.scrollScreen(forward = false)
                SingleStepOutcome(ok, if (ok) "Scrolled up." else "No scrollable view found.", ok)
            }

            ActionIntent.READ_SCREEN -> {
                if (a11y == null) return SingleStepOutcome(false, "Accessibility Service is not enabled.", true)
                val lines = a11y.readScreenSummary(12)
                if (lines.isEmpty()) {
                    SingleStepOutcome(false, "No readable accessibility nodes found on screen.", true)
                } else {
                    SingleStepOutcome(true, "Screen highlights: ${lines.take(5).joinToString(", ")}.", true)
                }
            }

            ActionIntent.YOUTUBE_SEARCH -> {
                val res = youTubeAutomationHandler.searchOnYouTube(action.query.ifBlank { action.target })
                SingleStepOutcome(res.success, res.message, res.verifiedResultsPresent || !autoVerify)
            }

            ActionIntent.SET_MEDIA_VOLUME -> {
                val res = systemControlEngine.setMediaVolumePercent(action.numericValue ?: 50)
                val v = if (autoVerify && res.success) verificationEngine.verifyAction(action) else VerificationOutcome(res.success, "")
                SingleStepOutcome(res.success, res.message, v.verified)
            }

            ActionIntent.ADJUST_MEDIA_VOLUME -> {
                val res = systemControlEngine.adjustMediaVolume(action.boolValue ?: true)
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.SET_ALARM_VOLUME -> {
                val res = systemControlEngine.setAlarmVolumePercent(action.numericValue ?: 80)
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.SET_NOTIFICATION_VOLUME -> {
                val res = systemControlEngine.setNotificationVolumePercent(action.numericValue ?: 70)
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.MUTE_AUDIO -> {
                val res = systemControlEngine.setMute(true)
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.UNMUTE_AUDIO -> {
                val res = systemControlEngine.setMute(false)
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.SET_BRIGHTNESS -> {
                val res = systemControlEngine.setBrightnessPercent(action.numericValue ?: 50)
                val v = if (autoVerify && res.success && !res.openedSettingsFallback) verificationEngine.verifyAction(action) else VerificationOutcome(res.success, "")
                SingleStepOutcome(res.success, res.message, v.verified)
            }

            ActionIntent.ADJUST_BRIGHTNESS -> {
                val res = systemControlEngine.adjustBrightness(action.boolValue ?: true)
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.TOGGLE_TORCH -> {
                val desired = action.boolValue ?: !systemControlEngine.currentTorchState()
                val res = systemControlEngine.setTorch(desired)
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.READ_WIFI_STATE ->
                SingleStepOutcome(true, systemControlEngine.readWifiState(), true)

            ActionIntent.OPEN_WIFI_SETTINGS -> {
                val res = systemControlEngine.openWifiPanel()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.READ_BLUETOOTH_STATE ->
                SingleStepOutcome(true, systemControlEngine.readBluetoothState(), true)

            ActionIntent.OPEN_BLUETOOTH_SETTINGS -> {
                val res = systemControlEngine.openBluetoothSettings()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.GET_BATTERY_STATUS -> {
                val res = systemControlEngine.getBatteryStatus()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.SET_RINGER_MODE -> {
                val mode = when (action.target.lowercase()) {
                    "silent" -> AudioManager.RINGER_MODE_SILENT
                    "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
                    else -> AudioManager.RINGER_MODE_NORMAL
                }
                val res = systemControlEngine.setRingerMode(mode)
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.OPEN_DND_SETTINGS -> {
                val res = systemControlEngine.openDndSettings()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.OPEN_BATTERY_SAVER_SETTINGS -> {
                val res = systemControlEngine.openBatterySaverSettings()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.OPEN_AUTO_ROTATE_SETTINGS -> {
                val res = systemControlEngine.openAutoRotateSettings()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.OPEN_SCREEN_TIMEOUT_SETTINGS -> {
                val res = systemControlEngine.openScreenTimeoutSettings()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.OPEN_LOCATION_SETTINGS -> {
                val res = systemControlEngine.openLocationSettings()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.OPEN_HOTSPOT_SETTINGS -> {
                val res = systemControlEngine.openHotspotSettings()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.OPEN_AIRPLANE_SETTINGS -> {
                val res = systemControlEngine.openAirplaneModeSettings()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.OPEN_MOBILE_NETWORK_SETTINGS -> {
                val res = systemControlEngine.openMobileNetworkSettings()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.OPEN_QUICK_SETTINGS -> {
                val res = systemControlEngine.openQuickSettings()
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.CREATE_ALARM -> {
                val hour = action.hour
                val minute = action.minute ?: 0
                if (hour == null) {
                    return SingleStepOutcome(false, "Alarm hour was not specified. Please clarify the exact time.", true)
                }
                val mask = AlarmEngine.weekdaysMaskFromCsv(action.weekdaysCsv)
                val res = alarmEngine.createAlarm(
                    hour = hour,
                    minute = minute,
                    label = action.label.ifBlank { "Jarvis Alarm" },
                    dayOffset = action.dayOffset,
                    weekdaysMask = mask
                )
                val v = if (autoVerify && res.alarm != null) verificationEngine.verifyAction(action, alarmId = res.alarm.id) else VerificationOutcome(res.success, "")
                SingleStepOutcome(res.success, res.message, v.verified)
            }

            ActionIntent.CANCEL_ALARM -> {
                val res = alarmEngine.cancelMatchingAlarm(action.hour, action.minute, action.label.ifBlank { action.target })
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.TOGGLE_ALARM -> {
                val res = alarmEngine.cancelMatchingAlarm(action.hour, action.minute, action.label.ifBlank { action.target })
                SingleStepOutcome(res.success, res.message, res.success)
            }

            ActionIntent.CREATE_REMINDER -> {
                val hour = action.hour
                val minute = action.minute ?: 0
                val triggerAt = if (hour != null) {
                    AlarmEngine.computeNextTriggerMillis(hour, minute, action.dayOffset, 0)
                } else {
                    System.currentTimeMillis() + (action.durationSeconds?.times(1000L) ?: 3_600_000L)
                }
                val (_, msg) = reminderEngine.createReminder(
                    title = action.label.ifBlank { action.query.ifBlank { action.target } },
                    triggerAtMillis = triggerAt
                )
                SingleStepOutcome(true, msg, true)
            }

            ActionIntent.START_TIMER -> {
                val sec = action.durationSeconds ?: ((action.numericValue ?: 5) * 60)
                val timer = timerEngine.startTimer(sec, action.label.ifBlank { "Jarvis Timer" })
                SingleStepOutcome(true, "Started ${timer.label} for ${TimerEngine.formatSeconds(timer.totalSeconds)}.", true)
            }

            ActionIntent.CANCEL_TIMER -> {
                val count = timerEngine.cancelAllTimers()
                SingleStepOutcome(count > 0, if (count > 0) "Cancelled $count active timer(s)." else "No active timers running.", true)
            }

            ActionIntent.SAVE_MEMORY -> {
                val key = action.label.ifBlank { action.target.ifBlank { "Note" } }
                val value = action.query
                if (value.isBlank()) {
                    SingleStepOutcome(false, "Memory content was empty.", true)
                } else {
                    memoryEngine.saveMemoryFact("user_fact", key, value, approvedByUser = true)
                    SingleStepOutcome(true, "Saved \"$key\" to local memory.", true)
                }
            }

            ActionIntent.CLEAR_MEMORY -> {
                memoryEngine.clearAllMemories()
                SingleStepOutcome(true, "Cleared saved local memories.", true)
            }
        }
    }
}
