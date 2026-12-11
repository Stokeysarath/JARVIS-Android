package com.example

import com.example.ai.ActionIntent
import com.example.ai.ActionRegistryValidator
import com.example.ai.JarvisAiPlan
import com.example.ai.OfflineCommandParser
import com.example.ai.ProposedAction
import com.example.scheduling.AlarmEngine
import com.example.scheduling.TimerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class JarvisEnginesTest {

    @Test
    fun `action registry strips unknown intents, caps at 12, and enforces confirmation`() {
        val actions = (1..15).map {
            ProposedAction(intent = ActionIntent.OPEN_APP.name, target = "App$it")
        } + listOf(
            ProposedAction(intent = "EXEC_SHELL_COMMAND", target = "rm -rf"),
            ProposedAction(intent = ActionIntent.CANCEL_ALARM.name, hour = 6, requiresConfirmation = false)
        )

        val validated = ActionRegistryValidator.validate(
            JarvisAiPlan(
                spokenResponse = "Ok",
                displayResponse = "Ok",
                actions = actions
            ),
            enforceConfirmation = true
        )

        assertEquals(12, validated.actions.size)
        assertTrue(validated.actions.none { it.intent == "EXEC_SHELL_COMMAND" })

        val cancelPlan = ActionRegistryValidator.validate(
            JarvisAiPlan(
                spokenResponse = "Confirm",
                displayResponse = "Confirm",
                actions = listOf(
                    ProposedAction(
                        intent = ActionIntent.CANCEL_ALARM.name,
                        requiresConfirmation = false
                    )
                )
            ),
            enforceConfirmation = true
        )
        assertTrue(cancelPlan.actions.first().requiresConfirmation)
    }

    @Test
    fun `offline command parser recognizes youtube search, torch, volume, and timers`() {
        val yt = OfflineCommandParser.parse("Open YouTube and search for Android AI agent development")
        assertNotNull(yt)
        assertEquals(ActionIntent.YOUTUBE_SEARCH.name, yt?.actions?.first()?.intent)
        assertEquals("Android AI agent development", yt?.actions?.first()?.query)

        val timer = OfflineCommandParser.parse("Set a timer for 15 minutes")
        assertNotNull(timer)
        assertEquals(ActionIntent.START_TIMER.name, timer?.actions?.first()?.intent)
        assertEquals(900, timer?.actions?.first()?.durationSeconds)

        val torch = OfflineCommandParser.parse("Turn on flashlight")
        assertNotNull(torch)
        assertEquals(ActionIntent.TOGGLE_TORCH.name, torch?.actions?.first()?.intent)
        assertEquals(true, torch?.actions?.first()?.boolValue)

        val vol = OfflineCommandParser.parse("Set media volume to 70%")
        assertNotNull(vol)
        assertEquals(ActionIntent.SET_MEDIA_VOLUME.name, vol?.actions?.first()?.intent)
        assertEquals(70, vol?.actions?.first()?.numericValue)
    }

    @Test
    fun `alarm trigger calculation honors tomorrow and weekday masks`() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val tomorrow6am = AlarmEngine.computeNextTriggerMillis(
            hour = 6,
            minute = 0,
            dayOffset = 1,
            weekdaysMask = 0,
            nowMillis = baseCal.timeInMillis
        )
        val resultCal = Calendar.getInstance().apply { timeInMillis = tomorrow6am }
        assertEquals(11, resultCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(6, resultCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, resultCal.get(Calendar.MINUTE))

        val mask = AlarmEngine.weekdaysMaskFromCsv("MON,FRI")
        assertTrue((mask and (1 shl 0)) != 0)
        assertTrue((mask and (1 shl 4)) != 0)
        assertFalse((mask and (1 shl 1)) != 0)

        assertEquals("6:05 AM", AlarmEngine.formatTime(6, 5))
        assertEquals("7:30 PM", AlarmEngine.formatTime(19, 30))
        assertEquals("15:00", TimerEngine.formatSeconds(900))
    }
}
