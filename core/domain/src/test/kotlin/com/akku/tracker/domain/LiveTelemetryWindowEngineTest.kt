package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.CurrentFlowDirection
import com.akku.tracker.domain.model.LiveChartWindow
import com.akku.tracker.domain.model.TelemetrySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTelemetryWindowEngineTest {

    private val engine = LiveTelemetryWindowEngine()

    @Test
    fun `persists immediately on current spike and throttles steady readings`() {
        val base = TelemetrySample(
            timestampMillis = 100_000L,
            currentMa = -300,
            voltageMv = 3900,
            tempCelsius = 30.0f,
            batteryPercent = 70,
            isCharging = false,
            isScreenOn = true,
            isDeviceIdleMode = false
        )
        val steadySoon = base.copy(timestampMillis = 104_000L, currentMa = -340)
        assertFalse(engine.shouldPersistSample(steadySoon, base, isForegroundOrCharging = true))

        val spikeSoon = base.copy(timestampMillis = 104_000L, currentMa = -1100)
        assertTrue(engine.shouldPersistSample(spikeSoon, base, isForegroundOrCharging = true))

        val steadyAfterInterval = base.copy(timestampMillis = 116_000L, currentMa = -310)
        assertTrue(engine.shouldPersistSample(steadyAfterInterval, base, isForegroundOrCharging = true))
    }

    @Test
    fun `computes avg min max and marks Doze pause gap without injecting zero`() {
        val now = 1_700_000_600_000L
        val samples = listOf(
            TelemetrySample(1, now - 400_000L, -200, 3900, 30f, 65, false, true, false),
            TelemetrySample(2, now - 390_000L, -1800, 3850, 31f, 65, false, true, false),
            // 3-minute Doze gap (exceeds 45s threshold for MIN_10)
            TelemetrySample(3, now - 200_000L, -110, 3910, 29f, 64, false, false, true),
            TelemetrySample(4, now - 10_000L, -490, 3890, 30f, 64, false, true, false),
            // Charging sample should be excluded from DISCHARGING view
            TelemetrySample(5, now - 5_000L, 2500, 4200, 33f, 65, true, true, false)
        )

        val result = engine.buildCurrentFlowWindow(
            mergedSamples = samples,
            window = LiveChartWindow.MIN_10,
            direction = CurrentFlowDirection.DISCHARGING,
            nowMillis = now
        )

        assertEquals(4, result.stats.sampleCount)
        assertEquals(110f, result.stats.minValue, 0.1f)
        assertEquals(1800f, result.stats.maxValue, 0.1f)
        assertEquals(650f, result.stats.averageValue, 0.1f)
        assertTrue(result.stats.hadDozeOrPauseGap)
        assertTrue(result.points.any { it.isGapStart })
        assertTrue(result.points.none { it.value == 0f })
    }

    @Test
    fun `peak preserving downsampling retains maximum spike in dense series`() {
        val now = 1_700_000_000_000L
        val dense = (0 until 500).map { i ->
            val current = if (i == 237) -3409 else -220
            TelemetrySample(
                id = i.toLong(),
                timestampMillis = now - (500 - i) * 5_000L,
                currentMa = current,
                voltageMv = 3880,
                tempCelsius = 30f,
                batteryPercent = 54,
                isCharging = false,
                isScreenOn = true,
                isDeviceIdleMode = false
            )
        }

        val result = engine.buildCurrentFlowWindow(
            mergedSamples = dense,
            window = LiveChartWindow.HOUR_1,
            direction = CurrentFlowDirection.DISCHARGING,
            nowMillis = now,
            maxRenderedPoints = 120
        )

        assertTrue(result.points.size <= 122)
        assertEquals(3409f, result.stats.maxValue, 0.1f)
        assertTrue(result.points.any { it.value == 3409f })
    }
}
