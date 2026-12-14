package com.akku.tracker.ui.screens.overview

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.data.db.AggregatedAppUsageRow
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.domain.model.AnomalyFinding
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
import kotlin.math.roundToInt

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
    val sharePercent: Float = 0f,
    val displayPercent: Int = 0
)

@Immutable
data class OverviewUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val timeRange: TimeRange = TimeRange.DAYS_7,
    val customStartDate: String? = null,
    val customEndDate: String? = null,
    val usageFilter: UsageFilter = UsageFilter.ALL,
    val powerContext: PowerContextFilter = PowerContextFilter.ON_BATTERY,
    val sortBy: AppSortBy = AppSortBy.MAH,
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
    private val sortByFlow = MutableStateFlow(AppSortBy.MAH)
    private val showMinorAppsFlow = MutableStateFlow(false)
    private val anomaliesFlow = MutableStateFlow<Map<String, AnomalyFinding>>(emptyMap())
    private val feedbackFlow = MutableStateFlow<String?>(null)
    private val isRefreshingFlow = MutableStateFlow(false)

    private val dateBoundsFlow = combine(timeRangeFlow, customDatesFlow) { range, custom ->
        resolveDateBounds(range, custom)
    }

    private val appsDataFlow = dateBoundsFlow.flatMapLatest { (start, end) ->
        container.batteryRepository.observeAggregatedApps(start, end)
    }

    private val chartDataFlow = dateBoundsFlow.flatMapLatest { (start, end) ->
        container.batteryRepository.observeDailySeries(start, end)
    }

    val uiState: StateFlow<OverviewUiState> = combine(
        timeRangeFlow,
        customDatesFlow,
        usageFilterFlow,
        powerContextFlow,
        sortByFlow,
        showMinorAppsFlow,
        appsDataFlow,
        chartDataFlow,
        container.preferencesRepository.preferencesFlow,
        container.preferencesRepository.etaCacheFlow,
        container.shizukuBridge.availabilityFlow,
        anomaliesFlow,
        feedbackFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val range = values[0] as TimeRange
        @Suppress("UNCHECKED_CAST")
        val custom = values[1] as Pair<String, String>?
        val filter = values[2] as UsageFilter
        val powerCtx = values[3] as PowerContextFilter
        val sortBy = values[4] as AppSortBy
        val showMinor = values[5] as Boolean
        @Suppress("UNCHECKED_CAST")
        val rawApps = values[6] as List<AggregatedAppUsageRow>
        @Suppress("UNCHECKED_CAST")
        val series = values[7] as List<com.akku.tracker.data.db.DailyEnergyPointRow>
        val prefs = values[8] as com.akku.tracker.data.prefs.UserPreferences
        val etaCache = values[9] as EtaSnapshotCache?
        val shizukuAvailability = values[10] as ShizukuAvailability
        @Suppress("UNCHECKED_CAST")
        val anomalies = values[11] as Map<String, AnomalyFinding>
        val feedback = values[12] as String?

        val allItems = buildAppItems(rawApps, filter, powerCtx, sortBy, anomalies)
        val relevantItems = allItems.filter { isRelevantApp(it) }
        val hiddenCount = (allItems.size - relevantItems.size).coerceAtLeast(0)
        val displayedApps = when {
            showMinor -> allItems
            relevantItems.isNotEmpty() -> relevantItems
            else -> allItems.take(10)
        }

        val totalMah = allItems.sumOf { it.displayMah }
        val sotMs = series.sumOf { it.foregroundTimeMs }
        val screenOffMah = rawApps.sumOf {
            when (powerCtx) {
                PowerContextFilter.ON_BATTERY -> it.backgroundMah
                PowerContextFilter.ON_CHARGER -> it.chargingBgMah
                PowerContextFilter.ALL -> it.backgroundMah + it.chargingBgMah
            }
        }
        val capMah = prefs.designCapacityMah.coerceAtLeast(1000.0)
        val pctOfCap = ((totalMah / capMah) * 100.0).toInt()

        val chartPoints = series.takeLast(14).map { point ->
            val primary = when (powerCtx) {
                PowerContextFilter.ON_BATTERY -> point.onBatteryMah
                PowerContextFilter.ON_CHARGER -> point.onChargerMah
                PowerContextFilter.ALL -> point.onBatteryMah
            }
            val secondary = if (powerCtx == PowerContextFilter.ALL) point.onChargerMah else 0.0
            ChartBarPoint(
                label = point.date.takeLast(5),
                primaryValue = primary,
                secondaryValue = secondary
            )
        }

        OverviewUiState(
            isLoading = false,
            errorMessage = null,
            timeRange = range,
            customStartDate = custom?.first,
            customEndDate = custom?.second,
            usageFilter = filter,
            powerContext = powerCtx,
            sortBy = sortBy,
            showMinorApps = showMinor,
            hiddenMinorAppsCount = hiddenCount,
            totalMah = totalMah,
            totalPercentOfCapacity = pctOfCap,
            screenOnTimeMs = sotMs,
            screenOffDrainMah = screenOffMah,
            activeSource = prefs.lastActiveSource,
            lastSnapshotMillis = prefs.lastSnapshotMillis,
            fallbackReason = prefs.lastFallbackReason,
            shizukuReady = shizukuAvailability == ShizukuAvailability.READY,
            etaCache = etaCache,
            chartPoints = chartPoints,
            apps = displayedApps,
            actionFeedback = feedback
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
        }
    }

    fun triggerManualSnapshot() {
        if (isRefreshingFlow.value) return
        viewModelScope.launch {
            isRefreshingFlow.value = true
            container.shizukuBridge.awaitAvailability()
            val result = container.snapshotCoordinator.runSnapshot("manual_refresh")
            if (result.isFailure) {
                feedbackFlow.value = result.exceptionOrNull()?.message
            }
            refreshAnomaliesOnly()
            isRefreshingFlow.value = false
        }
    }

    fun seedDemoData() {
        viewModelScope.launch {
            container.batteryRepository.seedDemoHistoryIfEmpty(force = true)
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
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

    private fun isRelevantApp(item: OverviewAppItem): Boolean {
        return item.sharePercent >= 0.01f ||
            item.displayMah >= 5.0 ||
            (item.displayTimeMs >= 60_000L && item.displayMah >= 1.0) ||
            item.anomaly != null
    }

    private fun refreshAnomaliesAndSnapshot() {
        viewModelScope.launch {
            container.shizukuBridge.awaitAvailability()
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
            refreshAnomaliesOnly()
        }
    }

    private suspend fun refreshAnomaliesOnly() {
        val (_, anomalies) = container.batteryRepository.computeBaselinesAndAnomalies(35)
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
        anomalies: Map<String, AnomalyFinding>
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
                UsageFilter.ALL -> row.foregroundTimeMs + row.backgroundTimeMs
                UsageFilter.FOREGROUND -> row.foregroundTimeMs
                UsageFilter.BACKGROUND -> row.backgroundTimeMs
                UsageFilter.WIFI -> row.wifiTimeMs
                UsageFilter.MOBILE -> row.mobileTimeMs
            }

            if (displayMah <= 0.05 && displayTimeMs <= 0L) return@mapNotNull null

            val totalEnergy = (fgMah + bgMah).coerceAtLeast(0.001)
            val bgShare = ((bgMah / totalEnergy) * 100.0).toInt().coerceIn(0, 100)
            val fgHours = row.foregroundTimeMs / 3_600_000.0
            val rate = if (fgHours >= 0.05) fgMah / fgHours else 0.0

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
                anomaly = anomalies[row.packageName]
            )
        }

        val totalSum = rawItems.sumOf { it.displayMah }.coerceAtLeast(1.0)
        val sorted = when (sortBy) {
            AppSortBy.MAH -> rawItems.sortedByDescending { it.displayMah }
            AppSortBy.TIME -> rawItems.sortedByDescending { it.displayTimeMs }
            AppSortBy.BACKGROUND_SHARE -> rawItems.sortedByDescending { it.backgroundSharePercent }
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

    class Factory(private val container: AkkuAppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = OverviewViewModel(container) as T
    }
}
