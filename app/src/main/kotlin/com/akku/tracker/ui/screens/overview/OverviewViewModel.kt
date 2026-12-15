package com.akku.tracker.ui.screens.overview

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.data.db.AggregatedAppUsageRow
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.domain.engine.LiveTelemetryWindowEngine
import com.akku.tracker.domain.model.AnomalyFinding
import com.akku.tracker.domain.model.AppBaseline
import com.akku.tracker.domain.model.AppSortBy
import com.akku.tracker.domain.model.AppUsageColorGroup
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.EtaSnapshotCache
import com.akku.tracker.domain.model.HourlyAppStat
import com.akku.tracker.domain.model.PowerContextFilter
import com.akku.tracker.domain.model.TelemetrySample
import com.akku.tracker.domain.model.TimeRange
import com.akku.tracker.domain.model.UsageFilter
import com.akku.tracker.ui.components.ChartBarPoint
import com.akku.tracker.ui.components.LineSeriesPoint
import com.akku.tracker.ui.screens.dashboard.HourlyCategoryBar
import com.akku.tracker.ui.screens.dashboard.HourlyCategorySegment
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class LiveSensorTelemetry(
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val currentMa: Int = 0,
    val powerWatts: Double = 0.0,
    val voltageVolts: Double = 0.0,
    val temperatureCelsius: Float = 0f
)

@Immutable
data class OverviewAppItem(
    val packageName: String,
    val appLabel: String,
    val isUninstalled: Boolean,
    val displayMah: Double,
    val totalOnBatteryMah: Double,
    val totalOnChargerMah: Double,
    val foregroundTimeMs: Long,
    val backgroundTimeMs: Long,
    val displayTimeMs: Long,
    val backgroundSharePercent: Int,
    val mahPerHour: Double,
    val anomaly: AnomalyFinding? = null,
    val isNormalRange: Boolean = false,
    val baselineActiveDays: Int = 0,
    val isBaselineCalibrating: Boolean = true,
    val colorGroup: AppUsageColorGroup = AppUsageColorGroup.OTHER,
    val sharePercent: Float = 0f,
    val displayPercent: Int = 0
)

