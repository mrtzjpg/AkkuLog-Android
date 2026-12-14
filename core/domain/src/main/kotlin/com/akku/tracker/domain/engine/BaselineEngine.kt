package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.AnomalyFinding
import com.akku.tracker.domain.model.AppBaseline
import com.akku.tracker.domain.model.AppCategory
import com.akku.tracker.domain.model.AppVersionRecord
import com.akku.tracker.domain.model.DailyAppStat

/**
 * Computes rolling 30-day median baselines per app, Day-1 category benchmarks,
 * and update-correlated consumption anomalies.
 */
class BaselineEngine {

    fun categoryBenchmark(category: AppCategory): Pair<Double, Double> {
        // Pair(foreground mAh/h, background mAh/day)
        return when (category) {
            AppCategory.GAME -> 420.0 to 12.0
            AppCategory.VIDEO -> 290.0 to 15.0
            AppCategory.MAPS -> 310.0 to 24.0
            AppCategory.IMAGE -> 240.0 to 10.0
            AppCategory.SOCIAL -> 195.0 to 38.0
            AppCategory.AUDIO -> 130.0 to 42.0
            AppCategory.NEWS -> 150.0 to 18.0
            AppCategory.PRODUCTIVITY -> 140.0 to 16.0
            AppCategory.ACCESSIBILITY -> 110.0 to 25.0
            AppCategory.UNDEFINED -> 175.0 to 20.0
        }
    }

    fun computeBaseline(
        packageName: String,
        category: AppCategory,
        historyLast30Days: List<DailyAppStat>
    ): AppBaseline {
        val (catFgRate, catBgDaily) = categoryBenchmark(category)
        val fgRatesOverall = mutableListOf<Double>()
        val fgRatesWifi = mutableListOf<Double>()
        val fgRatesMobile = mutableListOf<Double>()
        val bgDailyValues = mutableListOf<Double>()

        for (day in historyLast30Days) {
            if (day.foregroundTimeMs >= MIN_ACTIVE_FG_MS_FOR_RATE) {
                val hours = day.foregroundTimeMs / 3_600_000.0
                val rate = day.foregroundMah / hours
                fgRatesOverall.add(rate)

                val totalNetMs = day.wifiTimeMs + day.mobileTimeMs
                if (totalNetMs > 0L) {
                    val wifiShare = day.wifiTimeMs.toDouble() / totalNetMs
                    if (wifiShare >= 0.7) fgRatesWifi.add(rate)
                    if (wifiShare <= 0.3) fgRatesMobile.add(rate)
                }
            }
            if (day.backgroundMah > 0.0 || day.backgroundTimeMs > 0L) {
                bgDailyValues.add(day.backgroundMah)
            }
        }

        val activeDays = historyLast30Days.count {
            it.foregroundTimeMs > 0L || it.backgroundMah > 0.0 || it.foregroundMah > 0.0
        }
        val isFallback = activeDays < MIN_DAYS_FOR_PERSONAL_BASELINE

        val overallMedian = median(fgRatesOverall) ?: catFgRate
        val wifiMedian = median(fgRatesWifi) ?: overallMedian
        val mobileMedian = median(fgRatesMobile) ?: (overallMedian * 1.15)
        val bgMedian = median(bgDailyValues) ?: catBgDaily

        return AppBaseline(
            packageName = packageName,
            medianFgMahPerHourOverall = overallMedian,
            medianFgMahPerHourWifi = wifiMedian,
            medianFgMahPerHourMobile = mobileMedian,
            medianBgMahPerDay = bgMedian,
            activeDayCount = activeDays,
            isCategoryFallback = isFallback,
            categoryBenchmarkFgMahPerHour = catFgRate,
            categoryBenchmarkBgMahPerDay = catBgDaily
        )
    }

