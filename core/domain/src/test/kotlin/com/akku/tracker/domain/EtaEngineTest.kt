package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.ChargerType
import com.akku.tracker.domain.model.DevicePowerSample
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.HourlyDeviceStat
import com.akku.tracker.domain.model.NetworkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EtaEngineTest {

    private val engine = EtaEngine()

    @Test
    fun `discharging eta orders pure standby longest and live trend reflects current draw`() {
        val now = 1_700_000_000_000L
        val sample = DevicePowerSample(
            timestampMillis = now,
            batteryLevelPercent = 50,
            isCharging = false,
            chargerType = ChargerType.UNKNOWN,
            currentMicroAmps = 500_000, // 500 mA
            chargeCounterMicroAh = 2_500_000L, // 2500 mAh remaining
            voltageMilliVolts = 3850,
            temperatureCelsius = 31.0f,
            isScreenOn = true,
            networkType = NetworkType.WIFI,
            estimatedDesignCapacityMah = 5000.0
        )

        val stats = listOf(
            HourlyDeviceStat(
                timestampHour = now - 3_600_000L,
                screenOnMs = 1_800_000L, // 0.5h
                screenOffMs = 1_800_000L, // 0.5h
                screenOnMah = 250.0, // 500 mAh/h
                screenOffMah = 25.0, // 50 mAh/h
                avgTempCelsius = 30.0f,
                networkType = NetworkType.WIFI,
                isCharging = false
            ),
            HourlyDeviceStat(
                timestampHour = now - 7_200_000L,
                screenOnMs = 1_800_000L,
                screenOffMs = 1_800_000L,
                screenOnMah = 250.0,
                screenOffMah = 25.0,
                avgTempCelsius = 29.5f,
                networkType = NetworkType.WIFI,
                isCharging = false
            )
        )

        val cache = engine.buildSnapshotCache(sample, 5000.0, stats, EtaMode.DAILY_MIX)
        assertEquals(3, cache.dischargingEtas.size)
        val live = cache.dischargingEtas.first { it.mode == EtaMode.LIVE_TREND }
        val mix = cache.dischargingEtas.first { it.mode == EtaMode.DAILY_MIX }
        val standby = cache.dischargingEtas.first { it.mode == EtaMode.PURE_STANDBY }

        assertTrue(standby.remainingMinutes > mix.remainingMinutes)
        assertTrue(mix.remainingMinutes > live.remainingMinutes)
        assertTrue(mix.estimatedEmptyAtMillis > now)
    }

    @Test
    fun `charging eta calculates both 80 and 100 targets below 80 and only 100 above 80`() {
        val now = 1_700_000_000_000L
        val below80 = DevicePowerSample(
            timestampMillis = now,
            batteryLevelPercent = 40,
            isCharging = true,
            chargerType = ChargerType.AC,
            currentMicroAmps = 2_500_000, // 2500 mA
            chargeCounterMicroAh = 2_000_000L,
            voltageMilliVolts = 4200,
            temperatureCelsius = 34.0f,
            isScreenOn = false,
            networkType = NetworkType.WIFI,
            estimatedDesignCapacityMah = 5000.0
        )

        val etaBelow = engine.computeChargingEta(below80, 5000.0)
        assertNotNull(etaBelow.minutesTo80)
        assertNotNull(etaBelow.minutesTo100)
        assertTrue(etaBelow.minutesTo100!! > etaBelow.minutesTo80!!)
        assertTrue(etaBelow.powerWatts > 9.0)

        val above80 = below80.copy(batteryLevelPercent = 85)
        val etaAbove = engine.computeChargingEta(above80, 5000.0)
        assertNull(etaAbove.minutesTo80)
        assertNotNull(etaAbove.minutesTo100)
    }
}
