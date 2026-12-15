package com.akku.tracker.system

import android.content.Context
import android.content.Intent
import com.akku.tracker.data.log.AppLogger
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
    private val appsInspector: InstalledAppsInspector,
    private val repository: BatteryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val chargingNotificationManager: ChargingLiveNotificationManager,
    private val anomalyNotificationManager: AnomalyNotificationManager,
    private val deltaEngine: DeltaEngine = DeltaEngine(),
    private val etaEngine: EtaEngine = EtaEngine()
) {

    private val captureMutex = Mutex()

    suspend fun runSnapshot(triggerReason: String): Result<Unit> =
        runSnapshotDetailed(triggerReason).map { Unit }

    suspend fun runSnapshotDetailed(triggerReason: String): Result<SnapshotRunSummary> = captureMutex.withLock {
        val prefs = preferencesRepository.preferencesFlow.first()
        AppLogger.i(TAG, "Starting snapshot (trigger=$triggerReason, mode=${prefs.providerMode})")

        val snapshotResult = dataProvider.captureSnapshot(prefs.providerMode)
        val snapshot = snapshotResult.getOrElse { err ->
            AppLogger.e(TAG, "Snapshot capture failed (trigger=$triggerReason)", err)
            return Result.failure(err)
        }

        val now = snapshot.capturedAtMillis
        val dateIso = BatteryRepository.formatIsoDate(now)
        val previousMap = repository.getPreviousSnapshotsMap()
        val isInitialRun = previousMap.isEmpty()

        // Never dump pre-existing multi-day dumpsys batterystats backlog into "Today" on first install;
        // establish baseline first and record accurate deltas from this point onward.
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

        // Compute real wall-clock screen-on / screen-off duration since previous snapshot
        // (never sum overlapping per-app foreground times across 100+ apps).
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

        val summary = SnapshotRunSummary(
            source = snapshot.source,
            capturedApps = snapshot.appSamples.size,
            writtenDeltas = deltaResult.dailyDeltas.size,
            resetCount = deltaResult.resetDetectedPackages.size,
            versionsSynced = versionRecords.size,
            fallbackReason = snapshot.fallbackReason
        )
        AppLogger.i(
            TAG,
            "Snapshot saved: source=${summary.source}, samples=${summary.capturedApps}, deltas=${summary.writtenDeltas}, resets=${summary.resetCount}, versions=${summary.versionsSynced}, initial=$isInitialRun, charging=${snapshot.deviceSample.isCharging}"
        )
        return Result.success(summary)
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
            AppLogger.i(
                TAG,
                "Completing charging session: ${active.startLevel}% -> ${sample.batteryLevelPercent}%, measuredMah=$measuredMah"
            )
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
    }
}
