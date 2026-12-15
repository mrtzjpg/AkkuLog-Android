package com.akku.tracker.ui.screens.health

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.domain.model.BatteryHealthRecord
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.ui.components.ChartBarPoint
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class BatteryHealthUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val estimatedCapacityMah: Double = 5000.0,
    val designCapacityMah: Double = 5000.0,
    val healthPercent: Int = 100,
    val cycleCount: Double = 0.0,
    val currentTempCelsius: Float = 0f,
    val liveCurrentMa: Int = 0,
    val livePowerWatts: Double = 0.0,
    val liveVoltageVolts: Double = 0.0,
    val liveIsCharging: Boolean = false,
    val liveLevelPercent: Int = 0,
    val onBatteryMahTotal: Double = 0.0,
    val onChargerMahTotal: Double = 0.0,
    val temperatureTrend: List<ChartBarPoint> = emptyList(),
    val chargingSessions: List<ChargingSession> = emptyList()
)

class BatteryHealthViewModel(private val container: AkkuAppContainer) : ViewModel() {

    val uiState: StateFlow<BatteryHealthUiState> = combine(
        container.batteryRepository.observeBatteryHealthLogs(),
        container.batteryRepository.observeChargingSessions(),
        container.batteryRepository.observeHourlyDeviceStats(daysBack = 7),
        container.batteryRepository.observeLifetimeContextSplit(),
        container.preferencesRepository.preferencesFlow
    ) { healthLogs: List<BatteryHealthRecord>,
        sessions: List<ChargingSession>,
        hourly,
        contextSplit,
        prefs ->

        val latest = healthLogs.firstOrNull()
        val designMah = latest?.designCapacityMah ?: prefs.designCapacityMah
        val estimatedMah = latest?.estimatedFullCapacityMah ?: designMah
        val healthPct = ((estimatedMah / designMah.coerceAtLeast(1000.0)) * 100.0)
            .toInt()
            .coerceIn(1, 100)

        val liveSample = container.hardwareSampler.sample(designMah)
        val liveMa = (abs(liveSample.currentMicroAmps) / 1000.0).roundToInt()
        val liveV = liveSample.voltageMilliVolts / 1000.0
        val liveW = (liveMa / 1000.0) * liveV

        val tempPoints = hourly.takeLast(16).map {
            ChartBarPoint(
                label = "${java.time.Instant.ofEpochMilli(it.timestampHour).atZone(java.time.ZoneId.systemDefault()).hour}h",
                primaryValue = it.avgTempCelsius.toDouble()
            )
        }

        BatteryHealthUiState(
            isLoading = false,
            errorMessage = null,
            estimatedCapacityMah = estimatedMah,
            designCapacityMah = designMah,
            healthPercent = healthPct,
            cycleCount = latest?.cycleCount ?: 0.0,
            currentTempCelsius = liveSample.temperatureCelsius,
            liveCurrentMa = liveMa,
            livePowerWatts = liveW,
            liveVoltageVolts = liveV,
            liveIsCharging = liveSample.isCharging,
            liveLevelPercent = liveSample.batteryLevelPercent,
            onBatteryMahTotal = contextSplit.onBatteryMah,
            onChargerMahTotal = contextSplit.onChargerMah,
            temperatureTrend = tempPoints,
            chargingSessions = sessions
        )
    }.catch { err ->
        emit(BatteryHealthUiState(isLoading = false, errorMessage = err.message ?: "Error"))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BatteryHealthUiState(isLoading = true)
    )

    class Factory(private val container: AkkuAppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = BatteryHealthViewModel(container) as T
    }
}
