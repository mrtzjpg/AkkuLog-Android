package com.akku.tracker.domain.engine

import com.akku.tracker.domain.model.CurrentFlowDirection
import com.akku.tracker.domain.model.GapAwarePoint
import com.akku.tracker.domain.model.LiveChartWindow
import com.akku.tracker.domain.model.LiveWindowStats
import com.akku.tracker.domain.model.TelemetrySample
import kotlin.math.abs

data class LiveCurrentWindowSeries(
    val window: LiveChartWindow,
    val direction: CurrentFlowDirection,
    val windowStartMillis: Long,
    val windowEndMillis: Long,
    val points: List<GapAwarePoint>,
    val stats: LiveWindowStats
)

/**
 * Pure domain engine for high-resolution live current/temperature telemetry:
 * 1. Decides when an in-memory 1-2s sample should be persisted to Room (periodic batching or spike).
 * 2. Merges in-memory ring buffer and persisted telemetry_samples for 1Min / 10Min / 1Std / 6Std windows.
 * 3. Computes honest Average / Minimum / Maximum stats without injecting fake 0 mA values during Doze/pauses.
 * 4. Marks real time gaps / Doze pauses via [GapAwarePoint.isGapStart] so charts render pauses honestly.
 * 5. Preserves peaks (min/max per bucket) when downsampling dense multi-hour series.
 */
class LiveTelemetryWindowEngine {

    fun shouldPersistSample(
        candidate: TelemetrySample,
        lastPersisted: TelemetrySample?,
        isForegroundOrCharging: Boolean
    ): Boolean {
        if (lastPersisted == null) return true
        val elapsedMs = candidate.timestampMillis - lastPersisted.timestampMillis
        if (elapsedMs < MIN_PERSIST_SPACING_MS) return false

        // Always persist on state transitions
        if (candidate.isCharging != lastPersisted.isCharging ||
            candidate.isScreenOn != lastPersisted.isScreenOn ||
            candidate.isDeviceIdleMode != lastPersisted.isDeviceIdleMode
        ) {
            return true
        }

        // Persist immediately on significant current or temperature spike
        val deltaMa = abs(candidate.currentMa - lastPersisted.currentMa)
        val deltaTemp = abs(candidate.tempCelsius - lastPersisted.tempCelsius)
        if (deltaMa >= SPIKE_DELTA_MA || deltaTemp >= SPIKE_DELTA_TEMP_C) {
            return true
        }

        val maxIntervalMs = if (isForegroundOrCharging) {
            PERSIST_INTERVAL_ACTIVE_MS
        } else {
            PERSIST_INTERVAL_BG_MS
        }
        return elapsedMs >= maxIntervalMs
    }

    fun mergeSamples(
        persisted: List<TelemetrySample>,
        ringBuffer: List<TelemetrySample>,
        sinceMillis: Long
    ): List<TelemetrySample> {
        if (persisted.isEmpty() && ringBuffer.isEmpty()) return emptyList()
        val bySecond = LinkedHashMap<Long, TelemetrySample>(persisted.size + ringBuffer.size)
        for (s in persisted) {
            if (s.timestampMillis >= sinceMillis) {
                bySecond[s.timestampMillis / 1000L] = s
            }
        }
        for (s in ringBuffer) {
            if (s.timestampMillis >= sinceMillis) {
                bySecond[s.timestampMillis / 1000L] = s
            }
        }
        return bySecond.values.sortedBy { it.timestampMillis }
    }

