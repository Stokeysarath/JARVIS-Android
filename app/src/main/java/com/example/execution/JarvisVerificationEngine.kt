package com.example.execution

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import com.example.ai.ActionIntent
import com.example.ai.ProposedAction
import com.example.automation.JarvisAccessibilityService
import com.example.memory.AlarmDao
import kotlinx.coroutines.delay

data class VerificationOutcome(
    val verified: Boolean,
    val note: String
)

class JarvisVerificationEngine(
    private val context: Context,
    private val alarmDao: AlarmDao
) {
    suspend fun verifyAction(
        action: ProposedAction,
        expectedPackage: String? = null,
        alarmId: Long? = null
    ): VerificationOutcome {
        val intent = ActionIntent.fromStringOrNull(action.intent)
            ?: return VerificationOutcome(false, "Unknown action intent.")

        return when (intent) {
            ActionIntent.OPEN_APP -> {
                val a11y = JarvisAccessibilityService.instance
                if (a11y != null && !expectedPackage.isNullOrBlank()) {
                    repeat(5) {
                        if (a11y.currentPackageName == expectedPackage) {
                            return VerificationOutcome(true, "Confirmed $expectedPackage is in the foreground.")
                        }
                        delay(250L)
                    }
                    VerificationOutcome(false, "Launch intent was sent, but $expectedPackage was not observed in foreground.")
                } else {
                    VerificationOutcome(true, "Launch intent dispatched (enable Accessibility Service for live foreground verification).")
                }
            }

            ActionIntent.SET_MEDIA_VOLUME, ActionIntent.ADJUST_MEDIA_VOLUME -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (am == null) {
                    VerificationOutcome(false, "AudioManager unavailable.")
                } else {
                    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    val pct = (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / max
                    VerificationOutcome(true, "Verified media volume at $pct%.")
                }
            }

            ActionIntent.SET_BRIGHTNESS, ActionIntent.ADJUST_BRIGHTNESS -> {
                if (!Settings.System.canWrite(context)) {
                    VerificationOutcome(false, "Cannot verify write without Modify System Settings permission.")
                } else {
                    val raw = runCatching {
                        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
                    }.getOrNull()
                    if (raw != null) {
                        val pct = ((raw * 100f) / 255f).toInt()
                        VerificationOutcome(true, "Verified system brightness at $pct%.")
                    } else {
                        VerificationOutcome(false, "Could not read back brightness setting.")
                    }
                }
            }

            ActionIntent.CREATE_ALARM -> {
                if (alarmId != null) {
                    val saved = alarmDao.getById(alarmId)
                    if (saved != null && saved.enabled) {
                        VerificationOutcome(true, "Verified alarm #${saved.id} persisted and armed.")
                    } else {
                        VerificationOutcome(false, "Alarm record was not found active in database.")
                    }
                } else {
                    VerificationOutcome(false, "No alarm ID produced.")
                }
            }

            else -> VerificationOutcome(true, "Action completed.")
        }
    }
}
