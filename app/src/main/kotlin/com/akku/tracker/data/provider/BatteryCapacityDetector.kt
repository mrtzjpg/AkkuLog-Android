package com.akku.tracker.data.provider

import android.annotation.SuppressLint
import android.content.Context
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.data.shizuku.ShizukuBridge
import com.akku.tracker.domain.model.CapacitySource
import com.akku.tracker.domain.model.DetectedBatteryCapacity
import java.io.File

class BatteryCapacityDetector(
    private val context: Context,
    private val shizukuBridge: ShizukuBridge
) {

    suspend fun detect(manualOverrideMah: Double?): DetectedBatteryCapacity {
        if (manualOverrideMah != null && manualOverrideMah in 1000.0..20000.0) {
            return DetectedBatteryCapacity(
                designCapacityMah = manualOverrideMah,
                source = CapacitySource.MANUAL
            )
        }

        val directDesign = readSysfsMah("/sys/class/power_supply/battery/charge_full_design")
        val directFull = readSysfsMah("/sys/class/power_supply/battery/charge_full")
        val directCycles = readSysfsDouble("/sys/class/power_supply/battery/cycle_count")
        if (directDesign != null) {
            return DetectedBatteryCapacity(
                designCapacityMah = directDesign,
                source = CapacitySource.SYSFS_DIRECT,
                hardwareFullCapacityMah = directFull,
                hardwareCycleCount = directCycles
            )
        }

        if (shizukuBridge.awaitAvailability() == ShizukuAvailability.READY) {
            val sysfsOut = shizukuBridge.runCommand(
                "sh", "-c",
                "cat /sys/class/power_supply/battery/charge_full_design 2>/dev/null; echo '---'; " +
                    "cat /sys/class/power_supply/battery/charge_full 2>/dev/null; echo '---'; " +
                    "cat /sys/class/power_supply/battery/cycle_count 2>/dev/null"
            ).getOrNull()

            if (!sysfsOut.isNullOrBlank()) {
                val parts = sysfsOut.split("---").map { it.trim() }
                val shizukuDesign = parts.getOrNull(0)?.let(::parseMicroOrMilliAh)
                val shizukuFull = parts.getOrNull(1)?.let(::parseMicroOrMilliAh)
                val shizukuCycles = parts.getOrNull(2)?.toDoubleOrNull()?.takeIf { it >= 0.0 }
                if (shizukuDesign != null) {
                    return DetectedBatteryCapacity(
                        designCapacityMah = shizukuDesign,
                        source = CapacitySource.SHIZUKU_SYSFS,
                        hardwareFullCapacityMah = shizukuFull,
                        hardwareCycleCount = shizukuCycles
                    )
                }
            }

            val dump = shizukuBridge.runCommand("dumpsys", "batterystats").getOrNull().orEmpty()
            val match = ESTIMATED_CAPACITY_REGEX.find(dump)
            val parsedMah = match?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (parsedMah != null && parsedMah in 1000.0..20000.0) {
                return DetectedBatteryCapacity(
                    designCapacityMah = parsedMah,
                    source = CapacitySource.SHIZUKU_BATTERYSTATS
                )
            }
        }

        val profileMah = readPowerProfileCapacity()
        if (profileMah != null) {
            return DetectedBatteryCapacity(
                designCapacityMah = profileMah,
                source = CapacitySource.POWER_PROFILE
            )
        }

        return DetectedBatteryCapacity(
            designCapacityMah = DEFAULT_CAPACITY_MAH,
            source = CapacitySource.DEFAULT
        )
    }

    private fun readSysfsMah(path: String): Double? {
        val raw = runCatching { File(path).takeIf { it.canRead() }?.readText()?.trim() }.getOrNull()
        return raw?.let(::parseMicroOrMilliAh)
    }

    private fun readSysfsDouble(path: String): Double? =
        runCatching { File(path).takeIf { it.canRead() }?.readText()?.trim()?.toDoubleOrNull() }
            .getOrNull()
            ?.takeIf { it >= 0.0 }

    private fun parseMicroOrMilliAh(raw: String): Double? {
        val value = raw.lineSequence().firstOrNull()?.trim()?.toDoubleOrNull() ?: return null
        val mah = when {
            value > 100_000.0 -> value / 1000.0
            value in 1000.0..20000.0 -> value
            else -> return null
        }
        return mah.takeIf { it in 1000.0..20000.0 }
    }

    @SuppressLint("PrivateApi")
    private fun readPowerProfileCapacity(): Double? = runCatching {
        val clazz = Class.forName("com.android.internal.os.PowerProfile")
        val instance = clazz.getConstructor(Context::class.java).newInstance(context)
        val method = clazz.getMethod("getBatteryCapacity")
        val value = (method.invoke(instance) as? Number)?.toDouble()
        value?.takeIf { it in 1000.0..20000.0 }
    }.onFailure {
        AppLogger.d(TAG, "PowerProfile unavailable: ${it.message}")
    }.getOrNull()

    companion object {
        private const val TAG = "CapacityDetector"
        const val DEFAULT_CAPACITY_MAH = 5000.0
        private val ESTIMATED_CAPACITY_REGEX =
            Regex("""Estimated battery capacity:\s*([0-9]+(?:\.[0-9]+)?)\s*mAh""", RegexOption.IGNORE_CASE)
    }
}
