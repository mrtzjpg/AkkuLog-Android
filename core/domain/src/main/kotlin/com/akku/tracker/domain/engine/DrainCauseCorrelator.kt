package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.CorrelatedEventFinding
import com.akku.tracker.domain.model.HourlyAppStat
import com.akku.tracker.domain.model.TelemetrySample
import com.akku.tracker.domain.model.ThermalDrainCause

class DrainCauseCorrelator {

    fun analyze(
        samples: List<TelemetrySample>,
        hourlyApps: List<HourlyAppStat>,
        labelResolver: (String) -> String = { it }
    ): List<CorrelatedEventFinding> {
        if (samples.size < 2) return emptyList()
        val sorted = samples.sortedBy { it.timestampMillis }
        val rawFindings = mutableListOf<CorrelatedEventFinding>()

        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            val dt = curr.tempCelsius - prev.tempCelsius
            val dischargeMa = (-curr.currentMa).coerceAtLeast(0)
            val isTempSpike = dt >= TEMP_SPIKE_DELTA_C || curr.tempCelsius >= HIGH_TEMP_THRESHOLD_C
            val isPowerSpike = !curr.isCharging && dischargeMa >= HIGH_DISCHARGE_MA

            if (!isTempSpike && !isPowerSpike) continue

            val hourBucket = (curr.timestampMillis / 3_600_000L) * 3_600_000L
            val candidateApps = hourlyApps
                .filter { it.timestampHour == hourBucket && it.mah >= 3.0 }
                .sortedByDescending { it.mah }
                .map { it.appLabel }
                .distinct()
                .toMutableList()

            curr.foregroundPackage
                ?.takeIf { it.isNotBlank() }
                ?.let { pkg ->
                    val label = labelResolver(pkg)
                    if (candidateApps.none { it.equals(label, ignoreCase = true) }) {
                        candidateApps.add(0, label)
                    }
                }

            val cause = when {
                curr.isCharging -> ThermalDrainCause.CHARGING_HEAT
                isTempSpike && dischargeMa < EXTERNAL_HEAT_MAX_DISCHARGE_MA && !curr.isScreenOn ->
                    ThermalDrainCause.POSSIBLE_EXTERNAL_HEAT
                isTempSpike && dischargeMa < EXTERNAL_HEAT_IDLE_SCREEN_ON_MA && candidateApps.isEmpty() ->
                    ThermalDrainCause.POSSIBLE_EXTERNAL_HEAT
                else -> ThermalDrainCause.APP_LOAD
            }

            rawFindings += CorrelatedEventFinding(
                timestampMillis = curr.timestampMillis,
                cause = cause,
                peakTempCelsius = curr.tempCelsius,
                tempDeltaCelsius = dt,
                peakDischargeMa = dischargeMa,
                involvedApps = candidateApps.take(3),
                isCharging = curr.isCharging
            )
        }

        return rawFindings
            .groupBy { it.timestampMillis / DEDUP_WINDOW_MS }
            .values
            .map { bucket ->
                bucket.maxBy { it.peakDischargeMa + (it.tempDeltaCelsius * 200f).toInt() }
            }
            .sortedByDescending { it.timestampMillis }
            .take(12)
    }

    companion object {
        private const val TEMP_SPIKE_DELTA_C = 1.2f
        private const val HIGH_TEMP_THRESHOLD_C = 38.5f
        private const val HIGH_DISCHARGE_MA = 900
        private const val EXTERNAL_HEAT_MAX_DISCHARGE_MA = 450
        private const val EXTERNAL_HEAT_IDLE_SCREEN_ON_MA = 320
        private const val DEDUP_WINDOW_MS = 15 * 60_000L
    }
}
