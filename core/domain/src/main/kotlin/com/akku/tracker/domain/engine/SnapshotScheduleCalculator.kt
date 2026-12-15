package com.akku.tracker.domain.engine

object SnapshotScheduleCalculator {

    const val TOP_OF_HOUR_BUFFER_MINUTES = 8L
    private const val HOUR_MS = 3_600_000L

    fun computeNextSnapshotMillis(
        nowMillis: Long,
        intervalMinutes: Int,
        bufferMinutes: Long = TOP_OF_HOUR_BUFFER_MINUTES
    ): Long {
        val clampedIntervalMs = intervalMinutes.coerceIn(15, 60) * 60_000L
        val intervalTarget = nowMillis + clampedIntervalMs
        val nextTopOfHour = ((nowMillis / HOUR_MS) + 1L) * HOUR_MS
        val bufferMs = bufferMinutes.coerceIn(5L, 10L) * 60_000L

        return when {
            intervalTarget >= nextTopOfHour -> nextTopOfHour
            (nextTopOfHour - intervalTarget) <= bufferMs -> nextTopOfHour
            else -> intervalTarget
        }
    }

    fun computeInitialDelayMillis(
        nowMillis: Long,
        intervalMinutes: Int,
        bufferMinutes: Long = TOP_OF_HOUR_BUFFER_MINUTES
    ): Long {
        val target = computeNextSnapshotMillis(nowMillis, intervalMinutes, bufferMinutes)
        return (target - nowMillis).coerceAtLeast(10_000L)
    }
}
