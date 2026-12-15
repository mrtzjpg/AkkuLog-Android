package com.akku.tracker.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class AggregatedAppUsageRow(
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
    val latestSource: String
)

data class DailyEnergyPointRow(
    val date: String,
    val onBatteryMah: Double,
    val onChargerMah: Double,
    val foregroundTimeMs: Long,
    val backgroundTimeMs: Long
)

data class ContextEnergySplitRow(
    val onBatteryMah: Double,
    val onChargerMah: Double
)

@Dao
interface DailyAppStatDao {

    @Query(
        """
        SELECT
            packageName,
            MAX(appLabelCache) AS appLabelCache,
            MAX(isUninstalled) AS isUninstalled,
            SUM(foregroundTimeMs) AS foregroundTimeMs,
            SUM(backgroundTimeMs) AS backgroundTimeMs,
            SUM(foregroundMah) AS foregroundMah,
            SUM(backgroundMah) AS backgroundMah,
            SUM(chargingFgMah) AS chargingFgMah,
            SUM(chargingBgMah) AS chargingBgMah,
            SUM(wakelockTimeMs) AS wakelockTimeMs,
            SUM(wifiTimeMs) AS wifiTimeMs,
            SUM(mobileTimeMs) AS mobileTimeMs,
            MAX(dataSource) AS latestSource
        FROM daily_app_stats
        WHERE date BETWEEN :startDate AND :endDate
        GROUP BY packageName
        """
    )
    fun observeAggregatedUsage(startDate: String, endDate: String): Flow<List<AggregatedAppUsageRow>>

    @Query(
        """
        SELECT
            date,
            SUM(foregroundMah + backgroundMah) AS onBatteryMah,
            SUM(chargingFgMah + chargingBgMah) AS onChargerMah,
            SUM(foregroundTimeMs) AS foregroundTimeMs,
            SUM(backgroundTimeMs) AS backgroundTimeMs
        FROM daily_app_stats
        WHERE date BETWEEN :startDate AND :endDate
        GROUP BY date
        ORDER BY date ASC
        """
    )
    fun observeDailyEnergySeries(startDate: String, endDate: String): Flow<List<DailyEnergyPointRow>>

    @Query("SELECT * FROM daily_app_stats WHERE packageName = :packageName ORDER BY date ASC")
    fun observeAppHistory(packageName: String): Flow<List<DailyAppStatEntity>>

    @Query("SELECT * FROM daily_app_stats WHERE date >= :sinceDate")
    fun observeSinceDate(sinceDate: String): Flow<List<DailyAppStatEntity>>

    @Query("SELECT * FROM daily_app_stats WHERE date >= :sinceDate")
    suspend fun getSinceDate(sinceDate: String): List<DailyAppStatEntity>

    @Query("SELECT * FROM daily_app_stats WHERE date = :date AND packageName = :packageName LIMIT 1")
    suspend fun getForDay(date: String, packageName: String): DailyAppStatEntity?

    @Query("SELECT * FROM daily_app_stats ORDER BY date ASC, packageName ASC")
    suspend fun getAll(): List<DailyAppStatEntity>

    @Query(
        """
        SELECT
            COALESCE(SUM(foregroundMah + backgroundMah), 0.0) AS onBatteryMah,
            COALESCE(SUM(chargingFgMah + chargingBgMah), 0.0) AS onChargerMah
        FROM daily_app_stats
        """
    )
    fun observeLifetimeContextSplit(): Flow<ContextEnergySplitRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DailyAppStatEntity>)

    @Query("UPDATE daily_app_stats SET isUninstalled = :isUninstalled WHERE packageName = :packageName")
    suspend fun updateUninstalledFlag(packageName: String, isUninstalled: Boolean)

    @Query("DELETE FROM daily_app_stats")
    suspend fun deleteAll()
}

@Dao
interface HourlyDeviceStatDao {
    @Query("SELECT * FROM hourly_device_stats WHERE timestampHour >= :sinceMillis ORDER BY timestampHour ASC")
    fun observeSince(sinceMillis: Long): Flow<List<HourlyDeviceStatEntity>>

    @Query("SELECT * FROM hourly_device_stats WHERE timestampHour >= :sinceMillis ORDER BY timestampHour ASC")
    suspend fun getSince(sinceMillis: Long): List<HourlyDeviceStatEntity>

    @Query("SELECT * FROM hourly_device_stats WHERE timestampHour = :timestampHour LIMIT 1")
    suspend fun getByHour(timestampHour: Long): HourlyDeviceStatEntity?

    @Query("SELECT * FROM hourly_device_stats ORDER BY timestampHour ASC")
    suspend fun getAll(): List<HourlyDeviceStatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: HourlyDeviceStatEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<HourlyDeviceStatEntity>)

    @Query("DELETE FROM hourly_device_stats")
    suspend fun deleteAll()
}

