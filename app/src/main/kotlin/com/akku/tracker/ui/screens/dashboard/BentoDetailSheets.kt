package com.akku.tracker.ui.screens.dashboard

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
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
    onResetTracking: () -> Unit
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
            onResetTracking = onResetTracking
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
    modifier: Modifier = Modifier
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
                    healthSummary = healthSummary
                )

                BentoPopup.CurrentFlow -> CurrentFlowSheetBody(
                    overviewState = overviewState,
                    healthSummary = healthSummary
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
                    onSetAppLanguage = onSetAppLanguage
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
                PopupStatColumn(
                    label = stringResource(R.string.bento_total_left),
                    value = mixEta?.let { formatDurationMinutes(it.remainingMinutes) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.bento_screen_on_left),
                    value = liveEta?.let { formatDurationMinutes(it.remainingMinutes) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                PopupStatColumn(
                    label = stringResource(R.string.bento_screen_off_left),
                    value = standbyEta?.let { formatDurationMinutes(it.remainingMinutes) } ?: "—",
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

    Text(
        text = stringResource(R.string.bento_battery_health),
        style = MaterialTheme.typography.headlineMedium
    )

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

    Text(
        text = "${formatMah(healthSummary.estimatedCapacityMah)} / ${formatMah(healthSummary.designCapacityMah)} · " +
            stringResource(R.string.health_cycles) + ": " +
            String.format(Locale.getDefault(), "%.1f", healthSummary.cycleCount),
        style = MaterialTheme.typography.bodyLarge.tabular(),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    // Expandable explanation card matching screenshot 1 (image_30a63e)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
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
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.bento_health_why_title),
                        style = MaterialTheme.typography.titleMedium
                    )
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
            Text(
                text = stringResource(R.string.range_30d),
                style = MaterialTheme.typography.titleMedium
            )
            HealthScatterTrendChart(healthPoints = healthSummary.healthSeries)
        }
    }
}

@Composable
private fun WeeklySummarySheetBody(healthSummary: BentoHealthAndSessionSummary) {
    val isDark = isSystemInDarkTheme()
    val chargeColor = if (isDark) BatteryChargeGreenDark else BatteryChargeGreen
    val dischargeColor = if (isDark) BatteryDischargeCoralDark else BatteryDischargeCoral

    Text(
        text = stringResource(R.string.bento_weekly_summary),
        style = MaterialTheme.typography.headlineMedium
    )

    // Score card matching screenshot 5 (image_3a83c6)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularRingGauge(
                progress = healthSummary.batteryScore / 100f,
                centerText = "${healthSummary.batteryScore}",
                subText = "/100",
                ringSize = 76.dp,
                strokeWidth = 7.dp
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.bento_battery_rating),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.bento_rating_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Dual Charged vs Discharged Chart matching screenshot 5 & 7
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
                Text(
                    text = stringResource(R.string.bento_history_title),
                    style = MaterialTheme.typography.titleMedium
                )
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

    if (healthSummary.chargingSessions.isNotEmpty()) {
        Text(
            text = stringResource(R.string.health_charging_sessions),
            style = MaterialTheme.typography.titleLarge
        )
        healthSummary.chargingSessions.take(8).forEach { session ->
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
    healthSummary: BentoHealthAndSessionSummary
) {
    val telemetry = overviewState.liveTelemetry
    val sign = if (telemetry.isCharging) "+" else "-"
    val isDark = isSystemInDarkTheme()
    val accent = if (telemetry.isCharging) {
        if (isDark) BatteryChargeGreenDark else BatteryChargeGreen
    } else {
        MaterialTheme.colorScheme.primary
    }

    Text(
        text = stringResource(R.string.bento_current_flow),
        style = MaterialTheme.typography.headlineMedium
    )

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
                text = String.format(
                    Locale.getDefault(),
                    "%.1f W · %.0f mV",
                    telemetry.powerWatts,
                    telemetry.voltageVolts * 1000.0
                ),
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = PillShape,
            color = MaterialTheme.colorScheme.secondaryContainer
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

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null)
            Text(
                text = stringResource(R.string.bento_current_info_note),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            LineAreaChart(
                points = healthSummary.currentSeries,
                unitSuffix = "mA",
                lineColor = accent
            )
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
    val sliceCounts = listOf(4, 8, 12, 16)
    val points = remember(healthSummary.tempSeries, rangeIdx) {
        healthSummary.tempSeries.takeLast(sliceCounts[rangeIdx])
    }

    Text(
        text = stringResource(R.string.bento_battery_temp),
        style = MaterialTheme.typography.headlineMedium
    )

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
            text = String.format(
                Locale.getDefault(),
                "↑ %.1f°  ↓ %.1f°",
                healthSummary.maxTempCelsius,
                healthSummary.minTempCelsius
            ),
            style = MaterialTheme.typography.titleMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LineAreaChart(
                points = points,
                unitSuffix = "°C",
                lineColor = MaterialTheme.colorScheme.primary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LegendDotItem(
                    color = MaterialTheme.colorScheme.primary,
                    label = stringResource(R.string.badge_normal_range)
                )
                LegendDotItem(
                    color = MaterialTheme.colorScheme.error,
                    label = stringResource(R.string.bento_temp_high_legend)
                )
            }
        }
    }

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        val labels = listOf("1h", "6h", "12h", "24h")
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
    onSetAppLanguage: (String) -> Unit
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
