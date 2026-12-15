package com.akku.tracker.ui.screens.dashboard

import androidx.compose.runtime.Immutable
import com.akku.tracker.domain.model.ChargingSession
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
}

sealed interface BentoSubmenu {
    data object None : BentoSubmenu
    data object AllApps : BentoSubmenu
    data object ShizukuActions : BentoSubmenu
    data object DiagnosticsLog : BentoSubmenu
}

@Immutable
data class BentoHealthAndSessionSummary(
    val estimatedCapacityMah: Double = 5000.0,
    val designCapacityMah: Double = 5000.0,
    val healthPercent: Int = 100,
    val cycleCount: Double = 0.0,
    val batteryScore: Int = 85,
    val sessionPercentDelta: Int = 0,
    val sessionMahDelta: Double = 0.0,
    val sessionDurationMs: Long = 0L,
    val sessionRatePercentPerHour: Double = 0.0,
    val sessionScreenOnMs: Long = 0L,
    val sessionScreenOffMs: Long = 0L,
    val onBatteryMahTotal: Double = 0.0,
    val onChargerMahTotal: Double = 0.0,
    val minTempCelsius: Float = 28.0f,
    val maxTempCelsius: Float = 33.0f,
    val currentSeries: List<LineSeriesPoint> = emptyList(),
    val tempSeries: List<LineSeriesPoint> = emptyList(),
    val healthSeries: List<LineSeriesPoint> = emptyList(),
    val weeklyDualBars: List<DualBarDayPoint> = emptyList(),
    val totalChargedPercentWeek: Int = 0,
    val totalDischargedPercentWeek: Int = 0,
    val chargingSessions: List<ChargingSession> = emptyList()
)
