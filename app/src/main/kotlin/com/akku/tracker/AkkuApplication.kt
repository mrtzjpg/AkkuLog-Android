package com.akku.tracker

import android.app.Application
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.system.BatteryChangeWatcher
import com.akku.tracker.system.SnapshotScheduler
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
            val prefs = container.preferencesRepository.preferencesFlow.first()
            SnapshotScheduler.schedulePeriodic(this@AkkuApplication, prefs.snapshotIntervalMinutes)
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()

            val staleThresholdMs = prefs.snapshotIntervalMinutes * 60_000L
            val ageMs = System.currentTimeMillis() - prefs.lastSnapshotMillis
            if (prefs.lastSnapshotMillis == 0L || ageMs >= staleThresholdMs) {
                container.snapshotCoordinator.runSnapshot("app_start")
            }
        }

        batteryChangeWatcher = BatteryChangeWatcher(this) { level, isCharging ->
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
            val now = System.currentTimeMillis()
            if (now - lastEventSnapshotMs >= 5 * 60_000L) {
                lastEventSnapshotMs = now
                container.snapshotCoordinator.runSnapshot("battery_change_${level}_${if (isCharging) "chg" else "dis"}")
            }
        }.also { it.start() }
    }
}
