package com.akku.tracker.data.provider

import android.util.Log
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
            Log.w(TAG, "Shizuku capture skipped: state=$availability")
            return Result.failure(IllegalStateException("Shizuku state: $availability"))
        }

        val rawOutput = shizukuBridge.runCommand("dumpsys", "batterystats", "--checkin")
            .getOrElse { err ->
                Log.w(TAG, "dumpsys batterystats --checkin execution failed", err)
                return Result.failure(err)
            }

        val installedMeta = appsInspector.inspectAll()
        val parsed = parser.parse(rawOutput) { pkg ->
            installedMeta[pkg]?.label ?: appsInspector.resolveLabel(pkg)
        }

        if (parsed.apps.isEmpty()) {
            Log.w(TAG, "dumpsys batterystats --checkin returned 0 parsed apps (len=${rawOutput.length})")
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

    companion object {
        private const val TAG = "AkkuShizuku"
    }
}
