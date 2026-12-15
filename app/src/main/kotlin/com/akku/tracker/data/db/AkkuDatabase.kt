package com.akku.tracker.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DailyAppStatEntity::class,
        HourlyDeviceStatEntity::class,
        HourlyAppStatEntity::class,
        TelemetrySampleEntity::class,
        LastSnapshotEntity::class,
        AppVersionHistoryEntity::class,
        ChargingSessionEntity::class,
        BatteryHealthLogEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AkkuDatabase : RoomDatabase() {
    abstract fun dailyAppStatDao(): DailyAppStatDao
    abstract fun hourlyDeviceStatDao(): HourlyDeviceStatDao
    abstract fun hourlyAppStatDao(): HourlyAppStatDao
    abstract fun telemetrySampleDao(): TelemetrySampleDao
    abstract fun lastSnapshotDao(): LastSnapshotDao
    abstract fun appVersionHistoryDao(): AppVersionHistoryDao
    abstract fun chargingSessionDao(): ChargingSessionDao
    abstract fun batteryHealthLogDao(): BatteryHealthLogDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hourly_app_stats` (
                        `timestampHour` INTEGER NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `appLabel` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `mah` REAL NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `isCharging` INTEGER NOT NULL,
                        PRIMARY KEY(`timestampHour`, `packageName`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hourly_app_stats_timestampHour` ON `hourly_app_stats` (`timestampHour`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hourly_app_stats_packageName` ON `hourly_app_stats` (`packageName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hourly_app_stats_category` ON `hourly_app_stats` (`category`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `telemetry_samples` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestampMillis` INTEGER NOT NULL,
                        `currentMa` INTEGER NOT NULL,
                        `voltageMv` INTEGER NOT NULL,
                        `tempCelsius` REAL NOT NULL,
                        `batteryPercent` INTEGER NOT NULL,
                        `isCharging` INTEGER NOT NULL,
                        `isScreenOn` INTEGER NOT NULL,
                        `isDeviceIdleMode` INTEGER NOT NULL,
                        `foregroundPackage` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_telemetry_samples_timestampMillis` ON `telemetry_samples` (`timestampMillis`)")
            }
        }

        fun build(context: Context): AkkuDatabase = Room.databaseBuilder(
            context.applicationContext,
            AkkuDatabase::class.java,
            "akku_tracker.db"
        )
            .addMigrations(MIGRATION_1_2)
            .fallbackToDestructiveMigration(dropAllTables = false)
            .build()
    }
}
