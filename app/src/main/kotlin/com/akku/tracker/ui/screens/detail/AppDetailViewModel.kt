package com.akku.tracker.ui.screens.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.domain.engine.BaselineEngine
import com.akku.tracker.domain.model.AppBaseline
import com.akku.tracker.domain.model.AppCategory
import com.akku.tracker.domain.model.AppVersionRecord
import com.akku.tracker.domain.model.DailyAppStat
import com.akku.tracker.ui.components.ChartBarPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class AppDetailUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val packageName: String = "",
    val appLabel: String = "",
    val latestVersionName: String? = null,
    val isUninstalled: Boolean = false,
    val totalOnBatteryMah: Double = 0.0,
    val totalOnChargerMah: Double = 0.0,
    val totalFgTimeMs: Long = 0L,
    val totalBgTimeMs: Long = 0L,
    val totalWakelockMs: Long = 0L,
    val fgMahPerHour: Double = 0.0,
    val backgroundSharePercent: Int = 0,
    val wifiSharePercent: Int = 0,
    val mobileSharePercent: Int = 0,
    val baseline: AppBaseline? = null,
    val versions: List<AppVersionRecord> = emptyList(),
    val trendPoints: List<ChartBarPoint> = emptyList(),
    val shizukuReady: Boolean = false,
    val actionFeedback: String? = null
)

class AppDetailViewModel(
    private val packageName: String,
    private val container: AkkuAppContainer
) : ViewModel() {

    private val baselineEngine = BaselineEngine()
    private val feedbackFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<AppDetailUiState> = combine(
        container.batteryRepository.observeAppHistory(packageName),
        container.batteryRepository.observeAppVersions(packageName),
        container.shizukuBridge.availabilityFlow,
        feedbackFlow
    ) { history, versions, shizukuAvailability, feedback ->
        buildState(history, versions, shizukuAvailability == ShizukuAvailability.READY, feedback)
    }.catch { err ->
        emit(AppDetailUiState(isLoading = false, errorMessage = err.message ?: "Error", packageName = packageName))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppDetailUiState(isLoading = true, packageName = packageName)
    )

    fun forceStop() {
        viewModelScope.launch {
            feedbackFlow.value = container.shizukuPowerActionsManager.forceStopApp(packageName).detail
        }
    }

    fun setStandbyBucket(bucket: String) {
        viewModelScope.launch {
            feedbackFlow.value = container.shizukuPowerActionsManager.setStandbyBucket(packageName, bucket).detail
        }
    }

    fun restrictBackground() {
        viewModelScope.launch {
            feedbackFlow.value = container.shizukuPowerActionsManager.restrictBackground(packageName, true).detail
        }
    }

    fun clearFeedback() {
        feedbackFlow.value = null
    }

    private fun buildState(
        history: List<DailyAppStat>,
        versions: List<AppVersionRecord>,
        shizukuReady: Boolean,
        feedback: String?
    ): AppDetailUiState {
        val installedMeta = container.appsInspector.inspectAll()[packageName]
        val isUninstalled = installedMeta == null || history.any { it.isUninstalled }
        val label = installedMeta?.label ?: history.lastOrNull()?.appLabelCache ?: packageName
        val category = installedMeta?.category ?: AppCategory.UNDEFINED
        val latestVer = installedMeta?.versionName?.takeIf { it.isNotBlank() }
            ?: versions.firstOrNull()?.versionName?.takeIf { it.isNotBlank() }

        val onBatteryFg = history.sumOf { it.foregroundMah }
        val onBatteryBg = history.sumOf { it.backgroundMah }
        val onCharger = history.sumOf { it.chargingFgMah + it.chargingBgMah }
        val totalOnBattery = onBatteryFg + onBatteryBg
        val fgMs = history.sumOf { it.foregroundTimeMs }
        val bgMs = history.sumOf { it.backgroundTimeMs }
        val wlMs = history.sumOf { it.wakelockTimeMs }
        val wifiMs = history.sumOf { it.wifiTimeMs }
        val mobileMs = history.sumOf { it.mobileTimeMs }

        val fgHours = fgMs / 3_600_000.0
        val fgRate = if (fgHours >= 0.05) onBatteryFg / fgHours else 0.0
        val bgShare = if (totalOnBattery > 0.0) ((onBatteryBg / totalOnBattery) * 100.0).toInt().coerceIn(0, 100) else 0
        val totalNet = wifiMs + mobileMs
        val wifiPct = if (totalNet > 0L) ((wifiMs.toDouble() / totalNet) * 100.0).toInt().coerceIn(0, 100) else 0
        val mobilePct = if (totalNet > 0L) (100 - wifiPct).coerceIn(0, 100) else 0

        val baseline = baselineEngine.computeBaseline(packageName, category, history.takeLast(30))
        val points = history.takeLast(14).map {
            ChartBarPoint(
                label = it.date.takeLast(5),
                primaryValue = it.foregroundMah,
                secondaryValue = it.backgroundMah
            )
        }

        return AppDetailUiState(
            isLoading = false,
            errorMessage = null,
            packageName = packageName,
            appLabel = label,
            latestVersionName = latestVer,
            isUninstalled = isUninstalled,
            totalOnBatteryMah = totalOnBattery,
            totalOnChargerMah = onCharger,
            totalFgTimeMs = fgMs,
            totalBgTimeMs = bgMs,
            totalWakelockMs = wlMs,
            fgMahPerHour = fgRate,
            backgroundSharePercent = bgShare,
            wifiSharePercent = wifiPct,
            mobileSharePercent = mobilePct,
            baseline = baseline,
            versions = versions,
            trendPoints = points,
            shizukuReady = shizukuReady,
            actionFeedback = feedback
        )
    }

    class Factory(
        private val packageName: String,
        private val container: AkkuAppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AppDetailViewModel(packageName, container) as T
    }
}
