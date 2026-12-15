package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.AppUsageColorGroup
import com.akku.tracker.domain.model.HourlyAppStat
import com.akku.tracker.domain.model.TelemetrySample
import com.akku.tracker.domain.model.ThermalDrainCause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrainCauseCorrelatorTest {
    private val correlator = DrainCauseCorrelator()

    @Test
    fun `distinguishes app load charging heat and possible external heat`() {
        val hour = (1_700_000_000_000L / 3_600_000L) * 3_600_000L
        val samples = listOf(
            TelemetrySample(1, hour + 60_000L, -200, 3900, 29.0f, 80, false, false, false, null),
            TelemetrySample(2, hour + 300_000L, -180, 3890, 32.0f, 80, false, false, false, null),
            TelemetrySample(3, hour + 1_500_000L, -1450, 3820, 35.5f, 76, false, true, false, "com.game.heavy"),
            TelemetrySample(4, hour + 2_700_000L, 2500, 4200, 39.2f, 84, true, false, false, null)
        )
        val hourlyApps = listOf(
            HourlyAppStat(hour, "com.game.heavy", "Heavy Game", AppUsageColorGroup.GAMES, 180.0, 900_000L, false)
        )
        val findings = correlator.analyze(samples, hourlyApps)
        assertEquals(3, findings.size)
        assertTrue(findings.any { it.cause == ThermalDrainCause.POSSIBLE_EXTERNAL_HEAT })
        assertTrue(findings.any { it.cause == ThermalDrainCause.APP_LOAD && "Heavy Game" in it.involvedApps })
        assertTrue(findings.any { it.cause == ThermalDrainCause.CHARGING_HEAT })
    }
}
