package com.akku.tracker.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class SnapshotScheduleCalculatorTest {
    private val hourMs = 3_600_000L
    private val minMs = 60_000L

    @Test
    fun `schedules regular interval when well before top of hour`() {
        val baseHour = 1_700_000_000_000L / hourMs * hourMs
        val now = baseHour + 10 * minMs
        assertEquals(baseHour + 25 * minMs, SnapshotScheduleCalculator.computeNextSnapshotMillis(now, 15))
    }

    @Test
    fun `skips intermediate run and aligns to top of hour inside 8 minute buffer`() {
        val baseHour = 1_700_000_000_000L / hourMs * hourMs
        val now = baseHour + 38 * minMs
        assertEquals(baseHour + hourMs, SnapshotScheduleCalculator.computeNextSnapshotMillis(now, 15))
    }

    @Test
    fun `caps target at top of hour when interval crosses hour boundary`() {
        val baseHour = 1_700_000_000_000L / hourMs * hourMs
        val now = baseHour + 40 * minMs
        assertEquals(baseHour + hourMs, SnapshotScheduleCalculator.computeNextSnapshotMillis(now, 30))
    }
}
