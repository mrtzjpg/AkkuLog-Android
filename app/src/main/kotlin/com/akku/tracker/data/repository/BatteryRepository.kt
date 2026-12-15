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
import com.akku.tracker.data.db.DeviceEventEntity
import com.akku.tracker.data.db.IdleLogEntity
import com.akku.tracker.data.db.HourlyAppStatEntity
import com.akku.tracker.data.db.HourlyDeviceStatEntity
import com.akku.tracker.data.db.LastSnapshotEntity
import com.akku.tracker.data.db.TelemetrySampleEntity
import com.akku.tracker.data.provider.InstalledAppsInspector
import com.akku.tracker.domain.engine.BaselineEngine
import com.akku.tracker.domain.export.ExportSerializer
import com.akku.tracker.domain.model.AnomalyFinding
import com.akku.tracker.domain.model.AppBaseline
import com.akku.tracker.domain.model.AppCategory
import com.akku.tracker.domain.model.AppUsageColorGroup
import com.akku.tracker.domain.model.AppVersionRecord
import com.akku.tracker.domain.model.BatteryHealthRecord
import com.akku.tracker.domain.model.ChargerType
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.domain.model.DailyAppStat
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.DeviceEventRecord
import com.akku.tracker.domain.model.DeviceEventType
import com.akku.tracker.domain.model.IdleLogEntry
import com.akku.tracker.domain.model.ExportBackupPayload
import com.akku.tracker.domain.model.HourlyAppStat
import com.akku.tracker.domain.model.HourlyDeviceStat
import com.akku.tracker.domain.model.LastAppSnapshot
import com.akku.tracker.domain.model.NetworkType
import com.akku.tracker.domain.model.TelemetrySample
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
    private val hourlyAppDao = database.hourlyAppStatDao()
    private val telemetryDao = database.telemetrySampleDao()
    private val snapshotDao = database.lastSnapshotDao()
    private val versionDao = database.appVersionHistoryDao()
    private val chargingDao = database.chargingSessionDao()
    private val healthDao = database.batteryHealthLogDao()
    private val deviceEventDao = database.deviceEventDao()
    private val idleLogDao = database.idleLogDao()

    fun observeAggregatedApps(startDate: String, endDate: String): Flow<List<AggregatedAppUsageRow>> =
        dailyDao.observeAggregatedUsage(startDate, endDate)

    fun observeDailySeries(startDate: String, endDate: String): Flow<List<DailyEnergyPointRow>> =
        dailyDao.observeDailyEnergySeries(startDate, endDate)

    fun observeDailyStatsSince(daysBack: Int = 14): Flow<List<DailyAppStat>> {
        val since = LocalDate.now().minusDays(daysBack.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
        return dailyDao.observeSinceDate(since).map { list -> list.map { it.toDomain() } }
    }

    fun observeAppHistory(packageName: String): Flow<List<DailyAppStat>> =
        dailyDao.observeAppHistory(packageName).map { list -> list.map { it.toDomain() } }

    fun observeAppVersions(packageName: String): Flow<List<AppVersionRecord>> =
        versionDao.observeForPackage(packageName).map { list -> list.map { it.toDomain() } }

    fun observeHourlyDeviceStats(daysBack: Int = 30): Flow<List<HourlyDeviceStat>> {
        val since = System.currentTimeMillis() - daysBack * 86_400_000L
        return hourlyDao.observeSince(since).map { list -> list.map { it.toDomain() } }
    }

    fun observeHourlyAppStatsBetween(startMillis: Long, endMillis: Long): Flow<List<HourlyAppStat>> =
        hourlyAppDao.observeBetween(startMillis, endMillis).map { list -> list.map { it.toDomain() } }

    fun observeHourlyAppStatsSince(hoursBack: Int = 168): Flow<List<HourlyAppStat>> {
        val since = System.currentTimeMillis() - hoursBack * 3_600_000L
        return hourlyAppDao.observeSince(since).map { list -> list.map { it.toDomain() } }
    }

    fun observeTelemetrySamplesSince(hoursBack: Int = 24): Flow<List<TelemetrySample>> {
        val since = System.currentTimeMillis() - hoursBack * 3_600_000L
        return telemetryDao.observeSince(since).map { list -> list.map { it.toDomain() } }
    }

    fun observeDeviceEvents(limit: Int = 400): Flow<List<DeviceEventRecord>> =
        deviceEventDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    fun observeIdleLogs(limit: Int = 300): Flow<List<IdleLogEntry>> =
        idleLogDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    suspend fun recordDeviceEvent(
        batteryPercent: Int,
        isCharging: Boolean,
        eventType: DeviceEventType,
        detailText: String = "",
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        deviceEventDao.insert(
            DeviceEventEntity(
                timestampMillis = timestampMillis,
                batteryPercent = batteryPercent.coerceIn(0, 100),
                isCharging = isCharging,
                eventType = eventType,
                detailText = detailText
            )
        )
        deviceEventDao.pruneOlderThan(timestampMillis - 14L * 86_400_000L)
    }

    suspend fun recordIdleLog(
        enteringIdle: Boolean,
        batteryPercent: Int,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        idleLogDao.insert(
            IdleLogEntity(
                timestampMillis = timestampMillis,
                enteringIdle = enteringIdle,
                batteryPercent = batteryPercent.coerceIn(0, 100)
            )
        )
        idleLogDao.pruneOlderThan(timestampMillis - 14L * 86_400_000L)
    }

    suspend fun clearDeviceEvents() = withContext(Dispatchers.IO) {
        deviceEventDao.deleteAll()
    }

    suspend fun clearIdleLogs() = withContext(Dispatchers.IO) {
        idleLogDao.deleteAll()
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

    suspend fun getLatestTelemetrySample(): TelemetrySample? =
        telemetryDao.getLatest()?.toDomain()

    suspend fun recordTelemetrySample(sample: TelemetrySample) {
        telemetryDao.insert(sample.toEntity())
        telemetryDao.pruneOlderThan(sample.timestampMillis - 7L * 86_400_000L)
    }

    suspend fun recordTelemetrySamplesBatch(samples: List<TelemetrySample>) {
        if (samples.isEmpty()) return
        database.withTransaction {
            telemetryDao.insertAll(samples.map { it.toEntity() })
            val latestTs = samples.maxOf { it.timestampMillis }
            telemetryDao.pruneOlderThan(latestTs - 7L * 86_400_000L)
        }
    }

    suspend fun recordHardwareHealthIfChanged(
        timestampMillis: Long,
        hardwareFullCapacityMah: Double,
        designCapacityMah: Double,
        cycleCount: Double,
        tempCelsius: Float
    ) {
        val latest = healthDao.getLatest()
        val shouldInsert = latest == null ||
            kotlin.math.abs(latest.estimatedFullCapacityMah - hardwareFullCapacityMah) >= 15.0 ||
            kotlin.math.abs(latest.designCapacityMah - designCapacityMah) >= 15.0 ||
            kotlin.math.abs(latest.cycleCount - cycleCount) >= 0.5
        if (shouldInsert) {
            healthDao.insert(
                BatteryHealthLogEntity(
                    recordedAt = timestampMillis,
                    estimatedFullCapacityMah = hardwareFullCapacityMah,
                    designCapacityMah = designCapacityMah,
                    cycleCount = cycleCount,
                    maxTempCelsius = tempCelsius
                )
            )
        }
    }

    suspend fun persistSnapshotDelta(
        dailyDeltas: List<DailyAppStat>,
        hourlyAppDeltas: List<HourlyAppStat>,
        updatedSnapshots: List<LastAppSnapshot>,
        hourlyDelta: HourlyDeviceStat,
        telemetrySample: TelemetrySample,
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

            if (hourlyAppDeltas.isNotEmpty()) {
                val mergedHourlyApps = hourlyAppDeltas.map { delta ->
                    val existing = hourlyAppDao.getForHour(delta.timestampHour, delta.packageName)
                    if (existing == null) {
                        delta.toEntity()
                    } else {
                        existing.copy(
                            appLabel = delta.appLabel,
                            category = delta.category,
                            mah = existing.mah + delta.mah,
                            durationMs = existing.durationMs + delta.durationMs,
                            isCharging = existing.isCharging || delta.isCharging
                        )
                    }
                }
                hourlyAppDao.upsertAll(mergedHourlyApps)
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

            telemetryDao.insert(telemetrySample.toEntity())
            telemetryDao.pruneOlderThan(telemetrySample.timestampMillis - 7L * 86_400_000L)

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
            batteryHealthLogs = healthDao.getAll().map { it.toDomain() },
            hourlyAppStats = hourlyAppDao.getAll().map { it.toDomain() },
            telemetrySamples = telemetryDao.getAll().map { it.toDomain() }
        )
        exportSerializer.toBackupJson(payload)
    }

    suspend fun restoreBackupJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        val parsed = exportSerializer.parseBackupJson(rawJson)
        val payload = parsed.getOrElse { return@withContext Result.failure(it) }

        database.withTransaction {
            dailyDao.deleteAll()
            hourlyDao.deleteAll()
            hourlyAppDao.deleteAll()
            telemetryDao.deleteAll()
            versionDao.deleteAll()
            chargingDao.deleteAll()
            healthDao.deleteAll()
            snapshotDao.deleteAll()

            dailyDao.upsertAll(payload.dailyAppStats.map { it.toEntity() })
            hourlyDao.upsertAll(payload.hourlyDeviceStats.map { it.toEntity() })
            hourlyAppDao.upsertAll(payload.hourlyAppStats.map { it.toEntity() })
            telemetryDao.insertAll(payload.telemetrySamples.map { it.toEntity() })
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
            hourlyAppDao.deleteAll()
            telemetryDao.deleteAll()
            snapshotDao.deleteAll()
            versionDao.deleteAll()
            chargingDao.deleteAll()
            healthDao.deleteAll()
            deviceEventDao.deleteAll()
            idleLogDao.deleteAll()
        }
    }

    suspend fun seedDemoHistoryIfEmpty(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!force && dailyDao.getAll().isNotEmpty()) return@withContext

        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        val demoApps = listOf(
            DemoAppSpec("com.google.android.youtube", "YouTube", 280.0, AppUsageColorGroup.STREAMING),
            DemoAppSpec("com.whatsapp", "WhatsApp", 115.0, AppUsageColorGroup.SOCIAL),
            DemoAppSpec("com.android.chrome", "Chrome", 160.0, AppUsageColorGroup.PRODUCTIVITY),
            DemoAppSpec("com.google.android.apps.maps", "Maps", 210.0, AppUsageColorGroup.NAVIGATION),
            DemoAppSpec("com.spotify.music", "Spotify", 95.0, AppUsageColorGroup.STREAMING),
            DemoAppSpec("com.legacy.removed", "Old Benchmark", 65.0, AppUsageColorGroup.GAMES)
        )

        val dailyEntities = mutableListOf<DailyAppStatEntity>()
        for (offset in 0..13) {
            val date = today.minusDays(offset.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
            demoApps.forEachIndexed { idx, app ->
                val isTodaySpike = offset == 0 && app.pkg == "com.whatsapp"
                val fgMin = (20 + (idx * 9) + (offset % 4) * 7).toLong()
                val fgMs = fgMin * 60_000L
                val bgMs = (15L + idx * 5L) * 60_000L
                val fgMah = (fgMs / 3_600_000.0) * app.baseRate * if (isTodaySpike) 1.8 else 1.0
                val bgMah = (bgMs / 3_600_000.0) * 45.0 * if (isTodaySpike) 2.1 else 1.0
                dailyEntities += DailyAppStatEntity(
                    date = date,
                    packageName = app.pkg,
                    appLabelCache = app.label,
                    isUninstalled = app.pkg == "com.legacy.removed",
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

        val hourlyEntities = (1..96).map { hoursAgo ->
            val ts = ((now - hoursAgo * 3_600_000L) / 3_600_000L) * 3_600_000L
            HourlyDeviceStatEntity(
                timestampHour = ts,
                screenOnMs = 1_200_000L + (hoursAgo % 3) * 300_000L,
                screenOffMs = 2_100_000L,
                screenOnMah = 135.0 + (hoursAgo % 5) * 28.0,
                screenOffMah = 22.0,
                avgTempCelsius = 29.5f + (hoursAgo % 6) * 1.1f,
                networkType = if (hoursAgo % 4 == 0) NetworkType.MOBILE else NetworkType.WIFI,
                isCharging = hoursAgo % 24 in 6..7
            )
        }

        val hourlyAppEntities = mutableListOf<HourlyAppStatEntity>()
        for (hoursAgo in 1..24) {
            val ts = ((now - hoursAgo * 3_600_000L) / 3_600_000L) * 3_600_000L
            demoApps.take(4).forEachIndexed { idx, app ->
                if ((hoursAgo + idx) % 2 == 0) {
                    hourlyAppEntities += HourlyAppStatEntity(
                        timestampHour = ts,
                        packageName = app.pkg,
                        appLabel = app.label,
                        category = app.group,
                        mah = 18.0 + (idx * 14.0) + (hoursAgo % 4) * 9.0,
                        durationMs = (8L + idx * 5L) * 60_000L,
                        isCharging = hoursAgo in 6..7
                    )
                }
            }
        }

        val telemetryEntities = (1..36).map { step ->
            val ts = now - (36 - step) * 5 * 60_000L
            val isSpike = step == 24 || step == 30
            val isChargingStep = step in 1..6
            TelemetrySampleEntity(
                timestampMillis = ts,
                currentMa = when {
                    isChargingStep -> 2400
                    isSpike -> -1320
                    else -> -(240 + (step % 5) * 65)
                },
                voltageMv = if (isChargingStep) 4220 else 3910,
                tempCelsius = when {
                    isChargingStep -> 36.2f
                    isSpike -> 35.8f
                    else -> 29.5f + (step % 4) * 0.5f
                },
                batteryPercent = (60 + (step % 25)).coerceIn(10, 100),
                isCharging = isChargingStep,
                isScreenOn = !isChargingStep && step % 3 != 0,
                isDeviceIdleMode = false,
                foregroundPackage = if (isSpike) "com.google.android.youtube" else "com.whatsapp"
            )
        }

        val sessions = listOf(
            ChargingSessionEntity(startTime = now - 7 * 3_600_000L, endTime = now - 5 * 3_600_000L, startLevel = 18, endLevel = 88, chargedMah = 3380.0, estimatedFullCapacityMah = 4830.0, maxTempCelsius = 36.4f, chargerType = ChargerType.AC, isCompleted = true),
            ChargingSessionEntity(startTime = now - 31 * 3_600_000L, endTime = now - 29 * 3_600_000L, startLevel = 24, endLevel = 100, chargedMah = 3670.0, estimatedFullCapacityMah = 4835.0, maxTempCelsius = 37.8f, chargerType = ChargerType.WIRELESS, isCompleted = true),
            ChargingSessionEntity(startTime = now - 55 * 3_600_000L, endTime = now - 53 * 3_600_000L, startLevel = 20, endLevel = 92, chargedMah = 3480.0, estimatedFullCapacityMah = 4833.0, maxTempCelsius = 35.9f, chargerType = ChargerType.AC, isCompleted = true)
        )

        val versions = listOf(
            AppVersionHistoryEntity(packageName = "com.whatsapp", versionCode = 241802L, versionName = "2.26.24.8", detectedAt = now - 36 * 3_600_000L, lastUpdateTime = now - 40 * 3_600_000L),
            AppVersionHistoryEntity(packageName = "com.google.android.youtube", versionCode = 194501L, versionName = "19.45.36", detectedAt = now - 5 * 86_400_000L, lastUpdateTime = now - 5 * 86_400_000L)
        )

        val healthLogs = listOf(
            BatteryHealthLogEntity(recordedAt = now - 5 * 3_600_000L, estimatedFullCapacityMah = 4830.0, designCapacityMah = 5000.0, cycleCount = 148.4, maxTempCelsius = 37.8f)
        )

        database.withTransaction {
            if (force) {
                dailyDao.deleteAll()
                hourlyDao.deleteAll()
                hourlyAppDao.deleteAll()
                telemetryDao.deleteAll()
                versionDao.deleteAll()
                chargingDao.deleteAll()
                healthDao.deleteAll()
                snapshotDao.deleteAll()
            }
            dailyDao.upsertAll(dailyEntities)
            hourlyDao.upsertAll(hourlyEntities)
            hourlyAppDao.upsertAll(hourlyAppEntities)
            telemetryDao.insertAll(telemetryEntities)
            chargingDao.insertAll(sessions)
            versionDao.insertAllIgnore(versions)
            healthDao.insertAll(healthLogs)
            deviceEventDao.insertAll(
                listOf(
                    DeviceEventEntity(timestampMillis = now - 2 * 60_000L, batteryPercent = 61, isCharging = false, eventType = DeviceEventType.SCREEN_STATUS, detailText = "SCREEN_ON"),
                    DeviceEventEntity(timestampMillis = now - 5 * 60_000L, batteryPercent = 61, isCharging = false, eventType = DeviceEventType.SCREEN_STATUS, detailText = "SCREEN_OFF"),
                    DeviceEventEntity(timestampMillis = now - 6 * 60_000L, batteryPercent = 61, isCharging = false, eventType = DeviceEventType.LEVEL_CHANGED, detailText = "62% -> 61%"),
                    DeviceEventEntity(timestampMillis = now - 11 * 60_000L, batteryPercent = 62, isCharging = false, eventType = DeviceEventType.SCREEN_STATUS, detailText = "SCREEN_ON"),
                    DeviceEventEntity(timestampMillis = now - 15 * 60_000L, batteryPercent = 62, isCharging = false, eventType = DeviceEventType.NORMAL_TEMP, detailText = "30.4 °C")
                )
            )
            idleLogDao.insertAll(
                listOf(
                    IdleLogEntity(timestampMillis = now - 8 * 60_000L, enteringIdle = true, batteryPercent = 61),
                    IdleLogEntity(timestampMillis = now - 19 * 60_000L, enteringIdle = true, batteryPercent = 62),
                    IdleLogEntity(timestampMillis = now - 34 * 60_000L, enteringIdle = true, batteryPercent = 63)
                )
            )
        }
    }

    private data class DemoAppSpec(
        val pkg: String,
        val label: String,
        val baseRate: Double,
        val group: AppUsageColorGroup
    )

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

private fun HourlyAppStatEntity.toDomain() = HourlyAppStat(
    timestampHour, packageName, appLabel, category, mah, durationMs, isCharging
)

private fun HourlyAppStat.toEntity() = HourlyAppStatEntity(
    timestampHour, packageName, appLabel, category, mah, durationMs, isCharging
)

private fun TelemetrySampleEntity.toDomain() = TelemetrySample(
    id, timestampMillis, currentMa, voltageMv, tempCelsius, batteryPercent, isCharging, isScreenOn, isDeviceIdleMode, foregroundPackage
)

private fun TelemetrySample.toEntity() = TelemetrySampleEntity(
    id = id, timestampMillis = timestampMillis, currentMa = currentMa, voltageMv = voltageMv,
    tempCelsius = tempCelsius, batteryPercent = batteryPercent, isCharging = isCharging,
    isScreenOn = isScreenOn, isDeviceIdleMode = isDeviceIdleMode, foregroundPackage = foregroundPackage
)

private fun AppVersionHistoryEntity.toDomain() = AppVersionRecord(
    packageName, versionCode, versionName, detectedAt, lastUpdateTime
)

private fun AppVersionRecord.toEntity() = AppVersionHistoryEntity(
    packageName = packageName, versionCode = versionCode, versionName = versionName,
    detectedAt = detectedAt, lastUpdateTime = lastUpdateTime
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
    recordedAt = recordedAt, estimatedFullCapacityMah = estimatedFullCapacityMah,
    designCapacityMah = designCapacityMah, cycleCount = cycleCount, maxTempCelsius = maxTempCelsius
)


private fun DeviceEventEntity.toDomain() = DeviceEventRecord(
    id = id,
    timestampMillis = timestampMillis,
    batteryPercent = batteryPercent,
    isCharging = isCharging,
    eventType = eventType,
    detailText = detailText
)

private fun IdleLogEntity.toDomain() = IdleLogEntry(
    id = id,
    timestampMillis = timestampMillis,
    enteringIdle = enteringIdle,
    batteryPercent = batteryPercent
)
