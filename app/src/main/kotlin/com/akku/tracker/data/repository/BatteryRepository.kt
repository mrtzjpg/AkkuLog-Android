package com.akku.tracker.data.repository

import androidx.room.withTransaction
import com.akku.tracker.data.db.AkkuDatabase
import com.akku.tracker.data.db.AggregatedAppUsageRow
import com.akku.tracker.data.db.AppVersionHistoryEntity
import com.akku.tracker.data.db.BatteryHealthLogEntity
import com.akku.tracker.data.db.ChargingSessionEntity
import com.akku.tracker.data.db.ContextEnergySplitRow
import com.akku.tracker.data.db.DailyAppStatEntity
import com.akku.tracker.data.db.DailyEnergyPointRow
import com.akku.tracker.data.db.HourlyDeviceStatEntity
import com.akku.tracker.data.db.LastSnapshotEntity
import com.akku.tracker.data.provider.InstalledAppsInspector
import com.akku.tracker.domain.engine.BaselineEngine
import com.akku.tracker.domain.export.ExportSerializer
import com.akku.tracker.domain.model.AnomalyFinding
import com.akku.tracker.domain.model.AppBaseline
import com.akku.tracker.domain.model.AppCategory
import com.akku.tracker.domain.model.AppVersionRecord
import com.akku.tracker.domain.model.BatteryHealthRecord
import com.akku.tracker.domain.model.ChargerType
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.domain.model.DailyAppStat
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.ExportBackupPayload
import com.akku.tracker.domain.model.HourlyDeviceStat
import com.akku.tracker.domain.model.LastAppSnapshot
import com.akku.tracker.domain.model.NetworkType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class BatteryRepository(
    private val database: AkkuDatabase,
    private val appsInspector: InstalledAppsInspector,
    private val baselineEngine: BaselineEngine = BaselineEngine(),
    private val exportSerializer: ExportSerializer = ExportSerializer()
) {

    private val dailyDao = database.dailyAppStatDao()
    private val hourlyDao = database.hourlyDeviceStatDao()
    private val snapshotDao = database.lastSnapshotDao()
    private val versionDao = database.appVersionHistoryDao()
    private val chargingDao = database.chargingSessionDao()
    private val healthDao = database.batteryHealthLogDao()

    fun observeAggregatedApps(startDate: String, endDate: String): Flow<List<AggregatedAppUsageRow>> =
        dailyDao.observeAggregatedUsage(startDate, endDate)

    fun observeDailySeries(startDate: String, endDate: String): Flow<List<DailyEnergyPointRow>> =
        dailyDao.observeDailyEnergySeries(startDate, endDate)

    fun observeAppHistory(packageName: String): Flow<List<DailyAppStat>> =
        dailyDao.observeAppHistory(packageName).map { list -> list.map { it.toDomain() } }

    fun observeAppVersions(packageName: String): Flow<List<AppVersionRecord>> =
        versionDao.observeForPackage(packageName).map { list -> list.map { it.toDomain() } }

    fun observeHourlyDeviceStats(daysBack: Int = 30): Flow<List<HourlyDeviceStat>> {
        val since = System.currentTimeMillis() - daysBack * 86_400_000L
        return hourlyDao.observeSince(since).map { list -> list.map { it.toDomain() } }
    }

    fun observeChargingSessions(): Flow<List<ChargingSession>> =
        chargingDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeBatteryHealthLogs(): Flow<List<BatteryHealthRecord>> =
        healthDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeLifetimeContextSplit(): Flow<ContextEnergySplitRow> =
        dailyDao.observeLifetimeContextSplit()

    suspend fun getPreviousSnapshotsMap(): Map<String, LastAppSnapshot> =
        snapshotDao.getAll().associate { it.packageName to it.toDomain() }

    suspend fun getRecentHourlyStats(hoursBack: Int = 48): List<HourlyDeviceStat> {
        val since = System.currentTimeMillis() - hoursBack * 3_600_000L
        return hourlyDao.getSince(since).map { it.toDomain() }
    }

    suspend fun getLatestHealthLog(): BatteryHealthRecord? =
        healthDao.getLatest()?.toDomain()

    suspend fun persistSnapshotDelta(
        dailyDeltas: List<DailyAppStat>,
        updatedSnapshots: List<LastAppSnapshot>,
        hourlyDelta: HourlyDeviceStat,
        versionRecords: List<AppVersionRecord>,
        uninstalledPackages: Set<String>
    ) {
        database.withTransaction {
            if (updatedSnapshots.isNotEmpty()) {
                snapshotDao.upsertAll(updatedSnapshots.map { it.toEntity() })
            }

            if (dailyDeltas.isNotEmpty()) {
                val merged = dailyDeltas.map { delta ->
                    val existing = dailyDao.getForDay(delta.date, delta.packageName)
                    if (existing == null) {
                        delta.toEntity()
                    } else {
                        existing.copy(
                            appLabelCache = delta.appLabelCache,
                            isUninstalled = false,
                            foregroundTimeMs = existing.foregroundTimeMs + delta.foregroundTimeMs,
                            backgroundTimeMs = existing.backgroundTimeMs + delta.backgroundTimeMs,
                            foregroundMah = existing.foregroundMah + delta.foregroundMah,
                            backgroundMah = existing.backgroundMah + delta.backgroundMah,
                            chargingFgMah = existing.chargingFgMah + delta.chargingFgMah,
                            chargingBgMah = existing.chargingBgMah + delta.chargingBgMah,
                            wakelockTimeMs = existing.wakelockTimeMs + delta.wakelockTimeMs,
                            wifiTimeMs = existing.wifiTimeMs + delta.wifiTimeMs,
                            mobileTimeMs = existing.mobileTimeMs + delta.mobileTimeMs,
                            dataSource = delta.dataSource
                        )
                    }
                }
                dailyDao.upsertAll(merged)
            }

            for (pkg in uninstalledPackages) {
                dailyDao.updateUninstalledFlag(pkg, true)
            }

            val existingHour = hourlyDao.getByHour(hourlyDelta.timestampHour)
            val mergedHour = if (existingHour == null) {
                hourlyDelta.toEntity()
            } else {
                existingHour.copy(
                    screenOnMs = existingHour.screenOnMs + hourlyDelta.screenOnMs,
                    screenOffMs = existingHour.screenOffMs + hourlyDelta.screenOffMs,
                    screenOnMah = existingHour.screenOnMah + hourlyDelta.screenOnMah,
                    screenOffMah = existingHour.screenOffMah + hourlyDelta.screenOffMah,
                    avgTempCelsius = (existingHour.avgTempCelsius + hourlyDelta.avgTempCelsius) / 2f,
                    networkType = hourlyDelta.networkType,
                    isCharging = hourlyDelta.isCharging
                )
            }
            hourlyDao.upsert(mergedHour)

            if (versionRecords.isNotEmpty()) {
                versionDao.insertAllIgnore(versionRecords.map { it.toEntity() })
            }
        }
    }

    suspend fun getActiveChargingSession(): ChargingSession? =
        chargingDao.getActiveSession()?.toDomain()

    suspend fun startOrUpdateChargingSession(
        timestampMillis: Long,
        batteryLevel: Int,
        temperatureCelsius: Float,
        chargerType: ChargerType,
        designCapacityMah: Double
    ) {
        val active = chargingDao.getActiveSession()
        if (active == null) {
            chargingDao.insert(
                ChargingSessionEntity(
                    startTime = timestampMillis,
                    endTime = timestampMillis,
                    startLevel = batteryLevel,
                    endLevel = batteryLevel,
                    chargedMah = 0.0,
                    estimatedFullCapacityMah = designCapacityMah,
                    maxTempCelsius = temperatureCelsius,
                    chargerType = chargerType,
                    isCompleted = false
                )
            )
        } else {
            val deltaLevel = (batteryLevel - active.startLevel).coerceAtLeast(0)
            val chargedMah = designCapacityMah * (deltaLevel / 100.0)
            chargingDao.update(
                active.copy(
                    endTime = timestampMillis,
                    endLevel = maxOf(active.endLevel, batteryLevel),
                    chargedMah = chargedMah,
                    maxTempCelsius = maxOf(active.maxTempCelsius, temperatureCelsius)
                )
            )
        }
    }

    suspend fun completeChargingSession(
        timestampMillis: Long,
        endLevel: Int,
        temperatureCelsius: Float,
        designCapacityMah: Double,
        measuredChargeMah: Double? = null
    ) {
        val active = chargingDao.getActiveSession() ?: return
        val deltaLevel = (endLevel - active.startLevel).coerceAtLeast(1)
        val chargedMah = measuredChargeMah ?: (designCapacityMah * (deltaLevel / 100.0))
        val estimatedFull = if (deltaLevel >= 20 && measuredChargeMah != null && measuredChargeMah > 200.0) {
            (measuredChargeMah / (deltaLevel / 100.0)).coerceIn(designCapacityMah * 0.55, designCapacityMah * 1.08)
        } else {
            designCapacityMah
        }

        database.withTransaction {
            chargingDao.update(
                active.copy(
                    endTime = timestampMillis,
                    endLevel = endLevel,
                    chargedMah = chargedMah,
                    estimatedFullCapacityMah = estimatedFull,
                    maxTempCelsius = maxOf(active.maxTempCelsius, temperatureCelsius),
                    isCompleted = true
                )
            )

            val previousHealth = healthDao.getLatest()
            val addedCycles = deltaLevel / 100.0
            healthDao.insert(
                BatteryHealthLogEntity(
                    recordedAt = timestampMillis,
                    estimatedFullCapacityMah = estimatedFull,
                    designCapacityMah = designCapacityMah,
                    cycleCount = (previousHealth?.cycleCount ?: 0.0) + addedCycles,
                    maxTempCelsius = maxOf(active.maxTempCelsius, temperatureCelsius)
                )
            )
        }
    }

    suspend fun computeBaselinesAndAnomalies(
        thresholdPercent: Int
    ): Pair<Map<String, AppBaseline>, List<AnomalyFinding>> = withContext(Dispatchers.Default) {
        val today = LocalDate.now()
        val since30 = today.minusDays(30).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val todayStr = today.format(DateTimeFormatter.ISO_LOCAL_DATE)

        val stats30 = dailyDao.getSinceDate(since30).map { it.toDomain() }
        val installedMeta = appsInspector.inspectAll()
        val versionsByPkg = versionDao.getAll().map { it.toDomain() }.groupBy { it.packageName }

        val byPkg = stats30.groupBy { it.packageName }
        val baselines = HashMap<String, AppBaseline>(byPkg.size)
        for ((pkg, history) in byPkg) {
            val category = installedMeta[pkg]?.category ?: AppCategory.UNDEFINED
            baselines[pkg] = baselineEngine.computeBaseline(pkg, category, history)
        }

        val todayStats = stats30.filter { it.date == todayStr }
        val anomalies = baselineEngine.detectAnomalies(
            recentStats = todayStats,
            baselinesByPackage = baselines,
            versionsByPackage = versionsByPkg,
            thresholdPercent = thresholdPercent
        )
        baselines to anomalies
    }

    suspend fun exportDailyCsv(): String = withContext(Dispatchers.IO) {
        exportSerializer.toDailyStatsCsv(dailyDao.getAll().map { it.toDomain() })
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val payload = ExportBackupPayload(
            exportedAtMillis = System.currentTimeMillis(),
            dailyAppStats = dailyDao.getAll().map { it.toDomain() },
            hourlyDeviceStats = hourlyDao.getAll().map { it.toDomain() },
            appVersions = versionDao.getAll().map { it.toDomain() },
            chargingSessions = chargingDao.getAll().map { it.toDomain() },
            batteryHealthLogs = healthDao.getAll().map { it.toDomain() }
        )
        exportSerializer.toBackupJson(payload)
    }

    suspend fun restoreBackupJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        val parsed = exportSerializer.parseBackupJson(rawJson)
        val payload = parsed.getOrElse { return@withContext Result.failure(it) }

        database.withTransaction {
            dailyDao.deleteAll()
            hourlyDao.deleteAll()
            versionDao.deleteAll()
            chargingDao.deleteAll()
            healthDao.deleteAll()
            snapshotDao.deleteAll()

            dailyDao.upsertAll(payload.dailyAppStats.map { it.toEntity() })
            hourlyDao.upsertAll(payload.hourlyDeviceStats.map { it.toEntity() })
            versionDao.insertAllIgnore(payload.appVersions.map { it.toEntity() })
            chargingDao.insertAll(payload.chargingSessions.map { it.toEntity() })
            healthDao.insertAll(payload.batteryHealthLogs.map { it.toEntity() })
        }

        Result.success(payload.dailyAppStats.size)
    }


    suspend fun resetAllTrackingData() = withContext(Dispatchers.IO) {
        database.withTransaction {
            dailyDao.deleteAll()
            hourlyDao.deleteAll()
            snapshotDao.deleteAll()
            versionDao.deleteAll()
            chargingDao.deleteAll()
            healthDao.deleteAll()
        }
    }

    suspend fun seedDemoHistoryIfEmpty(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!force && dailyDao.getAll().isNotEmpty()) return@withContext

        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        val demoApps = listOf(
            Triple("com.google.android.youtube", "YouTube", 280.0),
            Triple("com.whatsapp", "WhatsApp", 115.0),
            Triple("com.android.chrome", "Chrome", 160.0),
            Triple("com.google.android.apps.maps", "Maps", 210.0),
            Triple("com.spotify.music", "Spotify", 95.0),
            Triple("com.legacy.removed", "Old Benchmark", 65.0)
        )

        val dailyEntities = mutableListOf<DailyAppStatEntity>()
        for (offset in 0..13) {
            val date = today.minusDays(offset.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
            demoApps.forEachIndexed { idx, (pkg, label, baseRate) ->
                val isTodaySpike = offset == 0 && pkg == "com.whatsapp"
                val fgMin = (20 + (idx * 9) + (offset % 4) * 7).toLong()
                val fgMs = fgMin * 60_000L
                val bgMs = (15L + idx * 5L) * 60_000L
                val fgMah = (fgMs / 3_600_000.0) * baseRate * if (isTodaySpike) 1.8 else 1.0
                val bgMah = (bgMs / 3_600_000.0) * 45.0 * if (isTodaySpike) 2.1 else 1.0
                dailyEntities += DailyAppStatEntity(
                    date = date,
                    packageName = pkg,
                    appLabelCache = label,
                    isUninstalled = pkg == "com.legacy.removed",
                    foregroundTimeMs = fgMs,
                    backgroundTimeMs = bgMs,
                    foregroundMah = fgMah,
                    backgroundMah = bgMah,
                    chargingFgMah = fgMah * 0.12,
                    chargingBgMah = bgMah * 0.15,
                    wakelockTimeMs = bgMs / 4,
                    wifiTimeMs = (fgMs * 0.72).toLong(),
                    mobileTimeMs = (fgMs * 0.28).toLong(),
                    dataSource = if (offset % 3 == 0) DataSource.STANDARD_API else DataSource.SHIZUKU
                )
            }
        }

        val hourlyEntities = (1..24).map { hoursAgo ->
            val ts = ((now - hoursAgo * 3_600_000L) / 3_600_000L) * 3_600_000L
            HourlyDeviceStatEntity(
                timestampHour = ts,
                screenOnMs = 1_200_000L,
                screenOffMs = 2_400_000L,
                screenOnMah = 155.0,
                screenOffMah = 26.0,
                avgTempCelsius = 29.5f + (hoursAgo % 5) * 0.8f,
                networkType = if (hoursAgo % 4 == 0) NetworkType.MOBILE else NetworkType.WIFI,
                isCharging = hoursAgo in 6..7
            )
        }

        val sessions = listOf(
            ChargingSessionEntity(
                startTime = now - 7 * 3_600_000L,
                endTime = now - 5 * 3_600_000L,
                startLevel = 18,
                endLevel = 88,
                chargedMah = 3380.0,
                estimatedFullCapacityMah = 4830.0,
                maxTempCelsius = 36.4f,
                chargerType = ChargerType.AC,
                isCompleted = true
            ),
            ChargingSessionEntity(
                startTime = now - 31 * 3_600_000L,
                endTime = now - 29 * 3_600_000L,
                startLevel = 24,
                endLevel = 100,
                chargedMah = 3670.0,
                estimatedFullCapacityMah = 4835.0,
                maxTempCelsius = 37.8f,
                chargerType = ChargerType.WIRELESS,
                isCompleted = true
            )
        )

        val versions = listOf(
            AppVersionHistoryEntity(
                packageName = "com.whatsapp",
                versionCode = 241802L,
                versionName = "2.26.24.8",
                detectedAt = now - 36 * 3_600_000L,
                lastUpdateTime = now - 40 * 3_600_000L
            ),
            AppVersionHistoryEntity(
                packageName = "com.google.android.youtube",
                versionCode = 194501L,
                versionName = "19.45.36",
                detectedAt = now - 5 * 86_400_000L,
                lastUpdateTime = now - 5 * 86_400_000L
            )
        )

        val healthLogs = listOf(
            BatteryHealthLogEntity(
                recordedAt = now - 5 * 3_600_000L,
                estimatedFullCapacityMah = 4830.0,
                designCapacityMah = 5000.0,
                cycleCount = 148.4,
                maxTempCelsius = 37.8f
            )
        )

        database.withTransaction {
            if (force) {
                dailyDao.deleteAll()
                hourlyDao.deleteAll()
                versionDao.deleteAll()
                chargingDao.deleteAll()
                healthDao.deleteAll()
                snapshotDao.deleteAll()
            }
            dailyDao.upsertAll(dailyEntities)
            hourlyDao.upsertAll(hourlyEntities)
            chargingDao.insertAll(sessions)
            versionDao.insertAllIgnore(versions)
            healthDao.insertAll(healthLogs)
        }
    }

    companion object {
        fun formatIsoDate(epochMillis: Long): String =
            Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(DateTimeFormatter.ISO_LOCAL_DATE)
    }
}

