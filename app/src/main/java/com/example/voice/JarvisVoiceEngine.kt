package com.example.voice

import kotlinx.coroutines.flow.StateFlow

enum class AssistantActivityState {
    IDLE,
    WAKE_LISTENING,
    LISTENING,
    THINKING,
    EXECUTING,
    SPEAKING
}

class JarvisVoiceEngine(
    val wakeWordEngine: WakeWordEngine,
    val speechRecognitionEngine: SpeechRecognitionEngine,
    val textToSpeechEngine: TextToSpeechEngine
) {
    val wakeStatus: StateFlow<WakeWordStatus> = wakeWordEngine.status
    val wakeWaveform: StateFlow<List<Float>> = wakeWordEngine.waveformLevels
    val isRecognizingSpeech: StateFlow<Boolean> = speechRecognitionEngine.isListening
    val speechRms: StateFlow<Float> = speechRecognitionEngine.rmsLevel
    val isSpeaking: StateFlow<Boolean> = textToSpeechEngine.isSpeaking

    fun beginCommandListening() {
        textToSpeechEngine.stop()
        wakeWordEngine.pauseForCommandRecognition()
        speechRecognitionEngine.startListening()
    }

    fun speakAndMaybeResumeWake(
        text: String,
        voiceOutputEnabled: Boolean,
        shouldResumeWakeWord: Boolean
    ) {
        if (!voiceOutputEnabled || text.isBlank()) {
            if (shouldResumeWakeWord) {
                wakeWordEngine.resumeAfterCommandRecognition()
            }
            return
        }
        textToSpeechEngine.speak(text) {
            if (shouldResumeWakeWord) {
                wakeWordEngine.resumeAfterCommandRecognition()
            }
        }
    }

    fun emergencyStopAll() {
        speechRecognitionEngine.cancel()
        textToSpeechEngine.stop()
        wakeWordEngine.stopListening()
    }
}
