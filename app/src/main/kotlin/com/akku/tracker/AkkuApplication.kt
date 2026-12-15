package com.akku.tracker

import android.app.Application
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.system.BatteryChangeWatcher
import com.akku.tracker.system.LiveTelemetryServiceController
import com.akku.tracker.system.SnapshotScheduler
import com.akku.tracker.system.TelemetryScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AkkuApplication : Application() {

    lateinit var container: AkkuAppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var batteryChangeWatcher: BatteryChangeWatcher? = null
    private var lastEventSnapshotMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        AppLogger.i("AkkuApp", "Application onCreate")
        container = AkkuAppContainer(this)
        container.shizukuBridge.initialize()

        appScope.launch {
            container.snapshotCoordinator.detectAndPersistCapacity()
            val prefs = container.preferencesRepository.preferencesFlow.first()
            SnapshotScheduler.scheduleNext(this@AkkuApplication, prefs.snapshotIntervalMinutes)
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
            container.snapshotCoordinator.runForegroundStartSnapshotIfNeeded()
            val sample = container.hardwareSampler.sample(prefs.effectiveDesignCapacityMah)
            LiveTelemetryServiceController.sync(this@AkkuApplication, prefs.backgroundLiveTrackingMode, sample.isCharging)
        }

        batteryChangeWatcher = BatteryChangeWatcher(this) { level, isCharging ->
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
            val decision = container.snapshotCoordinator.captureCoupledTelemetrySample("battery_broadcast")
            TelemetryScheduler.applyDecision(this@AkkuApplication, decision)
            val prefsNow = container.preferencesRepository.preferencesFlow.first()
            LiveTelemetryServiceController.sync(this@AkkuApplication, prefsNow.backgroundLiveTrackingMode, isCharging)
            val now = System.currentTimeMillis()
            if (now - lastEventSnapshotMs >= 5 * 60_000L) {
                lastEventSnapshotMs = now
                container.snapshotCoordinator.runSnapshot("battery_change_${level}_${if (isCharging) "chg" else "dis"}")
            }
        }.also { it.start() }
    }
}
