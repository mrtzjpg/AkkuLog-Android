package com.akku.tracker.system

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.akku.tracker.AkkuApplication
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.domain.engine.SnapshotScheduleCalculator
import com.akku.tracker.domain.engine.TelemetryCadenceDecision
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class SnapshotWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AkkuApplication ?: return Result.failure()
        app.container.shizukuBridge.initialize()
        app.container.shizukuBridge.awaitAvailability()
        val reason = inputData.getString(KEY_TRIGGER_REASON) ?: "scheduled"
        return try {
            val outcome = app.container.snapshotCoordinator.runSnapshot(reason)
            if (outcome.isSuccess) Result.success() else Result.retry()
        } finally {
            val prefs = app.container.preferencesRepository.preferencesFlow.first()
            SnapshotScheduler.scheduleNext(applicationContext, prefs.snapshotIntervalMinutes)
        }
    }

    companion object {
        const val KEY_TRIGGER_REASON = "trigger_reason"
    }
}

class TelemetrySampleWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AkkuApplication ?: return Result.failure()
        val decision = app.container.snapshotCoordinator.captureCoupledTelemetrySample("telemetry_worker")
        TelemetryScheduler.applyDecision(applicationContext, decision)
        return Result.success()
    }
}

object SnapshotScheduler {

    private const val SCHEDULED_WORK_NAME = "akku_hourly_aligned_snapshot"
    private const val IMMEDIATE_WORK_NAME = "akku_immediate_snapshot"

    fun schedulePeriodic(context: Context, intervalMinutes: Int) {
        scheduleNext(context, intervalMinutes)
    }

    fun scheduleNext(context: Context, intervalMinutes: Int) {
        val now = System.currentTimeMillis()
        val delayMs = SnapshotScheduleCalculator.computeInitialDelayMillis(
            nowMillis = now,
            intervalMinutes = intervalMinutes
        )
        val request = OneTimeWorkRequestBuilder<SnapshotWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(SnapshotWorker.KEY_TRIGGER_REASON to "scheduled_aligned"))
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            SCHEDULED_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
        AppLogger.d("SnapshotSched", "Next aligned snapshot in ${delayMs / 60_000L}m (interval=${intervalMinutes}m)")
    }

    fun triggerImmediate(context: Context, reason: String) {
        val request = OneTimeWorkRequestBuilder<SnapshotWorker>()
            .setInputData(workDataOf(SnapshotWorker.KEY_TRIGGER_REASON to reason))
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}

object TelemetryScheduler {

    private const val TELEMETRY_WORK_NAME = "akku_coupled_telemetry"

    fun applyDecision(context: Context, decision: TelemetryCadenceDecision) {
        val wm = WorkManager.getInstance(context)
        when (decision) {
            TelemetryCadenceDecision.CoupledWithSnapshotOnly -> {
                wm.cancelUniqueWork(TELEMETRY_WORK_NAME)
                AppLogger.d("TelemetrySched", "Deep Doze -> telemetry coupled strictly with snapshot worker")
            }

            is TelemetryCadenceDecision.ScheduleAfterMinutes -> {
                val request = OneTimeWorkRequestBuilder<TelemetrySampleWorker>()
                    .setInitialDelay(decision.minutes.toLong().coerceAtLeast(1L), TimeUnit.MINUTES)
                    .build()
                wm.enqueueUniqueWork(
                    TELEMETRY_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        }
    }
}
