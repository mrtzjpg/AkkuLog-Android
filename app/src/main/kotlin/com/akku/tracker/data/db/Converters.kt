package com.akku.tracker.data.db

import androidx.room.TypeConverter
import com.akku.tracker.domain.model.AppUsageColorGroup
import com.akku.tracker.domain.model.ChargerType
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.DeviceEventType
import com.akku.tracker.domain.model.NetworkType

class Converters {

    @TypeConverter
    fun fromDataSource(value: DataSource): String = value.name

    @TypeConverter
    fun toDataSource(value: String): DataSource =
        runCatching { DataSource.valueOf(value) }.getOrDefault(DataSource.STANDARD_API)

    @TypeConverter
    fun fromNetworkType(value: NetworkType): String = value.name

    @TypeConverter
    fun toNetworkType(value: String): NetworkType =
        runCatching { NetworkType.valueOf(value) }.getOrDefault(NetworkType.UNKNOWN)

    @TypeConverter
    fun fromChargerType(value: ChargerType): String = value.name

    @TypeConverter
    fun toChargerType(value: String): ChargerType =
        runCatching { ChargerType.valueOf(value) }.getOrDefault(ChargerType.UNKNOWN)

    @TypeConverter
    fun fromColorGroup(value: AppUsageColorGroup): String = value.name

    @TypeConverter
    fun toColorGroup(value: String): AppUsageColorGroup =
        runCatching { AppUsageColorGroup.valueOf(value) }.getOrDefault(AppUsageColorGroup.OTHER)

    @TypeConverter
    fun fromDeviceEventType(value: DeviceEventType): String = value.name

    @TypeConverter
    fun toDeviceEventType(value: String): DeviceEventType =
        runCatching { DeviceEventType.valueOf(value) }.getOrDefault(DeviceEventType.LEVEL_CHANGED)
}
