package com.akku.tracker.ui.screens.dashboard

import androidx.compose.runtime.Immutable
import com.akku.tracker.domain.model.AppUsageColorGroup
import com.akku.tracker.domain.model.CalibrationProgress
import com.akku.tracker.domain.model.CapacitySource
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.domain.model.ChargingWearSummary
import com.akku.tracker.domain.model.CorrelatedEventFinding
import com.akku.tracker.domain.model.DeviceEventRecord
import com.akku.tracker.domain.model.DeviceStateTimeline
import com.akku.tracker.domain.model.IdleLogEntry
import com.akku.tracker.domain.model.InstantBatteryReport
import com.akku.tracker.ui.components.DualBarDayPoint
import com.akku.tracker.ui.components.LineSeriesPoint

sealed interface BentoPopup {
    data object BatteryInfo : BentoPopup
    data object CurrentSession : BentoPopup
    data object BatteryHealth : BentoPopup
    data object WeeklySummary : BentoPopup
    data object CurrentFlow : BentoPopup
    data object Temperature : BentoPopup
    data class AppDetail(val packageName: String) : BentoPopup
    data object AlertsAndTile : BentoPopup
    data object ExportAndBackup : BentoPopup
    data object GeneralSettings : BentoPopup
    data object BatteryTips : BentoPopup
    data object WearExplanation : BentoPopup
}

sealed interface BentoSubmenu {
    data object None : BentoSubmenu
    data object AllApps : BentoSubmenu
    data object ShizukuActions : BentoSubmenu
    data object DiagnosticsLog : BentoSubmenu
    data object Overlays : BentoSubmenu
    data object DeviceEvents : BentoSubmenu
    data object IdleLog : BentoSubmenu
    data object BluetoothDevices : BentoSubmenu
}

@Immutable
sealed interface AiReportUiState {
    data object Idle : AiReportUiState
    data object Generating : AiReportUiState
    data class Generated(val text: String, val providerName: String, val languageTag: String) : AiReportUiState
    data class ComingSoon(val languageTag: String) : AiReportUiState
}

@Immutable
data class HourlyCategorySegment(
    val category: AppUsageColorGroup,
    val mah: Double,
    val packages: Set<String>
)

@Immutable
data class HourlyCategoryBar(
    val timestampHour: Long,
    val label: String,
    val totalMah: Double,
    val segments: List<HourlyCategorySegment>,
    val mahByPackage: Map<String, Double>
)

@Immutable
data class BentoHealthAndSessionSummary(
    val estimatedCapacityMah: Double = 5000.0,
    val designCapacityMah: Double = 5000.0,
    val capacitySource: CapacitySource = CapacitySource.DEFAULT,
    val calibration: CalibrationProgress = CalibrationProgress(),
    val healthPercent: Int = 100,
    val cycleCount: Double = 0.0,
    val batteryScore: Int? = null,
    val sessionPercentDelta: Int = 0,
    val sessionMahDelta: Double = 0.0,
    val sessionDurationMs: Long = 0L,
    val sessionRatePercentPerHour: Double = 0.0,
    val sessionScreenOnMs: Long = 0L,
    val sessionScreenOffMs: Long = 0L,
    val sessionScreenOnMah: Double = 0.0,
    val sessionScreenOffMah: Double = 0.0,
    val sessionDeepSleepMs: Long = 0L,
    val sessionAwakeOffMs: Long = 0L,
    val last24hUsedPercent: Int = 0,
    val last24hChargedPercent: Int = 0,
    val lastHourDeltaPercent: Int = 0,
    val onBatteryMahTotal: Double = 0.0,
    val onChargerMahTotal: Double = 0.0,
    val minTempCelsius: Float = 28.0f,
    val maxTempCelsius: Float = 33.0f,
    val currentSeries: List<LineSeriesPoint> = emptyList(),
    val tempSeries: List<LineSeriesPoint> = emptyList(),
    val socSeries: List<LineSeriesPoint> = emptyList(),
    val healthSeries: List<LineSeriesPoint> = emptyList(),
    val weeklyDualBars: List<DualBarDayPoint> = emptyList(),
    val totalChargedPercentWeek: Int = 0,
    val totalDischargedPercentWeek: Int = 0,
    val chargingSessions: List<ChargingSession> = emptyList(),
    val wearSummary: ChargingWearSummary = ChargingWearSummary(),
    val stateTimeline: DeviceStateTimeline = DeviceStateTimeline(),
    val correlatedFindings: List<CorrelatedEventFinding> = emptyList(),
    val instantReport: InstantBatteryReport = InstantBatteryReport(),
    val aiReportState: AiReportUiState = AiReportUiState.Idle,
    val deviceEvents: List<DeviceEventRecord> = emptyList(),
    val idleLogs: List<IdleLogEntry> = emptyList()
)
