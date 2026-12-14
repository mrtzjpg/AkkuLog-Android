package com.akku.tracker.system

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.akku.tracker.AkkuApplication
import java.util.concurrent.TimeUnit

class SnapshotWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AkkuApplication ?: return Result.failure()
        app.container.shizukuBridge.initialize()
        app.container.shizukuBridge.awaitAvailability()
        val reason = inputData.getString(KEY_TRIGGER_REASON) ?: "periodic"
        val outcome = app.container.snapshotCoordinator.runSnapshot(reason)
        return if (outcome.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        const val KEY_TRIGGER_REASON = "trigger_reason"
    }
}

object SnapshotScheduler {

    private const val PERIODIC_WORK_NAME = "akku_periodic_snapshot"
    private const val IMMEDIATE_WORK_NAME = "akku_immediate_snapshot"

    fun schedulePeriodic(context: Context, intervalMinutes: Int) {
        val clamped = intervalMinutes.toLong().coerceIn(15L, 60L)
        val request = PeriodicWorkRequestBuilder<SnapshotWorker>(clamped, TimeUnit.MINUTES)
            .setInputData(workDataOf(SnapshotWorker.KEY_TRIGGER_REASON to "periodic"))
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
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
