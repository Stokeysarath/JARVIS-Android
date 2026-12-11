package com.example.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

private const val TAG = "WakeWordEngine"
private const val SAMPLE_RATE_HZ = 16_000
private const val FRAME_SAMPLES = 512

enum class WakeWordStatus {
    STOPPED,
    LISTENING,
    PAUSED_FOR_COMMAND,
    PERMISSION_REQUIRED,
    HARDWARE_UNAVAILABLE
}

class WakeWordEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var sensitivity: Float = 0.60f

    @Volatile
    private var wakePhrase: String = "Hey Jarvis"

    @Volatile
    private var pausedForSpeechRecognizer = false

    private val _status = MutableStateFlow(WakeWordStatus.STOPPED)
    val status: StateFlow<WakeWordStatus> = _status.asStateFlow()

    private val _waveformLevels = MutableStateFlow(List(24) { 0.08f })
    val waveformLevels: StateFlow<List<Float>> = _waveformLevels.asStateFlow()

    private val _wakeDetections = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val wakeDetections: SharedFlow<String> = _wakeDetections.asSharedFlow()

    fun configure(phrase: String, newSensitivity: Float) {
        wakePhrase = phrase.ifBlank { "Hey Jarvis" }
        sensitivity = newSensitivity.coerceIn(0.2f, 0.95f)
    }

    fun startListening() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            _status.value = WakeWordStatus.PERMISSION_REQUIRED
            return
        }
        if (captureJob?.isActive == true && !pausedForSpeechRecognizer) {
            return
        }
        pausedForSpeechRecognizer = false
        startAudioCaptureLoop()
    }

    fun pauseForCommandRecognition() {
        pausedForSpeechRecognizer = true
        stopAudioRecordOnly()
        if (_status.value == WakeWordStatus.LISTENING) {
            _status.value = WakeWordStatus.PAUSED_FOR_COMMAND
        }
    }

    fun resumeAfterCommandRecognition() {
        if (!pausedForSpeechRecognizer) return
        pausedForSpeechRecognizer = false
        startListening()
    }

    fun stopListening() {
        pausedForSpeechRecognizer = false
        captureJob?.cancel()
        captureJob = null
        stopAudioRecordOnly()
        _waveformLevels.value = List(24) { 0.08f }
        _status.value = WakeWordStatus.STOPPED
    }

    fun triggerManualWake() {
        _wakeDetections.tryEmit(wakePhrase)
    }

    private fun startAudioCaptureLoop() {
        captureJob?.cancel()
        captureJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf == AudioRecord.ERROR || minBuf == AudioRecord.ERROR_BAD_VALUE) {
                _status.value = WakeWordStatus.HARDWARE_UNAVAILABLE
                return@launch
            }

            val bufferSize = maxOf(minBuf * 2, FRAME_SAMPLES * 4)
            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            } catch (e: SecurityException) {
                Log.e(TAG, "Microphone permission denied", e)
                _status.value = WakeWordStatus.PERMISSION_REQUIRED
                return@launch
            } catch (e: Exception) {
                Log.e(TAG, "AudioRecord init error", e)
                _status.value = WakeWordStatus.HARDWARE_UNAVAILABLE
                return@launch
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                _status.value = WakeWordStatus.HARDWARE_UNAVAILABLE
                return@launch
            }

            audioRecord = recorder
            try {
                recorder.startRecording()
                _status.value = WakeWordStatus.LISTENING
                processAcousticFrames(recorder)
            } catch (e: Exception) {
                Log.e(TAG, "Wake-word audio loop error", e)
                _status.value = WakeWordStatus.HARDWARE_UNAVAILABLE
            } finally {
                stopAudioRecordOnly()
            }
        }
    }

    private suspend fun CoroutineScope.processAcousticFrames(recorder: AudioRecord) {
        val frame = ShortArray(FRAME_SAMPLES)
        var noiseFloor = 180.0
        var lastTriggerMs = 0L
        var syllableCount = 0
        var inSpeechBurst = false
        var burstFrameCount = 0
        var quietFrameCount = 0

        while (isActive && !pausedForSpeechRecognizer) {
            val samplesRead = recorder.read(frame, 0, frame.size)
            if (samplesRead <= 0) continue

            var energySum = 0.0
            var crossings = 0
            for (i in 0 until samplesRead) {
                val v = frame[i].toDouble()
                energySum += v * v
                if (i > 0 && ((frame[i] >= 0 && frame[i - 1] < 0) || (frame[i] < 0 && frame[i - 1] >= 0))) {
                    crossings++
                }
            }
            val rms = sqrt(energySum / samplesRead)
            val zcr = crossings.toDouble() / samplesRead

            if (!inSpeechBurst) {
                noiseFloor = noiseFloor * 0.96 + rms.coerceAtMost(2500.0) * 0.04
            }

            val barLevel = ((rms / 4500.0).toFloat()).coerceIn(0.06f, 1.0f)
            _waveformLevels.value = _waveformLevels.value.drop(1) + barLevel

            val multiplier = 4.4 - (sensitivity * 2.4)
            val threshold = maxOf(420.0, noiseFloor * multiplier)
            val vocalBand = zcr in 0.03..0.38

            if (rms > threshold && vocalBand) {
                quietFrameCount = 0
                if (!inSpeechBurst) {
                    inSpeechBurst = true
                    burstFrameCount = 1
                } else {
                    burstFrameCount++
                }
            } else {
                quietFrameCount++
                if (inSpeechBurst && quietFrameCount >= 3) {
                    if (burstFrameCount in 3..26) {
                        syllableCount++
                    }
                    inSpeechBurst = false
                    burstFrameCount = 0
                }
                if (quietFrameCount > 28) {
                    syllableCount = 0
                }
            }

            val now = System.currentTimeMillis()
            if (syllableCount >= 2 && now - lastTriggerMs > 3000L) {
                syllableCount = 0
                lastTriggerMs = now
                _wakeDetections.emit(wakePhrase)
            }
        }
    }

    private fun stopAudioRecordOnly() {
        runCatching {
            audioRecord?.let { rec ->
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
                rec.release()
            }
        }
        audioRecord = null
    }
}
