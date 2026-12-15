package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.CalibrationProgress
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.domain.model.CorrelatedEventFinding
import com.akku.tracker.domain.model.DailyAppStat
import com.akku.tracker.domain.model.DayDrainSummary
import com.akku.tracker.domain.model.HourlyDeviceStat
import com.akku.tracker.domain.model.InstantBatteryReport
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

class InstantBatteryReportEngine {

    fun buildWeeklyReport(
        hourlyStats: List<HourlyDeviceStat>,
        dailyApps: List<DailyAppStat>,
        sessions: List<ChargingSession>,
        findings: List<CorrelatedEventFinding>,
        designCapacityMah: Double,
        calibration: CalibrationProgress,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
        referenceDate: LocalDate = LocalDate.now(zoneId)
    ): InstantBatteryReport {
        val safeCap = designCapacityMah.coerceAtLeast(1000.0)
        val weekStart = referenceDate.minusDays(6)
        val weekStartMillis = weekStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val weekEndMillis = referenceDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val weekHours = hourlyStats.filter { it.timestampHour in weekStartMillis until weekEndMillis }
        val weekSessions = sessions.filter { it.startTime in weekStartMillis until weekEndMillis }
        val weekApps = dailyApps.filter { it.date >= weekStart.toString() && it.date <= referenceDate.toString() }

        val totalOnMs = weekHours.sumOf { it.screenOnMs.coerceAtLeast(0L) }
        val totalOffMs = weekHours.sumOf { it.screenOffMs.coerceAtLeast(0L) }
        val dischargeHours = weekHours.filter { !it.isCharging }
        val totalDisMah = dischargeHours.sumOf { (it.screenOnMah + it.screenOffMah).coerceAtLeast(0.0) }
        val totalChgMah = weekSessions.sumOf { it.chargedMah.coerceAtLeast(0.0) }
        val fullCycles = totalDisMah / safeCap

        val onRatePct = if (totalOnMs >= 60_000L) {
            ((dischargeHours.sumOf { it.screenOnMah } / safeCap) * 100.0) / (totalOnMs / 3_600_000.0)
        } else 0.0
        val offRatePct = if (totalOffMs >= 60_000L) {
            ((dischargeHours.sumOf { it.screenOffMah } / safeCap) * 100.0) / (totalOffMs / 3_600_000.0)
        } else 0.0

        val byDate = dischargeHours.groupBy {
            Instant.ofEpochMilli(it.timestampHour).atZone(zoneId).toLocalDate()
        }

        val daySummaries = byDate.mapNotNull { (date, list) ->
            val onMs = list.sumOf { it.screenOnMs }
            val disMah = list.sumOf { it.screenOnMah + it.screenOffMah }
            if (disMah <= 1.0) return@mapNotNull null
            val rate = if (onMs >= 60_000L) {
                ((list.sumOf { it.screenOnMah } / safeCap) * 100.0) / (onMs / 3_600_000.0)
            } else {
                (disMah / safeCap) * 100.0
            }
            DayDrainSummary(date.toString(), disMah, rate)
        }

        val rawGrid = mutableListOf<List<Float>>()
        val dayLabels = mutableListOf<String>()
        for (offset in 6 downTo 0) {
            val d = referenceDate.minusDays(offset.toLong())
            val shortName = d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).take(2)
            dayLabels += "$shortName, ${d.dayOfMonth}."
            val mapByH = byDate[d].orEmpty().groupBy {
                Instant.ofEpochMilli(it.timestampHour).atZone(zoneId).hour
            }
            rawGrid += (0..23).map { h ->
                mapByH[h].orEmpty().sumOf { it.screenOnMah + it.screenOffMah }.toFloat()
            }
        }
        val maxCell = rawGrid.flatten().maxOrNull()?.coerceAtLeast(1f) ?: 1f
        val heatmap = rawGrid.map { row -> row.map { (it / maxCell).coerceIn(0f, 1f) } }

        val hourTotals = (0..23).associateWith { h ->
            dischargeHours
                .filter { Instant.ofEpochMilli(it.timestampHour).atZone(zoneId).hour == h }
                .sumOf { it.screenOnMah + it.screenOffMah }
        }
        val peakEntry = hourTotals.maxByOrNull { it.value }?.takeIf { it.value > 0.0 }
        val peakShare = if (peakEntry != null && totalDisMah > 0.0) {
            ((peakEntry.value / totalDisMah) * 100.0).roundToInt().coerceIn(0, 100)
        } else 0

        val score = if (!calibration.isWeeklyScoreCalibrated) {
            null
        } else {
            val maxTemp = weekHours.maxOfOrNull { it.avgTempCelsius } ?: 32f
            val tempPenalty = ((maxTemp - 36f).coerceAtLeast(0f) * 2.5f).roundToInt()
            val standbyPenalty = ((offRatePct - 2.0).coerceAtLeast(0.0) * 4.0).roundToInt()
            (94 - tempPenalty - standbyPenalty).coerceIn(40, 99)
        }

