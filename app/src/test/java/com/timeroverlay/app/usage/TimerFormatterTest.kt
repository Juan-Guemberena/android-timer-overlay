package com.timeroverlay.app.usage

import com.timeroverlay.app.data.OvertimeBehavior
import org.junit.Assert.assertEquals
import org.junit.Test

class TimerFormatterTest {

    @Test
    fun `formats one hour or more as hours and minutes`() {
        val formatted = TimerFormatter.formatRemaining(
            remainingSeconds = 5040L, // 1h 24m
            overtimeBehavior = OvertimeBehavior.STOP_AT_ZERO
        )
        assertEquals("1h 24m", formatted.text)
        assertEquals(PillVisualState.NORMAL, formatted.state)
    }

    @Test
    fun `formats under one hour as mm ss`() {
        val formatted = TimerFormatter.formatRemaining(
            remainingSeconds = 14 * 60L + 32L,
            overtimeBehavior = OvertimeBehavior.STOP_AT_ZERO
        )
        assertEquals("14:32", formatted.text)
        assertEquals(PillVisualState.NORMAL, formatted.state)
    }

    @Test
    fun `switches to warning state at or below 5 minutes`() {
        val atFiveMin = TimerFormatter.formatRemaining(300L, OvertimeBehavior.STOP_AT_ZERO)
        assertEquals("05:00", atFiveMin.text)
        assertEquals(PillVisualState.WARNING, atFiveMin.state)

        val aboveFiveMin = TimerFormatter.formatRemaining(301L, OvertimeBehavior.STOP_AT_ZERO)
        assertEquals(PillVisualState.NORMAL, aboveFiveMin.state)
    }

    @Test
    fun `handles over limit according to overtime behavior`() {
        val stopped = TimerFormatter.formatRemaining(-135L, OvertimeBehavior.STOP_AT_ZERO)
        assertEquals("00:00", stopped.text)
        assertEquals(PillVisualState.OVER_LIMIT, stopped.state)

        val negative = TimerFormatter.formatRemaining(-135L, OvertimeBehavior.COUNT_NEGATIVE)
        assertEquals("-02:15", negative.text)
        assertEquals(PillVisualState.OVER_LIMIT, negative.state)
    }
}
