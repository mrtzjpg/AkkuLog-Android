package com.akku.tracker.ui.screens.health

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.domain.engine.BatteryWearEngine
import com.akku.tracker.domain.engine.DrainCauseCorrelator
import com.akku.tracker.domain.engine.InstantBatteryReportEngine
import com.akku.tracker.domain.model.BatteryHealthRecord
import com.akku.tracker.domain.model.CalibrationProgress
import com.akku.tracker.domain.model.CapacitySource
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.domain.model.DailyAppStat
import com.akku.tracker.domain.model.DeviceEventRecord
import com.akku.tracker.domain.model.IdleLogEntry
import com.akku.tracker.domain.model.HourlyAppStat
import com.akku.tracker.domain.model.HourlyDeviceStat
import com.akku.tracker.domain.model.InstantBatteryReport
import com.akku.tracker.domain.model.TelemetrySample
import com.akku.tracker.system.AiReportResult
import com.akku.tracker.ui.components.ChartBarPoint
import com.akku.tracker.ui.components.DualBarDayPoint
import com.akku.tracker.ui.components.LineSeriesPoint
import com.akku.tracker.ui.screens.dashboard.AiReportUiState
import com.akku.tracker.ui.screens.dashboard.BentoHealthAndSessionSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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

    private val correlator = DrainCauseCorrelator()
    private val wearEngine = BatteryWearEngine()
    private val reportEngine = InstantBatteryReportEngine()
    private val aiReportStateFlow = MutableStateFlow<AiReportUiState>(AiReportUiState.Idle)

    private data class ExtraTelemetryBundle(
        val samples: List<TelemetrySample>,
        val hourlyApps: List<HourlyAppStat>,
        val dailyApps: List<DailyAppStat>,
        val deviceEvents: List<DeviceEventRecord>,
        val idleLogs: List<IdleLogEntry>
    )

    private val telemetryAndAppsFlow = combine(
        container.batteryRepository.observeTelemetrySamplesSince(hoursBack = 168),
        container.batteryRepository.observeHourlyAppStatsSince(hoursBack = 168),
        container.batteryRepository.observeDailyStatsSince(daysBack = 14),
        container.batteryRepository.observeDeviceEvents(400),
        container.batteryRepository.observeIdleLogs(300)
    ) { samples, hourlyApps, dailyApps, events, idleLogs ->
        ExtraTelemetryBundle(samples, hourlyApps, dailyApps, events, idleLogs)
    }

    val uiState: StateFlow<BatteryHealthUiState> = combine(
        container.batteryRepository.observeBatteryHealthLogs(),
        container.batteryRepository.observeChargingSessions(),
        container.batteryRepository.observeHourlyDeviceStats(daysBack = 14),
        container.batteryRepository.observeLifetimeContextSplit(),
        container.preferencesRepository.preferencesFlow,
        telemetryAndAppsFlow,
        aiReportStateFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val healthLogs = values[0] as List<BatteryHealthRecord>
        @Suppress("UNCHECKED_CAST")
        val sessions = values[1] as List<ChargingSession>
        @Suppress("UNCHECKED_CAST")
        val hourly = values[2] as List<HourlyDeviceStat>
        val contextSplit = values[3] as com.akku.tracker.data.db.ContextEnergySplitRow
        val prefs = values[4] as com.akku.tracker.data.prefs.UserPreferences
        @Suppress("UNCHECKED_CAST")
        val extraBundle = values[5] as ExtraTelemetryBundle
        val telemetrySamples = extraBundle.samples
        val hourlyApps = extraBundle.hourlyApps
        val dailyApps = extraBundle.dailyApps
        val aiReportState = values[6] as AiReportUiState

        val latest = healthLogs.firstOrNull()
        val designMah = prefs.effectiveDesignCapacityMah
        val estimatedMah = prefs.hardwareFullCapacityMah ?: latest?.estimatedFullCapacityMah ?: designMah
        val healthPct = ((estimatedMah / designMah.coerceAtLeast(1000.0)) * 100.0).toInt().coerceIn(1, 100)

        val zone = ZoneId.systemDefault()
        val qualifyingCharges = sessions.count {
            it.isCompleted && (it.endLevel - it.startLevel) >= 20 && it.chargedMah > 200.0
        }
        val hasVerifiedHardwareCap = prefs.hardwareFullCapacityMah != null &&
            prefs.capacitySource in setOf(CapacitySource.SYSFS_DIRECT, CapacitySource.SHIZUKU_SYSFS)
        val observedUsageDays = hourly
            .map { Instant.ofEpochMilli(it.timestampHour).atZone(zone).toLocalDate() }
            .distinct()
            .size
            .coerceAtLeast(dailyApps.map { it.date }.distinct().size)

        val calibration = CalibrationProgress(
            completedQualifyingCharges = qualifyingCharges,
            requiredQualifyingCharges = 3,
            minChargeDeltaPercent = 20,
            hasVerifiedHardwareCapacity = hasVerifiedHardwareCap,
            observedUsageDays = observedUsageDays,
            requiredUsageDays = 3
        )

        val liveSample = container.hardwareSampler.sample(designMah)
        val liveMa = (abs(liveSample.currentMicroAmps) / 1000.0).roundToInt()
        val liveV = liveSample.voltageMilliVolts / 1000.0
        val liveW = (liveMa / 1000.0) * liveV

        val recentHours = hourly.takeLast(24)
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

        val tempPoints = recentHours.takeLast(16).map {
            val h = Instant.ofEpochMilli(it.timestampHour).atZone(zone).hour
            ChartBarPoint(label = "${h}h", primaryValue = it.avgTempCelsius.toDouble())
        }

        val tempSeries = if (telemetrySamples.size >= 4) {
            telemetrySamples.takeLast(24).map { s ->
                LineSeriesPoint(Instant.ofEpochMilli(s.timestampMillis).atZone(zone).toLocalTime().format(timeFmt), s.tempCelsius)
            }
        } else {
            recentHours.takeLast(16).map {
                LineSeriesPoint("${Instant.ofEpochMilli(it.timestampHour).atZone(zone).hour}h", it.avgTempCelsius)
            }.ifEmpty {
                listOf(LineSeriesPoint("Now", liveSample.temperatureCelsius), LineSeriesPoint("Now", liveSample.temperatureCelsius))
            }
        }

        val currentSeries = if (telemetrySamples.size >= 4) {
            telemetrySamples.takeLast(24).map { s ->
                LineSeriesPoint(Instant.ofEpochMilli(s.timestampMillis).atZone(zone).toLocalTime().format(timeFmt), abs(s.currentMa).toFloat())
            }
        } else {
            recentHours.takeLast(16).map {
                val h = Instant.ofEpochMilli(it.timestampHour).atZone(zone).hour
                val totalMs = (it.screenOnMs + it.screenOffMs).coerceAtLeast(1L)
                val estMa = ((it.screenOnMah + it.screenOffMah) / (totalMs / 3_600_000.0)).toFloat().coerceIn(30f, 3500f)
                LineSeriesPoint("${h}h", if (estMa > 35f) estMa else liveMa.toFloat())
            }.ifEmpty {
                listOf(LineSeriesPoint("Now", liveMa.toFloat()), LineSeriesPoint("Now", liveMa.toFloat()))
            }
        }

        val healthSeries = healthLogs.take(12).asReversed().mapIndexed { idx, rec ->
            val pct = ((rec.estimatedFullCapacityMah / rec.designCapacityMah.coerceAtLeast(1000.0)) * 100.0).toFloat().coerceIn(75f, 100f)
            LineSeriesPoint("#${idx + 1}", pct)
        }.ifEmpty { listOf(LineSeriesPoint("Now", healthPct.toFloat())) }

        val minTemp = telemetrySamples.takeLast(48).minOfOrNull { it.tempCelsius }
            ?: recentHours.minOfOrNull { it.avgTempCelsius } ?: liveSample.temperatureCelsius
        val maxTemp = telemetrySamples.takeLast(48).maxOfOrNull { it.tempCelsius }
            ?: recentHours.maxOfOrNull { it.avgTempCelsius } ?: liveSample.temperatureCelsius

        val today = LocalDate.now(zone)
        val hoursByDate = hourly.groupBy { Instant.ofEpochMilli(it.timestampHour).atZone(zone).toLocalDate() }
        val sessionsByDate = sessions.groupBy { Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() }

        val dualBars = (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val dayLabel = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2)
            val disMah = hoursByDate[d].orEmpty().filter { !it.isCharging }.sumOf { it.screenOnMah + it.screenOffMah }
            val disPct = ((disMah / estimatedMah.coerceAtLeast(1000.0)) * 100.0).toFloat().coerceIn(0f, 200f)
            val chgPct = sessionsByDate[d].orEmpty().sumOf { (it.endLevel - it.startLevel).coerceAtLeast(0) }.toFloat().coerceIn(0f, 200f)
            DualBarDayPoint(dayLabel = dayLabel, chargedPercent = chgPct, dischargedPercent = disPct)
        }

        val todayHours = hoursByDate[today].orEmpty()
        val sessionScreenOnMs = todayHours.sumOf { it.screenOnMs }
        val sessionScreenOffMs = todayHours.sumOf { it.screenOffMs }
        val sessionMah = todayHours.filter { !it.isCharging }.sumOf { it.screenOnMah + it.screenOffMah }
        val sessionPct = ((sessionMah / estimatedMah.coerceAtLeast(1000.0)) * 100.0).roundToInt()
        val totalSessionHours = ((sessionScreenOnMs + sessionScreenOffMs) / 3_600_000.0).coerceAtLeast(0.1)
        val sessionRatePct = sessionPct / totalSessionHours

        val correlatedFindings = correlator.analyze(
            samples = telemetrySamples,
            hourlyApps = hourlyApps,
            labelResolver = { pkg -> container.appsInspector.resolveLabel(pkg) }
        )

        val instantReport: InstantBatteryReport = reportEngine.buildWeeklyReport(
            hourlyStats = hourly,
            dailyApps = dailyApps,
            sessions = sessions,
            findings = correlatedFindings,
            designCapacityMah = designMah,
            calibration = calibration,
            zoneId = zone
        )

        val nowMs = System.currentTimeMillis()
        val wearSummary = wearEngine.summarizeSessions(sessions, zone)
        val last24hStart = nowMs - 24 * 3_600_000L
        val stateTimeline = wearEngine.buildStateTimeline(telemetrySamples, last24hStart, nowMs)

        val todayOnMah = todayHours.filter { !it.isCharging }.sumOf { it.screenOnMah }
        val todayOffMah = todayHours.filter { !it.isCharging }.sumOf { it.screenOffMah }
        val samplesTodayOff = telemetrySamples.filter {
            it.timestampMillis >= today.atStartOfDay(zone).toInstant().toEpochMilli() && !it.isScreenOn
        }
        val idleRatio = if (samplesTodayOff.isNotEmpty()) {
            (samplesTodayOff.count { it.isDeviceIdleMode }.toDouble() / samplesTodayOff.size).coerceIn(0.15, 0.92)
        } else 0.72
        val deepSleepMs = (sessionScreenOffMs * idleRatio).toLong()
        val awakeOffMs = (sessionScreenOffMs - deepSleepMs).coerceAtLeast(0L)

        val last24hHours = hourly.filter { it.timestampHour >= last24hStart }
        val last24hUsedPct = ((last24hHours.filter { !it.isCharging }.sumOf { it.screenOnMah + it.screenOffMah } / estimatedMah.coerceAtLeast(1000.0)) * 100.0).roundToInt()
        val last24hChgPct = sessions.filter { it.endTime >= last24hStart }.sumOf { (it.endLevel - it.startLevel).coerceAtLeast(0) }
        val lastHourSample = telemetrySamples.lastOrNull { it.timestampMillis <= nowMs - 3_600_000L }
        val lastHourDeltaPct = if (lastHourSample != null) (liveSample.batteryLevelPercent - lastHourSample.batteryPercent) else 0

        val socSeries = telemetrySamples.filter { it.timestampMillis >= last24hStart }.takeLast(24).map { s ->
            LineSeriesPoint(Instant.ofEpochMilli(s.timestampMillis).atZone(zone).toLocalTime().format(timeFmt), s.batteryPercent.toFloat())
        }.ifEmpty {
            listOf(
                LineSeriesPoint("Now", liveSample.batteryLevelPercent.toFloat()),
                LineSeriesPoint("Now", liveSample.batteryLevelPercent.toFloat())
            )
        }

        val bentoSummary = BentoHealthAndSessionSummary(
            estimatedCapacityMah = estimatedMah,
            designCapacityMah = designMah,
            capacitySource = prefs.capacitySource,
            calibration = calibration,
            healthPercent = healthPct,
            cycleCount = prefs.hardwareCycleCount ?: latest?.cycleCount ?: 0.0,
            batteryScore = instantReport.score,
            sessionPercentDelta = sessionPct,
            sessionMahDelta = sessionMah,
            sessionDurationMs = sessionScreenOnMs + sessionScreenOffMs,
            sessionRatePercentPerHour = sessionRatePct,
            sessionScreenOnMs = sessionScreenOnMs,
            sessionScreenOffMs = sessionScreenOffMs,
            sessionScreenOnMah = todayOnMah,
            sessionScreenOffMah = todayOffMah,
            sessionDeepSleepMs = deepSleepMs,
            sessionAwakeOffMs = awakeOffMs,
            last24hUsedPercent = last24hUsedPct,
            last24hChargedPercent = last24hChgPct,
            lastHourDeltaPercent = lastHourDeltaPct,
            onBatteryMahTotal = contextSplit.onBatteryMah,
            onChargerMahTotal = contextSplit.onChargerMah,
            minTempCelsius = minTemp,
            maxTempCelsius = maxTemp,
            currentSeries = currentSeries,
            tempSeries = tempSeries,
            socSeries = socSeries,
            healthSeries = healthSeries,
            weeklyDualBars = dualBars,
            totalChargedPercentWeek = dualBars.sumOf { it.chargedPercent.toInt() },
            totalDischargedPercentWeek = dualBars.sumOf { it.dischargedPercent.toInt() },
            chargingSessions = sessions,
            wearSummary = wearSummary,
            stateTimeline = stateTimeline,
            correlatedFindings = correlatedFindings,
            instantReport = instantReport,
            aiReportState = aiReportState,
            deviceEvents = extraBundle.deviceEvents,
            idleLogs = extraBundle.idleLogs
        )

        BatteryHealthUiState(
            isLoading = false,
            errorMessage = null,
            estimatedCapacityMah = estimatedMah,
            designCapacityMah = designMah,
            healthPercent = healthPct,
            cycleCount = bentoSummary.cycleCount,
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

    fun requestAiReport() {
        val currentReport = uiState.value.bentoSummary.instantReport
        if (aiReportStateFlow.value is AiReportUiState.Generating) return
        viewModelScope.launch {
            aiReportStateFlow.value = AiReportUiState.Generating
            when (val res = container.aiReportController.generateAiReport(currentReport)) {
                is AiReportResult.Generated -> aiReportStateFlow.value = AiReportUiState.Generated(res.text, res.providerName, res.languageTag)
                is AiReportResult.NanoUnavailableComingSoon -> aiReportStateFlow.value = AiReportUiState.ComingSoon(res.languageTag)
            }
        }
    }

    fun resetAiReportState() { aiReportStateFlow.value = AiReportUiState.Idle }

    fun clearIdleLogs() {
        viewModelScope.launch { container.batteryRepository.clearIdleLogs() }
    }

    fun clearDeviceEvents() {
        viewModelScope.launch { container.batteryRepository.clearDeviceEvents() }
    }

    class Factory(private val container: AkkuAppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = BatteryHealthViewModel(container) as T
    }
}
