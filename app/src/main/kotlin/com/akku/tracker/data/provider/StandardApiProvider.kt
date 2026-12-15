package com.akku.tracker.data.provider

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.domain.model.AppCategory
import com.akku.tracker.domain.model.AppUsageSample
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.NetworkType
import com.akku.tracker.domain.model.ProviderSnapshot
import java.util.Calendar
import kotlin.math.abs

/**
 * Fallback provider using standard Android APIs (UsageStatsManager + BatteryManager).
 * Keeps cumulative daily rawFgMah monotonic even while plugged in so DeltaEngine does not
 * falsely detect a counter reset; DeltaEngine separates on-battery vs. on-charger via isCharging.
 */
class StandardApiProvider(
    private val context: Context,
    private val hardwareSampler: DeviceHardwareSampler,
    private val appsInspector: InstalledAppsInspector
) {

    fun hasUsageAccessPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun capture(
        designCapacityMah: Double,
        fallbackReason: String? = null
    ): ProviderSnapshot {
        val now = System.currentTimeMillis()
        val deviceSample = hardwareSampler.sample(designCapacityMah)
        val installedMeta = appsInspector.inspectAll()
        val hasPerm = hasUsageAccessPermission()

        val usageSamples = if (hasPerm) {
            queryTodayUsageSamples(now, deviceSample, installedMeta)
        } else {
            AppLogger.w(TAG, "PACKAGE_USAGE_STATS not granted -> StandardApiProvider returned 0 app samples")
            emptyList()
        }

        val effectiveFallback = when {
            !hasPerm && fallbackReason == null -> "USAGE_ACCESS_REQUIRED"
            !hasPerm -> "$fallbackReason · USAGE_ACCESS_REQUIRED"
            else -> fallbackReason
        }

        AppLogger.i(
            TAG,
            "StandardApi capture: usageAccess=$hasPerm, apps=${usageSamples.size}, isCharging=${deviceSample.isCharging}, fallback=$effectiveFallback"
        )

        return ProviderSnapshot(
            capturedAtMillis = now,
            source = DataSource.STANDARD_API,
            fallbackReason = effectiveFallback,
            deviceSample = deviceSample,
            appSamples = usageSamples
        )
    }

    private fun queryTodayUsageSamples(
        nowMillis: Long,
        deviceSample: com.akku.tracker.domain.model.DevicePowerSample,
        installedMeta: Map<String, InstalledAppMeta>
    ): List<AppUsageSample> {
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()

        val startOfDay = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val stats = usageStatsManager.queryAndAggregateUsageStats(startOfDay, nowMillis)
        if (stats.isEmpty()) {
            AppLogger.w(TAG, "UsageStatsManager.queryAndAggregateUsageStats returned 0 entries for today")
            return emptyList()
        }

        // Use a stable nominal current when charging so cumulative rawFgMah stays monotonic
        // and DeltaEngine routes any incremental energy cleanly to chargingFgMah without fake resets.
        val currentMa = if (deviceSample.isCharging) {
            NOMINAL_CHARGING_ACTIVE_MA
        } else {
            (abs(deviceSample.currentMicroAmps) / 1000.0).coerceIn(140.0, 1800.0)
        }

        val samples = mutableListOf<AppUsageSample>()
        for ((pkg, usage) in stats) {
            val fgMs = usage.totalTimeInForeground.coerceAtLeast(0L)
            if (fgMs <= 0L) continue

            val meta = installedMeta[pkg]
            val category = meta?.category ?: AppCategory.UNDEFINED
            val categoryFactor = categoryPowerWeight(category)
            val estimatedFgMah = (fgMs / 3_600_000.0) * (currentMa * 0.45 + categoryFactor * 165.0)

            val isWifi = deviceSample.networkType == NetworkType.WIFI
            val isMobile = deviceSample.networkType == NetworkType.MOBILE

            samples.add(
                AppUsageSample(
                    packageName = pkg,
                    appLabel = meta?.label ?: pkg,
                    rawFgMah = estimatedFgMah,
                    rawBgMah = 0.0,
                    rawFgMs = fgMs,
                    rawBgMs = 0L,
                    rawWakelockMs = 0L,
                    rawWifiMs = if (isWifi) fgMs else 0L,
                    rawMobileMs = if (isMobile) fgMs else 0L,
                    dataSource = DataSource.STANDARD_API,
                    category = category,
                    versionCode = meta?.versionCode ?: 0L,
                    versionName = meta?.versionName.orEmpty(),
                    lastUpdateTime = meta?.lastUpdateTime ?: 0L
                )
            )
        }
        return samples.sortedByDescending { it.rawFgMs }
    }

    private fun categoryPowerWeight(category: AppCategory): Double = when (category) {
        AppCategory.GAME -> 1.65
        AppCategory.VIDEO, AppCategory.MAPS -> 1.25
        AppCategory.IMAGE, AppCategory.SOCIAL -> 1.05
        AppCategory.AUDIO -> 0.70
        else -> 0.90
    }

    companion object {
        private const val TAG = "StandardProvider"
        private const val NOMINAL_CHARGING_ACTIVE_MA = 320.0
    }
}
