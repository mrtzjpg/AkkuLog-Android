package com.akku.tracker.domain.export

import com.akku.tracker.domain.model.AppVersionRecord
import com.akku.tracker.domain.model.BatteryHealthRecord
import com.akku.tracker.domain.model.ChargerType
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.domain.model.DailyAppStat
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.ExportBackupPayload
import com.akku.tracker.domain.model.HourlyDeviceStat
import com.akku.tracker.domain.model.NetworkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportSerializerTest {

    private val serializer = ExportSerializer()

    @Test
    fun `csv export escapes commas and quotes properly`() {
        val csv = serializer.toDailyStatsCsv(
            listOf(
                DailyAppStat(
                    date = "2026-12-14",
                    packageName = "com.test.app",
                    appLabelCache = "Music, \"Pro\" Edition",
                    foregroundTimeMs = 120_000L,
                    foregroundMah = 14.5,
                    dataSource = DataSource.SHIZUKU
                )
            )
        )
        assertTrue(csv.contains("\"Music, \"\"Pro\"\" Edition\""))
        assertTrue(csv.contains("14.500"))
    }

    @Test
    fun `json backup roundtrip preserves all tables`() {
        val payload = ExportBackupPayload(
            exportedAtMillis = 1_700_000_000_000L,
            dailyAppStats = listOf(
                DailyAppStat(
                    date = "2026-12-14",
                    packageName = "com.akku.sample",
                    appLabelCache = "Sample",
                    foregroundMah = 85.2
                )
            ),
            hourlyDeviceStats = listOf(
                HourlyDeviceStat(
                    timestampHour = 1_700_000_000_000L,
                    screenOnMs = 900_000L,
                    networkType = NetworkType.WIFI
                )
            ),
            appVersions = listOf(
                AppVersionRecord("com.akku.sample", 10L, "1.2.0", 1_700_000_000_000L, 1_699_900_000_000L)
            ),
            chargingSessions = listOf(
                ChargingSession(1L, 1000L, 5000L, 20, 95, 3600.0, 4800.0, 36.2f, ChargerType.AC, true)
            ),
            batteryHealthLogs = listOf(
                BatteryHealthRecord(5000L, 4800.0, 5000.0, 142.5, 36.2f)
            )
        )

        val encoded = serializer.toBackupJson(payload)
        val decoded = serializer.parseBackupJson(encoded)
        assertTrue(decoded.isSuccess)
        assertEquals(payload, decoded.getOrThrow())
    }

    @Test
    fun `invalid json backup returns failure result`() {
        val invalid = serializer.parseBackupJson("{not valid")
        assertTrue(invalid.isFailure)
    }
}
