package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.ChargerType
import com.akku.tracker.domain.model.ChargingSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryWearEngineTest {

    private val engine = BatteryWearEngine()

    @Test
    fun `80 to 100 charge yields 0_10 classic used and 0_75 weighted wear`() {
        val classic = engine.computeClassicCyclesForSession(80, 100)
        val wear = engine.computeWeightedWearForSession(80, 100)
        assertEquals(0.10, classic, 0.001)
        assertEquals(0.75, wear, 0.001)
    }

    @Test
    fun `0 to 50 charge is gentler and scores higher quality than 80 to 100`() {
        val gentle = ChargingSession(1, 1000L, 2000L, 20, 70, 2400.0, 4800.0, 32.0f, ChargerType.AC, true)
        val stressful = ChargingSession(2, 3000L, 4000L, 80, 100, 960.0, 4800.0, 39.5f, ChargerType.AC, true)
        assertTrue(engine.computeChargingQualityScore(gentle) > engine.computeChargingQualityScore(stressful))
        assertTrue(engine.computeWeightedWearForSession(20, 40) < engine.computeWeightedWearForSession(80, 100))
    }
}