        val mergedApps = weekApps
            .groupBy { it.packageName }
            .values
            .map { list ->
                val first = list.last()
                DailyAppStat(
                    date = referenceDate.toString(),
                    packageName = first.packageName,
                    appLabelCache = first.appLabelCache,
                    isUninstalled = first.isUninstalled,
                    foregroundTimeMs = list.sumOf { it.foregroundTimeMs },
                    backgroundTimeMs = list.sumOf { it.backgroundTimeMs },
                    foregroundMah = list.sumOf { it.foregroundMah },
                    backgroundMah = list.sumOf { it.backgroundMah },
                    chargingFgMah = list.sumOf { it.chargingFgMah },
                    chargingBgMah = list.sumOf { it.chargingBgMah },
                    wakelockTimeMs = list.sumOf { it.wakelockTimeMs },
                    wifiTimeMs = list.sumOf { it.wifiTimeMs },
                    mobileTimeMs = list.sumOf { it.mobileTimeMs },
                    dataSource = first.dataSource
                )
            }
            .sortedByDescending { it.onBatteryMah }
            .take(8)

        return InstantBatteryReport(
            score = score,
            calibration = calibration,
            totalScreenOnMs = totalOnMs,
            totalScreenOffMs = totalOffMs,
            totalDischargedMah = totalDisMah,
            totalChargedMah = totalChgMah,
            fullCycles = fullCycles,
            chargingSessionsCount = weekSessions.size,
            avgScreenOnPctPerHour = onRatePct,
            avgScreenOffPctPerHour = offRatePct,
            bestDay = daySummaries.minByOrNull { it.screenOnRatePctPerHour },
            worstDay = daySummaries.maxByOrNull { it.screenOnRatePctPerHour },
            hourlyHeatmapMatrix = heatmap,
            heatmapDayLabels = dayLabels,
            peakHourOfDay = peakEntry?.key,
            peakHourSharePercent = peakShare,
            findings = findings,
            topApps = mergedApps
        )
    }

    fun buildCompactDigestForAi(report: InstantBatteryReport, languageTag: String): String = buildString {
        val safeLang = languageTag.ifBlank { "en" }
        appendLine("SYSTEM_INSTRUCTION: You are a concise battery diagnostics analyst. Respond strictly in language '$safeLang'. Use ONLY the provided metrics. Never claim absolute causality; describe app/temperature links as temporal correlations. Output: 1) Short Summary, 2) Key Findings, 3) 2-3 Actionable Tips.")
        appendLine("SCORE: ${report.score?.toString() ?: "CALIBRATING (${report.calibration.observedUsageDays}/${report.calibration.requiredUsageDays} days)"}")
        appendLine("SCREEN_ON_MIN: ${report.totalScreenOnMs / 60_000L}, SCREEN_OFF_MIN: ${report.totalScreenOffMs / 60_000L}")
        appendLine("DISCHARGED_MAH: ${report.totalDischargedMah.roundToInt()}, CHARGED_MAH: ${report.totalChargedMah.roundToInt()}, FULL_CYCLES: ${String.format(Locale.US, "%.1f", report.fullCycles)}, SESSIONS: ${report.chargingSessionsCount}")
        appendLine("AVG_SCREEN_ON_PCT_H: ${String.format(Locale.US, "%.1f", report.avgScreenOnPctPerHour)}, AVG_SCREEN_OFF_PCT_H: ${String.format(Locale.US, "%.1f", report.avgScreenOffPctPerHour)}")
        report.bestDay?.let { appendLine("BEST_DAY: ${it.dateIso} (${String.format(Locale.US, "%.1f", it.screenOnRatePctPerHour)}%/h)") }
        report.worstDay?.let { appendLine("WORST_DAY: ${it.dateIso} (${String.format(Locale.US, "%.1f", it.screenOnRatePctPerHour)}%/h)") }
        report.peakHourOfDay?.let { appendLine("PEAK_HOUR: ${it}:00 (${report.peakHourSharePercent}% of weekly drain)") }
        if (report.topApps.isNotEmpty()) {
            appendLine("TOP_APPS: " + report.topApps.take(5).joinToString("; ") {
                "${it.appLabelCache}=${it.onBatteryMah.roundToInt()}mAh (${it.foregroundTimeMs / 60_000L}m fg, ${it.backgroundTimeMs / 60_000L}m bg)"
            })
        }
        if (report.findings.isNotEmpty()) {
            appendLine("CORRELATED_EVENTS: " + report.findings.take(4).joinToString("; ") {
                "${it.cause.name}(${String.format(Locale.US, "%.1f", it.peakTempCelsius)}C, dT=${String.format(Locale.US, "+%.1f", it.tempDeltaCelsius)}C, ${it.peakDischargeMa}mA, apps=${it.involvedApps.joinToString("/")})"
            })
        }
    }
}
