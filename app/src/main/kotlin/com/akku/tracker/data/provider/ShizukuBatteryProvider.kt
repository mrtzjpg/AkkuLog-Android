package com.akku.tracker.data.provider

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
        val rawOutput = shizukuBridge.runCommand("dumpsys", "batterystats", "--checkin")
            .getOrElse { return Result.failure(it) }

        val installedMeta = appsInspector.inspectAll()
        val parsed = parser.parse(rawOutput) { pkg ->
            installedMeta[pkg]?.label ?: appsInspector.resolveLabel(pkg)
        }

        if (parsed.apps.isEmpty()) {
            return Result.failure(IllegalStateException("Empty dumpsys batterystats --checkin output"))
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
}
