package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.AppUsageSample
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.LastAppSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeltaEngineTest {

    private val engine = DeltaEngine()

    @Test
    fun `normal increment computes exact difference and separates charging state`() {
        val prev = mapOf(
            "com.example.app" to LastAppSnapshot(
                packageName = "com.example.app",
                rawFgMah = 120.0,
                rawBgMah = 30.0,
                rawFgMs = 600_000L,
                rawBgMs = 120_000L,
                rawWakelockMs = 10_000L,
                rawWifiMs = 500_000L,
                rawMobileMs = 100_000L,
                capturedAt = 1000L,
                sourceType = DataSource.SHIZUKU
            )
        )

        val current = listOf(
            sample(
                pkg = "com.example.app",
                fgMah = 165.5,
                bgMah = 42.0,
                fgMs = 900_000L,
                bgMs = 180_000L,
                wlMs = 15_000L,
                wifiMs = 750_000L,
                mobileMs = 150_000L,
                source = DataSource.SHIZUKU
            )
        )

        val onBattery = engine.computeDeltas("2026-12-14", 2000L, isCharging = false, current, prev)
        assertEquals(1, onBattery.dailyDeltas.size)
        val stat = onBattery.dailyDeltas.first()
        assertEquals(45.5, stat.foregroundMah, 0.001)
        assertEquals(12.0, stat.backgroundMah, 0.001)
        assertEquals(0.0, stat.chargingFgMah, 0.001)
        assertEquals(300_000L, stat.foregroundTimeMs)
        assertTrue(onBattery.resetDetectedPackages.isEmpty())

        val onCharger = engine.computeDeltas("2026-12-14", 2000L, isCharging = true, current, prev)
        val chargeStat = onCharger.dailyDeltas.first()
        assertEquals(0.0, chargeStat.foregroundMah, 0.001)
        assertEquals(45.5, chargeStat.chargingFgMah, 0.001)
        assertEquals(12.0, chargeStat.chargingBgMah, 0.001)
    }

    @Test
    fun `counter reset below previous snapshot treats new reading as delta`() {
        val prev = mapOf(
            "com.example.maps" to LastAppSnapshot(
                packageName = "com.example.maps",
                rawFgMah = 500.0,
                rawBgMah = 80.0,
                rawFgMs = 3_600_000L,
                rawBgMs = 500_000L,
                rawWakelockMs = 20_000L,
                rawWifiMs = 1_000_000L,
                rawMobileMs = 2_600_000L,
                capturedAt = 1000L,
                sourceType = DataSource.SHIZUKU
            )
        )

        val afterFullChargeReset = listOf(
            sample(
                pkg = "com.example.maps",
                fgMah = 48.0,
                bgMah = 9.0,
                fgMs = 420_000L,
                bgMs = 60_000L,
                wlMs = 5_000L,
                wifiMs = 100_000L,
                mobileMs = 320_000L,
                source = DataSource.SHIZUKU
            )
        )

        val result = engine.computeDeltas("2026-12-14", 5000L, isCharging = false, afterFullChargeReset, prev)
        assertTrue(result.resetDetectedPackages.contains("com.example.maps"))
        val stat = result.dailyDeltas.first()
        assertEquals(48.0, stat.foregroundMah, 0.001)
        assertEquals(9.0, stat.backgroundMah, 0.001)
        assertEquals(420_000L, stat.foregroundTimeMs)
    }

    @Test
    fun `switching provider source resets baseline without bogus subtraction`() {
        val prev = mapOf(
            "com.example.chat" to LastAppSnapshot(
                packageName = "com.example.chat",
                rawFgMah = 150.0,
                rawBgMah = 20.0,
                rawFgMs = 800_000L,
                rawBgMs = 200_000L,
                rawWakelockMs = 0L,
                rawWifiMs = 800_000L,
                rawMobileMs = 0L,
                capturedAt = 1000L,
                sourceType = DataSource.STANDARD_API
            )
        )

        val shizukuSample = listOf(
            sample(
                pkg = "com.example.chat",
                fgMah = 210.0,
                bgMah = 50.0,
                fgMs = 1_200_000L,
                bgMs = 300_000L,
                wlMs = 25_000L,
                wifiMs = 1_000_000L,
                mobileMs = 200_000L,
                source = DataSource.SHIZUKU
            )
        )

        val result = engine.computeDeltas("2026-12-14", 3000L, isCharging = false, shizukuSample, prev)
        assertTrue(result.dailyDeltas.isEmpty())
        assertEquals(DataSource.SHIZUKU, result.updatedSnapshots.first().sourceType)
        assertEquals(210.0, result.updatedSnapshots.first().rawFgMah, 0.001)
    }

    private fun sample(
        pkg: String,
        fgMah: Double,
        bgMah: Double,
        fgMs: Long,
        bgMs: Long,
        wlMs: Long,
        wifiMs: Long,
        mobileMs: Long,
        source: DataSource
    ) = AppUsageSample(
        packageName = pkg,
        appLabel = pkg,
        rawFgMah = fgMah,
        rawBgMah = bgMah,
        rawFgMs = fgMs,
        rawBgMs = bgMs,
        rawWakelockMs = wlMs,
        rawWifiMs = wifiMs,
        rawMobileMs = mobileMs,
        dataSource = source
    )
}
