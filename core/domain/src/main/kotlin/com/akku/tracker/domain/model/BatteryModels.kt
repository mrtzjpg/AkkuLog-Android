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

enum class CapacitySource {
    MANUAL,
    SHIZUKU_SYSFS,
    SHIZUKU_BATTERYSTATS,
    POWER_PROFILE,
    SYSFS_DIRECT,
    DEFAULT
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

enum class AppUsageColorGroup {
    SYSTEM,
    SOCIAL,
    STREAMING,
    GAMES,
    NAVIGATION,
    PRODUCTIVITY,
    OTHER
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
    BATTERY_PERCENT,
    SCREEN_TIME,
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

enum class BackgroundLiveTrackingMode {
    OFF,
    CHARGING_ONLY,
    ACTIVE
}

enum class LiveChartWindow(val durationMs: Long) {
    MIN_1(60_000L),
    MIN_10(10 * 60_000L),
    HOUR_1(60 * 60_000L),
    HOUR_6(6 * 60 * 60_000L)
}

enum class CurrentFlowDirection {
    CHARGING,
    DISCHARGING
}

@Serializable
data class GapAwarePoint(
    val timestampMillis: Long,
    val value: Float,
    val isGapStart: Boolean = false
)

@Serializable
data class LiveWindowStats(
    val averageValue: Float = 0f,
    val minValue: Float = 0f,
    val maxValue: Float = 0f,
    val sampleCount: Int = 0,
    val hadDozeOrPauseGap: Boolean = false
)

enum class DeviceEventType {
    HIGH_TEMP,
    NORMAL_TEMP,
    BATTERY_FULL,
    BATTERY_LOW,
    LEVEL_CHANGED,
    SCREEN_STATUS,
    CHARGING_STATE
}

@Serializable
data class DeviceEventRecord(
    val id: Long = 0L,
    val timestampMillis: Long,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val eventType: DeviceEventType,
    val detailText: String = ""
)

@Serializable
data class IdleLogEntry(
    val id: Long = 0L,
    val timestampMillis: Long,
    val enteringIdle: Boolean = true,
    val batteryPercent: Int = 0
)

@Serializable
data class OverlaySettings(
    val allInOneEnabled: Boolean = false,
    val showLevel: Boolean = false,
    val showCurrent: Boolean = false,
    val showPower: Boolean = false,
    val showVoltage: Boolean = false,
    val showTemp: Boolean = false,
    val onlyWhileGaming: Boolean = false,
    val portraitXPercent: Int = 90,
    val portraitYPercent: Int = 5,
    val landscapeXPercent: Int = 90,
    val landscapeYPercent: Int = 5,
    val oledPixelShift: Boolean = true,
    val useSystemColor: Boolean = true,
    val customColorArgb: Long = 0xFF3F6900L
) {
    val anyOverlayEnabled: Boolean
        get() = allInOneEnabled || showLevel || showCurrent || showPower || showVoltage || showTemp
}

@Serializable
data class ChargingWearSummary(
    val classicCyclesUsed: Double = 0.0,
    val weightedWearCycles: Double = 0.0,
    val qualityTrendPoints: List<Pair<String, Float>> = emptyList(),
    val qualifyingSessionsCount: Int = 0,
    val totalChargedPercent: Int = 0,
    val totalChargedMah: Double = 0.0,
    val lastFullChargeMillis: Long? = null
)

@Serializable
data class ActivityTimelineSpan(
    val startFraction: Float,
    val endFraction: Float
)

@Serializable
data class DeviceStateTimeline(
    val screenOnSpans: List<ActivityTimelineSpan> = emptyList(),
    val screenOffSpans: List<ActivityTimelineSpan> = emptyList(),
    val deepSleepSpans: List<ActivityTimelineSpan> = emptyList(),
    val awakeOffSpans: List<ActivityTimelineSpan> = emptyList(),
    val chargingSpans: List<ActivityTimelineSpan> = emptyList()
)

enum class ThermalDrainCause {
    APP_LOAD,
    CHARGING_HEAT,
    POSSIBLE_EXTERNAL_HEAT
}

@Serializable
data class DetectedBatteryCapacity(
    val designCapacityMah: Double,
    val source: CapacitySource,
    val hardwareFullCapacityMah: Double? = null,
    val hardwareCycleCount: Double? = null
)

@Serializable
data class CalibrationProgress(
    val completedQualifyingCharges: Int = 0,
    val requiredQualifyingCharges: Int = 3,
    val minChargeDeltaPercent: Int = 20,
    val hasVerifiedHardwareCapacity: Boolean = false,
    val observedUsageDays: Int = 0,
    val requiredUsageDays: Int = 3
) {
    val isHealthCalibrated: Boolean
        get() = hasVerifiedHardwareCapacity || completedQualifyingCharges >= requiredQualifyingCharges

    val remainingChargesNeeded: Int
        get() = (requiredQualifyingCharges - completedQualifyingCharges).coerceAtLeast(0)

    val isWeeklyScoreCalibrated: Boolean
        get() = observedUsageDays >= requiredUsageDays

    val remainingDaysNeeded: Int
        get() = (requiredUsageDays - observedUsageDays).coerceAtLeast(0)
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
    val estimatedDesignCapacityMah: Double,
    val isDeviceIdleMode: Boolean = false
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
    val date: String,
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
    val timestampHour: Long,
    val screenOnMs: Long = 0L,
    val screenOffMs: Long = 0L,
    val screenOnMah: Double = 0.0,
    val screenOffMah: Double = 0.0,
    val avgTempCelsius: Float = 0f,
    val networkType: NetworkType = NetworkType.UNKNOWN,
    val isCharging: Boolean = false
)

@Serializable
data class HourlyAppStat(
    val timestampHour: Long,
    val packageName: String,
    val appLabel: String,
    val category: AppUsageColorGroup,
    val mah: Double,
    val durationMs: Long,
    val isCharging: Boolean
)

@Serializable
data class TelemetrySample(
    val id: Long = 0L,
    val timestampMillis: Long,
    val currentMa: Int,
    val voltageMv: Int,
    val tempCelsius: Float,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isScreenOn: Boolean,
    val isDeviceIdleMode: Boolean,
    val foregroundPackage: String? = null
)

@Serializable
data class CorrelatedEventFinding(
    val timestampMillis: Long,
    val cause: ThermalDrainCause,
    val peakTempCelsius: Float,
    val tempDeltaCelsius: Float,
    val peakDischargeMa: Int,
    val involvedApps: List<String>,
    val isCharging: Boolean
)

@Serializable
data class DayDrainSummary(
    val dateIso: String,
    val dischargedMah: Double,
    val screenOnRatePctPerHour: Double
)

@Serializable
data class InstantBatteryReport(
    val score: Int? = null,
    val calibration: CalibrationProgress = CalibrationProgress(),
    val totalScreenOnMs: Long = 0L,
    val totalScreenOffMs: Long = 0L,
    val totalDischargedMah: Double = 0.0,
    val totalChargedMah: Double = 0.0,
    val fullCycles: Double = 0.0,
    val chargingSessionsCount: Int = 0,
    val avgScreenOnPctPerHour: Double = 0.0,
    val avgScreenOffPctPerHour: Double = 0.0,
    val bestDay: DayDrainSummary? = null,
    val worstDay: DayDrainSummary? = null,
    val hourlyHeatmapMatrix: List<List<Float>> = emptyList(),
    val heatmapDayLabels: List<String> = emptyList(),
    val peakHourOfDay: Int? = null,
    val peakHourSharePercent: Int = 0,
    val findings: List<CorrelatedEventFinding> = emptyList(),
    val topApps: List<DailyAppStat> = emptyList()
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
    val metricType: String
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
    val batteryHealthLogs: List<BatteryHealthRecord>,
    val hourlyAppStats: List<HourlyAppStat> = emptyList(),
    val telemetrySamples: List<TelemetrySample> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}
