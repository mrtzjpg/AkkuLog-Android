package com.akku.tracker.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.akku.tracker.AkkuApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

class PowerEventReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? AkkuApplication ?: return

        when (action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val prefs = app.container.preferencesRepository.preferencesFlow.first()
                        SnapshotScheduler.scheduleNext(context, prefs.snapshotIntervalMinutes)
                        SnapshotScheduler.triggerImmediate(context, action)
                        BatteryEtaTileService.requestRefresh(context)
                        val sample = app.container.hardwareSampler.sample(prefs.effectiveDesignCapacityMah)
                        LiveTelemetryServiceController.sync(context, prefs.backgroundLiveTrackingMode, sample.isCharging)
                    } finally {
                        pending.finish()
                    }
                }
            }

            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED,
            Intent.ACTION_SHUTDOWN -> {
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        app.container.snapshotCoordinator.runSnapshot(action)
                        val prefs = app.container.preferencesRepository.preferencesFlow.first()
                        val isChargingNow = action == Intent.ACTION_POWER_CONNECTED
                        if (action != Intent.ACTION_SHUTDOWN) {
                            LiveTelemetryServiceController.sync(context, prefs.backgroundLiveTrackingMode, isChargingNow)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}

class BatteryChangeWatcher(
    private val context: Context,
    private val onSignificantChange: suspend (level: Int, isCharging: Boolean) -> Unit
) {

    private var lastReportedLevel = -1
    private var lastChargingState: Boolean? = null
    private var lastTempTenths: Int = -1
    private var receiver: BroadcastReceiver? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        if (receiver != null) return
        val br = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_BATTERY_CHANGED) return
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                if (level < 0) return
                val percent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                val isCharging = plugged != 0
                val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)

                val stateChanged = lastChargingState != null && lastChargingState != isCharging
                val jumped = lastReportedLevel >= 0 && abs(percent - lastReportedLevel) >= 3
                val tempJumped = lastTempTenths > 0 && tempTenths > 0 && abs(tempTenths - lastTempTenths) >= 12
                val hitFullThreshold = lastReportedLevel in 0..89 && percent >= 90

                if (lastReportedLevel == -1 || stateChanged || jumped || tempJumped || hitFullThreshold || isCharging) {
                    lastReportedLevel = percent
                    lastChargingState = isCharging
                    if (tempTenths > 0) lastTempTenths = tempTenths
                    scope.launch { onSignificantChange(percent, isCharging) }
                }
            }
        }
        receiver = br
        context.registerReceiver(br, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    fun stop() {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
    }
}
