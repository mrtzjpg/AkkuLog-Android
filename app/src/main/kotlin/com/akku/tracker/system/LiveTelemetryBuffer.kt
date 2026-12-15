package com.akku.tracker.system

import com.akku.tracker.data.repository.BatteryRepository
import com.akku.tracker.domain.engine.LiveTelemetryWindowEngine
import com.akku.tracker.domain.model.TelemetrySample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Shared thread-safe in-memory ring buffer for fine-grained (1-2s) live telemetry.
 * Feeds both the foreground UI ticker and the optional background [LiveTelemetryService],
 * and batches selected points (every 15-30s or immediately on spikes/state changes) into Room.
 */
class LiveTelemetryBuffer(
    private val repository: BatteryRepository,
    private val windowEngine: LiveTelemetryWindowEngine = LiveTelemetryWindowEngine(),
    private val maxRingSize: Int = DEFAULT_RING_CAPACITY
) {

    private val mutex = Mutex()
    private val ring = ArrayDeque<TelemetrySample>(maxRingSize)
    private val pendingDbBatch = mutableListOf<TelemetrySample>()
    private var lastPersistedSample: TelemetrySample? = null
    private var lastBatchFlushMs: Long = 0L

    private val _samplesFlow = MutableStateFlow<List<TelemetrySample>>(emptyList())
    val samplesFlow: StateFlow<List<TelemetrySample>> = _samplesFlow.asStateFlow()

    private val _latestFlow = MutableStateFlow<TelemetrySample?>(null)
    val latestFlow: StateFlow<TelemetrySample?> = _latestFlow.asStateFlow()

    suspend fun pushSample(
        sample: TelemetrySample,
        isForegroundOrCharging: Boolean,
        forceFlushNow: Boolean = false
    ) {
        val batchToFlush: List<TelemetrySample>? = mutex.withLock {
            if (ring.size >= maxRingSize) {
                ring.removeFirst()
            }
            ring.addLast(sample)
            _latestFlow.value = sample
            _samplesFlow.value = ring.toList()

            val shouldQueue = forceFlushNow || windowEngine.shouldPersistSample(
                candidate = sample,
                lastPersisted = lastPersistedSample,
                isForegroundOrCharging = isForegroundOrCharging
            )
            if (shouldQueue) {
                pendingDbBatch += sample
                lastPersistedSample = sample
            }

            val flushInterval = if (isForegroundOrCharging) FLUSH_INTERVAL_ACTIVE_MS else FLUSH_INTERVAL_BG_MS
            val due = pendingDbBatch.isNotEmpty() && (
                forceFlushNow ||
                    pendingDbBatch.size >= MAX_PENDING_BATCH ||
                    (sample.timestampMillis - lastBatchFlushMs) >= flushInterval
                )
            if (due) {
                lastBatchFlushMs = sample.timestampMillis
                pendingDbBatch.toList().also { pendingDbBatch.clear() }
            } else {
                null
            }
        }

        if (!batchToFlush.isNullOrEmpty()) {
            runCatching { repository.recordTelemetrySamplesBatch(batchToFlush) }
        }
    }

    suspend fun flushPending() {
        val toFlush = mutex.withLock {
            if (pendingDbBatch.isEmpty()) return@withLock emptyList()
            lastBatchFlushMs = System.currentTimeMillis()
            pendingDbBatch.toList().also { pendingDbBatch.clear() }
        }
        if (toFlush.isNotEmpty()) {
            runCatching { repository.recordTelemetrySamplesBatch(toFlush) }
        }
    }

    companion object {
        private const val DEFAULT_RING_CAPACITY = 720 // ~24 minutes at 2s cadence
        private const val MAX_PENDING_BATCH = 8
        private const val FLUSH_INTERVAL_ACTIVE_MS = 15_000L
        private const val FLUSH_INTERVAL_BG_MS = 30_000L
    }
}
