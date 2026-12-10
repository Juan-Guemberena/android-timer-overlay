package com.timeroverlay.app.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class UsageEventType {
    RESUMED,
    PAUSED,
    SCREEN_OFF
}

data class UsageEventRecord(
    val packageName: String,
    val timestampMillis: Long,
    val type: UsageEventType
)

data class UsageSnapshot(
    val currentForegroundPackage: String?,
    val usedTodayMillisByPackage: Map<String, Long>,
    val snapshotTimeMillis: Long
) {
    fun usedTodayMillis(packageName: String): Long =
        usedTodayMillisByPackage[packageName] ?: 0L
}

/**
 * Pure, deterministic accumulator for Android UsageEvents.
 * Handles:
 * - Full daily scan from local midnight (00:00:00)
 * - Exact resume/pause pairing per package
 * - Live elapsed time for currently resumed app
 * - Incremental window updates with overlap deduplication
 * - Midnight rollover detection and reset
 */
class UsageAccumulator(
    private val zoneId: ZoneId = ZoneId.systemDefault()
) {
    private var currentDay: LocalDate? = null
    private var startOfDayMillis: Long = 0L
    private var lastEventTimestampProcessed: Long = 0L
    private var lastTickTimeMillis: Long = 0L

    private val completedUsageMillis = mutableMapOf<String, Long>()
    private var activePackage: String? = null
    private var activeResumedAtMillis: Long = 0L

    fun startOfLocalDayMillis(nowMillis: Long): Long {
        val date = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun isNewDay(nowMillis: Long): Boolean {
        val date = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return currentDay != null && currentDay != date
    }

    /**
     * Replaces internal state from a full day's UsageEvents list [startOfDay..nowMillis].
     */
    fun seedFromFullDayEvents(
        events: List<UsageEventRecord>,
        nowMillis: Long
    ): UsageSnapshot {
        val date = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val dayStart = date.atStartOfDay(zoneId).toInstant().toEpochMilli()

        currentDay = date
        startOfDayMillis = dayStart
        completedUsageMillis.clear()
        activePackage = null
        activeResumedAtMillis = 0L
        lastEventTimestampProcessed = dayStart
        lastTickTimeMillis = nowMillis

        val sortedEvents = events
            .filter { it.timestampMillis in dayStart..nowMillis }
            .sortedBy { it.timestampMillis }

        for (event in sortedEvents) {
            applyEvent(event)
            if (event.timestampMillis > lastEventTimestampProcessed) {
                lastEventTimestampProcessed = event.timestampMillis
            }
        }

        return buildSnapshot(nowMillis)
    }

    /**
     * Applies incremental UsageEvents queried from (lastPollTime - 2000ms) to nowMillis.
     * Deduplicates events already processed by timestamp.
     * If a midnight rollover occurred since the last update, returns null to signal
     * the caller should perform a full day re-sync.
     */
    fun applyIncrementalEvents(
        events: List<UsageEventRecord>,
        nowMillis: Long
    ): UsageSnapshot? {
        if (currentDay == null || isNewDay(nowMillis)) {
            return null
        }

        val sortedNewEvents = events
            .filter { it.timestampMillis > lastEventTimestampProcessed && it.timestampMillis <= nowMillis }
            .sortedBy { it.timestampMillis }

        for (event in sortedNewEvents) {
            applyEvent(event)
            lastEventTimestampProcessed = event.timestampMillis
        }

        lastTickTimeMillis = nowMillis
        return buildSnapshot(nowMillis)
    }

    private fun applyEvent(event: UsageEventRecord) {
        when (event.type) {
            UsageEventType.RESUMED -> {
                val previous = activePackage
                if (previous != null && previous != event.packageName) {
                    closeActivePackage(event.timestampMillis)
                }
                if (activePackage != event.packageName) {
                    activePackage = event.packageName
                    activeResumedAtMillis = event.timestampMillis
                }
            }
            UsageEventType.PAUSED -> {
                if (activePackage == event.packageName) {
                    closeActivePackage(event.timestampMillis)
                }
            }
            UsageEventType.SCREEN_OFF -> {
                if (activePackage != null) {
                    closeActivePackage(event.timestampMillis)
                }
            }
        }
    }

    private fun closeActivePackage(endTimestampMillis: Long) {
        val pkg = activePackage ?: return
        val elapsed = (endTimestampMillis - activeResumedAtMillis).coerceAtLeast(0L)
        completedUsageMillis[pkg] = (completedUsageMillis[pkg] ?: 0L) + elapsed
        activePackage = null
        activeResumedAtMillis = 0L
    }

    private fun buildSnapshot(nowMillis: Long): UsageSnapshot {
        val totals = HashMap<String, Long>(completedUsageMillis.size + 1)
        totals.putAll(completedUsageMillis)

        val currentPkg = activePackage
        if (currentPkg != null) {
            val liveElapsed = (nowMillis - activeResumedAtMillis).coerceAtLeast(0L)
            totals[currentPkg] = (totals[currentPkg] ?: 0L) + liveElapsed
        }

        return UsageSnapshot(
            currentForegroundPackage = currentPkg,
            usedTodayMillisByPackage = totals,
            snapshotTimeMillis = nowMillis
        )
    }
}

/**
 * Android UsageStatsManager wrapper backed by UsageAccumulator.
 * Uses queryEvents() exclusively (never queryUsageStats()) for second-level accuracy.
 */
class UsageTracker(
    context: Context,
    private val clock: () -> Long = { System.currentTimeMillis() },
    zoneId: ZoneId = ZoneId.systemDefault()
) {
    private val usageStatsManager =
        context.applicationContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val accumulator = UsageAccumulator(zoneId)

    private var lastPollTimeMillis: Long = 0L
    private var lastFullSyncTimeMillis: Long = 0L

    fun fullSync(): UsageSnapshot {
        val now = clock()
        val startOfDay = accumulator.startOfLocalDayMillis(now)
        val events = queryEventsRange(startOfDay, now)
        lastPollTimeMillis = now
        lastFullSyncTimeMillis = now
        return accumulator.seedFromFullDayEvents(events, now)
    }

    fun pollIncremental(): UsageSnapshot {
        val now = clock()
        val needsFullSync = lastFullSyncTimeMillis == 0L ||
            accumulator.isNewDay(now) ||
            (now - lastFullSyncTimeMillis) >= FULL_SYNC_INTERVAL_MS

        if (needsFullSync) {
            return fullSync()
        }

        val queryStart = (lastPollTimeMillis - INCREMENTAL_OVERLAP_MS).coerceAtLeast(
            accumulator.startOfLocalDayMillis(now)
        )
        val events = queryEventsRange(queryStart, now)
        lastPollTimeMillis = now

        return accumulator.applyIncrementalEvents(events, now) ?: fullSync()
    }

    @Suppress("DEPRECATION")
    private fun queryEventsRange(startMillis: Long, endMillis: Long): List<UsageEventRecord> {
        if (endMillis <= startMillis) return emptyList()
        val usageEvents = usageStatsManager.queryEvents(startMillis, endMillis) ?: return emptyList()
        val out = ArrayList<UsageEventRecord>()
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val mappedType = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_FOREGROUND -> UsageEventType.RESUMED

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.MOVE_TO_BACKGROUND -> UsageEventType.PAUSED

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEventType.SCREEN_OFF

                else -> null
            }
            if (mappedType != null) {
                out.add(
                    UsageEventRecord(
                        packageName = pkg,
                        timestampMillis = event.timeStamp,
                        type = mappedType
                    )
                )
            }
        }
        return out
    }

    companion object {
        const val INCREMENTAL_OVERLAP_MS = 2_000L
        const val FULL_SYNC_INTERVAL_MS = 60_000L
    }
}
