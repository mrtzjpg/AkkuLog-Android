package com.akku.tracker.domain.model

import kotlinx.serialization.Serializable

enum class DataSource {
    SHIZUKU,
    STANDARD_API
}

enum class ProviderMode {
    AUTO,
    SHIZUKU,
    STANDARD_API
}

enum class AppCategory {
    GAME,
    AUDIO,
    VIDEO,
    IMAGE,
    SOCIAL,
    NEWS,
    MAPS,
    PRODUCTIVITY,
    ACCESSIBILITY,
    UNDEFINED
}

enum class EtaMode {
    LIVE_TREND,
    DAILY_MIX,
    PURE_STANDBY
}

enum class TimeRange {
    TODAY,
    DAYS_7,
    DAYS_30,
    ALL_TIME,
    CUSTOM
}

enum class UsageFilter {
    ALL,
    FOREGROUND,
    BACKGROUND,
    WIFI,
    MOBILE
}

enum class PowerContextFilter {
    ON_BATTERY,
    ON_CHARGER,
    ALL
}

enum class AppSortBy {
    MAH,
    TIME,
    BACKGROUND_SHARE,
    MAH_PER_HOUR
}

enum class ChargerType {
    AC,
    USB,
    WIRELESS,
    DOCK,
    UNKNOWN
}

enum class NetworkType {
    WIFI,
    MOBILE,
    OFFLINE,
    UNKNOWN
}

@Serializable
data class AppUsageSample(
    val packageName: String,
    val appLabel: String,
    val rawFgMah: Double,
    val rawBgMah: Double,
    val rawFgMs: Long,
    val rawBgMs: Long,
    val rawWakelockMs: Long,
    val rawWifiMs: Long,
    val rawMobileMs: Long,
    val dataSource: DataSource,
    val category: AppCategory = AppCategory.UNDEFINED,
    val versionCode: Long = 0L,
    val versionName: String = "",
    val lastUpdateTime: Long = 0L
)

@Serializable
data class DevicePowerSample(
    val timestampMillis: Long,
    val batteryLevelPercent: Int,
    val isCharging: Boolean,
    val chargerType: ChargerType,
    val currentMicroAmps: Int,
    val chargeCounterMicroAh: Long,
    val voltageMilliVolts: Int,
    val temperatureCelsius: Float,
    val isScreenOn: Boolean,
    val networkType: NetworkType,
    val estimatedDesignCapacityMah: Double
)

@Serializable
data class ProviderSnapshot(
    val capturedAtMillis: Long,
    val source: DataSource,
    val fallbackReason: String? = null,
    val deviceSample: DevicePowerSample,
    val appSamples: List<AppUsageSample>,
    val systemScreenOnMs: Long? = null,
    val systemScreenOffMs: Long? = null,
    val systemScreenOnMah: Double? = null,
    val systemScreenOffMah: Double? = null
)

@Serializable
data class LastAppSnapshot(
    val packageName: String,
    val rawFgMah: Double,
    val rawBgMah: Double,
    val rawFgMs: Long,
    val rawBgMs: Long,
    val rawWakelockMs: Long,
    val rawWifiMs: Long,
    val rawMobileMs: Long,
    val capturedAt: Long,
    val sourceType: DataSource
)

@Serializable
data class DailyAppStat(
    val date: String, // ISO-8601 yyyy-MM-dd
    val packageName: String,
    val appLabelCache: String,
    val isUninstalled: Boolean = false,
    val foregroundTimeMs: Long = 0L,
    val backgroundTimeMs: Long = 0L,
    val foregroundMah: Double = 0.0,
    val backgroundMah: Double = 0.0,
    val chargingFgMah: Double = 0.0,
    val chargingBgMah: Double = 0.0,
    val wakelockTimeMs: Long = 0L,
    val wifiTimeMs: Long = 0L,
    val mobileTimeMs: Long = 0L,
    val dataSource: DataSource = DataSource.STANDARD_API
) {
    val onBatteryMah: Double get() = foregroundMah + backgroundMah
    val onChargerMah: Double get() = chargingFgMah + chargingBgMah
    val totalTimeMs: Long get() = foregroundTimeMs + backgroundTimeMs
}

