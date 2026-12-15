package com.akku.tracker.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.akku.tracker.domain.model.AppUsageColorGroup
import com.akku.tracker.domain.model.ChargerType
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.DeviceEventType
import com.akku.tracker.domain.model.NetworkType

@Entity(
    tableName = "daily_app_stats",
    primaryKeys = ["date", "packageName"],
    indices = [Index(value = ["date"]), Index(value = ["packageName"])]
)
data class DailyAppStatEntity(
    val date: String,
    val packageName: String,
    val appLabelCache: String,
    val isUninstalled: Boolean,
    val foregroundTimeMs: Long,
    val backgroundTimeMs: Long,
    val foregroundMah: Double,
    val backgroundMah: Double,
    val chargingFgMah: Double,
    val chargingBgMah: Double,
    val wakelockTimeMs: Long,
    val wifiTimeMs: Long,
    val mobileTimeMs: Long,
    val dataSource: DataSource
)

@Entity(
    tableName = "hourly_device_stats",
    indices = [Index(value = ["isCharging"])]
)
data class HourlyDeviceStatEntity(
    @PrimaryKey val timestampHour: Long,
    val screenOnMs: Long,
    val screenOffMs: Long,
    val screenOnMah: Double,
    val screenOffMah: Double,
    val avgTempCelsius: Float,
    val networkType: NetworkType,
    val isCharging: Boolean
)

@Entity(
    tableName = "hourly_app_stats",
    primaryKeys = ["timestampHour", "packageName"],
    indices = [
        Index(value = ["timestampHour"]),
        Index(value = ["packageName"]),
        Index(value = ["category"])
    ]
)
data class HourlyAppStatEntity(
    val timestampHour: Long,
    val packageName: String,
    val appLabel: String,
    val category: AppUsageColorGroup,
    val mah: Double,
    val durationMs: Long,
    val isCharging: Boolean
)

@Entity(
    tableName = "telemetry_samples",
    indices = [Index(value = ["timestampMillis"])]
)
data class TelemetrySampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long,
    val currentMa: Int,
    val voltageMv: Int,
    val tempCelsius: Float,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isScreenOn: Boolean,
    val isDeviceIdleMode: Boolean,
    val foregroundPackage: String?
)

@Entity(tableName = "last_snapshot")
data class LastSnapshotEntity(
    @PrimaryKey val packageName: String,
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

@Entity(
    tableName = "app_version_history",
    indices = [
        Index(value = ["packageName", "versionCode", "lastUpdateTime"], unique = true),
        Index(value = ["packageName", "detectedAt"])
    ]
)
data class AppVersionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val detectedAt: Long,
    val lastUpdateTime: Long
)

@Entity(
    tableName = "charging_sessions",
    indices = [Index(value = ["startTime"])]
)
data class ChargingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startTime: Long,
    val endTime: Long,
    val startLevel: Int,
    val endLevel: Int,
    val chargedMah: Double,
    val estimatedFullCapacityMah: Double,
    val maxTempCelsius: Float,
    val chargerType: ChargerType,
    val isCompleted: Boolean
)

@Entity(
    tableName = "battery_health_log",
    indices = [Index(value = ["recordedAt"])]
)
data class BatteryHealthLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val recordedAt: Long,
    val estimatedFullCapacityMah: Double,
    val designCapacityMah: Double,
    val cycleCount: Double,
    val maxTempCelsius: Float
)


@Entity(
    tableName = "device_events",
    indices = [
        Index(value = ["timestampMillis"]),
        Index(value = ["eventType"])
    ]
)
data class DeviceEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val eventType: DeviceEventType,
    val detailText: String
)

@Entity(
    tableName = "idle_log",
    indices = [Index(value = ["timestampMillis"])]
)
data class IdleLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long,
    val enteringIdle: Boolean,
    val batteryPercent: Int
)
