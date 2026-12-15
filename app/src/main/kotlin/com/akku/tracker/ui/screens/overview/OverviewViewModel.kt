package com.akku.tracker.ui.screens.overview

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.data.db.AggregatedAppUsageRow
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.domain.model.AnomalyFinding
import com.akku.tracker.domain.model.AppBaseline
import com.akku.tracker.domain.model.AppSortBy
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.EtaSnapshotCache
import com.akku.tracker.domain.model.PowerContextFilter
import com.akku.tracker.domain.model.TimeRange
import com.akku.tracker.domain.model.UsageFilter
import com.akku.tracker.ui.components.ChartBarPoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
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
    val etaCache: EtaSnapshotCache? = null,
    val chartPoints: List<ChartBarPoint> = emptyList(),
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
    private val anomaliesFlow = MutableStateFlow<Map<String, AnomalyFinding>>(emptyMap())
    private val baselinesFlow = MutableStateFlow<Map<String, AppBaseline>>(emptyMap())
    private val feedbackFlow = MutableStateFlow<String?>(null)
    private val isRefreshingFlow = MutableStateFlow(false)
    private val usageAccessFlow = MutableStateFlow(container.standardProvider.hasUsageAccessPermission())
    private val liveTelemetryFlow = MutableStateFlow(sampleTelemetry())

    private val dateBoundsFlow = combine(timeRangeFlow, customDatesFlow) { range, custom ->
        resolveDateBounds(range, custom)
    }

    private val appsDataFlow = dateBoundsFlow.flatMapLatest { (start, end) ->
        container.batteryRepository.observeAggregatedApps(start, end)
    }

    private val chartDataFlow = dateBoundsFlow.flatMapLatest { (start, end) ->
        container.batteryRepository.observeDailySeries(start, end)
    }

    private val hourlyDataFlow = container.batteryRepository.observeHourlyDeviceStats(daysBack = 365)

    private val filterBundleFlow = combine(
        timeRangeFlow,
        customDatesFlow,
        usageFilterFlow,
        powerContextFlow,
        sortByFlow,
        showMinorAppsFlow
    ) { vals ->
        @Suppress("UNCHECKED_CAST")
        FilterBundle(
            range = vals[0] as TimeRange,
            custom = vals[1] as Pair<String, String>?,
            filter = vals[2] as UsageFilter,
            powerCtx = vals[3] as PowerContextFilter,
            sortBy = vals[4] as AppSortBy,
            showMinor = vals[5] as Boolean
        )
    }

    private val metaBundleFlow = combine(
        isRefreshingFlow,
        usageAccessFlow,
        liveTelemetryFlow,
        anomaliesFlow,
        baselinesFlow,
        feedbackFlow
    ) { vals ->
        @Suppress("UNCHECKED_CAST")
        MetaBundle(
            isRefreshing = vals[0] as Boolean,
            hasUsageAccess = vals[1] as Boolean,
            telemetry = vals[2] as LiveSensorTelemetry,
            anomalies = vals[3] as Map<String, AnomalyFinding>,
            baselines = vals[4] as Map<String, AppBaseline>,
            feedback = vals[5] as String?
        )
    }

    val uiState: StateFlow<OverviewUiState> = combine(
        filterBundleFlow,
        dateBoundsFlow,
        appsDataFlow,
        chartDataFlow,
        hourlyDataFlow,
        container.preferencesRepository.preferencesFlow,
        container.preferencesRepository.etaCacheFlow,
        container.shizukuBridge.availabilityFlow,
        metaBundleFlow
    ) { values ->
        val fb = values[0] as FilterBundle
        @Suppress("UNCHECKED_CAST")
        val bounds = values[1] as Pair<String, String>
        @Suppress("UNCHECKED_CAST")
        val rawApps = values[2] as List<AggregatedAppUsageRow>
        @Suppress("UNCHECKED_CAST")
        val series = values[3] as List<com.akku.tracker.data.db.DailyEnergyPointRow>
        @Suppress("UNCHECKED_CAST")
        val hourlyList = values[4] as List<com.akku.tracker.domain.model.HourlyDeviceStat>
        val prefs = values[5] as com.akku.tracker.data.prefs.UserPreferences
        val etaCache = values[6] as EtaSnapshotCache?
        val shizukuAvailability = values[7] as ShizukuAvailability
        val meta = values[8] as MetaBundle

        val allItems = buildAppItems(rawApps, fb.filter, fb.powerCtx, fb.sortBy, meta.anomalies, meta.baselines)
        val relevantItems = allItems.filter { isRelevantApp(it) }
        val hiddenCount = (allItems.size - relevantItems.size).coerceAtLeast(0)
        val displayedApps = when {
            fb.showMinor -> allItems
            relevantItems.isNotEmpty() -> relevantItems
            else -> allItems.take(10)
        }

        val totalMah = allItems.sumOf { it.displayMah }

        // Compute true device screen-on time from hourly_device_stats in the selected date bounds
        val zone = ZoneId.systemDefault()
        val startMillis = LocalDate.parse(bounds.first).atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = LocalDate.parse(bounds.second).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val filteredHours = hourlyList.filter { h ->
            h.timestampHour in startMillis until endMillis &&
                when (fb.powerCtx) {
                    PowerContextFilter.ON_BATTERY -> !h.isCharging
                    PowerContextFilter.ON_CHARGER -> h.isCharging
                    PowerContextFilter.ALL -> true
                }
        }
        val deviceSotMs = filteredHours.sumOf { it.screenOnMs }

        val screenOffMah = rawApps.sumOf {
            when (fb.powerCtx) {
                PowerContextFilter.ON_BATTERY -> it.backgroundMah
                PowerContextFilter.ON_CHARGER -> it.chargingBgMah
                PowerContextFilter.ALL -> it.backgroundMah + it.chargingBgMah
            }
        }
        val capMah = prefs.designCapacityMah.coerceAtLeast(1000.0)
        val pctOfCap = ((totalMah / capMah) * 100.0).toInt()

        val chartPoints = series.takeLast(14).map { point ->
            val primary = when (fb.powerCtx) {
                PowerContextFilter.ON_BATTERY -> point.onBatteryMah
                PowerContextFilter.ON_CHARGER -> point.onChargerMah
                PowerContextFilter.ALL -> point.onBatteryMah
            }
            val secondary = if (fb.powerCtx == PowerContextFilter.ALL) point.onChargerMah else 0.0
            ChartBarPoint(
                label = point.date.takeLast(5),
                primaryValue = primary,
                secondaryValue = secondary
            )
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
            etaCache = etaCache,
            chartPoints = chartPoints,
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

    fun selectTimeRange(range: TimeRange) {
        timeRangeFlow.value = range
    }

    fun setCustomDateRange(startMillis: Long, endMillis: Long) {
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(startMillis).atZone(zone).toLocalDate()
            .format(DateTimeFormatter.ISO_LOCAL_DATE)
        val end = Instant.ofEpochMilli(endMillis).atZone(zone).toLocalDate()
            .format(DateTimeFormatter.ISO_LOCAL_DATE)
        customDatesFlow.value = if (start <= end) start to end else end to start
        timeRangeFlow.value = TimeRange.CUSTOM
    }

    fun selectUsageFilter(filter: UsageFilter) {
        usageFilterFlow.value = filter
    }

    fun selectPowerContext(contextFilter: PowerContextFilter) {
        powerContextFlow.value = contextFilter
    }

    fun selectSortBy(sortBy: AppSortBy) {
        sortByFlow.value = sortBy
    }

    fun toggleShowMinorApps() {
        showMinorAppsFlow.value = !showMinorAppsFlow.value
    }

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
                onFailure = { err ->
                    feedbackFlow.value = err.message ?: "Snapshot failed"
                }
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
        viewModelScope.launch {
            val res = container.shizukuPowerActionsManager.forceStopApp(packageName)
            feedbackFlow.value = res.detail
        }
    }

    fun setStandbyBucket(packageName: String, bucket: String) {
        viewModelScope.launch {
            val res = container.shizukuPowerActionsManager.setStandbyBucket(packageName, bucket)
            feedbackFlow.value = res.detail
        }
    }

    fun restrictBackground(packageName: String) {
        viewModelScope.launch {
            val res = container.shizukuPowerActionsManager.restrictBackground(packageName, restrict = true)
            feedbackFlow.value = res.detail
        }
    }

    fun clearFeedback() {
        feedbackFlow.value = null
    }

    private fun sampleTelemetry(): LiveSensorTelemetry {
        val sample = container.hardwareSampler.sample()
        val currentMa = (abs(sample.currentMicroAmps) / 1000.0).roundToInt()
        val voltageV = sample.voltageMilliVolts / 1000.0
        val watts = (currentMa / 1000.0) * voltageV
        return LiveSensorTelemetry(
            batteryPercent = sample.batteryLevelPercent,
            isCharging = sample.isCharging,
            currentMa = currentMa,
            powerWatts = watts,
            voltageVolts = voltageV,
            temperatureCelsius = sample.temperatureCelsius
        )
    }

    private fun isRelevantApp(item: OverviewAppItem): Boolean {
        return item.sharePercent >= 0.01f ||
            item.displayMah >= 5.0 ||
            (item.foregroundTimeMs >= 60_000L && item.displayMah >= 1.0) ||
            item.anomaly != null
    }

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
        baselines: Map<String, AppBaseline>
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

            // When filter is ALL or FOREGROUND, displayTimeMs is Screen Time (foregroundTimeMs);
            // when filter is BACKGROUND/WIFI/MOBILE, it reflects that selected context.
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
            val isNormal = anomaly == null && baseline != null && !baseline.isCategoryFallback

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
                isNormalRange = isNormal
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
            item.copy(
                sharePercent = share,
                displayPercent = (share * 100f).roundToInt().coerceIn(0, 100)
            )
        }
    }

    private data class FilterBundle(
        val range: TimeRange,
        val custom: Pair<String, String>?,
        val filter: UsageFilter,
        val powerCtx: PowerContextFilter,
        val sortBy: AppSortBy,
        val showMinor: Boolean
    )

    private data class MetaBundle(
        val isRefreshing: Boolean,
        val hasUsageAccess: Boolean,
        val telemetry: LiveSensorTelemetry,
        val anomalies: Map<String, AnomalyFinding>,
        val baselines: Map<String, AppBaseline>,
        val feedback: String?
    )

    class Factory(private val container: AkkuAppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = OverviewViewModel(container) as T
    }
}
