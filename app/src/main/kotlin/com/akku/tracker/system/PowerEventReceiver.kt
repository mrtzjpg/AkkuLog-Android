package com.akku.tracker.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.akku.tracker.AkkuApplication
import com.akku.tracker.domain.model.DeviceEventType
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
                        BatteryOverlayController.sync(context, prefs.overlaySettings)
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
                        val prefs = app.container.preferencesRepository.preferencesFlow.first()
                        val sample = app.container.hardwareSampler.sample(prefs.effectiveDesignCapacityMah)
                        val isChargingNow = action == Intent.ACTION_POWER_CONNECTED
                        if (action != Intent.ACTION_SHUTDOWN) {
                            app.container.batteryRepository.recordDeviceEvent(
                                batteryPercent = sample.batteryLevelPercent,
                                isCharging = isChargingNow,
                                eventType = DeviceEventType.CHARGING_STATE,
                                detailText = if (isChargingNow) "CHARGING_CONNECTED" else "CHARGING_DISCONNECTED"
                            )
                            LiveTelemetryServiceController.sync(context, prefs.backgroundLiveTrackingMode, isChargingNow)
                        }
                        app.container.snapshotCoordinator.runSnapshot(action)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}

/**
 * Dynamically registered watcher capturing battery level, temperature thresholds,
 * screen on/off transitions, and Doze (Device Idle) state into Room for Device Events & Idle Log.
 */
class BatteryChangeWatcher(
    private val context: Context,
    private val onSignificantChange: suspend (level: Int, isCharging: Boolean) -> Unit
) {

    private var lastReportedLevel = -1
    private var lastLoggedLevel = -1
    private var lastChargingState: Boolean? = null
    private var lastTempTenths: Int = -1
    private var wasHighTemp = false
    private var receiver: BroadcastReceiver? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        if (receiver != null) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
        }
        val br = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val app = ctx.applicationContext as? AkkuApplication ?: return
                when (intent.action) {
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF -> {
                        val isOn = intent.action == Intent.ACTION_SCREEN_ON
                        scope.launch {
                            val sample = app.container.hardwareSampler.sample()
                            app.container.batteryRepository.recordDeviceEvent(
                                batteryPercent = sample.batteryLevelPercent,
                                isCharging = sample.isCharging,
                                eventType = DeviceEventType.SCREEN_STATUS,
                                detailText = if (isOn) "SCREEN_ON" else "SCREEN_OFF"
                            )
                        }
                    }

                    PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED -> {
                        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
                        val enteringIdle = pm.isDeviceIdleMode
                        scope.launch {
                            val sample = app.container.hardwareSampler.sample()
                            if (enteringIdle) {
                                app.container.batteryRepository.recordIdleLog(
                                    enteringIdle = true,
                                    batteryPercent = sample.batteryLevelPercent
                                )
                            }
                        }
                    }

                    Intent.ACTION_BATTERY_CHANGED -> {
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                        if (level < 0) return
                        val percent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
                        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                        val isCharging = plugged != 0
                        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)

                        if (lastLoggedLevel != -1 && lastLoggedLevel != percent) {
                            val prevPct = lastLoggedLevel
                            scope.launch {
                                app.container.batteryRepository.recordDeviceEvent(
                                    batteryPercent = percent,
                                    isCharging = isCharging,
                                    eventType = when {
                                        percent >= 100 -> DeviceEventType.BATTERY_FULL
                                        percent <= 15 && prevPct > 15 -> DeviceEventType.BATTERY_LOW
                                        else -> DeviceEventType.LEVEL_CHANGED
                                    },
                                    detailText = "$prevPct% -> $percent%"
                                )
                            }
                        }
                        lastLoggedLevel = percent

                        if (tempTenths > 0) {
                            val tempC = tempTenths / 10f
                            val isHighNow = tempC >= 39.0f
                            if (isHighNow && !wasHighTemp) {
                                wasHighTemp = true
                                scope.launch {
                                    app.container.batteryRepository.recordDeviceEvent(
                                        batteryPercent = percent,
                                        isCharging = isCharging,
                                        eventType = DeviceEventType.HIGH_TEMP,
                                        detailText = String.format(java.util.Locale.getDefault(), "%.1f °C", tempC)
                                    )
                                }
                            } else if (!isHighNow && wasHighTemp && tempC <= 36.5f) {
                                wasHighTemp = false
                                scope.launch {
                                    app.container.batteryRepository.recordDeviceEvent(
                                        batteryPercent = percent,
                                        isCharging = isCharging,
                                        eventType = DeviceEventType.NORMAL_TEMP,
                                        detailText = String.format(java.util.Locale.getDefault(), "%.1f °C", tempC)
                                    )
                                }
                            }
                        }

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
            }
        }
        receiver = br
        ContextCompat.registerReceiver(context, br, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun stop() {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
    }
}
