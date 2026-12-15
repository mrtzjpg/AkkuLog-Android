package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.ActivityTimelineSpan
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.domain.model.ChargingWearSummary
import com.akku.tracker.domain.model.DeviceStateTimeline
import com.akku.tracker.domain.model.TelemetrySample
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Computes classic cycle usage vs. weighted lithium-ion battery wear and charging gentleness quality:
 * - 0% to 50%:  1x weight (gentlest)
 * - 50% to 80%: 2x weight (moderate)
 * - 80% to 90%: 5x weight (elevated stress)
 * - 90% to 100%: 10x weight (highest stress)
 *
 * Normalized against a 200% throughput full-cycle denominator so:
 * - A 20% charge (80% -> 100%) counts as 0.10 classic "used" cycles,
 *   but (10 * 5 + 10 * 10) / 200 = 0.75 weighted "wear" cycles.
 */
class BatteryWearEngine {

    fun computeClassicCyclesForSession(startLevel: Int, endLevel: Int): Double {
        val delta = (endLevel.coerceIn(0, 100) - startLevel.coerceIn(0, 100)).coerceAtLeast(0)
        return delta / 200.0
    }

    fun computeWeightedWearForSession(startLevel: Int, endLevel: Int): Double {
        val from = startLevel.coerceIn(0, 100)
        val to = endLevel.coerceIn(0, 100)
        if (to <= from) return 0.0

        var weightedSum = 0.0
        for (pct in from until to) {
            val weight = when {
                pct < 50 -> 1.0
                pct < 80 -> 2.0
                pct < 90 -> 5.0
                else -> 10.0
            }
            weightedSum += weight
        }
        return weightedSum / 200.0
    }

    /**
     * Scores how gentle a single charging session was (0..100, higher is better),
     * penalizing high top-end wear density and elevated charging temperatures.
     */
    fun computeChargingQualityScore(session: ChargingSession): Float {
        val delta = (session.endLevel - session.startLevel).coerceAtLeast(1)
        val wear = computeWeightedWearForSession(session.startLevel, session.endLevel)
        val avgWeightPerPercent = (wear * 200.0) / delta // ranges from 1.0 (0..50%) to 10.0 (90..100%)
        val wearPenalty = ((avgWeightPerPercent - 1.0) * 6.5).coerceAtLeast(0.0)
        val tempPenalty = ((session.maxTempCelsius - 34f).coerceAtLeast(0f) * 3.0).toDouble()
        return (100.0 - wearPenalty - tempPenalty).toFloat().coerceIn(15f, 100f)
    }

    fun summarizeSessions(
        sessions: List<ChargingSession>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): ChargingWearSummary {
        if (sessions.isEmpty()) return ChargingWearSummary()
        val completed = sessions.filter { it.isCompleted }.sortedBy { it.startTime }
        val classic = completed.sumOf { computeClassicCyclesForSession(it.startLevel, it.endLevel) }
        val wear = completed.sumOf { computeWeightedWearForSession(it.startLevel, it.endLevel) }
        val qualifying = completed.filter { (it.endLevel - it.startLevel) >= 20 && it.chargedMah > 200.0 }
        val totalPct = completed.sumOf { (it.endLevel - it.startLevel).coerceAtLeast(0) }
        val totalMah = completed.sumOf { it.chargedMah.coerceAtLeast(0.0) }
        val lastFull = completed.filter { it.endLevel >= 98 }.maxByOrNull { it.endTime }?.endTime

        val fmt = DateTimeFormatter.ofPattern("d. MMM", locale)
        val qualityTrend = completed.takeLast(12).map { s ->
            val label = Instant.ofEpochMilli(s.startTime).atZone(zoneId).toLocalDate().format(fmt)
            label to computeChargingQualityScore(s)
        }

        return ChargingWearSummary(
            classicCyclesUsed = classic,
            weightedWearCycles = wear,
            qualityTrendPoints = qualityTrend,
            qualifyingSessionsCount = qualifying.size,
            totalChargedPercent = totalPct,
            totalChargedMah = totalMah,
            lastFullChargeMillis = lastFull
        )
    }

    /**
     * Builds normalized [0f..1f] activity track spans (Screen On, Screen Off, Deep Sleep,
     * Awake while Screen Off, Charging) from telemetry samples over a time window.
     */
    fun buildStateTimeline(
        samples: List<TelemetrySample>,
        windowStartMillis: Long,
        windowEndMillis: Long
    ): DeviceStateTimeline {
        val spanMs = (windowEndMillis - windowStartMillis).coerceAtLeast(1_000L)
        val sorted = samples.filter { it.timestampMillis in windowStartMillis..windowEndMillis }
            .sortedBy { it.timestampMillis }
        if (sorted.size < 2) return DeviceStateTimeline()

        val screenOn = mutableListOf<ActivityTimelineSpan>()
        val screenOff = mutableListOf<ActivityTimelineSpan>()
        val deepSleep = mutableListOf<ActivityTimelineSpan>()
        val awakeOff = mutableListOf<ActivityTimelineSpan>()
        val charging = mutableListOf<ActivityTimelineSpan>()

        for (i in 0 until sorted.lastIndex) {
            val cur = sorted[i]
            val next = sorted[i + 1]
            val dt = (next.timestampMillis - cur.timestampMillis).coerceAtMost(30 * 60_000L)
            if (dt <= 0L) continue
            val sFrac = ((cur.timestampMillis - windowStartMillis).toFloat() / spanMs).coerceIn(0f, 1f)
            val eFrac = (((cur.timestampMillis + dt) - windowStartMillis).toFloat() / spanMs).coerceIn(sFrac, 1f)
            if (eFrac <= sFrac) continue
            val seg = ActivityTimelineSpan(sFrac, eFrac)

            if (cur.isScreenOn) {
                screenOn.addMerged(seg)
            } else {
                screenOff.addMerged(seg)
                if (cur.isDeviceIdleMode) {
                    deepSleep.addMerged(seg)
                } else {
                    awakeOff.addMerged(seg)
                }
            }
            if (cur.isCharging) {
                charging.addMerged(seg)
            }
        }

        return DeviceStateTimeline(
            screenOnSpans = screenOn,
            screenOffSpans = screenOff,
            deepSleepSpans = deepSleep,
            awakeOffSpans = awakeOff,
            chargingSpans = charging
        )
    }

    private fun MutableList<ActivityTimelineSpan>.addMerged(next: ActivityTimelineSpan) {
        val last = lastOrNull()
        if (last != null && next.startFraction - last.endFraction <= 0.008f) {
            this[lastIndex] = last.copy(endFraction = maxOf(last.endFraction, next.endFraction))
        } else {
            add(next)
        }
    }
}