    fun buildCurrentFlowWindow(
        mergedSamples: List<TelemetrySample>,
        window: LiveChartWindow,
        direction: CurrentFlowDirection,
        nowMillis: Long,
        maxRenderedPoints: Int = 180
    ): LiveCurrentWindowSeries {
        val windowStart = nowMillis - window.durationMs
        val filtered = mergedSamples.filter { s ->
            s.timestampMillis in windowStart..nowMillis &&
                when (direction) {
                    CurrentFlowDirection.CHARGING -> s.isCharging
                    CurrentFlowDirection.DISCHARGING -> !s.isCharging
                }
        }

        if (filtered.isEmpty()) {
            return LiveCurrentWindowSeries(
                window = window,
                direction = direction,
                windowStartMillis = windowStart,
                windowEndMillis = nowMillis,
                points = emptyList(),
                stats = LiveWindowStats()
            )
        }

        val gapThresholdMs = gapThresholdFor(window)
        var minVal = Float.MAX_VALUE
        var maxVal = Float.MIN_VALUE
        var sumVal = 0.0
        var hadGap = false

        val rawPoints = ArrayList<GapAwarePoint>(filtered.size)
        var prev: TelemetrySample? = null

        for (sample in filtered) {
            val magMa = abs(sample.currentMa).toFloat()
            if (magMa < minVal) minVal = magMa
            if (magMa > maxVal) maxVal = magMa
            sumVal += magMa

            val isGap = prev != null && (
                (sample.timestampMillis - prev.timestampMillis) > gapThresholdMs ||
                    prev.isDeviceIdleMode
                )
            if (isGap) hadGap = true

            rawPoints += GapAwarePoint(
                timestampMillis = sample.timestampMillis,
                value = magMa,
                isGapStart = isGap
            )
            prev = sample
        }

        // Also detect trailing pause/Doze if last sample is stale relative to now
        if ((nowMillis - filtered.last().timestampMillis) > gapThresholdMs) {
            hadGap = true
        }

        val finalPoints = if (rawPoints.size > maxRenderedPoints) {
            downsamplePeakPreserving(rawPoints, maxRenderedPoints)
        } else {
            rawPoints
        }

        val avgVal = (sumVal / filtered.size).toFloat()
        return LiveCurrentWindowSeries(
            window = window,
            direction = direction,
            windowStartMillis = windowStart,
            windowEndMillis = nowMillis,
            points = finalPoints,
            stats = LiveWindowStats(
                averageValue = avgVal,
                minValue = if (minVal == Float.MAX_VALUE) 0f else minVal,
                maxValue = if (maxVal == Float.MIN_VALUE) 0f else maxVal,
                sampleCount = filtered.size,
                hadDozeOrPauseGap = hadGap
            )
        )
    }

    fun gapThresholdFor(window: LiveChartWindow): Long = when (window) {
        LiveChartWindow.MIN_1 -> 12_000L
        LiveChartWindow.MIN_10 -> 45_000L
        LiveChartWindow.HOUR_1 -> 4 * 60_000L
        LiveChartWindow.HOUR_6 -> 16 * 60_000L
    }

    /**
     * Peak-preserving bucket decimation: keeps both the local min and local max
     * in each time bucket (ordered chronologically) so short mA spikes stay visible.
     */
    private fun downsamplePeakPreserving(
        points: List<GapAwarePoint>,
        targetMaxPoints: Int
    ): List<GapAwarePoint> {
        val bucketCount = (targetMaxPoints / 2).coerceAtLeast(10)
        val bucketSize = points.size.toDouble() / bucketCount
        val out = ArrayList<GapAwarePoint>(targetMaxPoints)

        for (b in 0 until bucketCount) {
            val startIdx = (b * bucketSize).toInt().coerceIn(0, points.lastIndex)
            val endIdx = (((b + 1) * bucketSize).toInt() - 1).coerceIn(startIdx, points.lastIndex)
            if (startIdx == endIdx) {
                out += points[startIdx]
                continue
            }
            var minPt = points[startIdx]
            var maxPt = points[startIdx]
            var bucketHasGap = false
            for (i in startIdx..endIdx) {
                val p = points[i]
                if (p.isGapStart) bucketHasGap = true
                if (p.value < minPt.value) minPt = p
                if (p.value > maxPt.value) maxPt = p
            }
            val ordered = if (minPt.timestampMillis <= maxPt.timestampMillis) {
                listOf(minPt, maxPt)
            } else {
                listOf(maxPt, minPt)
            }
            ordered.forEachIndexed { idx, pt ->
                val marked = if (idx == 0 && bucketHasGap) pt.copy(isGapStart = true) else pt
                if (out.isEmpty() || out.last().timestampMillis != marked.timestampMillis) {
                    out += marked
                }
            }
        }
        return out
    }

    companion object {
        const val MIN_PERSIST_SPACING_MS = 2_000L
        const val PERSIST_INTERVAL_ACTIVE_MS = 15_000L
        const val PERSIST_INTERVAL_BG_MS = 30_000L
        const val SPIKE_DELTA_MA = 250
        const val SPIKE_DELTA_TEMP_C = 0.4f
    }
}
