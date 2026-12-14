package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.ChargingEta
import com.akku.tracker.domain.model.DevicePowerSample
import com.akku.tracker.domain.model.EtaEstimate
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.EtaSnapshotCache
import com.akku.tracker.domain.model.HourlyDeviceStat
import kotlin.math.abs

/**
 * Estimates remaining battery runtime across Live Trend, Personal Daily Mix, and Pure Standby,
 * as well as charging ETAs to 80% and 100%.
 */
class EtaEngine {

    fun buildSnapshotCache(
        deviceSample: DevicePowerSample,
        estimatedFullCapacityMah: Double,
        recentHourlyStats: List<HourlyDeviceStat>,
        activeMode: EtaMode
    ): EtaSnapshotCache {
        val capacityMah = estimatedFullCapacityMah
            .takeIf { it > 500.0 }
            ?: deviceSample.estimatedDesignCapacityMah.coerceAtLeast(3000.0)

        return if (deviceSample.isCharging) {
            EtaSnapshotCache(
                updatedAtMillis = deviceSample.timestampMillis,
                batteryLevelPercent = deviceSample.batteryLevelPercent,
                isCharging = true,
                activeMode = activeMode,
                dischargingEtas = emptyList(),
                chargingEta = computeChargingEta(deviceSample, capacityMah)
            )
        } else {
            EtaSnapshotCache(
                updatedAtMillis = deviceSample.timestampMillis,
                batteryLevelPercent = deviceSample.batteryLevelPercent,
                isCharging = false,
                activeMode = activeMode,
                dischargingEtas = computeDischargingEtas(deviceSample, capacityMah, recentHourlyStats),
                chargingEta = null
            )
        }
    }

    fun computeDischargingEtas(
        deviceSample: DevicePowerSample,
        fullCapacityMah: Double,
        recentHourlyStats: List<HourlyDeviceStat>
    ): List<EtaEstimate> {
        val remainingMah = resolveRemainingMah(deviceSample, fullCapacityMah)
        val dischargeStats = recentHourlyStats.filter { !it.isCharging }

        val (avgScreenOnRate, avgScreenOffRate, typicalScreenOnFraction) = computePersonalRates(dischargeStats)
        val liveDrainRate = computeLiveTrendRate(deviceSample, dischargeStats, avgScreenOnRate, avgScreenOffRate)

        val liveMinutes = minutesForRate(remainingMah, liveDrainRate)
        val dailyMixRate = (avgScreenOnRate * typicalScreenOnFraction) +
            (avgScreenOffRate * (1.0 - typicalScreenOnFraction))
        val dailyMixMinutes = minutesForRate(remainingMah, dailyMixRate)
        val standbyMinutes = minutesForRate(remainingMah, avgScreenOffRate)

        val now = deviceSample.timestampMillis
        val lowConfidence = dischargeStats.size < 2

        return listOf(
            EtaEstimate(
                mode = EtaMode.LIVE_TREND,
                remainingMinutes = liveMinutes,
                estimatedEmptyAtMillis = now + liveMinutes * 60_000L,
                drainRateMahPerHour = liveDrainRate,
                confidenceLow = lowConfidence && deviceSample.currentMicroAmps == 0
            ),
            EtaEstimate(
                mode = EtaMode.DAILY_MIX,
                remainingMinutes = dailyMixMinutes,
                estimatedEmptyAtMillis = now + dailyMixMinutes * 60_000L,
                drainRateMahPerHour = dailyMixRate,
                confidenceLow = lowConfidence
            ),
            EtaEstimate(
                mode = EtaMode.PURE_STANDBY,
                remainingMinutes = standbyMinutes,
                estimatedEmptyAtMillis = now + standbyMinutes * 60_000L,
                drainRateMahPerHour = avgScreenOffRate,
                confidenceLow = lowConfidence
            )
        )
    }