@Immutable
data class OverviewUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val timeRange: TimeRange = TimeRange.DAYS_7,
    val customStartDate: String? = null,
    val customEndDate: String? = null,
    val usageFilter: UsageFilter = UsageFilter.ALL,
    val powerContext: PowerContextFilter = PowerContextFilter.ON_BATTERY,
    val sortBy: AppSortBy = AppSortBy.BATTERY_PERCENT,
    val showMinorApps: Boolean = false,
    val hiddenMinorAppsCount: Int = 0,
    val totalMah: Double = 0.0,
    val totalPercentOfCapacity: Int = 0,
    val screenOnTimeMs: Long = 0L,
    val screenOffDrainMah: Double = 0.0,
    val activeSource: DataSource = DataSource.STANDARD_API,
    val lastSnapshotMillis: Long = 0L,
    val fallbackReason: String? = null,
    val shizukuReady: Boolean = false,
    val hasUsageAccess: Boolean = true,
    val liveTelemetry: LiveSensorTelemetry = LiveSensorTelemetry(),
    val liveCurrentBuffer: List<LineSeriesPoint> = emptyList(),
    val liveTempBuffer: List<LineSeriesPoint> = emptyList(),
    val mergedTelemetrySamples: List<TelemetrySample> = emptyList(),
    val etaCache: EtaSnapshotCache? = null,
    val chartPoints: List<ChartBarPoint> = emptyList(),
    val hourlyCategoryBars: List<HourlyCategoryBar> = emptyList(),
    val selectedHourBucket: Long? = null,
    val highlightedPackageName: String? = null,
    val apps: List<OverviewAppItem> = emptyList(),
    val actionFeedback: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class OverviewViewModel(private val container: AkkuAppContainer) : ViewModel() {

    private val timeRangeFlow = MutableStateFlow(TimeRange.DAYS_7)
    private val customDatesFlow = MutableStateFlow<Pair<String, String>?>(null)
    private val usageFilterFlow = MutableStateFlow(UsageFilter.ALL)
    private val powerContextFlow = MutableStateFlow(PowerContextFilter.ON_BATTERY)
    private val sortByFlow = MutableStateFlow(AppSortBy.BATTERY_PERCENT)
    private val showMinorAppsFlow = MutableStateFlow(false)
    private val selectedHourBucketFlow = MutableStateFlow<Long?>(null)
    private val highlightedPackageFlow = MutableStateFlow<String?>(null)
    private val anomaliesFlow = MutableStateFlow<Map<String, AnomalyFinding>>(emptyMap())
    private val baselinesFlow = MutableStateFlow<Map<String, AppBaseline>>(emptyMap())
    private val feedbackFlow = MutableStateFlow<String?>(null)
    private val isRefreshingFlow = MutableStateFlow(false)
    private val usageAccessFlow = MutableStateFlow(container.standardProvider.hasUsageAccessPermission())
    private val liveWindowEngine = LiveTelemetryWindowEngine()
    private val liveTelemetryFlow = MutableStateFlow(sampleTelemetry())
    private val mergedTelemetryFlow = combine(
        container.batteryRepository.observeTelemetrySamplesSince(hoursBack = 6),
        container.liveTelemetryBuffer.samplesFlow
    ) { persisted, ring ->
        val since = System.currentTimeMillis() - 6 * 3_600_000L
        liveWindowEngine.mergeSamples(persisted, ring, since)
    }

    private var liveTickerJob: Job? = null

    private val dateBoundsFlow = combine(timeRangeFlow, customDatesFlow) { range, custom ->
        resolveDateBounds(range, custom)
    }

    private val appsDataFlow = dateBoundsFlow.flatMapLatest { (start, end) ->
        container.batteryRepository.observeAggregatedApps(start, end)
    }

    private val chartDataFlow = dateBoundsFlow.flatMapLatest { (start, end) ->
        container.batteryRepository.observeDailySeries(start, end)
    }

    private val hourlyAppDataFlow = dateBoundsFlow.flatMapLatest { (start, end) ->
        val zone = ZoneId.systemDefault()
        val startMillis = LocalDate.parse(start).atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = LocalDate.parse(end).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        container.batteryRepository.observeHourlyAppStatsBetween(startMillis, endMillis)
    }

    private val hourlyDataFlow = container.batteryRepository.observeHourlyDeviceStats(daysBack = 365)

    private val filterBundleFlow = combine(
        timeRangeFlow,
        customDatesFlow,
        usageFilterFlow,
        powerContextFlow,
        sortByFlow,
        showMinorAppsFlow,
        selectedHourBucketFlow,
        highlightedPackageFlow
    ) { vals ->
        @Suppress("UNCHECKED_CAST")
        FilterBundle(
            range = vals[0] as TimeRange,
            custom = vals[1] as Pair<String, String>?,
            filter = vals[2] as UsageFilter,
            powerCtx = vals[3] as PowerContextFilter,
            sortBy = vals[4] as AppSortBy,
            showMinor = vals[5] as Boolean,
            selectedHourBucket = vals[6] as Long?,
            highlightedPackage = vals[7] as String?
        )
    }

    private val metaBundleFlow = combine(
        isRefreshingFlow,
        usageAccessFlow,
        liveTelemetryFlow,
        mergedTelemetryFlow,
        anomaliesFlow,
        baselinesFlow,
        feedbackFlow
    ) { vals ->
        @Suppress("UNCHECKED_CAST")
        MetaBundle(
            isRefreshing = vals[0] as Boolean,
            hasUsageAccess = vals[1] as Boolean,
            telemetry = vals[2] as LiveSensorTelemetry,
            liveSamples = vals[3] as List<TelemetrySample>,
            anomalies = vals[4] as Map<String, AnomalyFinding>,
            baselines = vals[5] as Map<String, AppBaseline>,
            feedback = vals[6] as String?
        )
    }

    private val repoDataBundleFlow = combine(
        appsDataFlow,
        chartDataFlow,
        hourlyDataFlow,
        hourlyAppDataFlow
    ) { rawApps, series, hourlyDevice, hourlyApps ->
        RepoDataBundle(rawApps, series, hourlyDevice, hourlyApps)
    }

    val uiState: StateFlow<OverviewUiState> = combine(
        filterBundleFlow,
        dateBoundsFlow,
        repoDataBundleFlow,
        container.preferencesRepository.preferencesFlow,
        container.preferencesRepository.etaCacheFlow,
        container.shizukuBridge.availabilityFlow,
        metaBundleFlow
    ) { values ->
        val fb = values[0] as FilterBundle
        @Suppress("UNCHECKED_CAST")
        val bounds = values[1] as Pair<String, String>
        val repoData = values[2] as RepoDataBundle
        val prefs = values[3] as com.akku.tracker.data.prefs.UserPreferences
        val etaCache = values[4] as EtaSnapshotCache?
        val shizukuAvailability = values[5] as ShizukuAvailability
        val meta = values[6] as MetaBundle

        val zone = ZoneId.systemDefault()
        val filteredHourlyApps = repoData.hourlyApps.filter { stat ->
            when (fb.powerCtx) {
                PowerContextFilter.ON_BATTERY -> !stat.isCharging
                PowerContextFilter.ON_CHARGER -> stat.isCharging
                PowerContextFilter.ALL -> true
            }
        }
        val hourlyBars = buildHourlyCategoryBars(filteredHourlyApps, zone)
        val installedColorMap = container.appsInspector.inspectAll().mapValues { it.value.colorGroup }

        val allItems = if (fb.selectedHourBucket != null) {
            buildAppItemsForHour(
                hourStats = filteredHourlyApps.filter { it.timestampHour == fb.selectedHourBucket },
                sortBy = fb.sortBy,
                anomalies = meta.anomalies,
                baselines = meta.baselines
            )
        } else {
            buildAppItems(
                rows = repoData.rawApps,
                filter = fb.filter,
                powerCtx = fb.powerCtx,
                sortBy = fb.sortBy,
                anomalies = meta.anomalies,
                baselines = meta.baselines,
                colorGroups = installedColorMap
            )
        }

        val relevantItems = allItems.filter { isRelevantApp(it) }
        val hiddenCount = (allItems.size - relevantItems.size).coerceAtLeast(0)
        val displayedApps = when {
            fb.showMinor || fb.selectedHourBucket != null -> allItems
            relevantItems.isNotEmpty() -> relevantItems
            else -> allItems.take(10)
        }

        val totalMah = allItems.sumOf { it.displayMah }

        val startMillis = LocalDate.parse(bounds.first).atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = LocalDate.parse(bounds.second).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val filteredHours = repoData.hourlyDevice.filter { h ->
            h.timestampHour in startMillis until endMillis &&
                when (fb.powerCtx) {
                    PowerContextFilter.ON_BATTERY -> !h.isCharging
                    PowerContextFilter.ON_CHARGER -> h.isCharging
                    PowerContextFilter.ALL -> true
                }
        }
        val deviceSotMs = filteredHours.sumOf { it.screenOnMs }

        val screenOffMah = repoData.rawApps.sumOf {
            when (fb.powerCtx) {
                PowerContextFilter.ON_BATTERY -> it.backgroundMah
                PowerContextFilter.ON_CHARGER -> it.chargingBgMah
                PowerContextFilter.ALL -> it.backgroundMah + it.chargingBgMah
            }
        }
        val capMah = prefs.effectiveDesignCapacityMah.coerceAtLeast(1000.0)
        val pctOfCap = ((totalMah / capMah) * 100.0).toInt()

        val chartPoints = repoData.series.takeLast(14).map { point ->
            val primary = when (fb.powerCtx) {
                PowerContextFilter.ON_BATTERY -> point.onBatteryMah
                PowerContextFilter.ON_CHARGER -> point.onChargerMah
                PowerContextFilter.ALL -> point.onBatteryMah
            }
            val secondary = if (fb.powerCtx == PowerContextFilter.ALL) point.onChargerMah else 0.0
            ChartBarPoint(label = point.date.takeLast(5), primaryValue = primary, secondaryValue = secondary)
        }

        val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")
        val liveCurSeries = meta.liveSamples.takeLast(30).map { s ->
            val lbl = Instant.ofEpochMilli(s.timestampMillis).atZone(zone).toLocalTime().format(timeFmt)
            LineSeriesPoint(lbl, abs(s.currentMa).toFloat())
        }
        val liveTmpSeries = meta.liveSamples.takeLast(30).map { s ->
            val lbl = Instant.ofEpochMilli(s.timestampMillis).atZone(zone).toLocalTime().format(timeFmt)
            LineSeriesPoint(lbl, s.tempCelsius)
        }

        OverviewUiState(
            isLoading = false,
            isRefreshing = meta.isRefreshing,
            errorMessage = null,
            timeRange = fb.range,
            customStartDate = fb.custom?.first,
            customEndDate = fb.custom?.second,
            usageFilter = fb.filter,
            powerContext = fb.powerCtx,
            sortBy = fb.sortBy,
            showMinorApps = fb.showMinor,
            hiddenMinorAppsCount = hiddenCount,
            totalMah = totalMah,
            totalPercentOfCapacity = pctOfCap,
            screenOnTimeMs = deviceSotMs,
            screenOffDrainMah = screenOffMah,
            activeSource = prefs.lastActiveSource,
            lastSnapshotMillis = prefs.lastSnapshotMillis,
            fallbackReason = prefs.lastFallbackReason,
            shizukuReady = shizukuAvailability == ShizukuAvailability.READY,
            hasUsageAccess = meta.hasUsageAccess,
            liveTelemetry = meta.telemetry,
            liveCurrentBuffer = liveCurSeries,
            liveTempBuffer = liveTmpSeries,
            mergedTelemetrySamples = meta.liveSamples,
            etaCache = etaCache,
            chartPoints = chartPoints,
            hourlyCategoryBars = hourlyBars,
            selectedHourBucket = fb.selectedHourBucket,
            highlightedPackageName = fb.highlightedPackage,
            apps = displayedApps,
            actionFeedback = meta.feedback
        )
    }.catch { err ->
        emit(OverviewUiState(isLoading = false, errorMessage = err.message ?: "Error"))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = OverviewUiState(isLoading = true)
    )

    init {
        refreshAnomaliesAndSnapshot()
    }

    fun setForegroundLiveActive(active: Boolean) {
        if (!active) {
            liveTickerJob?.cancel()
            liveTickerJob = null
            viewModelScope.launch {
                container.liveTelemetryBuffer.flushPending()
            }
            return
        }
        if (liveTickerJob?.isActive == true) return
        liveTickerJob = viewModelScope.launch {
            while (isActive) {
                val sample = container.hardwareSampler.sampleTelemetry(
                    foregroundPackage = container.standardProvider.resolveForegroundPackage()
                )
                val absMa = abs(sample.currentMa)
                val vVolts = sample.voltageMv / 1000.0
                liveTelemetryFlow.value = LiveSensorTelemetry(
                    batteryPercent = sample.batteryPercent,
                    isCharging = sample.isCharging,
                    currentMa = absMa,
                    powerWatts = (absMa / 1000.0) * vVolts,
                    voltageVolts = vVolts,
                    temperatureCelsius = sample.tempCelsius
                )
                container.liveTelemetryBuffer.pushSample(
                    sample = sample,
                    isForegroundOrCharging = true
                )
                delay(LIVE_TICK_MS)
            }
        }
    }

    fun triggerForegroundOpenSnapshot() {
        viewModelScope.launch {
            usageAccessFlow.value = container.standardProvider.hasUsageAccessPermission()
            container.snapshotCoordinator.runForegroundStartSnapshotIfNeeded()
            refreshAnomaliesOnly()
        }
    }

    fun selectHourBucket(hourMillis: Long?) {
        selectedHourBucketFlow.value = if (selectedHourBucketFlow.value == hourMillis) null else hourMillis
    }

    fun toggleHighlightApp(packageName: String?) {
        highlightedPackageFlow.value = if (highlightedPackageFlow.value == packageName) null else packageName
    }

    fun selectTimeRange(range: TimeRange) {
        timeRangeFlow.value = range
        selectedHourBucketFlow.value = null
    }

    fun setCustomDateRange(startMillis: Long, endMillis: Long) {
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(startMillis).atZone(zone).toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val end = Instant.ofEpochMilli(endMillis).atZone(zone).toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
        customDatesFlow.value = if (start <= end) start to end else end to start
        timeRangeFlow.value = TimeRange.CUSTOM
        selectedHourBucketFlow.value = null
    }

    fun selectUsageFilter(filter: UsageFilter) { usageFilterFlow.value = filter }

    fun selectPowerContext(contextFilter: PowerContextFilter) {
        powerContextFlow.value = contextFilter
        selectedHourBucketFlow.value = null
    }

    fun selectSortBy(sortBy: AppSortBy) { sortByFlow.value = sortBy }

    fun toggleShowMinorApps() { showMinorAppsFlow.value = !showMinorAppsFlow.value }

    fun selectEtaMode(mode: EtaMode) {
        viewModelScope.launch {
            container.preferencesRepository.setActiveEtaMode(mode)
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
            liveTelemetryFlow.value = sampleTelemetry()
        }
    }

    fun triggerManualSnapshot() {
        if (isRefreshingFlow.value) return
        viewModelScope.launch {
            isRefreshingFlow.value = true
            usageAccessFlow.value = container.standardProvider.hasUsageAccessPermission()
            liveTelemetryFlow.value = sampleTelemetry()
            container.shizukuBridge.awaitAvailability()
            val result = container.snapshotCoordinator.runSnapshotDetailed("manual_refresh")
            result.fold(
                onSuccess = { summary ->
                    feedbackFlow.value = "${summary.source.name}: ${summary.capturedApps} apps (${summary.writtenDeltas} deltas)"
                },
                onFailure = { err -> feedbackFlow.value = err.message ?: "Snapshot failed" }
            )
            refreshAnomaliesOnly()
            isRefreshingFlow.value = false
        }
    }

    fun seedDemoData() {
        viewModelScope.launch {
            container.batteryRepository.seedDemoHistoryIfEmpty(force = true)
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
            liveTelemetryFlow.value = sampleTelemetry()
            refreshAnomaliesOnly()
        }
    }

    fun forceStopApp(packageName: String) {
        viewModelScope.launch { feedbackFlow.value = container.shizukuPowerActionsManager.forceStopApp(packageName).detail }
    }

    fun setStandbyBucket(packageName: String, bucket: String) {
        viewModelScope.launch { feedbackFlow.value = container.shizukuPowerActionsManager.setStandbyBucket(packageName, bucket).detail }
    }

    fun restrictBackground(packageName: String) {
        viewModelScope.launch { feedbackFlow.value = container.shizukuPowerActionsManager.restrictBackground(packageName, restrict = true).detail }
    }

    fun clearFeedback() { feedbackFlow.value = null }

    private fun buildHourlyCategoryBars(hourlyApps: List<HourlyAppStat>, zone: ZoneId): List<HourlyCategoryBar> {
        if (hourlyApps.isEmpty()) return emptyList()
        return hourlyApps.groupBy { it.timestampHour }.entries.sortedBy { it.key }.takeLast(24).map { (hourTs, stats) ->
            val hourNum = Instant.ofEpochMilli(hourTs).atZone(zone).hour
            val segments = stats.groupBy { it.category }.entries.sortedBy { it.key.ordinal }.map { (cat, list) ->
                HourlyCategorySegment(cat, list.sumOf { it.mah }, list.map { it.packageName }.toSet())
            }.filter { it.mah > 0.05 }
            HourlyCategoryBar(
                timestampHour = hourTs,
                label = "${hourNum}h",
                totalMah = segments.sumOf { it.mah },
                segments = segments,
                mahByPackage = stats.groupBy { it.packageName }.mapValues { e -> e.value.sumOf { it.mah } }
            )
        }
    }

    private fun buildAppItemsForHour(
        hourStats: List<HourlyAppStat>,
        sortBy: AppSortBy,
        anomalies: Map<String, AnomalyFinding>,
        baselines: Map<String, AppBaseline>
    ): List<OverviewAppItem> {
        val raw = hourStats.map { stat ->
            val hours = stat.durationMs / 3_600_000.0
            val rate = if (hours >= 0.02) stat.mah / hours else 0.0
            val baseline = baselines[stat.packageName]
            val anomaly = anomalies[stat.packageName]
            val isCalibrating = baseline == null || baseline.isCategoryFallback
            OverviewAppItem(
                packageName = stat.packageName,
                appLabel = stat.appLabel,
                isUninstalled = false,
                displayMah = stat.mah,
                totalOnBatteryMah = if (stat.isCharging) 0.0 else stat.mah,
                totalOnChargerMah = if (stat.isCharging) stat.mah else 0.0,
                foregroundTimeMs = stat.durationMs,
                backgroundTimeMs = 0L,
                displayTimeMs = stat.durationMs,
                backgroundSharePercent = 0,
                mahPerHour = rate,
                anomaly = anomaly,
                isNormalRange = anomaly == null && !isCalibrating,
                baselineActiveDays = baseline?.activeDayCount ?: 0,
                isBaselineCalibrating = isCalibrating,
                colorGroup = stat.category
            )
        }
        val total = raw.sumOf { it.displayMah }.coerceAtLeast(1.0)
        val sorted = when (sortBy) {
            AppSortBy.BATTERY_PERCENT -> raw.sortedByDescending { it.displayMah }
            AppSortBy.SCREEN_TIME -> raw.sortedByDescending { it.displayTimeMs }
            AppSortBy.MAH_PER_HOUR -> raw.sortedByDescending { it.mahPerHour }
        }
        return sorted.map { item ->
            val share = (item.displayMah / total).toFloat().coerceIn(0f, 1f)
            item.copy(sharePercent = share, displayPercent = (share * 100f).roundToInt().coerceIn(0, 100))
        }
    }

    private fun sampleTelemetry(): LiveSensorTelemetry {
        val sample = container.hardwareSampler.sample()
        val currentMa = (abs(sample.currentMicroAmps) / 1000.0).roundToInt()
        val voltageV = sample.voltageMilliVolts / 1000.0
        val watts = (currentMa / 1000.0) * voltageV
        return LiveSensorTelemetry(sample.batteryLevelPercent, sample.isCharging, currentMa, watts, voltageV, sample.temperatureCelsius)
    }

    private fun isRelevantApp(item: OverviewAppItem): Boolean =
        item.sharePercent >= 0.01f || item.displayMah >= 5.0 ||
            (item.foregroundTimeMs >= 60_000L && item.displayMah >= 1.0) || item.anomaly != null

    private fun refreshAnomaliesAndSnapshot() {
        viewModelScope.launch {
            usageAccessFlow.value = container.standardProvider.hasUsageAccessPermission()
            liveTelemetryFlow.value = sampleTelemetry()
            container.shizukuBridge.awaitAvailability()
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
            refreshAnomaliesOnly()
        }
    }

    private suspend fun refreshAnomaliesOnly() {
        val (baselines, anomalies) = container.batteryRepository.computeBaselinesAndAnomalies(35)
        baselinesFlow.value = baselines
        anomaliesFlow.value = anomalies.associateBy { it.packageName }
    }

    private fun resolveDateBounds(range: TimeRange, custom: Pair<String, String>?): Pair<String, String> {
        val today = LocalDate.now()
        val end = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        return when (range) {
            TimeRange.TODAY -> end to end
            TimeRange.DAYS_7 -> today.minusDays(6).format(DateTimeFormatter.ISO_LOCAL_DATE) to end
            TimeRange.DAYS_30 -> today.minusDays(29).format(DateTimeFormatter.ISO_LOCAL_DATE) to end
            TimeRange.ALL_TIME -> "1970-01-01" to end
            TimeRange.CUSTOM -> custom ?: (today.minusDays(6).format(DateTimeFormatter.ISO_LOCAL_DATE) to end)
        }
    }

    private fun buildAppItems(
        rows: List<AggregatedAppUsageRow>,
        filter: UsageFilter,
        powerCtx: PowerContextFilter,
        sortBy: AppSortBy,
        anomalies: Map<String, AnomalyFinding>,
        baselines: Map<String, AppBaseline>,
        colorGroups: Map<String, AppUsageColorGroup>
    ): List<OverviewAppItem> {
        val rawItems = rows.mapNotNull { row ->
            val onBatFg = row.foregroundMah
            val onBatBg = row.backgroundMah
            val onChgFg = row.chargingFgMah
            val onChgBg = row.chargingBgMah

            val fgMah = when (powerCtx) {
                PowerContextFilter.ON_BATTERY -> onBatFg
                PowerContextFilter.ON_CHARGER -> onChgFg
                PowerContextFilter.ALL -> onBatFg + onChgFg
            }
            val bgMah = when (powerCtx) {
                PowerContextFilter.ON_BATTERY -> onBatBg
                PowerContextFilter.ON_CHARGER -> onChgBg
                PowerContextFilter.ALL -> onBatBg + onChgBg
            }

            val totalNet = (row.wifiTimeMs + row.mobileTimeMs).coerceAtLeast(1L)
            val displayMah = when (filter) {
                UsageFilter.ALL -> fgMah + bgMah
                UsageFilter.FOREGROUND -> fgMah
                UsageFilter.BACKGROUND -> bgMah
                UsageFilter.WIFI -> (fgMah + bgMah) * (row.wifiTimeMs.toDouble() / totalNet)
                UsageFilter.MOBILE -> (fgMah + bgMah) * (row.mobileTimeMs.toDouble() / totalNet)
            }

            val displayTimeMs = when (filter) {
                UsageFilter.ALL, UsageFilter.FOREGROUND -> row.foregroundTimeMs
                UsageFilter.BACKGROUND -> row.backgroundTimeMs
                UsageFilter.WIFI -> row.wifiTimeMs
                UsageFilter.MOBILE -> row.mobileTimeMs
            }

            if (displayMah <= 0.05 && displayTimeMs <= 0L && row.backgroundTimeMs <= 0L) return@mapNotNull null

            val totalEnergy = (fgMah + bgMah).coerceAtLeast(0.001)
            val bgShare = ((bgMah / totalEnergy) * 100.0).toInt().coerceIn(0, 100)
            val fgHours = row.foregroundTimeMs / 3_600_000.0
            val rate = if (fgHours >= 0.05) fgMah / fgHours else 0.0
            val anomaly = anomalies[row.packageName]
            val baseline = baselines[row.packageName]
            val isCalibrating = baseline == null || baseline.isCategoryFallback

            OverviewAppItem(
                packageName = row.packageName,
                appLabel = row.appLabelCache,
                isUninstalled = row.isUninstalled,
                displayMah = displayMah,
                totalOnBatteryMah = onBatFg + onBatBg,
                totalOnChargerMah = onChgFg + onChgBg,
                foregroundTimeMs = row.foregroundTimeMs,
                backgroundTimeMs = row.backgroundTimeMs,
                displayTimeMs = displayTimeMs,
                backgroundSharePercent = bgShare,
                mahPerHour = rate,
                anomaly = anomaly,
                isNormalRange = anomaly == null && !isCalibrating,
                baselineActiveDays = baseline?.activeDayCount ?: 0,
                isBaselineCalibrating = isCalibrating,
                colorGroup = colorGroups[row.packageName] ?: AppUsageColorGroup.OTHER
            )
        }

        val totalSum = rawItems.sumOf { it.displayMah }.coerceAtLeast(1.0)
        val sorted = when (sortBy) {
            AppSortBy.BATTERY_PERCENT -> rawItems.sortedByDescending { it.displayMah }
            AppSortBy.SCREEN_TIME -> rawItems.sortedByDescending { it.displayTimeMs }
            AppSortBy.MAH_PER_HOUR -> rawItems.sortedByDescending { it.mahPerHour }
        }
        return sorted.map { item ->
            val share = (item.displayMah / totalSum).toFloat().coerceIn(0f, 1f)
            item.copy(sharePercent = share, displayPercent = (share * 100f).roundToInt().coerceIn(0, 100))
        }
    }

    private data class FilterBundle(
        val range: TimeRange,
        val custom: Pair<String, String>?,
        val filter: UsageFilter,
        val powerCtx: PowerContextFilter,
        val sortBy: AppSortBy,
        val showMinor: Boolean,
        val selectedHourBucket: Long?,
        val highlightedPackage: String?
    )

    private data class RepoDataBundle(
        val rawApps: List<AggregatedAppUsageRow>,
        val series: List<com.akku.tracker.data.db.DailyEnergyPointRow>,
        val hourlyDevice: List<com.akku.tracker.domain.model.HourlyDeviceStat>,
        val hourlyApps: List<HourlyAppStat>
    )

    private data class MetaBundle(
        val isRefreshing: Boolean,
        val hasUsageAccess: Boolean,
        val telemetry: LiveSensorTelemetry,
        val liveSamples: List<TelemetrySample>,
        val anomalies: Map<String, AnomalyFinding>,
        val baselines: Map<String, AppBaseline>,
        val feedback: String?
    )

    companion object {
        private const val LIVE_TICK_MS = 1_500L
        private const val MAX_LIVE_RING_SAMPLES = 180
    }

    class Factory(private val container: AkkuAppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = OverviewViewModel(container) as T
    }
}