private fun DailyAppStatEntity.toDomain() = DailyAppStat(
    date, packageName, appLabelCache, isUninstalled, foregroundTimeMs, backgroundTimeMs,
    foregroundMah, backgroundMah, chargingFgMah, chargingBgMah, wakelockTimeMs, wifiTimeMs, mobileTimeMs, dataSource
)

private fun DailyAppStat.toEntity() = DailyAppStatEntity(
    date, packageName, appLabelCache, isUninstalled, foregroundTimeMs, backgroundTimeMs,
    foregroundMah, backgroundMah, chargingFgMah, chargingBgMah, wakelockTimeMs, wifiTimeMs, mobileTimeMs, dataSource
)

private fun LastSnapshotEntity.toDomain() = LastAppSnapshot(
    packageName, rawFgMah, rawBgMah, rawFgMs, rawBgMs, rawWakelockMs, rawWifiMs, rawMobileMs, capturedAt, sourceType
)

private fun LastAppSnapshot.toEntity() = LastSnapshotEntity(
    packageName, rawFgMah, rawBgMah, rawFgMs, rawBgMs, rawWakelockMs, rawWifiMs, rawMobileMs, capturedAt, sourceType
)

private fun HourlyDeviceStatEntity.toDomain() = HourlyDeviceStat(
    timestampHour, screenOnMs, screenOffMs, screenOnMah, screenOffMah, avgTempCelsius, networkType, isCharging
)

