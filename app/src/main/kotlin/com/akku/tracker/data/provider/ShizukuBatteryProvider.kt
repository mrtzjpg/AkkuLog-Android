package com.akku.tracker.data.provider

import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.data.shizuku.ShizukuBridge
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.ProviderSnapshot
import com.akku.tracker.domain.parser.BatteryStatsCheckinParser

class ShizukuBatteryProvider(
    private val shizukuBridge: ShizukuBridge,
    private val hardwareSampler: DeviceHardwareSampler,
    private val appsInspector: InstalledAppsInspector,
    private val parser: BatteryStatsCheckinParser = BatteryStatsCheckinParser()
) {

    suspend fun capture(designCapacityMah: Double): Result<ProviderSnapshot> {
        val availability = shizukuBridge.awaitAvailability()
        if (availability != ShizukuAvailability.READY) {
            AppLogger.w(TAG, "Shizuku capture skipped: state=$availability")
            return Result.failure(IllegalStateException("Shizuku state: $availability"))
        }

        val rawOutput = shizukuBridge.runCommand("dumpsys", "batterystats", "--checkin")
            .getOrElse { err ->
                AppLogger.e(TAG, "dumpsys batterystats --checkin execution failed", err)
                return Result.failure(err)
            }

        val rawLines = rawOutput.lineSequence().count { it.isNotBlank() }
        val installedMeta = appsInspector.inspectAll()
        val parsed = parser.parse(rawOutput) { pkg ->
            installedMeta[pkg]?.label ?: appsInspector.resolveLabel(pkg)
        }

        AppLogger.i(
            TAG,
            "Shizuku dumpsys parsed: rawBytes=${rawOutput.length}, rawLines=$rawLines, parsedApps=${parsed.apps.size}, screenOnMs=${parsed.screenOnMs}"
        )

        if (parsed.apps.isEmpty()) {
            val preview = rawOutput.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(5)
                .joinToString(" | ")
            AppLogger.w(TAG, "0 apps parsed from batterystats --checkin! Sample lines: $preview")
            return Result.failure(IllegalStateException("Empty parsed dumpsys batterystats --checkin ($rawLines lines)"))
        }

        val enrichedApps = parsed.apps.map { sample ->
            val meta = installedMeta[sample.packageName]
            if (meta != null) {
                sample.copy(
                    appLabel = meta.label,
                    category = meta.category,
                    versionCode = meta.versionCode,
                    versionName = meta.versionName,
                    lastUpdateTime = meta.lastUpdateTime
                )
            } else {
                sample
            }
        }

        val deviceSample = hardwareSampler.sample(designCapacityMah)
        return Result.success(
            ProviderSnapshot(
                capturedAtMillis = deviceSample.timestampMillis,
                source = DataSource.SHIZUKU,
                fallbackReason = null,
                deviceSample = deviceSample,
                appSamples = enrichedApps,
                systemScreenOnMs = parsed.screenOnMs,
                systemScreenOffMs = parsed.screenOffMs,
                systemScreenOnMah = parsed.screenOnMah,
                systemScreenOffMah = (parsed.totalDischargedMah - parsed.screenOnMah).coerceAtLeast(0.0)
            )
        )
    }

    companion object {
        private const val TAG = "ShizukuProvider"
    }
}