@Dao
interface HourlyAppStatDao {
    @Query("SELECT * FROM hourly_app_stats WHERE timestampHour BETWEEN :startMillis AND :endMillis ORDER BY timestampHour ASC")
    fun observeBetween(startMillis: Long, endMillis: Long): Flow<List<HourlyAppStatEntity>>

    @Query("SELECT * FROM hourly_app_stats WHERE timestampHour >= :sinceMillis ORDER BY timestampHour ASC")
    fun observeSince(sinceMillis: Long): Flow<List<HourlyAppStatEntity>>

    @Query("SELECT * FROM hourly_app_stats WHERE timestampHour = :timestampHour AND packageName = :packageName LIMIT 1")
    suspend fun getForHour(timestampHour: Long, packageName: String): HourlyAppStatEntity?

    @Query("SELECT * FROM hourly_app_stats ORDER BY timestampHour ASC, packageName ASC")
    suspend fun getAll(): List<HourlyAppStatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<HourlyAppStatEntity>)

    @Query("DELETE FROM hourly_app_stats")
    suspend fun deleteAll()
}

@Dao
interface TelemetrySampleDao {
    @Query("SELECT * FROM telemetry_samples WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC")
    fun observeSince(sinceMillis: Long): Flow<List<TelemetrySampleEntity>>

    @Query("SELECT * FROM telemetry_samples ORDER BY timestampMillis DESC LIMIT 1")
    suspend fun getLatest(): TelemetrySampleEntity?

    @Query("SELECT * FROM telemetry_samples WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC")
    suspend fun getSince(sinceMillis: Long): List<TelemetrySampleEntity>

    @Query("SELECT * FROM telemetry_samples ORDER BY timestampMillis ASC")
    suspend fun getAll(): List<TelemetrySampleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: TelemetrySampleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<TelemetrySampleEntity>)

    @Query("DELETE FROM telemetry_samples WHERE timestampMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)

    @Query("DELETE FROM telemetry_samples")
    suspend fun deleteAll()
}

@Dao
interface LastSnapshotDao {
    @Query("SELECT * FROM last_snapshot")
    suspend fun getAll(): List<LastSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LastSnapshotEntity>)

    @Query("DELETE FROM last_snapshot")
    suspend fun deleteAll()
}

@Dao
interface AppVersionHistoryDao {
    @Query("SELECT * FROM app_version_history WHERE packageName = :packageName ORDER BY lastUpdateTime DESC")
    fun observeForPackage(packageName: String): Flow<List<AppVersionHistoryEntity>>

    @Query("SELECT * FROM app_version_history ORDER BY lastUpdateTime DESC")
    suspend fun getAll(): List<AppVersionHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(item: AppVersionHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<AppVersionHistoryEntity>)

    @Query("DELETE FROM app_version_history")
    suspend fun deleteAll()
}

@Dao
interface ChargingSessionDao {
    @Query("SELECT * FROM charging_sessions ORDER BY startTime DESC")
    fun observeAll(): Flow<List<ChargingSessionEntity>>

    @Query("SELECT * FROM charging_sessions WHERE isCompleted = 0 ORDER BY startTime DESC LIMIT 1")
    suspend fun getActiveSession(): ChargingSessionEntity?

    @Query("SELECT * FROM charging_sessions ORDER BY startTime DESC")
    suspend fun getAll(): List<ChargingSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: ChargingSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<ChargingSessionEntity>)

    @Update
    suspend fun update(session: ChargingSessionEntity)

    @Query("DELETE FROM charging_sessions")
    suspend fun deleteAll()
}

@Dao
interface BatteryHealthLogDao {
    @Query("SELECT * FROM battery_health_log ORDER BY recordedAt DESC")
    fun observeAll(): Flow<List<BatteryHealthLogEntity>>

    @Query("SELECT * FROM battery_health_log ORDER BY recordedAt DESC LIMIT 1")
    suspend fun getLatest(): BatteryHealthLogEntity?

    @Query("SELECT * FROM battery_health_log ORDER BY recordedAt DESC")
    suspend fun getAll(): List<BatteryHealthLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: BatteryHealthLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<BatteryHealthLogEntity>)

    @Query("DELETE FROM battery_health_log")
    suspend fun deleteAll()
}


@Dao
interface DeviceEventDao {
    @Query("SELECT * FROM device_events ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int = 400): Flow<List<DeviceEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: DeviceEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<DeviceEventEntity>)

    @Query("DELETE FROM device_events WHERE timestampMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)

    @Query("DELETE FROM device_events")
    suspend fun deleteAll()
}

@Dao
interface IdleLogDao {
    @Query("SELECT * FROM idle_log ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int = 300): Flow<List<IdleLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: IdleLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<IdleLogEntity>)

    @Query("DELETE FROM idle_log WHERE timestampMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)

    @Query("DELETE FROM idle_log")
    suspend fun deleteAll()
}