    fun detectAnomalies(
        recentStats: List<DailyAppStat>,
        baselinesByPackage: Map<String, AppBaseline>,
        versionsByPackage: Map<String, List<AppVersionRecord>>,
        thresholdPercent: Int = DEFAULT_THRESHOLD_PERCENT,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AnomalyFinding> {
        val findings = mutableListOf<AnomalyFinding>()
        val multiplier = 1.0 + (thresholdPercent.coerceAtLeast(10) / 100.0)

        for (stat in recentStats) {
            val baseline = baselinesByPackage[stat.packageName] ?: continue
            if (baseline.isCategoryFallback) continue

            val recentVersion = findRecentUpdate(versionsByPackage[stat.packageName].orEmpty(), nowMillis)

            if (stat.foregroundTimeMs >= MIN_ACTIVE_FG_MS_FOR_ANOMALY &&
                baseline.medianFgMahPerHourOverall >= 20.0
            ) {
                val hours = stat.foregroundTimeMs / 3_600_000.0
                val currentRate = stat.foregroundMah / hours
                val expectedRate = selectNetworkAdjustedBaseline(stat, baseline)
                if (currentRate >= expectedRate * multiplier &&
                    (currentRate - expectedRate) >= MIN_FG_RATE_EXCESS_MAH_H
                ) {
                    val pct = (((currentRate - expectedRate) / expectedRate) * 100.0).toInt()
                    findings.add(
                        AnomalyFinding(
                            packageName = stat.packageName,
                            appLabel = stat.appLabelCache,
                            percentIncrease = pct,
                            currentValueMah = currentRate,
                            baselineValueMah = expectedRate,
                            correlatedVersionName = recentVersion?.versionName,
                            correlatedUpdateTime = recentVersion?.lastUpdateTime,
                            metricType = METRIC_FOREGROUND_RATE
                        )
                    )
                    continue
                }
            }

            if (baseline.medianBgMahPerDay >= 5.0 &&
                stat.backgroundMah >= baseline.medianBgMahPerDay * multiplier &&
                (stat.backgroundMah - baseline.medianBgMahPerDay) >= MIN_BG_EXCESS_MAH
            ) {
                val pct = (((stat.backgroundMah - baseline.medianBgMahPerDay) / baseline.medianBgMahPerDay) * 100.0).toInt()
                findings.add(
                    AnomalyFinding(
                        packageName = stat.packageName,
                        appLabel = stat.appLabelCache,
                        percentIncrease = pct,
                        currentValueMah = stat.backgroundMah,
                        baselineValueMah = baseline.medianBgMahPerDay,
                        correlatedVersionName = recentVersion?.versionName,
                        correlatedUpdateTime = recentVersion?.lastUpdateTime,
                        metricType = METRIC_BACKGROUND_DAILY
                    )
                )
            }
        }

        return findings.sortedByDescending { it.percentIncrease }
    }

    private fun selectNetworkAdjustedBaseline(stat: DailyAppStat, baseline: AppBaseline): Double {
        val totalNet = stat.wifiTimeMs + stat.mobileTimeMs
        if (totalNet <= 0L) return baseline.medianFgMahPerHourOverall
        val mobileRatio = stat.mobileTimeMs.toDouble() / totalNet
        return when {
            mobileRatio >= 0.7 -> baseline.medianFgMahPerHourMobile
            mobileRatio <= 0.3 -> baseline.medianFgMahPerHourWifi
            else -> baseline.medianFgMahPerHourOverall
        }
    }

    private fun findRecentUpdate(
        versions: List<AppVersionRecord>,
        nowMillis: Long
    ): AppVersionRecord? {
        val cutoff = nowMillis - UPDATE_CORRELATION_WINDOW_MS
        return versions
            .filter { it.lastUpdateTime >= cutoff }
            .maxByOrNull { it.lastUpdateTime }
    }

    fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid]
        }
    }

    companion object {
        const val DEFAULT_THRESHOLD_PERCENT = 35
        const val METRIC_FOREGROUND_RATE = "FOREGROUND_RATE"
        const val METRIC_BACKGROUND_DAILY = "BACKGROUND_DAILY"
        private const val MIN_DAYS_FOR_PERSONAL_BASELINE = 3
        private const val MIN_ACTIVE_FG_MS_FOR_RATE = 5 * 60_000L
        private const val MIN_ACTIVE_FG_MS_FOR_ANOMALY = 10 * 60_000L
        private const val MIN_FG_RATE_EXCESS_MAH_H = 30.0
        private const val MIN_BG_EXCESS_MAH = 15.0
        private const val UPDATE_CORRELATION_WINDOW_MS = 14L * 24L * 3_600_000L
    }
}
