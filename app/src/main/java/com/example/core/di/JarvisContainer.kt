package com.example.core.di

import android.content.Context
import com.example.ai.FirebaseJarvisAIEngine
import com.example.ai.JarvisAIEngine
import com.example.automation.AndroidAppDiscoveryEngine
import com.example.automation.AppDiscoveryEngine
import com.example.automation.YouTubeAutomationHandler
import com.example.core.context.SystemContextProvider
import com.example.core.permissions.PermissionManager
import com.example.core.settings.JarvisSettingsStore
import com.example.execution.JarvisActionEngine
import com.example.execution.JarvisVerificationEngine
import com.example.memory.JarvisDatabase
import com.example.memory.JarvisMemoryEngine
import com.example.memory.RoomJarvisMemoryEngine
import com.example.scheduling.AlarmEngine
import com.example.scheduling.ReminderEngine
import com.example.scheduling.TimerEngine
import com.example.system.SystemControlEngine
import com.example.voice.JarvisVoiceEngine
import com.example.voice.SpeechRecognitionEngine
import com.example.voice.TextToSpeechEngine
import com.example.voice.WakeWordEngine

class JarvisContainer private constructor(context: Context) {

    private val appContext = context.applicationContext

    val database: JarvisDatabase = JarvisDatabase.getInstance(appContext)
    val settingsStore: JarvisSettingsStore = JarvisSettingsStore(appContext)
    val permissionManager: PermissionManager = PermissionManager(appContext)
    val memoryEngine: JarvisMemoryEngine = RoomJarvisMemoryEngine(database)

    val appDiscoveryEngine: AppDiscoveryEngine = AndroidAppDiscoveryEngine(appContext)
    val systemContextProvider: SystemContextProvider = SystemContextProvider(appContext, appDiscoveryEngine)
    val systemControlEngine: SystemControlEngine = SystemControlEngine(appContext, permissionManager)
    val youTubeAutomationHandler: YouTubeAutomationHandler = YouTubeAutomationHandler(appContext, appDiscoveryEngine)

    val alarmEngine: AlarmEngine = AlarmEngine(appContext, database.alarmDao(), permissionManager)
    val timerEngine: TimerEngine = TimerEngine(appContext)
    val reminderEngine: ReminderEngine = ReminderEngine(appContext, database.reminderDao())

    val aiEngine: JarvisAIEngine = FirebaseJarvisAIEngine()
    val verificationEngine: JarvisVerificationEngine = JarvisVerificationEngine(appContext, database.alarmDao())
    val actionEngine: JarvisActionEngine = JarvisActionEngine(
        appDiscoveryEngine = appDiscoveryEngine,
        youTubeAutomationHandler = youTubeAutomationHandler,
        systemControlEngine = systemControlEngine,
        alarmEngine = alarmEngine,
        timerEngine = timerEngine,
        reminderEngine = reminderEngine,
        memoryEngine = memoryEngine,
        verificationEngine = verificationEngine
    )

    val wakeWordEngine: WakeWordEngine = WakeWordEngine(appContext)
    val speechRecognitionEngine: SpeechRecognitionEngine = SpeechRecognitionEngine(appContext)
    val textToSpeechEngine: TextToSpeechEngine = TextToSpeechEngine(appContext)
    val voiceEngine: JarvisVoiceEngine = JarvisVoiceEngine(
        wakeWordEngine = wakeWordEngine,
        speechRecognitionEngine = speechRecognitionEngine,
        textToSpeechEngine = textToSpeechEngine
    )

    companion object {
        @Volatile
        private var INSTANCE: JarvisContainer? = null

        fun getInstance(context: Context): JarvisContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: JarvisContainer(context).also { INSTANCE = it }
            }
        }
    }
}
