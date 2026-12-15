package com.akku.tracker.data.provider

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import com.akku.tracker.domain.model.ChargerType
import com.akku.tracker.domain.model.DevicePowerSample
import com.akku.tracker.domain.model.NetworkType
import com.akku.tracker.domain.model.TelemetrySample
import kotlin.math.abs

class DeviceHardwareSampler(private val context: Context) {

    fun sample(designCapacityMah: Double = 5000.0): DevicePowerSample {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager

        val rawLevel = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val rawScale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val levelPercent = if (rawLevel >= 0) {
            ((rawLevel * 100f) / rawScale).toInt().coerceIn(0, 100)
        } else {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        }

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val chargerType = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> ChargerType.AC
            BatteryManager.BATTERY_PLUGGED_USB -> ChargerType.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> ChargerType.WIRELESS
            BatteryManager.BATTERY_PLUGGED_DOCK -> ChargerType.DOCK
            else -> ChargerType.UNKNOWN
        }

        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280) ?: 280
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 3900) ?: 3900
        val currentUa = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            .takeIf { it != Int.MIN_VALUE } ?: 0
        val chargeCounterUah = batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            .takeIf { it != Long.MIN_VALUE && it > 0L } ?: 0L

        return DevicePowerSample(
            timestampMillis = System.currentTimeMillis(),
            batteryLevelPercent = levelPercent,
            isCharging = isCharging,
            chargerType = chargerType,
            currentMicroAmps = currentUa,
            chargeCounterMicroAh = chargeCounterUah,
            voltageMilliVolts = voltageMv,
            temperatureCelsius = tempTenths / 10f,
            isScreenOn = powerManager.isInteractive,
            networkType = resolveNetworkType(),
            estimatedDesignCapacityMah = designCapacityMah,
            isDeviceIdleMode = powerManager.isDeviceIdleMode
        )
    }

    fun sampleTelemetry(
        designCapacityMah: Double = 5000.0,
        foregroundPackage: String? = null
    ): TelemetrySample {
        val power = sample(designCapacityMah)
        return TelemetrySample(
            timestampMillis = power.timestampMillis,
            currentMa = normalizeSignedCurrentMa(power.currentMicroAmps, power.isCharging),
            voltageMv = power.voltageMilliVolts,
            tempCelsius = power.temperatureCelsius,
            batteryPercent = power.batteryLevelPercent,
            isCharging = power.isCharging,
            isScreenOn = power.isScreenOn,
            isDeviceIdleMode = power.isDeviceIdleMode,
            foregroundPackage = foregroundPackage
        )
    }

    private fun resolveNetworkType(): NetworkType {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkType.UNKNOWN
        val network = cm.activeNetwork ?: return NetworkType.OFFLINE
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkType.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.MOBILE
            else -> NetworkType.UNKNOWN
        }
    }

    companion object {
        fun normalizeSignedCurrentMa(rawMicroAmps: Int, isCharging: Boolean): Int {
            val magnitudeMa = (abs(rawMicroAmps) / 1000.0).toInt()
            return if (isCharging) magnitudeMa else -magnitudeMa
        }
    }
}
