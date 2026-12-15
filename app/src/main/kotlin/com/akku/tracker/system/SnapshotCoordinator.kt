package com.akku.tracker.system

import android.content.Context
import android.content.Intent
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.data.prefs.PreferencesRepository
import com.akku.tracker.data.provider.BatteryCapacityDetector
import com.akku.tracker.data.provider.BatteryDataProvider
import com.akku.tracker.data.provider.DeviceHardwareSampler
import com.akku.tracker.data.provider.InstalledAppsInspector
import com.akku.tracker.data.provider.StandardApiProvider
import com.akku.tracker.data.repository.BatteryRepository
import com.akku.tracker.domain.engine.DeltaEngine
import com.akku.tracker.domain.engine.EtaEngine
import com.akku.tracker.domain.engine.TelemetryCadenceDecision
import com.akku.tracker.domain.engine.TelemetryCadenceInput
import com.akku.tracker.domain.engine.TelemetryCadencePolicy
import com.akku.tracker.domain.model.AppCategory
import com.akku.tracker.domain.model.AppVersionRecord
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.HourlyAppStat
import com.akku.tracker.domain.model.HourlyDeviceStat
import com.akku.tracker.domain.model.TelemetrySample
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SnapshotRunSummary(
    val source: DataSource,
    val capturedApps: Int,
    val writtenDeltas: Int,
    val resetCount: Int,
    val versionsSynced: Int,
    val fallbackReason: String?
)

