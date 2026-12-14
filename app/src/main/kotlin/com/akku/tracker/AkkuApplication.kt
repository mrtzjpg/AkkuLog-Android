package com.akku.tracker

import android.app.Application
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

    override fun onCreate() {
        super.onCreate()
        container = AkkuAppContainer(this)
        container.shizukuBridge.initialize()

        appScope.launch {
            val prefs = container.preferencesRepository.preferencesFlow.first()
            SnapshotScheduler.schedulePeriodic(this@AkkuApplication, prefs.snapshotIntervalMinutes)
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
        }

        batteryChangeWatcher = BatteryChangeWatcher(this) { _, _ ->
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
        }.also { it.start() }
    }
}
