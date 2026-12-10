package com.timeroverlay.app.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class UsageAccumulatorTest {

    private val utc = ZoneOffset.UTC

    private fun millis(year: Int, month: Int, day: Int, hour: Int, min: Int, sec: Int = 0): Long {
        return LocalDateTime.of(year, month, day, hour, min, sec)
            .toInstant(utc)
            .toEpochMilli()
    }

    @Test
    fun `pairs multiple resume and pause sessions accurately`() {
        val accumulator = UsageAccumulator(utc)
        val events = listOf(
            UsageEventRecord("com.social.app", millis(2026, 6, 1, 9, 0, 0), UsageEventType.RESUMED),
            UsageEventRecord("com.social.app", millis(2026, 6, 1, 9, 10, 0), UsageEventType.PAUSED),
            UsageEventRecord("com.video.app", millis(2026, 6, 1, 9, 12, 0), UsageEventType.RESUMED),
            UsageEventRecord("com.video.app", millis(2026, 6, 1, 9, 17, 0), UsageEventType.PAUSED),
            UsageEventRecord("com.social.app", millis(2026, 6, 1, 10, 0, 0), UsageEventType.RESUMED),
            UsageEventRecord("com.social.app", millis(2026, 6, 1, 10, 5, 30), UsageEventType.PAUSED)
        )

        val now = millis(2026, 6, 1, 10, 10, 0)
        val snapshot = accumulator.seedFromFullDayEvents(events, now)

        assertNull(snapshot.currentForegroundPackage)
        assertEquals((15 * 60 + 30) * 1000L, snapshot.usedTodayMillis("com.social.app"))
        assertEquals(5 * 60 * 1000L, snapshot.usedTodayMillis("com.video.app"))
    }

    @Test
    fun `includes live elapsed time for currently resumed app`() {
        val accumulator = UsageAccumulator(utc)
        val events = listOf(
            UsageEventRecord("com.social.app", millis(2026, 6, 1, 12, 0, 0), UsageEventType.RESUMED)
        )

        val now = millis(2026, 6, 1, 12, 3, 45)
        val snapshot = accumulator.seedFromFullDayEvents(events, now)

        assertEquals("com.social.app", snapshot.currentForegroundPackage)
        assertEquals((3 * 60 + 45) * 1000L, snapshot.usedTodayMillis("com.social.app"))
    }

    @Test
    fun `incremental polling deduplicates overlapping events and advances live timer`() {
        val accumulator = UsageAccumulator(utc)
        val initialEvents = listOf(
            UsageEventRecord("com.social.app", millis(2026, 6, 1, 14, 0, 0), UsageEventType.RESUMED)
        )
        val t0 = millis(2026, 6, 1, 14, 0, 10)
        val snap0 = accumulator.seedFromFullDayEvents(initialEvents, t0)
        assertEquals(10_000L, snap0.usedTodayMillis("com.social.app"))

        // Poll 1 second later with overlapping initial event included
        val t1 = millis(2026, 6, 1, 14, 0, 11)
        val snap1 = accumulator.applyIncrementalEvents(initialEvents, t1)
        assertNotNull(snap1)
        assertEquals(11_000L, snap1!!.usedTodayMillis("com.social.app"))
        assertEquals("com.social.app", snap1.currentForegroundPackage)

        // App pauses at 14:00:12, another app resumes at 14:00:13
        val t2 = millis(2026, 6, 1, 14, 0, 15)
        val switchEvents = listOf(
            UsageEventRecord("com.social.app", millis(2026, 6, 1, 14, 0, 12), UsageEventType.PAUSED),
            UsageEventRecord("com.launcher", millis(2026, 6, 1, 14, 0, 13), UsageEventType.RESUMED)
        )
        val snap2 = accumulator.applyIncrementalEvents(switchEvents, t2)
        assertNotNull(snap2)
        assertEquals(12_000L, snap2!!.usedTodayMillis("com.social.app"))
        assertEquals("com.launcher", snap2.currentForegroundPackage)
        assertEquals(2_000L, snap2.usedTodayMillis("com.launcher"))
    }

    @Test
    fun `screen off closes active session`() {
        val accumulator = UsageAccumulator(utc)
        val events = listOf(
            UsageEventRecord("com.social.app", millis(2026, 6, 1, 15, 0, 0), UsageEventType.RESUMED),
            UsageEventRecord("android", millis(2026, 6, 1, 15, 2, 0), UsageEventType.SCREEN_OFF)
        )

        val now = millis(2026, 6, 1, 15, 30, 0)
        val snapshot = accumulator.seedFromFullDayEvents(events, now)

        assertNull(snapshot.currentForegroundPackage)
        assertEquals(120_000L, snapshot.usedTodayMillis("com.social.app"))
    }

    @Test
    fun `detects midnight rollover and resets daily totals`() {
        val accumulator = UsageAccumulator(utc)
        val day1Events = listOf(
            UsageEventRecord("com.social.app", millis(2026, 6, 1, 23, 50, 0), UsageEventType.RESUMED),
            UsageEventRecord("com.social.app", millis(2026, 6, 1, 23, 59, 50), UsageEventType.PAUSED)
        )
        val beforeMidnight = millis(2026, 6, 1, 23, 59, 55)
        val snapBefore = accumulator.seedFromFullDayEvents(day1Events, beforeMidnight)
        assertEquals((9 * 60 + 50) * 1000L, snapBefore.usedTodayMillis("com.social.app"))
        assertFalse(accumulator.isNewDay(beforeMidnight))

        val afterMidnight = millis(2026, 6, 2, 0, 0, 5)
        assertTrue(accumulator.isNewDay(afterMidnight))
        // Incremental update signals caller to do full day re-sync
        assertNull(accumulator.applyIncrementalEvents(emptyList(), afterMidnight))

        // Full day re-sync on new day ignores yesterday's events
        val day2Events = day1Events + listOf(
            UsageEventRecord("com.social.app", millis(2026, 6, 2, 0, 0, 2), UsageEventType.RESUMED)
        )
        val snapAfter = accumulator.seedFromFullDayEvents(day2Events, afterMidnight)
        assertEquals(3_000L, snapAfter.usedTodayMillis("com.social.app"))
        assertEquals("com.social.app", snapAfter.currentForegroundPackage)
    }
}