@Serializable
data class HourlyDeviceStat(
    val timestampHour: Long, // Epoch millis aligned to start of hour
    val screenOnMs: Long = 0L,
    val screenOffMs: Long = 0L,
    val screenOnMah: Double = 0.0,
    val screenOffMah: Double = 0.0,
    val avgTempCelsius: Float = 0f,
    val networkType: NetworkType = NetworkType.UNKNOWN,
    val isCharging: Boolean = false
)

@Serializable
data class AppVersionRecord(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val detectedAt: Long,
    val lastUpdateTime: Long
)

@Serializable
data class ChargingSession(
    val id: Long = 0L,
    val startTime: Long,
    val endTime: Long,
    val startLevel: Int,
    val endLevel: Int,
    val chargedMah: Double,
    val estimatedFullCapacityMah: Double,
    val maxTempCelsius: Float,
    val chargerType: ChargerType,
    val isCompleted: Boolean = true
)

@Serializable
data class BatteryHealthRecord(
    val recordedAt: Long,
    val estimatedFullCapacityMah: Double,
    val designCapacityMah: Double,
    val cycleCount: Double,
    val maxTempCelsius: Float
)

@Serializable
data class AppBaseline(
    val packageName: String,
    val medianFgMahPerHourOverall: Double,
    val medianFgMahPerHourWifi: Double,
    val medianFgMahPerHourMobile: Double,
    val medianBgMahPerDay: Double,
    val activeDayCount: Int,
    val isCategoryFallback: Boolean,
    val categoryBenchmarkFgMahPerHour: Double,
    val categoryBenchmarkBgMahPerDay: Double
)

@Serializable
data class AnomalyFinding(
    val packageName: String,
    val appLabel: String,
    val percentIncrease: Int,
    val currentValueMah: Double,
    val baselineValueMah: Double,
    val correlatedVersionName: String? = null,
    val correlatedUpdateTime: Long? = null,
    val metricType: String // "FOREGROUND_RATE" or "BACKGROUND_DAILY"
)

@Serializable
data class EtaEstimate(
    val mode: EtaMode,
    val remainingMinutes: Long,
    val estimatedEmptyAtMillis: Long,
    val drainRateMahPerHour: Double,
    val confidenceLow: Boolean = false
)

@Serializable
data class ChargingEta(
    val minutesTo80: Long?,
    val target80AtMillis: Long?,
    val minutesTo100: Long?,
    val target100AtMillis: Long?,
    val chargeRatePercentPerHour: Double,
    val powerWatts: Double,
    val currentMa: Int,
    val temperatureCelsius: Float
)

@Serializable
data class EtaSnapshotCache(
    val updatedAtMillis: Long,
    val batteryLevelPercent: Int,
    val isCharging: Boolean,
    val activeMode: EtaMode,
    val dischargingEtas: List<EtaEstimate> = emptyList(),
    val chargingEta: ChargingEta? = null
) {
    fun currentDischargingEta(): EtaEstimate? =
        dischargingEtas.firstOrNull { it.mode == activeMode } ?: dischargingEtas.firstOrNull()
}

@Serializable
data class PowerProfile(
    val id: String,
    val name: String,
    val description: String,
    val brightnessLimitPercent: Int? = null,
    val preferWifiOrRestrictData: Boolean = false,
    val targetPackages: List<String> = emptyList()
)

@Serializable
data class ActionCapability(
    val actionId: String,
    val labelKey: String,
    val supported: Boolean,
    val reason: String
)

@Serializable
data class ExportBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long,
    val dailyAppStats: List<DailyAppStat>,
    val hourlyDeviceStats: List<HourlyDeviceStat>,
    val appVersions: List<AppVersionRecord>,
    val chargingSessions: List<ChargingSession>,
    val batteryHealthLogs: List<BatteryHealthRecord>
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
