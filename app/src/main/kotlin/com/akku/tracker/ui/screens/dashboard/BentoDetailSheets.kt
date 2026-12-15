package com.akku.tracker.ui.screens.dashboard

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import com.akku.tracker.domain.model.ThermalDrainCause
import com.akku.tracker.ui.components.LivePulseDot
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.IconButton
import com.akku.tracker.domain.engine.LiveTelemetryWindowEngine
import com.akku.tracker.domain.model.BackgroundLiveTrackingMode
import com.akku.tracker.domain.model.CurrentFlowDirection
import com.akku.tracker.domain.model.LiveChartWindow
import com.akku.tracker.ui.components.GapAwareLiveCurrentChart
import com.akku.tracker.ui.components.WeeklyDrainHeatmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.ProviderMode
import com.akku.tracker.ui.components.AppIcon
import com.akku.tracker.ui.components.CircularRingGauge
import com.akku.tracker.ui.components.DualChargeDischargeChart
import com.akku.tracker.ui.components.HealthScatterTrendChart
import com.akku.tracker.ui.components.LineAreaChart
import com.akku.tracker.ui.components.LineSeriesPoint
import com.akku.tracker.ui.components.UsageTrendChart
import com.akku.tracker.ui.screens.detail.AppDetailViewModel
import com.akku.tracker.ui.screens.overview.OverviewUiState
import com.akku.tracker.ui.screens.settings.SettingsUiState
import com.akku.tracker.ui.theme.BatteryChargeGreen
import com.akku.tracker.ui.theme.BatteryChargeGreenDark
import com.akku.tracker.ui.theme.BatteryDischargeCoral
import com.akku.tracker.ui.theme.BatteryDischargeCoralDark
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.ListItemCardShape
import com.akku.tracker.ui.theme.PillShape
import com.akku.tracker.ui.theme.tabular
import com.akku.tracker.ui.util.formatClockTime
import com.akku.tracker.ui.util.formatDateTime
import com.akku.tracker.ui.util.formatDurationMinutes
import com.akku.tracker.ui.util.formatDurationMs
import com.akku.tracker.ui.util.formatMah
import com.akku.tracker.ui.util.formatMahPerHour
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BentoPopupHost(
    popup: BentoPopup,
    overviewState: OverviewUiState,
    healthSummary: BentoHealthAndSessionSummary,
    settingsState: SettingsUiState,
    appDetailViewModel: AppDetailViewModel?,
    onDismiss: () -> Unit,
    onSelectEtaMode: (EtaMode) -> Unit,
    onSetProviderMode: (ProviderMode) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onSetSnapshotInterval: (Int) -> Unit,
    onSetLiveChargingNotif: (Boolean) -> Unit,
    onSetAnomalyAlerts: (Boolean) -> Unit,
    onSetTileOpensApp: (Boolean) -> Unit,
    onSetAmoledBlack: (Boolean) -> Unit,
    onSetAppLanguage: (String) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onRestoreJson: () -> Unit,
    onSeedDemo: () -> Unit,
    onResetTracking: () -> Unit,
    onSetManualCapacity: (Double) -> Unit = {},
    onResetManualCapacity: () -> Unit = {},
    onRequestAiReport: () -> Unit = {},
    onSetBackgroundLiveMode: (BackgroundLiveTrackingMode) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        BentoPopupContent(
            popup = popup,
            overviewState = overviewState,
            healthSummary = healthSummary,
            settingsState = settingsState,
            appDetailViewModel = appDetailViewModel,
            onSelectEtaMode = onSelectEtaMode,
            onSetProviderMode = onSetProviderMode,
            onRequestShizukuPermission = onRequestShizukuPermission,
            onRefreshPermissions = onRefreshPermissions,
            onOpenUsageAccess = onOpenUsageAccess,
            onSetSnapshotInterval = onSetSnapshotInterval,
            onSetLiveChargingNotif = onSetLiveChargingNotif,
            onSetAnomalyAlerts = onSetAnomalyAlerts,
            onSetTileOpensApp = onSetTileOpensApp,
            onSetAmoledBlack = onSetAmoledBlack,
            onSetAppLanguage = onSetAppLanguage,
            onExportCsv = onExportCsv,
            onExportJson = onExportJson,
            onRestoreJson = onRestoreJson,
            onSeedDemo = onSeedDemo,
            onResetTracking = onResetTracking,
            onSetManualCapacity = onSetManualCapacity,
            onResetManualCapacity = onResetManualCapacity,
            onRequestAiReport = onRequestAiReport,
            onSetBackgroundLiveMode = onSetBackgroundLiveMode
        )
    }
}