private fun HourlyDeviceStat.toEntity() = HourlyDeviceStatEntity(
    timestampHour, screenOnMs, screenOffMs, screenOnMah, screenOffMah, avgTempCelsius, networkType, isCharging
)

private fun AppVersionHistoryEntity.toDomain() = AppVersionRecord(
    packageName, versionCode, versionName, detectedAt, lastUpdateTime
)

private fun AppVersionRecord.toEntity() = AppVersionHistoryEntity(
    packageName = packageName,
    versionCode = versionCode,
    versionName = versionName,
    detectedAt = detectedAt,
    lastUpdateTime = lastUpdateTime
)

private fun ChargingSessionEntity.toDomain() = ChargingSession(
    id, startTime, endTime, startLevel, endLevel, chargedMah, estimatedFullCapacityMah, maxTempCelsius, chargerType, isCompleted
)

private fun ChargingSession.toEntity() = ChargingSessionEntity(
    id, startTime, endTime, startLevel, endLevel, chargedMah, estimatedFullCapacityMah, maxTempCelsius, chargerType, isCompleted
)

private fun BatteryHealthLogEntity.toDomain() = BatteryHealthRecord(
    recordedAt, estimatedFullCapacityMah, designCapacityMah, cycleCount, maxTempCelsius
)

private fun BatteryHealthRecord.toEntity() = BatteryHealthLogEntity(
    recordedAt = recordedAt,
    estimatedFullCapacityMah = estimatedFullCapacityMah,
    designCapacityMah = designCapacityMah,
    cycleCount = cycleCount,
    maxTempCelsius = maxTempCelsius
)
