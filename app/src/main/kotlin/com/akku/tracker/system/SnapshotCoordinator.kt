package com.akku.tracker.system

import android.content.Context
import android.content.Intent
import com.akku.tracker.data.prefs.PreferencesRepository
import com.akku.tracker.data.provider.BatteryDataProvider
import com.akku.tracker.data.provider.DeviceHardwareSampler
import com.akku.tracker.data.provider.InstalledAppsInspector
import com.akku.tracker.data.repository.BatteryRepository
import com.akku.tracker.domain.engine.DeltaEngine
import com.akku.tracker.domain.engine.EtaEngine
import com.akku.tracker.domain.model.AppVersionRecord
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.HourlyDeviceStat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SnapshotCoordinator(
    private val context: Context,
    private val dataProvider: BatteryDataProvider,
    private val hardwareSampler: DeviceHardwareSampler,
    private val appsInspector: InstalledAppsInspector,
    private val repository: BatteryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val chargingNotificationManager: ChargingLiveNotificationManager,
    private val anomalyNotificationManager: AnomalyNotificationManager,
    private val deltaEngine: DeltaEngine = DeltaEngine(),
    private val etaEngine: EtaEngine = EtaEngine()
) {

    private val captureMutex = Mutex()

    suspend fun runSnapshot(triggerReason: String): Result<Unit> = captureMutex.withLock {
        val prefs = preferencesRepository.preferencesFlow.first()
        val snapshotResult = dataProvider.captureSnapshot(prefs.providerMode)
        val snapshot = snapshotResult.getOrElse {
            return Result.failure(it)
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
            seedInitialDelta = isInitialRun && snapshot.source == DataSource.SHIZUKU
        )

        val installedPackages = appsInspector.inspectAll().keys
        val uninstalled = previousMap.keys.filter { it !in installedPackages }.toSet()

        val versionRecords = snapshot.appSamples
            .filter { it.versionCode > 0L }
            .map {
                AppVersionRecord(
                    packageName = it.packageName,
                    versionCode = it.versionCode,
                    versionName = it.versionName,
                    detectedAt = now,
                    lastUpdateTime = it.lastUpdateTime
                )
            }

        val hourBucket = (now / 3_600_000L) * 3_600_000L
        val sumFgMah = deltaResult.dailyDeltas.sumOf {
            if (snapshot.deviceSample.isCharging) it.chargingFgMah else it.foregroundMah
        }
        val sumBgMah = deltaResult.dailyDeltas.sumOf {
            if (snapshot.deviceSample.isCharging) it.chargingBgMah else it.backgroundMah
        }
        val sumFgMs = deltaResult.dailyDeltas.sumOf { it.foregroundTimeMs }
        val sumBgMs = deltaResult.dailyDeltas.sumOf { it.backgroundTimeMs }

        val hourlyDelta = HourlyDeviceStat(
            timestampHour = hourBucket,
            screenOnMs = sumFgMs.coerceAtMost(3_600_000L),
            screenOffMs = if (snapshot.deviceSample.isScreenOn) 0L else sumBgMs.coerceAtMost(3_600_000L),
            screenOnMah = sumFgMah,
            screenOffMah = sumBgMah,
            avgTempCelsius = snapshot.deviceSample.temperatureCelsius,
            networkType = snapshot.deviceSample.networkType,
            isCharging = snapshot.deviceSample.isCharging
        )

        repository.persistSnapshotDelta(
            dailyDeltas = deltaResult.dailyDeltas,
            updatedSnapshots = deltaResult.updatedSnapshots,
            hourlyDelta = hourlyDelta,
            versionRecords = versionRecords,
            uninstalledPackages = uninstalled
        )

        preferencesRepository.recordSnapshotStatus(
            source = snapshot.source,
            timestampMillis = now,
            fallbackReason = snapshot.fallbackReason
        )

        updateChargingSessionIfNeeded(snapshot.deviceSample, prefs.designCapacityMah)

        val latestHealth = repository.getLatestHealthLog()
        val fullCapacityMah = latestHealth?.estimatedFullCapacityMah ?: prefs.designCapacityMah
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
        return Result.success(Unit)
    }

    suspend fun refreshFastDeviceEtaOnly() {
        val prefs = preferencesRepository.preferencesFlow.first()
        val deviceSample = hardwareSampler.sample(prefs.designCapacityMah)
        val latestHealth = repository.getLatestHealthLog()
        val fullCapacityMah = latestHealth?.estimatedFullCapacityMah ?: prefs.designCapacityMah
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
            repository.startOrUpdateChargingSession(
                timestampMillis = sample.timestampMillis,
                batteryLevel = sample.batteryLevelPercent,
                temperatureCelsius = sample.temperatureCelsius,
                chargerType = sample.chargerType,
                designCapacityMah = designCapacityMah
            )
        } else if (active != null) {
            repository.completeChargingSession(
                timestampMillis = sample.timestampMillis,
                endLevel = sample.batteryLevelPercent,
                temperatureCelsius = sample.temperatureCelsius,
                designCapacityMah = designCapacityMah
            )
        }
    }
}