class SnapshotCoordinator(
    private val context: Context,
    private val dataProvider: BatteryDataProvider,
    private val hardwareSampler: DeviceHardwareSampler,
    private val capacityDetector: BatteryCapacityDetector,
    private val standardProvider: StandardApiProvider,
    private val appsInspector: InstalledAppsInspector,
    private val repository: BatteryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val chargingNotificationManager: ChargingLiveNotificationManager,
    private val anomalyNotificationManager: AnomalyNotificationManager,
    private val deltaEngine: DeltaEngine = DeltaEngine(),
    private val etaEngine: EtaEngine = EtaEngine(),
    private val cadencePolicy: TelemetryCadencePolicy = TelemetryCadencePolicy()
) {

    private val captureMutex = Mutex()
    @Volatile
    private var lastForegroundOpenTriggerMs: Long = 0L

    suspend fun detectAndPersistCapacity(): Double {
        val prefs = preferencesRepository.preferencesFlow.first()
        val detected = capacityDetector.detect(prefs.manualCapacityOverrideMah)
        preferencesRepository.saveDetectedCapacity(detected)
        if (detected.hardwareFullCapacityMah != null) {
            val sample = hardwareSampler.sample(detected.designCapacityMah)
            repository.recordHardwareHealthIfChanged(
                timestampMillis = sample.timestampMillis,
                hardwareFullCapacityMah = detected.hardwareFullCapacityMah,
                designCapacityMah = detected.designCapacityMah,
                cycleCount = detected.hardwareCycleCount ?: (repository.getLatestHealthLog()?.cycleCount ?: 0.0),
                tempCelsius = sample.temperatureCelsius
            )
        }
        AppLogger.i(TAG, "Capacity detected: ${detected.designCapacityMah} mAh (source=${detected.source}, hwFull=${detected.hardwareFullCapacityMah})")
        return detected.designCapacityMah
    }

    suspend fun runForegroundStartSnapshotIfNeeded() {
        val now = System.currentTimeMillis()
        if (now - lastForegroundOpenTriggerMs < FOREGROUND_DEBOUNCE_MS) return
        val prefs = preferencesRepository.preferencesFlow.first()
        if (prefs.lastSnapshotMillis > 0L && (now - prefs.lastSnapshotMillis) < FOREGROUND_DEBOUNCE_MS) return
        lastForegroundOpenTriggerMs = now
        runSnapshot("app_foreground_open")
    }

    suspend fun runSnapshot(triggerReason: String): Result<Unit> =
        runSnapshotDetailed(triggerReason).map { Unit }

    suspend fun runSnapshotDetailed(triggerReason: String): Result<SnapshotRunSummary> = captureMutex.withLock {
        val prefsBefore = preferencesRepository.preferencesFlow.first()
        val effectiveDesignMah = if (prefsBefore.manualCapacityOverrideMah != null) {
            prefsBefore.effectiveDesignCapacityMah
        } else {
            detectAndPersistCapacity()
        }
        val prefs = preferencesRepository.preferencesFlow.first()
        AppLogger.i(TAG, "Starting snapshot (trigger=$triggerReason, mode=${prefs.providerMode}, cap=$effectiveDesignMah)")

        val snapshotResult = dataProvider.captureSnapshot(prefs.providerMode)
        val snapshot = snapshotResult.getOrElse { err ->
            AppLogger.e(TAG, "Snapshot capture failed (trigger=$triggerReason)", err)
            return Result.failure(err)
        }

        val now = snapshot.capturedAtMillis
        val dateIso = BatteryRepository.formatIsoDate(now)
        val previousMap = repository.getPreviousSnapshotsMap()
        val isInitialRun = previousMap.isEmpty()

        val deltaResult = deltaEngine.computeDeltas(
            dateIso = dateIso,
            capturedAtMillis = now,
            isCharging = snapshot.deviceSample.isCharging,
            samples = snapshot.appSamples,
            previousSnapshots = previousMap,
            seedInitialDelta = false
        )

        val installedMeta = appsInspector.inspectAll()
        val installedPackages = installedMeta.keys
        val uninstalled = previousMap.keys.filter { it !in installedPackages }.toSet()

        val versionMap = LinkedHashMap<String, AppVersionRecord>(installedMeta.size)
        for (meta in installedMeta.values) {
            if (meta.versionCode > 0L) {
                versionMap[meta.packageName] = AppVersionRecord(
                    packageName = meta.packageName,
                    versionCode = meta.versionCode,
                    versionName = meta.versionName,
                    detectedAt = now,
                    lastUpdateTime = meta.lastUpdateTime
                )
            }
        }
        for (sample in snapshot.appSamples) {
            if (sample.versionCode > 0L) {
                versionMap[sample.packageName] = AppVersionRecord(
                    packageName = sample.packageName,
                    versionCode = sample.versionCode,
                    versionName = sample.versionName,
                    detectedAt = now,
                    lastUpdateTime = sample.lastUpdateTime
                )
            }
        }
        val versionRecords = versionMap.values.toList()

        val hourBucket = (now / 3_600_000L) * 3_600_000L
        val sumFgMah = deltaResult.dailyDeltas.sumOf {
            if (snapshot.deviceSample.isCharging) it.chargingFgMah else it.foregroundMah
        }
        val sumBgMah = deltaResult.dailyDeltas.sumOf {
            if (snapshot.deviceSample.isCharging) it.chargingBgMah else it.backgroundMah
        }

        val hourlyAppDeltas = deltaResult.dailyDeltas.mapNotNull { delta ->
            val mah = if (snapshot.deviceSample.isCharging) delta.onChargerMah else delta.onBatteryMah
            val durMs = delta.foregroundTimeMs + delta.backgroundTimeMs
            if (mah <= 0.01 && durMs <= 0L) return@mapNotNull null
            val meta = installedMeta[delta.packageName]
            val colorGroup = meta?.colorGroup ?: appsInspector.resolveColorGroup(
                packageName = delta.packageName,
                category = AppCategory.UNDEFINED,
                isSystemApp = false
            )
            HourlyAppStat(
                timestampHour = hourBucket,
                packageName = delta.packageName,
                appLabel = delta.appLabelCache,
                category = colorGroup,
                mah = mah,
                durationMs = durMs,
                isCharging = snapshot.deviceSample.isCharging
            )
        }

        val elapsedSincePrevMs = if (prefs.lastSnapshotMillis > 0L && now > prefs.lastSnapshotMillis) {
            (now - prefs.lastSnapshotMillis).coerceIn(0L, 3_600_000L)
        } else {
            0L
        }
        val deviceScreenOnDeltaMs = if (snapshot.deviceSample.isScreenOn) elapsedSincePrevMs else 0L
        val deviceScreenOffDeltaMs = if (!snapshot.deviceSample.isScreenOn) elapsedSincePrevMs else 0L

        val hourlyDelta = HourlyDeviceStat(
            timestampHour = hourBucket,
            screenOnMs = deviceScreenOnDeltaMs,
            screenOffMs = deviceScreenOffDeltaMs,
            screenOnMah = sumFgMah,
            screenOffMah = sumBgMah,
            avgTempCelsius = snapshot.deviceSample.temperatureCelsius,
            networkType = snapshot.deviceSample.networkType,
            isCharging = snapshot.deviceSample.isCharging
        )

        val fgPkg = standardProvider.resolveForegroundPackage()
        val telemetrySample = TelemetrySample(
            timestampMillis = now,
            currentMa = DeviceHardwareSampler.normalizeSignedCurrentMa(
                snapshot.deviceSample.currentMicroAmps,
                snapshot.deviceSample.isCharging
            ),
            voltageMv = snapshot.deviceSample.voltageMilliVolts,
            tempCelsius = snapshot.deviceSample.temperatureCelsius,
            batteryPercent = snapshot.deviceSample.batteryLevelPercent,
            isCharging = snapshot.deviceSample.isCharging,
            isScreenOn = snapshot.deviceSample.isScreenOn,
            isDeviceIdleMode = snapshot.deviceSample.isDeviceIdleMode,
            foregroundPackage = fgPkg
        )

        val prevTelemetry = repository.getLatestTelemetrySample()

        repository.persistSnapshotDelta(
            dailyDeltas = deltaResult.dailyDeltas,
            hourlyAppDeltas = hourlyAppDeltas,
            updatedSnapshots = deltaResult.updatedSnapshots,
            hourlyDelta = hourlyDelta,
            telemetrySample = telemetrySample,
            versionRecords = versionRecords,
            uninstalledPackages = uninstalled
        )

        preferencesRepository.recordSnapshotStatus(
            source = snapshot.source,
            timestampMillis = now,
            fallbackReason = snapshot.fallbackReason
        )

        val cadenceDecision = evaluateAndPersistCadence(telemetrySample, prevTelemetry?.tempCelsius)
        TelemetryScheduler.applyDecision(context, cadenceDecision)

        updateChargingSessionIfNeeded(snapshot.deviceSample, effectiveDesignMah)

        val latestHealth = repository.getLatestHealthLog()
        val fullCapacityMah = prefs.hardwareFullCapacityMah
            ?: latestHealth?.estimatedFullCapacityMah
            ?: effectiveDesignMah
        val recentHours = repository.getRecentHourlyStats(hoursBack = 48)
        val etaCache = etaEngine.buildSnapshotCache(
            deviceSample = snapshot.deviceSample,
            estimatedFullCapacityMah = fullCapacityMah,
            recentHourlyStats = recentHours,
            activeMode = prefs.activeEtaMode
        )
        preferencesRepository.updateEtaCache(etaCache)

        if (snapshot.deviceSample.isCharging && prefs.liveChargingNotificationEnabled) {
            etaCache.chargingEta?.let {
                chargingNotificationManager.showOrUpdate(
                    levelPercent = snapshot.deviceSample.batteryLevelPercent,
                    chargingEta = it,
                    force = triggerReason == Intent.ACTION_POWER_CONNECTED
                )
            }
        } else {
            chargingNotificationManager.dismiss()
        }

        if (prefs.anomalyAlertsEnabled && !snapshot.deviceSample.isCharging) {
            val (_, anomalies) = repository.computeBaselinesAndAnomalies(prefs.anomalyThresholdPercent)
            anomalies.firstOrNull()?.let { top ->
                anomalyNotificationManager.notifyIfNeeded(top)
            }
        }

        BatteryEtaTileService.requestRefresh(context)

        val summary = SnapshotRunSummary(
            source = snapshot.source,
            capturedApps = snapshot.appSamples.size,
            writtenDeltas = deltaResult.dailyDeltas.size,
            resetCount = deltaResult.resetDetectedPackages.size,
            versionsSynced = versionRecords.size,
            fallbackReason = snapshot.fallbackReason
        )
        AppLogger.i(TAG, "Snapshot saved: source=${summary.source}, samples=${summary.capturedApps}, deltas=${summary.writtenDeltas}, hourlyApps=${hourlyAppDeltas.size}, initial=$isInitialRun")
        return Result.success(summary)
    }

    suspend fun captureCoupledTelemetrySample(reason: String): TelemetryCadenceDecision {
        val prefs = preferencesRepository.preferencesFlow.first()
        val prev = repository.getLatestTelemetrySample()
        val fgPkg = standardProvider.resolveForegroundPackage()
        val sample = hardwareSampler.sampleTelemetry(
            designCapacityMah = prefs.effectiveDesignCapacityMah,
            foregroundPackage = fgPkg
        )
        repository.recordTelemetrySample(sample)
        val decision = evaluateAndPersistCadence(sample, prev?.tempCelsius)
        AppLogger.d(TAG, "Coupled telemetry ($reason): ${sample.currentMa}mA, ${sample.tempCelsius}C, fg=$fgPkg -> $decision")
        return decision
    }

    private suspend fun evaluateAndPersistCadence(
        sample: TelemetrySample,
        previousTempCelsius: Float?
    ): TelemetryCadenceDecision {
        val elevatedStart = preferencesRepository.getScreenOffElevatedStartMillis()
        val decision = cadencePolicy.decide(
            TelemetryCadenceInput(
                isCharging = sample.isCharging,
                isScreenOn = sample.isScreenOn,
                isDeviceIdleMode = sample.isDeviceIdleMode,
                normalizedCurrentMa = sample.currentMa,
                currentTempCelsius = sample.tempCelsius,
                previousTempCelsius = previousTempCelsius,
                screenOffElevatedStartMillis = elevatedStart,
                nowMillis = sample.timestampMillis
            )
        )
        if (!sample.isScreenOn && decision is TelemetryCadenceDecision.ScheduleAfterMinutes && decision.isElevatedWindow) {
            if (elevatedStart == null) preferencesRepository.setScreenOffElevatedStartMillis(sample.timestampMillis)
        } else if (elevatedStart != null) {
            preferencesRepository.setScreenOffElevatedStartMillis(null)
        }
        return decision
    }

    suspend fun refreshFastDeviceEtaOnly() {
        val prefs = preferencesRepository.preferencesFlow.first()
        val designMah = prefs.effectiveDesignCapacityMah
        val deviceSample = hardwareSampler.sample(designMah)
        val latestHealth = repository.getLatestHealthLog()
        val fullCapacityMah = prefs.hardwareFullCapacityMah
            ?: latestHealth?.estimatedFullCapacityMah
            ?: designMah
        val recentHours = repository.getRecentHourlyStats(hoursBack = 48)
        val etaCache = etaEngine.buildSnapshotCache(
            deviceSample = deviceSample,
            estimatedFullCapacityMah = fullCapacityMah,
            recentHourlyStats = recentHours,
            activeMode = prefs.activeEtaMode
        )
        preferencesRepository.updateEtaCache(etaCache)

        if (deviceSample.isCharging && prefs.liveChargingNotificationEnabled) {
            etaCache.chargingEta?.let {
                chargingNotificationManager.showOrUpdate(
                    levelPercent = deviceSample.batteryLevelPercent,
                    chargingEta = it,
                    force = false
                )
            }
        } else {
            chargingNotificationManager.dismiss()
        }
        BatteryEtaTileService.requestRefresh(context)
    }

    private suspend fun updateChargingSessionIfNeeded(
        sample: com.akku.tracker.domain.model.DevicePowerSample,
        designCapacityMah: Double
    ) {
        val active = repository.getActiveChargingSession()
        if (sample.isCharging) {
            if (active == null && sample.chargeCounterMicroAh > 0L) {
                preferencesRepository.setActiveChargeStartCounterUah(sample.chargeCounterMicroAh)
            }
            repository.startOrUpdateChargingSession(
                timestampMillis = sample.timestampMillis,
                batteryLevel = sample.batteryLevelPercent,
                temperatureCelsius = sample.temperatureCelsius,
                chargerType = sample.chargerType,
                designCapacityMah = designCapacityMah
            )
        } else if (active != null) {
            val startUah = preferencesRepository.getActiveChargeStartCounterUah()
            val measuredMah = if (startUah > 0L && sample.chargeCounterMicroAh > startUah) {
                (sample.chargeCounterMicroAh - startUah) / 1000.0
            } else {
                null
            }
            repository.completeChargingSession(
                timestampMillis = sample.timestampMillis,
                endLevel = sample.batteryLevelPercent,
                temperatureCelsius = sample.temperatureCelsius,
                designCapacityMah = designCapacityMah,
                measuredChargeMah = measuredMah
            )
            preferencesRepository.setActiveChargeStartCounterUah(0L)
        }
    }

    companion object {
        private const val TAG = "SnapshotCoord"
        private const val FOREGROUND_DEBOUNCE_MS = 90_000L
    }
}
