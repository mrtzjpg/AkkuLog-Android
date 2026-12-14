package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.AppCategory
import com.akku.tracker.domain.model.AppVersionRecord
import com.akku.tracker.domain.model.DailyAppStat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BaselineEngineTest {

    private val engine = BaselineEngine()

    @Test
    fun `uses category fallback when fewer than 3 active days exist`() {
        val history = listOf(
            DailyAppStat(
                date = "2026-12-13",
                packageName = "com.game.rpg",
                appLabelCache = "Epic RPG",
                foregroundTimeMs = 3_600_000L,
                foregroundMah = 390.0
            )
        )

        val baseline = engine.computeBaseline("com.game.rpg", AppCategory.GAME, history)
        assertTrue(baseline.isCategoryFallback)
        assertEquals(420.0, baseline.categoryBenchmarkFgMahPerHour, 0.001)
    }

    @Test
    fun `computes rolling median and correlates anomaly with recent app update`() {
        val history = (1..7).map { day ->
            DailyAppStat(
                date = "2026-12-0$day",
                packageName = "com.social.feed",
                appLabelCache = "Social Feed",
                foregroundTimeMs = 3_600_000L,
                backgroundTimeMs = 1_800_000L,
                foregroundMah = if (day == 7) 400.0 else 180.0 + day,
                backgroundMah = 20.0,
                wifiTimeMs = 3_600_000L,
                mobileTimeMs = 0L
            )
        }

        val baseline = engine.computeBaseline("com.social.feed", AppCategory.SOCIAL, history)
        assertFalse(baseline.isCategoryFallback)
        // Median of [181, 182, 183, 184, 185, 186, 400] is 184
        assertEquals(184.0, baseline.medianFgMahPerHourOverall, 0.1)

        val now = 1_700_000_000_000L
        val spikeDay = DailyAppStat(
            date = "2026-12-14",
            packageName = "com.social.feed",
            appLabelCache = "Social Feed",
            foregroundTimeMs = 1_800_000L, // 0.5h
            foregroundMah = 190.0, // 380 mAh/h vs ~184 mAh/h baseline (+106%)
            backgroundMah = 22.0,
            wifiTimeMs = 1_800_000L
        )
        val versionHistory = mapOf(
            "com.social.feed" to listOf(
                AppVersionRecord(
                    packageName = "com.social.feed",
                    versionCode = 204L,
                    versionName = "2.4.1",
                    detectedAt = now - 86_400_000L,
                    lastUpdateTime = now - 2 * 86_400_000L
                )
            )
        )

        val anomalies = engine.detectAnomalies(
            recentStats = listOf(spikeDay),
            baselinesByPackage = mapOf("com.social.feed" to baseline),
            versionsByPackage = versionHistory,
            thresholdPercent = 35,
            nowMillis = now
        )

        assertEquals(1, anomalies.size)
        val finding = anomalies.first()
        assertEquals("2.4.1", finding.correlatedVersionName)
        assertTrue(finding.percentIncrease >= 100)
        assertEquals(BaselineEngine.METRIC_FOREGROUND_RATE, finding.metricType)
    }
}