    fun computeChargingEta(
        deviceSample: DevicePowerSample,
        fullCapacityMah: Double
    ): ChargingEta {
        val level = deviceSample.batteryLevelPercent.coerceIn(0, 100)
        // Positive or negative current sign varies across OEM HALs; magnitude during isCharging is charge current.
        val rawMa = abs(deviceSample.currentMicroAmps) / 1000.0
        val effectiveChargeMa = rawMa.takeIf { it in 80.0..15000.0 } ?: DEFAULT_FALLBACK_CHARGE_MA
        val voltageV = (deviceSample.voltageMilliVolts.takeIf { it in 2500..15000 } ?: 4100) / 1000.0
        val powerWatts = (effectiveChargeMa / 1000.0) * voltageV
        val chargeRatePctPerHour = (effectiveChargeMa / fullCapacityMah.coerceAtLeast(1000.0)) * 100.0

        val now = deviceSample.timestampMillis
        val minutesTo80 = if (level >= 80) {
            0L
        } else {
            val mahTo80 = fullCapacityMah * ((80 - level) / 100.0)
            ((mahTo80 / effectiveChargeMa) * 60.0).toLong().coerceAtLeast(1L)
        }

        val minutesTo100 = if (level >= 100) {
            0L
        } else {
            val mahBelow80 = if (level < 80) fullCapacityMah * ((80 - level) / 100.0) else 0.0
            val mahAbove80 = fullCapacityMah * ((100 - maxOf(level, 80)) / 100.0)
            // CC-CV taper above 80% averages ~55% of nominal bulk current
            val minsBelow80 = (mahBelow80 / effectiveChargeMa) * 60.0
            val minsAbove80 = (mahAbove80 / (effectiveChargeMa * CV_TAPER_FACTOR)) * 60.0
            (minsBelow80 + minsAbove80).toLong().coerceAtLeast(1L)
        }

        return ChargingEta(
            minutesTo80 = if (level >= 80) null else minutesTo80,
            target80AtMillis = if (level >= 80) null else now + minutesTo80 * 60_000L,
            minutesTo100 = if (level >= 100) null else minutesTo100,
            target100AtMillis = if (level >= 100) null else now + minutesTo100 * 60_000L,
            chargeRatePercentPerHour = chargeRatePctPerHour,
            powerWatts = powerWatts,
            currentMa = effectiveChargeMa.toInt(),
            temperatureCelsius = deviceSample.temperatureCelsius
        )
    }

    private fun resolveRemainingMah(sample: DevicePowerSample, fullCapacityMah: Double): Double {
        val counterMah = sample.chargeCounterMicroAh / 1000.0
        return if (counterMah in 50.0..(fullCapacityMah * 1.15)) {
            counterMah
        } else {
            fullCapacityMah * (sample.batteryLevelPercent.coerceIn(0, 100) / 100.0)
        }
    }

    private fun computePersonalRates(stats: List<HourlyDeviceStat>): Triple<Double, Double, Double> {
        var totalOnMs = 0L
        var totalOffMs = 0L
        var totalOnMah = 0.0
        var totalOffMah = 0.0

        for (hour in stats) {
            totalOnMs += hour.screenOnMs.coerceAtLeast(0L)
            totalOffMs += hour.screenOffMs.coerceAtLeast(0L)
            totalOnMah += hour.screenOnMah.coerceAtLeast(0.0)
            totalOffMah += hour.screenOffMah.coerceAtLeast(0.0)
        }

        val onRate = if (totalOnMs >= 10 * 60_000L && totalOnMah > 0.0) {
            (totalOnMah / (totalOnMs / 3_600_000.0)).coerceIn(80.0, 2500.0)
        } else {
            DEFAULT_SCREEN_ON_MAH_H
        }

        val offRate = if (totalOffMs >= 30 * 60_000L && totalOffMah > 0.0) {
            (totalOffMah / (totalOffMs / 3_600_000.0)).coerceIn(10.0, 450.0)
        } else {
            DEFAULT_SCREEN_OFF_MAH_H
        }

        val totalObservedMs = totalOnMs + totalOffMs
        val screenOnFraction = if (totalObservedMs > 0L) {
            (totalOnMs.toDouble() / totalObservedMs).coerceIn(0.08, 0.65)
        } else {
            DEFAULT_SCREEN_ON_FRACTION
        }

        return Triple(onRate, offRate, screenOnFraction)
    }

    private fun computeLiveTrendRate(
        sample: DevicePowerSample,
        dischargeStats: List<HourlyDeviceStat>,
        fallbackOnRate: Double,
        fallbackOffRate: Double
    ): Double {
        val latestHour = dischargeStats.maxByOrNull { it.timestampHour }
        val latestRate = latestHour?.let {
            val totalMs = (it.screenOnMs + it.screenOffMs).coerceAtLeast(1L)
            val totalMah = it.screenOnMah + it.screenOffMah
            if (totalMah > 0.0 && totalMs >= 5 * 60_000L) {
                totalMah / (totalMs / 3_600_000.0)
            } else null
        }

        val instantMa = (abs(sample.currentMicroAmps) / 1000.0).takeIf { it in 15.0..4000.0 }
        return when {
            latestRate != null && instantMa != null -> (latestRate * 0.65 + instantMa * 0.35)
            latestRate != null -> latestRate
            instantMa != null -> instantMa
            sample.isScreenOn -> fallbackOnRate
            else -> fallbackOffRate
        }.coerceIn(15.0, 3500.0)
    }

    private fun minutesForRate(remainingMah: Double, mahPerHour: Double): Long {
        if (remainingMah <= 0.0) return 0L
        val safeRate = mahPerHour.coerceAtLeast(10.0)
        return ((remainingMah / safeRate) * 60.0).toLong().coerceAtLeast(1L)
    }

    companion object {
        private const val DEFAULT_SCREEN_ON_MAH_H = 420.0
        private const val DEFAULT_SCREEN_OFF_MAH_H = 42.0
        private const val DEFAULT_SCREEN_ON_FRACTION = 0.22
        private const val DEFAULT_FALLBACK_CHARGE_MA = 1800.0
        private const val CV_TAPER_FACTOR = 0.55
    }
}
