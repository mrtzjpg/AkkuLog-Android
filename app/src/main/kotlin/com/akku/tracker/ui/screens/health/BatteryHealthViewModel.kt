package com.akku.tracker.ui.screens.health

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.domain.model.BatteryHealthRecord
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.ui.components.ChartBarPoint
import com.akku.tracker.ui.components.DualBarDayPoint
import com.akku.tracker.ui.components.LineSeriesPoint
import com.akku.tracker.ui.screens.dashboard.BentoHealthAndSessionSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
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
    val chargingSessions: List<ChargingSession> = emptyList(),
    val bentoSummary: BentoHealthAndSessionSummary = BentoHealthAndSessionSummary()
)

class BatteryHealthViewModel(private val container: AkkuAppContainer) : ViewModel() {

    val uiState: StateFlow<BatteryHealthUiState> = combine(
        container.batteryRepository.observeBatteryHealthLogs(),
        container.batteryRepository.observeChargingSessions(),
        container.batteryRepository.observeHourlyDeviceStats(daysBack = 14),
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

        val zone = ZoneId.systemDefault()
        val recentHours = hourly.takeLast(24)

        val tempPoints = recentHours.takeLast(16).map {
            val h = Instant.ofEpochMilli(it.timestampHour).atZone(zone).hour
            ChartBarPoint(label = "${h}h", primaryValue = it.avgTempCelsius.toDouble())
        }

        val tempSeries = recentHours.takeLast(16).map {
            val h = Instant.ofEpochMilli(it.timestampHour).atZone(zone).hour
            LineSeriesPoint(label = "${h}h", value = it.avgTempCelsius)
        }.ifEmpty {
            listOf(
                LineSeriesPoint("Jetzt", liveSample.temperatureCelsius),
                LineSeriesPoint("Jetzt", liveSample.temperatureCelsius)
            )
        }

        val currentSeries = recentHours.takeLast(16).map {
            val h = Instant.ofEpochMilli(it.timestampHour).atZone(zone).hour
            val totalMs = (it.screenOnMs + it.screenOffMs).coerceAtLeast(1L)
            val estMa = ((it.screenOnMah + it.screenOffMah) / (totalMs / 3_600_000.0))
                .toFloat()
                .coerceIn(30f, 3500f)
            LineSeriesPoint(label = "${h}h", value = if (estMa > 35f) estMa else liveMa.toFloat())
        }.ifEmpty {
            listOf(
                LineSeriesPoint("Jetzt", liveMa.toFloat()),
                LineSeriesPoint("Jetzt", liveMa.toFloat())
            )
        }

        val healthSeries = healthLogs.take(12).asReversed().mapIndexed { idx, rec ->
            val pct = ((rec.estimatedFullCapacityMah / rec.designCapacityMah.coerceAtLeast(1000.0)) * 100.0)
                .toFloat()
                .coerceIn(75f, 100f)
            LineSeriesPoint(label = "#${idx + 1}", value = pct)
        }.ifEmpty {
            listOf(LineSeriesPoint("Heute", healthPct.toFloat()))
        }

        val minTemp = recentHours.minOfOrNull { it.avgTempCelsius } ?: liveSample.temperatureCelsius
        val maxTemp = recentHours.maxOfOrNull { it.avgTempCelsius } ?: liveSample.temperatureCelsius

        val today = LocalDate.now(zone)
        val hoursByDate = hourly.groupBy {
            Instant.ofEpochMilli(it.timestampHour).atZone(zone).toLocalDate()
        }
        val sessionsByDate = sessions.groupBy {
            Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate()
        }

        val dualBars = (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val dayLabel = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2)
            val dayHours = hoursByDate[d].orEmpty()
            val disMah = dayHours.filter { !it.isCharging }.sumOf { it.screenOnMah + it.screenOffMah }
            val disPct = ((disMah / estimatedMah.coerceAtLeast(1000.0)) * 100.0).toFloat().coerceIn(0f, 200f)
            val chgPct = sessionsByDate[d].orEmpty()
                .sumOf { (it.endLevel - it.startLevel).coerceAtLeast(0) }
                .toFloat()
                .coerceIn(0f, 200f)
            DualBarDayPoint(dayLabel = dayLabel, chargedPercent = chgPct, dischargedPercent = disPct)
        }

        val todayHours = hoursByDate[today].orEmpty()
        val sessionScreenOnMs = todayHours.sumOf { it.screenOnMs }
        val sessionScreenOffMs = todayHours.sumOf { it.screenOffMs }
        val sessionMah = todayHours.filter { !it.isCharging }.sumOf { it.screenOnMah + it.screenOffMah }
        val sessionPct = ((sessionMah / estimatedMah.coerceAtLeast(1000.0)) * 100.0).roundToInt()
        val totalSessionHours = ((sessionScreenOnMs + sessionScreenOffMs) / 3_600_000.0).coerceAtLeast(0.1)
        val sessionRatePct = sessionPct / totalSessionHours

        // Compute intuitive 0..100 weekly battery care score from health, temperature & deep discharge behavior
        val tempPenalty = ((maxTemp - 36f).coerceAtLeast(0f) * 2.5f).roundToInt()
        val score = (healthPct - tempPenalty).coerceIn(55, 99)

        val bentoSummary = BentoHealthAndSessionSummary(
            estimatedCapacityMah = estimatedMah,
            designCapacityMah = designMah,
            healthPercent = healthPct,
            cycleCount = latest?.cycleCount ?: 0.0,
            batteryScore = score,
            sessionPercentDelta = sessionPct,
            sessionMahDelta = sessionMah,
            sessionDurationMs = sessionScreenOnMs + sessionScreenOffMs,
            sessionRatePercentPerHour = sessionRatePct,
            sessionScreenOnMs = sessionScreenOnMs,
            sessionScreenOffMs = sessionScreenOffMs,
            onBatteryMahTotal = contextSplit.onBatteryMah,
            onChargerMahTotal = contextSplit.onChargerMah,
            minTempCelsius = minTemp,
            maxTempCelsius = maxTemp,
            currentSeries = currentSeries,
            tempSeries = tempSeries,
            healthSeries = healthSeries,
            weeklyDualBars = dualBars,
            totalChargedPercentWeek = dualBars.sumOf { it.chargedPercent.toInt() },
            totalDischargedPercentWeek = dualBars.sumOf { it.dischargedPercent.toInt() },
            chargingSessions = sessions
        )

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
            chargingSessions = sessions,
            bentoSummary = bentoSummary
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
