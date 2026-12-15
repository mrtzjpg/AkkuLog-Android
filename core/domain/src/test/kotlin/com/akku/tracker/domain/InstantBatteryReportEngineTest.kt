package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.CalibrationProgress
import com.akku.tracker.domain.model.HourlyDeviceStat
import com.akku.tracker.domain.model.NetworkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class InstantBatteryReportEngineTest {
    private val engine = InstantBatteryReportEngine()

    @Test
    fun `returns null score when calibration has fewer than 3 usage days`() {
        val refDate = LocalDate.of(2026, 12, 15)
        val hourTs = refDate.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val report = engine.buildWeeklyReport(
            hourlyStats = listOf(HourlyDeviceStat(hourTs, 1_800_000L, 1_800_000L, 180.0, 20.0, 31f, NetworkType.WIFI, false)),
            dailyApps = emptyList(),
            sessions = emptyList(),
            findings = emptyList(),
            designCapacityMah = 5000.0,
            calibration = CalibrationProgress(observedUsageDays = 1, requiredUsageDays = 3),
            zoneId = ZoneOffset.UTC,
            referenceDate = refDate
        )
        assertNull(report.score)
        assertEquals(10, report.peakHourOfDay)
        assertEquals(100, report.peakHourSharePercent)
        assertEquals(7, report.hourlyHeatmapMatrix.size)
        assertEquals(24, report.hourlyHeatmapMatrix.first().size)
    }

    @Test
    fun `computes score and language-tagged AI digest when calibrated`() {
        val refDate = LocalDate.of(2026, 12, 15)
        val hours = (0..3).map { d ->
            val ts = refDate.minusDays(d.toLong()).atTime(14, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
            HourlyDeviceStat(ts, 1_800_000L, 1_800_000L, 160.0, 15.0, 32f, NetworkType.WIFI, false)
        }
        val report = engine.buildWeeklyReport(
            hourlyStats = hours,
            dailyApps = emptyList(),
            sessions = emptyList(),
            findings = emptyList(),
            designCapacityMah = 5000.0,
            calibration = CalibrationProgress(observedUsageDays = 4, requiredUsageDays = 3),
            zoneId = ZoneOffset.UTC,
            referenceDate = refDate
        )
        assertNotNull(report.score)
        val digest = engine.buildCompactDigestForAi(report, "de")
        assertTrue(digest.contains("language 'de'"))
        assertTrue(digest.contains("PEAK_HOUR: 14:00"))
    }
}
