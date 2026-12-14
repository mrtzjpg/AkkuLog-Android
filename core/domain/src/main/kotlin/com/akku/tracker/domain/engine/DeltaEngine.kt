package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.AppUsageSample
import com.akku.tracker.domain.model.DailyAppStat
import com.akku.tracker.domain.model.LastAppSnapshot

data class DeltaComputationResult(
    val updatedSnapshots: List<LastAppSnapshot>,
    val dailyDeltas: List<DailyAppStat>,
    val resetDetectedPackages: Set<String>
)

/**
 * Computes non-negative incremental battery and usage deltas across snapshots,
 * handling Android counter resets and provider source switches without double counting.
 */
class DeltaEngine {

    fun computeDeltas(
        dateIso: String,
        capturedAtMillis: Long,
        isCharging: Boolean,
        samples: List<AppUsageSample>,
        previousSnapshots: Map<String, LastAppSnapshot>,
        seedInitialDelta: Boolean = false
    ): DeltaComputationResult {
        val updatedSnapshots = ArrayList<LastAppSnapshot>(samples.size)
        val dailyDeltas = ArrayList<DailyAppStat>(samples.size)
        val resetPackages = LinkedHashSet<String>()

        for (sample in samples) {
            val cleanFgMah = sanitize(sample.rawFgMah)
            val cleanBgMah = sanitize(sample.rawBgMah)
            val cleanFgMs = sample.rawFgMs.coerceAtLeast(0L)
            val cleanBgMs = sample.rawBgMs.coerceAtLeast(0L)
            val cleanWlMs = sample.rawWakelockMs.coerceAtLeast(0L)
            val cleanWifiMs = sample.rawWifiMs.coerceAtLeast(0L)
            val cleanMobileMs = sample.rawMobileMs.coerceAtLeast(0L)

            val prev = previousSnapshots[sample.packageName]
            val newSnapshot = LastAppSnapshot(
                packageName = sample.packageName,
                rawFgMah = cleanFgMah,
                rawBgMah = cleanBgMah,
                rawFgMs = cleanFgMs,
                rawBgMs = cleanBgMs,
                rawWakelockMs = cleanWlMs,
                rawWifiMs = cleanWifiMs,
                rawMobileMs = cleanMobileMs,
                capturedAt = capturedAtMillis,
                sourceType = sample.dataSource
            )
            updatedSnapshots.add(newSnapshot)

            val delta = computeSingleDelta(
                sample = sample,
                cleanFgMah = cleanFgMah,
                cleanBgMah = cleanBgMah,
                cleanFgMs = cleanFgMs,
                cleanBgMs = cleanBgMs,
                cleanWlMs = cleanWlMs,
                cleanWifiMs = cleanWifiMs,
                cleanMobileMs = cleanMobileMs,
                previous = prev,
                seedInitialDelta = seedInitialDelta,
                resetPackages = resetPackages
            )

            if (delta.hasAnyChange()) {
                dailyDeltas.add(
                    toDailyStat(
                        dateIso = dateIso,
                        sample = sample,
                        isCharging = isCharging,
                        delta = delta
                    )
                )
            }
        }

        return DeltaComputationResult(
            updatedSnapshots = updatedSnapshots,
            dailyDeltas = dailyDeltas,
            resetDetectedPackages = resetPackages
        )
    }

    private fun computeSingleDelta(
        sample: AppUsageSample,
        cleanFgMah: Double,
        cleanBgMah: Double,
        cleanFgMs: Long,
        cleanBgMs: Long,
        cleanWlMs: Long,
        cleanWifiMs: Long,
        cleanMobileMs: Long,
        previous: LastAppSnapshot?,
        seedInitialDelta: Boolean,
        resetPackages: MutableSet<String>
    ): RawDelta {
        // Switching providers (e.g. Standard API -> Shizuku after unlock) resets baseline
        // so incompatible cumulative counters are never subtracted against each other.
        if (previous == null || previous.sourceType != sample.dataSource) {
            return if (previous == null && seedInitialDelta) {
                RawDelta(cleanFgMah, cleanBgMah, cleanFgMs, cleanBgMs, cleanWlMs, cleanWifiMs, cleanMobileMs)
            } else {
                RawDelta.ZERO
            }
        }

        var hadReset = false
        val dFgMah = deltaDouble(cleanFgMah, previous.rawFgMah) { hadReset = true }
        val dBgMah = deltaDouble(cleanBgMah, previous.rawBgMah) { hadReset = true }
        val dFgMs = deltaLong(cleanFgMs, previous.rawFgMs) { hadReset = true }
        val dBgMs = deltaLong(cleanBgMs, previous.rawBgMs) { hadReset = true }
        val dWlMs = deltaLong(cleanWlMs, previous.rawWakelockMs) { hadReset = true }
        val dWifiMs = deltaLong(cleanWifiMs, previous.rawWifiMs) { hadReset = true }
        val dMobileMs = deltaLong(cleanMobileMs, previous.rawMobileMs) { hadReset = true }

        if (hadReset) {
            resetPackages.add(sample.packageName)
        }

        return RawDelta(dFgMah, dBgMah, dFgMs, dBgMs, dWlMs, dWifiMs, dMobileMs)
    }

    private inline fun deltaDouble(current: Double, previous: Double, onReset: () -> Unit): Double {
        return if (current >= previous) {
            current - previous
        } else {
            onReset()
            current
        }
    }

    private inline fun deltaLong(current: Long, previous: Long, onReset: () -> Unit): Long {
        return if (current >= previous) {
            current - previous
        } else {
            onReset()
            current
        }
    }

    private fun toDailyStat(
        dateIso: String,
        sample: AppUsageSample,
        isCharging: Boolean,
        delta: RawDelta
    ): DailyAppStat {
        return DailyAppStat(
            date = dateIso,
            packageName = sample.packageName,
            appLabelCache = sample.appLabel,
            isUninstalled = false,
            foregroundTimeMs = delta.fgMs,
            backgroundTimeMs = delta.bgMs,
            foregroundMah = if (isCharging) 0.0 else delta.fgMah,
            backgroundMah = if (isCharging) 0.0 else delta.bgMah,
            chargingFgMah = if (isCharging) delta.fgMah else 0.0,
            chargingBgMah = if (isCharging) delta.bgMah else 0.0,
            wakelockTimeMs = delta.wlMs,
            wifiTimeMs = delta.wifiMs,
            mobileTimeMs = delta.mobileMs,
            dataSource = sample.dataSource
        )
    }

    private fun sanitize(value: Double): Double =
        if (value.isNaN() || value.isInfinite() || value < 0.0) 0.0 else value

    private data class RawDelta(
        val fgMah: Double,
        val bgMah: Double,
        val fgMs: Long,
        val bgMs: Long,
        val wlMs: Long,
        val wifiMs: Long,
        val mobileMs: Long
    ) {
        fun hasAnyChange(): Boolean =
            fgMah > 0.0 || bgMah > 0.0 || fgMs > 0L || bgMs > 0L ||
                wlMs > 0L || wifiMs > 0L || mobileMs > 0L

        companion object {
            val ZERO = RawDelta(0.0, 0.0, 0L, 0L, 0L, 0L, 0L)
        }
    }
}
