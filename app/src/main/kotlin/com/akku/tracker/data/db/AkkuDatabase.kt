package com.akku.tracker.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        DailyAppStatEntity::class,
        HourlyDeviceStatEntity::class,
        LastSnapshotEntity::class,
        AppVersionHistoryEntity::class,
        ChargingSessionEntity::class,
        BatteryHealthLogEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AkkuDatabase : RoomDatabase() {
    abstract fun dailyAppStatDao(): DailyAppStatDao
    abstract fun hourlyDeviceStatDao(): HourlyDeviceStatDao
    abstract fun lastSnapshotDao(): LastSnapshotDao
    abstract fun appVersionHistoryDao(): AppVersionHistoryDao
    abstract fun chargingSessionDao(): ChargingSessionDao
    abstract fun batteryHealthLogDao(): BatteryHealthLogDao

    companion object {
        fun build(context: Context): AkkuDatabase = Room.databaseBuilder(
            context.applicationContext,
            AkkuDatabase::class.java,
            "akku_tracker.db"
        ).build()
    }
}
