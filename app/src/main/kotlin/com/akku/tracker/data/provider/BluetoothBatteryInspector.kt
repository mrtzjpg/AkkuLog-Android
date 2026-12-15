package com.akku.tracker.data.provider

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat

@Immutable
data class PairedBluetoothDeviceInfo(
    val name: String,
    val address: String,
    val transportLabel: String,
    val deviceClassLabel: String,
    val batteryLevelPercent: Int? // null when device does not report battery level
)

class BluetoothBatteryInspector(private val context: Context) {

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun listPairedDevices(): List<PairedBluetoothDeviceInfo> {
        if (!hasConnectPermission()) return emptyList()
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            ?: return emptyList()
        val adapter = manager.adapter ?: return emptyList()
        val bonded = runCatching { adapter.bondedDevices }.getOrNull().orEmpty()

        return bonded.map { device ->
            val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: device.address
            val transport = when (runCatching { device.type }.getOrDefault(BluetoothDevice.DEVICE_TYPE_UNKNOWN)) {
                BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Classic"
                BluetoothDevice.DEVICE_TYPE_LE -> "BLE"
                BluetoothDevice.DEVICE_TYPE_DUAL -> "Dual Mode"
                else -> "Bluetooth"
            }
            val classLabel = resolveDeviceClassLabel(runCatching { device.bluetoothClass }.getOrNull())
            val battery = readBatteryLevelReflection(device)

            PairedBluetoothDeviceInfo(
                name = name,
                address = device.address,
                transportLabel = transport,
                deviceClassLabel = classLabel,
                batteryLevelPercent = battery
            )
        }.sortedWith(
            compareByDescending<PairedBluetoothDeviceInfo> { it.batteryLevelPercent != null }
                .thenBy { it.name.lowercase() }
        )
    }

    private fun readBatteryLevelReflection(device: BluetoothDevice): Int? {
        return runCatching {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val raw = (method.invoke(device) as? Int) ?: -1
            raw.takeIf { it in 0..100 }
        }.getOrNull()
    }

    private fun resolveDeviceClassLabel(btClass: BluetoothClass?): String {
        if (btClass == null) return "Bluetooth Device"
        return when (btClass.deviceClass) {
            BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET -> "Wearable Headset"
            BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> "Handsfree"
            BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> "Headphones"
            BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO -> "Portable Audio"
            BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO -> "Car Audio"
            BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER -> "Loudspeaker"
            BluetoothClass.Device.WEARABLE_WRIST_WATCH -> "Smartwatch"
            else -> when (btClass.majorDeviceClass) {
                BluetoothClass.Device.Major.AUDIO_VIDEO -> "Audio / Video"
                BluetoothClass.Device.Major.WEARABLE -> "Wearable"
                BluetoothClass.Device.Major.COMPUTER -> "Computer"
                BluetoothClass.Device.Major.PHONE -> "Phone"
                BluetoothClass.Device.Major.PERIPHERAL -> "Peripheral"
                else -> "Bluetooth Device"
            }
        }
    }
}