@Composable
fun BentoPopupContent(
    popup: BentoPopup,
    overviewState: OverviewUiState,
    healthSummary: BentoHealthAndSessionSummary,
    settingsState: SettingsUiState,
    appDetailViewModel: AppDetailViewModel?,
    onSelectEtaMode: (EtaMode) -> Unit,
    onSetProviderMode: (ProviderMode) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onSetSnapshotInterval: (Int) -> Unit,
    onSetLiveChargingNotif: (Boolean) -> Unit,
    onSetAnomalyAlerts: (Boolean) -> Unit,
    onSetTileOpensApp: (Boolean) -> Unit,
    onSetAmoledBlack: (Boolean) -> Unit,
    onSetAppLanguage: (String) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onRestoreJson: () -> Unit,
    onSeedDemo: () -> Unit,
    onResetTracking: () -> Unit,
    modifier: Modifier = Modifier,
    onSetManualCapacity: (Double) -> Unit = {},
    onResetManualCapacity: () -> Unit = {},
    onRequestAiReport: () -> Unit = {},
    onSetBackgroundLiveMode: (BackgroundLiveTrackingMode) -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
            when (popup) {
                BentoPopup.BatteryInfo -> BatteryInfoSheetBody(
                    overviewState = overviewState,
                    healthSummary = healthSummary,
                    onSelectEtaMode = onSelectEtaMode
                )

                BentoPopup.CurrentSession -> CurrentSessionSheetBody(
                    overviewState = overviewState,
                    healthSummary = healthSummary
                )

                BentoPopup.BatteryHealth -> BatteryHealthSheetBody(
                    healthSummary = healthSummary
                )

                BentoPopup.WeeklySummary -> WeeklySummarySheetBody(
                    healthSummary = healthSummary,
                    onRequestAiReport = onRequestAiReport
                )

                BentoPopup.CurrentFlow -> CurrentFlowSheetBody(
                    overviewState = overviewState,
                    healthSummary = healthSummary,
                    bgLiveMode = settingsState.prefs.backgroundLiveTrackingMode,
                    onSetBackgroundLiveMode = onSetBackgroundLiveMode
                )

                BentoPopup.Temperature -> TemperatureSheetBody(
                    overviewState = overviewState,
                    healthSummary = healthSummary
                )

                is BentoPopup.AppDetail -> {
                    if (appDetailViewModel != null) {
                        AppDetailSheetBody(viewModel = appDetailViewModel)
                    }
                }

                BentoPopup.AlertsAndTile -> AlertsAndTileSheetBody(
                    settingsState = settingsState,
                    onSetLiveChargingNotif = onSetLiveChargingNotif,
                    onSetAnomalyAlerts = onSetAnomalyAlerts,
                    onSetTileOpensApp = onSetTileOpensApp
                )

                BentoPopup.ExportAndBackup -> ExportBackupSheetBody(
                    onExportCsv = onExportCsv,
                    onExportJson = onExportJson,
                    onRestoreJson = onRestoreJson,
                    onSeedDemo = onSeedDemo,
                    onResetTracking = onResetTracking
                )

                BentoPopup.GeneralSettings -> GeneralSettingsSheetBody(
                    settingsState = settingsState,
                    onSetProviderMode = onSetProviderMode,
                    onRequestShizukuPermission = onRequestShizukuPermission,
                    onRefreshPermissions = onRefreshPermissions,
                    onOpenUsageAccess = onOpenUsageAccess,
                    onSetSnapshotInterval = onSetSnapshotInterval,
                    onSetAmoledBlack = onSetAmoledBlack,
                    onSetAppLanguage = onSetAppLanguage,
                    onSetManualCapacity = onSetManualCapacity,
                    onResetManualCapacity = onResetManualCapacity,
                    onSetBackgroundLiveMode = onSetBackgroundLiveMode
                )
            }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun BatteryInfoSheetBody(
    overviewState: OverviewUiState,
    healthSummary: BentoHealthAndSessionSummary,
    onSelectEtaMode: (EtaMode) -> Unit
) {
    val etaCache = overviewState.etaCache
    val telemetry = overviewState.liveTelemetry
    var windowTab by remember { mutableIntStateOf(0) }

    Text(
        text = stringResource(R.string.bento_battery_info),
        style = MaterialTheme.typography.headlineMedium
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "${telemetry.batteryPercent}%",
                style = MaterialTheme.typography.displayLarge.tabular()
            )
            val activeEta = etaCache?.currentDischargingEta()
            val chargingEta = etaCache?.chargingEta
            val sub = if (telemetry.isCharging) {
                chargingEta?.target80AtMillis?.let {
                    stringResource(
                        R.string.eta_until_80,
                        formatDurationMinutes(chargingEta.minutesTo80 ?: 0L),
                        formatClockTime(it)
                    )
                } ?: stringResource(R.string.eta_charging_header, telemetry.batteryPercent)
            } else if (activeEta != null) {
                stringResource(
                    R.string.eta_duration_clock,
                    formatDurationMinutes(activeEta.remainingMinutes),
                    formatClockTime(activeEta.estimatedEmptyAtMillis)
                )
            } else {
                stringResource(R.string.tile_eta_no_data)
            }
            Text(
                text = sub,
                style = MaterialTheme.typography.bodyLarge.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = PillShape,
            color = if (telemetry.isCharging) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.secondaryContainer
            }
        ) {
            Text(
                text = stringResource(
                    if (telemetry.isCharging) R.string.bento_state_charging else R.string.bento_state_discharging
                ),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        val labels = listOf(R.string.bento_last_24h, R.string.bento_since_unplugged)
        labels.forEachIndexed { idx, res ->
            SegmentedButton(
                selected = windowTab == idx,
                onClick = { windowTab = idx },
                shape = SegmentedButtonDefaults.itemShape(idx, labels.size)
            ) {
                Text(stringResource(res), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    // 3-column Remaining Time Breakdown matching screenshot 4 (image_3a83aa)
    val mixEta = etaCache?.dischargingEtas?.firstOrNull { it.mode == EtaMode.DAILY_MIX }
    val liveEta = etaCache?.dischargingEtas?.firstOrNull { it.mode == EtaMode.LIVE_TREND }
    val standbyEta = etaCache?.dischargingEtas?.firstOrNull { it.mode == EtaMode.PURE_STANDBY }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.bento_remaining_time_title),
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val learningLabel = stringResource(R.string.calibration_eta_learning)
                PopupStatColumn(
                    label = stringResource(R.string.bento_total_left),
                    value = when {
                        mixEta == null -> "—"
                        mixEta.confidenceLow -> learningLabel
                        else -> formatDurationMinutes(mixEta.remainingMinutes)
                    },
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.bento_screen_on_left),
                    value = liveEta?.let { formatDurationMinutes(it.remainingMinutes) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.bento_screen_off_left),
                    value = when {
                        standbyEta == null -> "—"
                        standbyEta.confidenceLow -> learningLabel
                        else -> formatDurationMinutes(standbyEta.remainingMinutes)
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (!telemetry.isCharging && etaCache != null) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    EtaMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = etaCache.activeMode == mode,
                            onClick = { onSelectEtaMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(idx, EtaMode.entries.size)
                        ) {
                            Text(
                                text = stringResource(
                                    when (mode) {
                                        EtaMode.LIVE_TREND -> R.string.eta_mode_live
                                        EtaMode.DAILY_MIX -> R.string.eta_mode_mix
                                        EtaMode.PURE_STANDBY -> R.string.eta_mode_standby
                                    }
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (healthSummary.currentSeries.isNotEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ExpressiveCardShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.bento_power_curve),
                    style = MaterialTheme.typography.titleMedium
                )
                LineAreaChart(
                    points = healthSummary.currentSeries,
                    unitSuffix = "mA",
                    lineColor = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun CurrentSessionSheetBody(
    overviewState: OverviewUiState,
    healthSummary: BentoHealthAndSessionSummary
) {
    Text(
        text = stringResource(R.string.bento_current_session),
        style = MaterialTheme.typography.headlineMedium
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PopupStatColumn(
                    label = stringResource(R.string.bento_used),
                    value = "${healthSummary.sessionPercentDelta}% · ${formatMah(healthSummary.sessionMahDelta)}",
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.bento_total_time),
                    value = formatDurationMs(overviewState.screenOnTimeMs),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PopupStatColumn(
                    label = stringResource(R.string.metric_sot),
                    value = formatDurationMs(healthSummary.sessionScreenOnMs),
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.bento_screen_off_time),
                    value = formatDurationMs(healthSummary.sessionScreenOffMs),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.health_context_split_title),
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PopupStatColumn(
                    label = stringResource(R.string.context_on_battery),
                    value = formatMah(healthSummary.onBatteryMahTotal),
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.context_on_charger),
                    value = formatMah(healthSummary.onChargerMahTotal),
                    modifier = Modifier.weight(1f)
                )
            }
            val total = (healthSummary.onBatteryMahTotal + healthSummary.onChargerMahTotal).coerceAtLeast(1.0)
            LinearProgressIndicator(
                progress = { (healthSummary.onBatteryMahTotal / total).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(PillShape)
            )
        }
    }
}

@Composable
private fun BatteryHealthSheetBody(healthSummary: BentoHealthAndSessionSummary) {
    var showWhy by remember { mutableStateOf(false) }
    val cal = healthSummary.calibration

    Text(
        text = stringResource(R.string.bento_battery_health),
        style = MaterialTheme.typography.headlineMedium
    )

    AnimatedContent(targetState = cal.isHealthCalibrated, label = "health_cal_state") { calibrated ->
        if (calibrated) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${healthSummary.healthPercent}%",
                    style = MaterialTheme.typography.displayLarge.tabular()
                )
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.bento_verified),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = ExpressiveCardShape,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.calibration_measuring),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(
                            R.string.calibration_charges_progress,
                            cal.remainingChargesNeeded,
                            cal.completedQualifyingCharges.coerceAtMost(cal.requiredQualifyingCharges),
                            cal.requiredQualifyingCharges
                        ),
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    LinearProgressIndicator(
                        progress = {
                            (cal.completedQualifyingCharges.toFloat() / cal.requiredQualifyingCharges.coerceAtLeast(1)).coerceIn(0.05f, 1f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(PillShape)
                    )
                }
            }
        }
    }

    Text(
        text = "${formatMah(healthSummary.estimatedCapacityMah)} / ${formatMah(healthSummary.designCapacityMah)} · " +
            stringResource(R.string.health_cycles) + ": " +
            String.format(Locale.getDefault(), "%.1f", healthSummary.cycleCount),
        style = MaterialTheme.typography.bodyLarge.tabular(),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Text(
        text = stringResource(R.string.capacity_source_label, healthSummary.capacitySource.name),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { showWhy = !showWhy },
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(text = stringResource(R.string.bento_health_why_title), style = MaterialTheme.typography.titleMedium)
                }
                Icon(
                    imageVector = if (showWhy) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null
                )
            }
            AnimatedVisibility(visible = showWhy) {
                Text(
                    text = stringResource(R.string.bento_health_why_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = stringResource(R.string.range_30d), style = MaterialTheme.typography.titleMedium)
            HealthScatterTrendChart(healthPoints = healthSummary.healthSeries)
        }
    }
}

@Composable
private fun WeeklySummarySheetBody(
    healthSummary: BentoHealthAndSessionSummary,
    onRequestAiReport: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val chargeColor = if (isDark) BatteryChargeGreenDark else BatteryChargeGreen
    val dischargeColor = if (isDark) BatteryDischargeCoralDark else BatteryDischargeCoral
    val report = healthSummary.instantReport
    val cal = report.calibration

    Text(
        text = stringResource(R.string.report_instant_title),
        style = MaterialTheme.typography.headlineMedium
    )

    // 1. Score or Honest Calibration State
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val scoreVal = report.score
            CircularRingGauge(
                progress = if (scoreVal != null) scoreVal / 100f else (cal.observedUsageDays.toFloat() / cal.requiredUsageDays.coerceAtLeast(1)).coerceIn(0.08f, 1f),
                centerText = scoreVal?.toString() ?: "—",
                subText = if (scoreVal != null) "/100" else null,
                ringSize = 76.dp,
                strokeWidth = 7.dp
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.bento_battery_rating),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = if (scoreVal != null) {
                        stringResource(R.string.bento_rating_desc)
                    } else {
                        stringResource(R.string.calibration_days_progress, cal.observedUsageDays, cal.requiredUsageDays)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // 2. Period Balance Card (matching weekly overview screenshot)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.report_period_balance),
                style = MaterialTheme.typography.titleMedium
            )
            SheetMetricRow(stringResource(R.string.bento_screen_on), formatDurationMs(report.totalScreenOnMs))
            SheetMetricRow(stringResource(R.string.bento_screen_off), formatDurationMs(report.totalScreenOffMs))
            SheetMetricRow(stringResource(R.string.bento_discharged), formatMah(report.totalDischargedMah))
            SheetMetricRow(stringResource(R.string.bento_charged), formatMah(report.totalChargedMah))
            SheetMetricRow(
                stringResource(R.string.health_cycles),
                String.format(Locale.getDefault(), "%.1f (%d)", report.fullCycles, report.chargingSessionsCount)
            )
            SheetMetricRow(
                stringResource(R.string.report_avg_rate_on),
                String.format(Locale.getDefault(), "%.1f %%/h", report.avgScreenOnPctPerHour)
            )
            SheetMetricRow(
                stringResource(R.string.report_avg_rate_off),
                String.format(Locale.getDefault(), "%.1f %%/h", report.avgScreenOffPctPerHour)
            )
        }
    }

    // 3. Best & Worst Day
    if (report.bestDay != null || report.worstDay != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PopupStatColumn(
                label = stringResource(R.string.report_best_day),
                value = report.bestDay?.let {
                    "${it.dateIso.takeLast(5)} · ${String.format(Locale.getDefault(), "%.1f%%/h", it.screenOnRatePctPerHour)}"
                } ?: "—",
                modifier = Modifier.weight(1f)
            )
            PopupStatColumn(
                label = stringResource(R.string.report_worst_day),
                value = report.worstDay?.let {
                    "${it.dateIso.takeLast(5)} · ${String.format(Locale.getDefault(), "%.1f%%/h", it.screenOnRatePctPerHour)}"
                } ?: "—",
                modifier = Modifier.weight(1f)
            )
        }
    }

    // 4. 7x24 Hourly Discharge Heatmap
    if (report.hourlyHeatmapMatrix.isNotEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ExpressiveCardShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.report_heatmap_title),
                    style = MaterialTheme.typography.titleMedium
                )
                WeeklyDrainHeatmap(
                    matrix = report.hourlyHeatmapMatrix,
                    dayLabels = report.heatmapDayLabels
                )
            }
        }
    }

    // 5. Insights & Correlated Causes (Peak Hour + Thermal/Power Attribution)
    if (report.peakHourOfDay != null || report.findings.isNotEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ExpressiveCardShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.report_insights_title),
                    style = MaterialTheme.typography.titleMedium
                )
                report.peakHourOfDay?.let { peakH ->
                    Text(
                        text = "• " + stringResource(
                            R.string.report_peak_hour_insight,
                            String.format(Locale.getDefault(), "%02d:00", peakH),
                            report.peakHourSharePercent
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                report.findings.take(4).forEach { finding ->
                    val causeLabel = stringResource(
                        when (finding.cause) {
                            ThermalDrainCause.APP_LOAD -> R.string.cause_app_load
                            ThermalDrainCause.CHARGING_HEAT -> R.string.cause_charging_heat
                            ThermalDrainCause.POSSIBLE_EXTERNAL_HEAT -> R.string.cause_external_heat
                        }
                    )
                    val appsText = if (finding.involvedApps.isNotEmpty()) {
                        " · " + finding.involvedApps.joinToString(", ")
                    } else ""
                    Text(
                        text = "• ${formatClockTime(finding.timestampMillis)}: $causeLabel " +
                            "(${String.format(Locale.getDefault(), "%.1f °C", finding.peakTempCelsius)}, ${finding.peakDischargeMa} mA)$appsText",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // 6. Optional Local AI Report (Gemini Nano if available, else Coming Soon notice)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = stringResource(R.string.report_ai_section_title),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            AnimatedContent(targetState = healthSummary.aiReportState, label = "ai_report_state") { aiState ->
                when (aiState) {
                    AiReportUiState.Idle -> {
                        Button(
                            onClick = onRequestAiReport,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.report_ai_button))
                        }
                    }

                    AiReportUiState.Generating -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(
                                text = stringResource(R.string.report_ai_generating),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    is AiReportUiState.Generated -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${aiState.providerName} (${aiState.languageTag})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = aiState.text,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    is AiReportUiState.ComingSoon -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.report_ai_coming_soon_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.report_ai_coming_soon_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // 7. Dual Charged vs Discharged Chart & Top Apps
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = stringResource(R.string.bento_history_title), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LegendDotItem(color = chargeColor, label = stringResource(R.string.bento_charged))
                    LegendDotItem(color = dischargeColor, label = stringResource(R.string.bento_discharged))
                }
            }

            DualChargeDischargeChart(days = healthSummary.weeklyDualBars)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PopupStatColumn(
                    label = stringResource(R.string.bento_charged),
                    value = "${healthSummary.totalChargedPercentWeek}%",
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.bento_discharged),
                    value = "${healthSummary.totalDischargedPercentWeek}%",
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.health_cycles),
                    value = String.format(Locale.getDefault(), "%.1f", healthSummary.cycleCount),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (report.topApps.isNotEmpty()) {
        Text(text = stringResource(R.string.report_top_apps), style = MaterialTheme.typography.titleLarge)
        report.topApps.take(5).forEach { app ->
            val fgHours = (app.foregroundTimeMs / 3_600_000.0).coerceAtLeast(0.01)
            val rateMahH = app.foregroundMah / fgHours
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = ListItemCardShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        AppIcon(
                            packageName = app.packageName,
                            appLabel = app.appLabelCache,
                            isUninstalled = app.isUninstalled,
                            size = 32.dp
                        )
                        Column {
                            Text(
                                text = app.appLabelCache,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatDurationMs(app.foregroundTimeMs)} · ${formatMahPerHour(rateMahH)}",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = formatMah(app.onBatteryMah),
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    if (healthSummary.chargingSessions.isNotEmpty()) {
        Text(text = stringResource(R.string.health_charging_sessions), style = MaterialTheme.typography.titleLarge)
        healthSummary.chargingSessions.take(6).forEach { session ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = ListItemCardShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${session.startLevel}% → ${session.endLevel}% (${session.chargerType.name})",
                            style = MaterialTheme.typography.titleMedium.tabular()
                        )
                        Text(
                            text = formatDateTime(session.startTime),
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "+${formatMah(session.chargedMah)}",
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentFlowSheetBody(
    overviewState: OverviewUiState,
    healthSummary: BentoHealthAndSessionSummary,
    bgLiveMode: BackgroundLiveTrackingMode,
    onSetBackgroundLiveMode: (BackgroundLiveTrackingMode) -> Unit
) {
    val telemetry = overviewState.liveTelemetry
    val isDark = isSystemInDarkTheme()
    val chargeColor = if (isDark) BatteryChargeGreenDark else BatteryChargeGreen
    val windowEngine = remember { LiveTelemetryWindowEngine() }

    var selectedDirection by remember(telemetry.isCharging) {
        mutableStateOf(
            if (telemetry.isCharging) CurrentFlowDirection.CHARGING else CurrentFlowDirection.DISCHARGING
        )
    }
    var selectedWindow by remember { mutableStateOf(LiveChartWindow.MIN_10) }
    var showBgModeConfig by remember { mutableStateOf(false) }

    val accent = if (selectedDirection == CurrentFlowDirection.CHARGING) {
        chargeColor
    } else {
        MaterialTheme.colorScheme.primary
    }

    val nowMillis = overviewState.mergedTelemetrySamples.lastOrNull()?.timestampMillis
        ?: System.currentTimeMillis()

    val windowSeries = remember(
        overviewState.mergedTelemetrySamples,
        selectedWindow,
        selectedDirection,
        nowMillis
    ) {
        windowEngine.buildCurrentFlowWindow(
            mergedSamples = overviewState.mergedTelemetrySamples,
            window = selectedWindow,
            direction = selectedDirection,
            nowMillis = nowMillis
        )
    }

    // Header + Live Pulse + Quick Settings Gear
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = stringResource(R.string.bento_current_flow), style = MaterialTheme.typography.headlineMedium)
            LivePulseDot(color = accent)
        }
        IconButton(onClick = { showBgModeConfig = !showBgModeConfig }) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.settings_bg_live_title),
                tint = if (showBgModeConfig) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // Charging / Discharging Toggle (matching Battery Guru screenshot)
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        val dirs = listOf(CurrentFlowDirection.CHARGING, CurrentFlowDirection.DISCHARGING)
        dirs.forEachIndexed { idx, dir ->
            SegmentedButton(
                selected = selectedDirection == dir,
                onClick = { selectedDirection = dir },
                shape = SegmentedButtonDefaults.itemShape(idx, dirs.size)
            ) {
                Text(
                    text = stringResource(
                        if (dir == CurrentFlowDirection.CHARGING) R.string.bento_state_charging else R.string.bento_state_discharging
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    // Inline expandable Background Live Tracking Mode selector (Aus / Nur beim Laden / Aktiv)
    AnimatedVisibility(visible = showBgModeConfig) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(),
            shape = ExpressiveCardShape,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_bg_live_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.settings_bg_live_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                BackgroundLiveModeSelector(
                    selectedMode = bgLiveMode,
                    onSelectMode = onSetBackgroundLiveMode
                )
            }
        }
    }

    // Live Readout Row
    val sign = if (telemetry.isCharging) "+" else "-"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column {
            Text(
                text = "$sign${telemetry.currentMa} mA",
                style = MaterialTheme.typography.displaySmall.tabular(),
                color = accent
            )
            Text(
                text = String.format(Locale.getDefault(), "%.1f W · %.0f mV", telemetry.powerWatts, telemetry.voltageVolts * 1000.0),
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(shape = PillShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(
                text = stringResource(
                    when (bgLiveMode) {
                        BackgroundLiveTrackingMode.OFF -> R.string.bg_live_mode_off
                        BackgroundLiveTrackingMode.CHARGING_ONLY -> R.string.bg_live_mode_charging
                        BackgroundLiveTrackingMode.ACTIVE -> R.string.bg_live_mode_active
                    }
                ),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }

    // Gap-Aware High-Resolution Current Chart
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (windowSeries.points.isEmpty()) {
                Text(
                    text = stringResource(R.string.live_chart_waiting_samples),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                GapAwareLiveCurrentChart(
                    series = windowSeries,
                    accentColor = accent,
                    unitSuffix = "mA"
                )
            }

            if (windowSeries.stats.hadDozeOrPauseGap) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.live_chart_doze_gap_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Window Selector Pills: 1Min / 10Min / 1Std / 6Std
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        val windows = listOf(
            LiveChartWindow.MIN_1 to R.string.window_1m,
            LiveChartWindow.MIN_10 to R.string.window_10m,
            LiveChartWindow.HOUR_1 to R.string.window_1h,
            LiveChartWindow.HOUR_6 to R.string.window_6h
        )
        windows.forEachIndexed { idx, (win, labelRes) ->
            SegmentedButton(
                selected = selectedWindow == win,
                onClick = { selectedWindow = win },
                shape = SegmentedButtonDefaults.itemShape(idx, windows.size)
            ) {
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    // Avg / Min / Max Summary Card (matching Battery Guru screenshot)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.bento_current_flow),
                style = MaterialTheme.typography.titleMedium
            )
            val stats = windowSeries.stats
            val hasStats = stats.sampleCount > 0
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PopupStatColumn(
                    label = stringResource(R.string.live_stat_avg),
                    value = if (hasStats) "${stats.averageValue.toInt()} mA" else "—",
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.live_stat_min),
                    value = if (hasStats) "${stats.minValue.toInt()} mA" else "—",
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.live_stat_max),
                    value = if (hasStats) "${stats.maxValue.toInt()} mA" else "—",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (healthSummary.correlatedFindings.isNotEmpty()) {
        CorrelatedFindingsCard(findings = healthSummary.correlatedFindings)
    }
}

@Composable
private fun BackgroundLiveModeSelector(
    selectedMode: BackgroundLiveTrackingMode,
    onSelectMode: (BackgroundLiveTrackingMode) -> Unit
) {
    val modes = listOf(
        BackgroundLiveTrackingMode.OFF to R.string.bg_live_mode_off,
        BackgroundLiveTrackingMode.CHARGING_ONLY to R.string.bg_live_mode_charging,
        BackgroundLiveTrackingMode.ACTIVE to R.string.bg_live_mode_active
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        modes.forEachIndexed { idx, (mode, resId) ->
            SegmentedButton(
                selected = selectedMode == mode,
                onClick = { onSelectMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(idx, modes.size)
            ) {
                Text(
                    text = stringResource(resId),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TemperatureSheetBody(
    overviewState: OverviewUiState,
    healthSummary: BentoHealthAndSessionSummary
) {
    val telemetry = overviewState.liveTelemetry
    var rangeIdx by remember { mutableIntStateOf(0) }
    val sliceCounts = listOf(6, 12, 18, 24)
    val baseSeries = if (overviewState.liveTempBuffer.size >= 4 && rangeIdx == 0) {
        overviewState.liveTempBuffer
    } else {
        healthSummary.tempSeries
    }
    val points = remember(baseSeries, rangeIdx) { baseSeries.takeLast(sliceCounts[rangeIdx]) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = stringResource(R.string.bento_battery_temp), style = MaterialTheme.typography.headlineMedium)
        LivePulseDot(color = MaterialTheme.colorScheme.primary)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = String.format(Locale.getDefault(), "%.1f °C", telemetry.temperatureCelsius),
            style = MaterialTheme.typography.displaySmall.tabular()
        )
        Text(
            text = String.format(Locale.getDefault(), "↑ %.1f°  ↓ %.1f°", healthSummary.maxTempCelsius, healthSummary.minTempCelsius),
            style = MaterialTheme.typography.titleMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LineAreaChart(points = points, unitSuffix = "°C", lineColor = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LegendDotItem(color = MaterialTheme.colorScheme.primary, label = stringResource(R.string.badge_normal_range))
                LegendDotItem(color = MaterialTheme.colorScheme.error, label = stringResource(R.string.bento_temp_high_legend))
            }
        }
    }

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        val labels = listOf("Live", "6h", "12h", "24h")
        labels.forEachIndexed { idx, txt ->
            SegmentedButton(
                selected = rangeIdx == idx,
                onClick = { rangeIdx = idx },
                shape = SegmentedButtonDefaults.itemShape(idx, labels.size)
            ) {
                Text(txt, style = MaterialTheme.typography.labelLarge.tabular())
            }
        }
    }

    if (healthSummary.correlatedFindings.isNotEmpty()) {
        CorrelatedFindingsCard(findings = healthSummary.correlatedFindings)
    }
}

@Composable
private fun CorrelatedFindingsCard(findings: List<com.akku.tracker.domain.model.CorrelatedEventFinding>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(text = stringResource(R.string.report_correlated_causes_title), style = MaterialTheme.typography.titleMedium)
            }
            findings.take(5).forEach { f ->
                val causeStr = stringResource(
                    when (f.cause) {
                        ThermalDrainCause.APP_LOAD -> R.string.cause_app_load
                        ThermalDrainCause.CHARGING_HEAT -> R.string.cause_charging_heat
                        ThermalDrainCause.POSSIBLE_EXTERNAL_HEAT -> R.string.cause_external_heat
                    }
                )
                val appsSuffix = if (f.involvedApps.isNotEmpty()) " · " + f.involvedApps.joinToString(", ") else ""
                Text(
                    text = "• ${formatClockTime(f.timestampMillis)} — $causeStr (${String.format(Locale.getDefault(), "%.1f °C", f.peakTempCelsius)}, ${f.peakDischargeMa} mA)$appsSuffix",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AppDetailSheetBody(viewModel: AppDetailViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AppIcon(
            packageName = state.packageName,
            appLabel = state.appLabel,
            isUninstalled = state.isUninstalled,
            size = 50.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = state.appLabel.ifBlank { state.packageName },
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                state.latestVersionName?.let { append("v$it · ") }
                append(stringResource(R.string.detail_since_install))
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    state.actionFeedback?.let { msg ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ListItemCardShape,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Text(
                text = msg,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PopupStatColumn(
            label = stringResource(R.string.detail_total_label),
            value = formatMah(state.totalOnBatteryMah),
            highlighted = true,
            modifier = Modifier.weight(1f)
        )
        PopupStatColumn(
            label = stringResource(R.string.detail_active_label),
            value = formatMahPerHour(state.fgMahPerHour),
            modifier = Modifier.weight(1f)
        )
        PopupStatColumn(
            label = stringResource(R.string.detail_bg_label),
            value = "${state.backgroundSharePercent}%",
            modifier = Modifier.weight(1f)
        )
    }

    state.baseline?.let { baseline ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ExpressiveCardShape,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (baseline.isCategoryFallback) {
                        stringResource(
                            R.string.detail_baseline_category_hint,
                            formatMahPerHour(baseline.categoryBenchmarkFgMahPerHour)
                        )
                    } else {
                        stringResource(
                            R.string.detail_baseline_personal_hint,
                            formatMahPerHour(baseline.medianFgMahPerHourWifi),
                            formatMahPerHour(baseline.medianFgMahPerHourMobile),
                            formatMah(baseline.medianBgMahPerDay)
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium.tabular()
                )
            }
        }
    }

    if (state.trendPoints.isNotEmpty()) {
        UsageTrendChart(
            title = stringResource(R.string.detail_long_term_chart),
            unitLabel = stringResource(R.string.unit_mah),
            points = state.trendPoints,
            showTrendLine = true
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            SheetMetricRow(Icons.Rounded.PhoneAndroid, stringResource(R.string.metric_fg_time), formatDurationMs(state.totalFgTimeMs))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            SheetMetricRow(Icons.Rounded.VisibilityOff, stringResource(R.string.metric_bg_time), formatDurationMs(state.totalBgTimeMs))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            SheetMetricRow(Icons.Rounded.Alarm, stringResource(R.string.metric_wakelocks), formatDurationMs(state.totalWakelockMs))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            SheetMetricRow(Icons.Rounded.Wifi, stringResource(R.string.detail_wifi_mobile_split), "${state.wifiSharePercent}% / ${state.mobileSharePercent}%")
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            SheetMetricRow(Icons.Rounded.BatteryChargingFull, stringResource(R.string.context_on_charger), formatMah(state.totalOnChargerMah))
        }
    }

    // Shizuku Power Brake Controls directly inside the App Pop-up
    Text(
        text = stringResource(R.string.settings_shizuku_actions_title),
        style = MaterialTheme.typography.titleMedium
    )
    if (!state.shizukuReady) {
        Text(
            text = stringResource(R.string.brake_shizuku_required),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilledTonalButton(
            onClick = viewModel::forceStop,
            enabled = state.shizukuReady,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.action_stop_app_short), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
            onClick = { viewModel.setStandbyBucket("restricted") },
            enabled = state.shizukuReady,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.HourglassBottom, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.action_bucket_restricted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    OutlinedButton(
        onClick = viewModel::restrictBackground,
        enabled = state.shizukuReady,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.action_restrict_bg))
    }
}

@Composable
private fun AlertsAndTileSheetBody(
    settingsState: SettingsUiState,
    onSetLiveChargingNotif: (Boolean) -> Unit,
    onSetAnomalyAlerts: (Boolean) -> Unit,
    onSetTileOpensApp: (Boolean) -> Unit
) {
    Text(
        text = stringResource(R.string.bento_tool_alerts),
        style = MaterialTheme.typography.headlineMedium
    )

    SheetSwitchRow(
        label = stringResource(R.string.settings_live_charging_notif),
        subtitle = if (Build.VERSION.SDK_INT >= 36) {
            stringResource(
                if (settingsState.canPostPromotedLiveUpdates) {
                    R.string.settings_live_updates_active
                } else {
                    R.string.settings_live_updates_fallback
                }
            )
        } else {
            stringResource(R.string.settings_live_updates_legacy)
        },
        checked = settingsState.prefs.liveChargingNotificationEnabled,
        onCheckedChange = onSetLiveChargingNotif
    )

    SheetSwitchRow(
        label = stringResource(R.string.settings_anomaly_alerts),
        subtitle = stringResource(R.string.settings_anomaly_alerts_desc),
        checked = settingsState.prefs.anomalyAlertsEnabled,
        onCheckedChange = onSetAnomalyAlerts
    )

    SheetSwitchRow(
        label = stringResource(R.string.settings_tile_opens_app),
        subtitle = stringResource(R.string.settings_tile_opens_app_desc),
        checked = settingsState.prefs.tileTapOpensApp,
        onCheckedChange = onSetTileOpensApp
    )
}

@Composable
private fun ExportBackupSheetBody(
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onRestoreJson: () -> Unit,
    onSeedDemo: () -> Unit,
    onResetTracking: () -> Unit
) {
    Text(
        text = stringResource(R.string.bento_tool_export),
        style = MaterialTheme.typography.headlineMedium
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilledTonalButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_export_csv))
        }
        FilledTonalButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_export_json))
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(onClick = onRestoreJson, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_restore_backup))
        }
        OutlinedButton(onClick = onSeedDemo, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_load_demo))
        }
    }

    OutlinedButton(onClick = onResetTracking, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.action_reset_tracking))
    }
}

@Composable
private fun GeneralSettingsSheetBody(
    settingsState: SettingsUiState,
    onSetProviderMode: (ProviderMode) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onSetSnapshotInterval: (Int) -> Unit,
    onSetAmoledBlack: (Boolean) -> Unit,
    onSetAppLanguage: (String) -> Unit,
    onSetManualCapacity: (Double) -> Unit = {},
    onResetManualCapacity: () -> Unit = {},
    onSetBackgroundLiveMode: (BackgroundLiveTrackingMode) -> Unit = {}
) {
    Text(
        text = stringResource(R.string.nav_settings),
        style = MaterialTheme.typography.headlineMedium
    )

    Text(
        text = stringResource(R.string.settings_data_source_title),
        style = MaterialTheme.typography.titleMedium
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        ProviderMode.entries.forEachIndexed { idx, mode ->
            SegmentedButton(
                selected = settingsState.prefs.providerMode == mode,
                onClick = { onSetProviderMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(idx, ProviderMode.entries.size)
            ) {
                Text(
                    text = stringResource(
                        when (mode) {
                            ProviderMode.AUTO -> R.string.mode_auto
                            ProviderMode.SHIZUKU -> R.string.source_shizuku
                            ProviderMode.STANDARD_API -> R.string.source_standard_api
                        }
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val shizukuLabel = when (settingsState.shizukuAvailability) {
            ShizukuAvailability.NOT_INSTALLED -> stringResource(R.string.shizuku_state_not_installed)
            ShizukuAvailability.NOT_RUNNING -> stringResource(R.string.shizuku_state_not_running)
            ShizukuAvailability.PERMISSION_REQUIRED -> stringResource(R.string.shizuku_state_permission_required)
            ShizukuAvailability.READY -> stringResource(R.string.shizuku_state_ready)
        }
        Text(
            text = stringResource(R.string.settings_shizuku_status, shizukuLabel),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        if (settingsState.shizukuAvailability == ShizukuAvailability.PERMISSION_REQUIRED) {
            FilledTonalButton(onClick = onRequestShizukuPermission) {
                Text(stringResource(R.string.action_grant))
            }
        } else if (settingsState.shizukuAvailability != ShizukuAvailability.READY) {
            OutlinedButton(onClick = onRefreshPermissions) {
                Text(stringResource(R.string.action_recheck))
            }
        }
    }

    if (!settingsState.hasUsageAccess) {
        OutlinedButton(onClick = onOpenUsageAccess, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_open_usage_access))
        }
    }

    Text(
        text = stringResource(
            R.string.settings_snapshot_interval,
            settingsState.prefs.snapshotIntervalMinutes
        ),
        style = MaterialTheme.typography.bodyMedium.tabular()
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        val intervals = listOf(15, 30, 45, 60)
        intervals.forEachIndexed { idx, mins ->
            SegmentedButton(
                selected = settingsState.prefs.snapshotIntervalMinutes == mins,
                onClick = { onSetSnapshotInterval(mins) },
                shape = SegmentedButtonDefaults.itemShape(idx, intervals.size)
            ) {
                Text("${mins}m", style = MaterialTheme.typography.labelLarge.tabular())
            }
        }
    }

    Text(
        text = stringResource(R.string.settings_bg_live_title),
        style = MaterialTheme.typography.titleMedium
    )
    Text(
        text = stringResource(R.string.settings_bg_live_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    BackgroundLiveModeSelector(
        selectedMode = settingsState.prefs.backgroundLiveTrackingMode,
        onSelectMode = onSetBackgroundLiveMode
    )

    var capacityInput by remember(settingsState.prefs.effectiveDesignCapacityMah) {
        mutableStateOf(settingsState.prefs.effectiveDesignCapacityMah.toInt().toString())
    }
    Text(
        text = stringResource(R.string.settings_manual_capacity_title),
        style = MaterialTheme.typography.titleMedium
    )
    Text(
        text = stringResource(R.string.settings_manual_capacity_desc) + " · " +
            stringResource(R.string.capacity_source_label, settingsState.prefs.capacitySource.name),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = capacityInput,
            onValueChange = { txt -> capacityInput = txt.filter { it.isDigit() }.take(5) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            suffix = { Text("mAh") },
            modifier = Modifier.weight(1f)
        )
        FilledTonalButton(
            onClick = {
                capacityInput.toDoubleOrNull()?.takeIf { it in 1000.0..20000.0 }?.let(onSetManualCapacity)
            }
        ) {
            Text(stringResource(R.string.settings_manual_capacity_apply))
        }
    }
    if (settingsState.prefs.manualCapacityOverrideMah != null) {
        OutlinedButton(onClick = onResetManualCapacity, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_manual_capacity_reset))
        }
    }

    SheetSwitchRow(
        label = stringResource(R.string.settings_amoled_black),
        subtitle = stringResource(R.string.settings_amoled_black_desc),
        checked = settingsState.prefs.amoledPitchBlack,
        onCheckedChange = onSetAmoledBlack
    )

    SheetLanguagePicker(
        currentTag = settingsState.currentLanguageTag,
        onSelectTag = onSetAppLanguage
    )
}

@Composable
private fun PopupStatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = ListItemCardShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Bold,
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SheetMetricRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.tabular(),
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SheetSwitchRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ListItemCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(text = label, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun LegendDotItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            modifier = Modifier.size(8.dp),
            shape = CircleShape,
            color = color
        ) {}
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SheetLanguagePicker(
    currentTag: String,
    onSelectTag: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(
        "" to stringResource(R.string.lang_system_default),
        "en" to "English",
        "de" to "Deutsch",
        "zh-CN" to "简体中文",
        "hi" to "हिन्दी",
        "es" to "Español",
        "fr" to "Français",
        "ar" to "العربية",
        "bn" to "বাংলা",
        "pt-BR" to "Português (Brasil)",
        "ru" to "Русский"
    )
    val currentLabel = options.firstOrNull { it.first.equals(currentTag, ignoreCase = true) }?.second
        ?: options.first().second

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = stringResource(R.string.settings_language), style = MaterialTheme.typography.bodyLarge)
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(currentLabel)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (tag, name) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            onSelectTag(tag)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
