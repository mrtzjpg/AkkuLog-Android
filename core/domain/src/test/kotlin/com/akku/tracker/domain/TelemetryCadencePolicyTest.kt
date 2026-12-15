package com.akku.tracker.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class TelemetryCadencePolicyTest {
    private val policy = TelemetryCadencePolicy()

    @Test
    fun `charging always uses 2 minute cadence`() {
        val res = policy.decide(TelemetryCadenceInput(true, false, true, 2200, 35f, 34f, null, 10_000L))
        assertEquals(2, (res as TelemetryCadenceDecision.ScheduleAfterMinutes).minutes)
    }

    @Test
    fun `doze mode couples strictly with snapshots`() {
        val res = policy.decide(TelemetryCadenceInput(false, false, true, -120, 27f, 27f, null, 10_000L))
        assertEquals(TelemetryCadenceDecision.CoupledWithSnapshotOnly, res)
    }

    @Test
    fun `screen off elevated stays at 5 min within window then drops to 15 min`() {
        val start = 1_000_000L
        val inside = policy.decide(TelemetryCadenceInput(false, false, false, -1100, 34f, 32f, start, start + 5 * 60_000L))
        assertEquals(5, (inside as TelemetryCadenceDecision.ScheduleAfterMinutes).minutes)
        val expired = policy.decide(TelemetryCadenceInput(false, false, false, -1100, 34f, 32f, start, start + 20 * 60_000L))
        assertEquals(15, (expired as TelemetryCadenceDecision.ScheduleAfterMinutes).minutes)
    }
}
