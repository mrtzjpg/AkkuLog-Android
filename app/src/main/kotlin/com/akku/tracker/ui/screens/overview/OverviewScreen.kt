package com.akku.tracker.ui.screens.overview

import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.domain.model.AnomalyFinding
import com.akku.tracker.domain.model.AppSortBy
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.EtaEstimate
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.EtaSnapshotCache
import com.akku.tracker.domain.model.PowerContextFilter
import com.akku.tracker.domain.model.TimeRange
import com.akku.tracker.domain.model.UsageFilter
import com.akku.tracker.ui.components.AppBrakeBottomSheet
import com.akku.tracker.ui.components.AppIcon
import com.akku.tracker.ui.components.ChartBarPoint
import com.akku.tracker.ui.components.EmptyStateView
import com.akku.tracker.ui.components.ErrorStateView
import com.akku.tracker.ui.components.LoadingStateView
import com.akku.tracker.ui.components.ProviderStatusBadge
import com.akku.tracker.ui.components.UsageTrendChart
import com.akku.tracker.ui.theme.AkkuTheme
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.HeroCardShape
import com.akku.tracker.ui.theme.PillShape
import com.akku.tracker.ui.theme.tabular
import com.akku.tracker.ui.util.formatClockTime
import com.akku.tracker.ui.util.formatDurationMinutes
import com.akku.tracker.ui.util.formatDurationMs
import com.akku.tracker.ui.util.formatMah
import com.akku.tracker.ui.util.formatMahPerHour
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(
    viewModel: OverviewViewModel,
    onAppClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showDatePicker by remember { mutableStateOf(false) }
    var brakeTarget by remember { mutableStateOf<OverviewAppItem?>(null) }

    LaunchedEffect(state.actionFeedback) {
        val msg = state.actionFeedback
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    if (showDatePicker) {
        CustomDateRangeModal(
            onConfirm = { start, end ->
                viewModel.setCustomDateRange(start, end)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }

    brakeTarget?.let { target ->
        AppBrakeBottomSheet(
            appLabel = target.appLabel,
            packageName = target.packageName,
            shizukuReady = state.shizukuReady,
            onForceStop = {
                viewModel.forceStopApp(target.packageName)
                brakeTarget = null
            },
            onSetStandbyRare = {
                viewModel.setStandbyBucket(target.packageName, "rare")
                brakeTarget = null
            },
            onSetStandbyRestricted = {
                viewModel.setStandbyBucket(target.packageName, "restricted")
                brakeTarget = null
            },
            onRestrictBackground = {
                viewModel.restrictBackground(target.packageName)
                brakeTarget = null
            },
            onDismiss = { brakeTarget = null }
        )
    }

    OverviewScreenContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onRefresh = viewModel::triggerManualSnapshot,
        onSeedDemo = viewModel::seedDemoData,
        onOpenUsageAccess = {
            runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        },
        onSelectTimeRange = { range ->
            if (range == TimeRange.CUSTOM) {
                showDatePicker = true
            } else {
                viewModel.selectTimeRange(range)
            }
        },
        onSelectPowerContext = viewModel::selectPowerContext,
        onSelectEtaMode = viewModel::selectEtaMode,
        onSelectUsageFilter = viewModel::selectUsageFilter,
        onSelectSort = viewModel::selectSortBy,
        onToggleMinorApps = viewModel::toggleShowMinorApps,
        onAppClick = onAppClick,
        onBrakeClick = { brakeTarget = it },
        modifier = modifier
    )
}

@Composable
internal fun OverviewScreenContent(
    state: OverviewUiState,
    snackbarHostState: SnackbarHostState,
    onRefresh: () -> Unit,
    onSeedDemo: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onSelectTimeRange: (TimeRange) -> Unit,
    onSelectPowerContext: (PowerContextFilter) -> Unit,
    onSelectEtaMode: (EtaMode) -> Unit,
    onSelectUsageFilter: (UsageFilter) -> Unit,
    onSelectSort: (AppSortBy) -> Unit,
    onToggleMinorApps: () -> Unit,
    onAppClick: (String) -> Unit,
    onBrakeClick: (OverviewAppItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        SnackbarHost(hostState = snackbarHostState)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OverviewTopBar(
                    state = state,
                    onRefresh = onRefresh
                )
            }

            if (!state.hasUsageAccess && !state.shizukuReady) {
                item {
                    DiagnosticNoticeBanner(
                        title = stringResource(R.string.diag_banner_usage_title),
                        body = stringResource(R.string.diag_banner_usage_desc),
                        actionLabel = stringResource(R.string.action_open_usage_access),
                        onAction = onOpenUsageAccess
                    )
                }
            } else if (!state.fallbackReason.isNullOrBlank() && state.activeSource == DataSource.STANDARD_API) {
                item {
                    DiagnosticNoticeBanner(
                        title = stringResource(R.string.diag_banner_fallback_title),
                        body = stringResource(R.string.diag_banner_fallback_desc, state.fallbackReason),
                        actionLabel = stringResource(R.string.action_capture_now),
                        onAction = onRefresh
                    )
                }
            }

            item {
                EtaHeroCard(
                    etaCache = state.etaCache,
                    telemetry = state.liveTelemetry,
                    onSelectEtaMode = onSelectEtaMode
                )
            }

            when {
                state.isLoading -> {
                    item {
                        LoadingStateView(message = stringResource(R.string.state_loading_usage))
                    }
                }

                state.errorMessage != null -> {
                    item {
                        ErrorStateView(
                            title = stringResource(R.string.state_error_title),
                            message = state.errorMessage.orEmpty(),
                            onRetry = onRefresh
                        )
                    }
                }

                state.apps.isEmpty() -> {
                    item {
                        EmptyStateView(
                            title = stringResource(R.string.state_empty_title),
                            subtitle = stringResource(R.string.state_empty_subtitle),
                            primaryActionLabel = stringResource(R.string.action_capture_now),
                            onPrimaryAction = onRefresh,
                            secondaryActionLabel = stringResource(R.string.action_load_demo),
                            onSecondaryAction = onSeedDemo
                        )
                    }
                }

                else -> {
                    item {
                        ConsumptionChartCard(
                            state = state,
                            onSelectPowerContext = onSelectPowerContext
                        )
                    }

                    item {
                        TimeRangePillBar(
                            selected = state.timeRange,
                            onSelect = onSelectTimeRange
                        )
                    }

                    item {
                        ContextFilterAndSortRow(
                            usageFilter = state.usageFilter,
                            sortBy = state.sortBy,
                            onSelectUsageFilter = onSelectUsageFilter,
                            onSelectSort = onSelectSort
                        )
                    }

                    itemsIndexed(
                        items = state.apps,
                        key = { _, item -> item.packageName }
                    ) { index, app ->
                        val shape = segmentedItemShape(index = index, count = state.apps.size)
                        Column {
                            AppUsageRowCard(
                                app = app,
                                shape = shape,
                                onClick = { onAppClick(app.packageName) },
                                onBrakeClick = { onBrakeClick(app) }
                            )
                            if (index < state.apps.lastIndex) {
                                Spacer(Modifier.height(3.dp))
                            }
                        }
                    }

                    if (state.hiddenMinorAppsCount > 0) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(onClick = onToggleMinorApps) {
                                    Text(
                                        text = if (state.showMinorApps) {
                                            stringResource(R.string.hide_minor_apps)
                                        } else {
                                            stringResource(R.string.show_minor_apps, state.hiddenMinorAppsCount)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewTopBar(
    state: OverviewUiState,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(horizontalAlignment = Alignment.End) {
                ProviderStatusBadge(source = state.activeSource)
                Text(
                    text = if (state.lastSnapshotMillis > 0L) {
                        stringResource(R.string.last_snapshot_at, formatClockTime(state.lastSnapshotMillis))
                    } else {
                        stringResource(R.string.last_snapshot_never)
                    },
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                if (state.isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.action_capture_now)
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticNoticeBanner(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            FilledTonalButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun EtaHeroCard(
    etaCache: EtaSnapshotCache?,
    telemetry: LiveSensorTelemetry,
    onSelectEtaMode: (EtaMode) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = HeroCardShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (etaCache == null) {
                Text(
                    text = stringResource(R.string.eta_card_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = stringResource(R.string.tile_eta_no_data),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (etaCache.isCharging) {
                val ch = etaCache.chargingEta
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.eta_charging_header, etaCache.batteryLevelPercent),
                            style = MaterialTheme.typography.displaySmall.tabular()
                        )
                    }
                    if (ch != null) {
                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = String.format(Locale.getDefault(), "%.1f W", ch.powerWatts),
                                style = MaterialTheme.typography.labelLarge.tabular(),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { etaCache.batteryLevelPercent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(PillShape)
                )

                if (ch != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = ch.target80AtMillis?.let {
                                stringResource(
                                    R.string.eta_until_80,
                                    formatDurationMinutes(ch.minutesTo80 ?: 0L),
                                    formatClockTime(it)
                                )
                            } ?: stringResource(R.string.eta_reached_80),
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = ch.target100AtMillis?.let {
                                stringResource(
                                    R.string.eta_until_100,
                                    formatDurationMinutes(ch.minutesTo100 ?: 0L),
                                    formatClockTime(it)
                                )
                            } ?: stringResource(R.string.notif_charged_full),
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val activeEta = etaCache.currentDischargingEta()
                Text(
                    text = if (activeEta != null) {
                        stringResource(R.string.tile_eta_until, formatClockTime(activeEta.estimatedEmptyAtMillis))
                    } else {
                        "${etaCache.batteryLevelPercent}%"
                    },
                    style = MaterialTheme.typography.displaySmall.tabular()
                )
                Text(
                    text = if (activeEta != null) {
                        "${formatDurationMinutes(activeEta.remainingMinutes)} (${etaCache.batteryLevelPercent}%)"
                    } else {
                        stringResource(R.string.eta_remaining_title, etaCache.batteryLevelPercent)
                    },
                    style = MaterialTheme.typography.bodyLarge.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (activeEta != null) {
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.metric_live_trend,
                                    formatMahPerHour(activeEta.drainRateMahPerHour)
                                ),
                                style = MaterialTheme.typography.labelLarge.tabular(),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    EtaMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = etaCache.activeMode == mode,
                            onClick = { onSelectEtaMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, EtaMode.entries.size)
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

            // Battery-Guru-inspired live sensor telemetry strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveMetricMiniTile(
                    label = stringResource(R.string.metric_current),
                    value = "${telemetry.currentMa} mA",
                    modifier = Modifier.weight(1f)
                )
                LiveMetricMiniTile(
                    label = stringResource(R.string.metric_power),
                    value = String.format(Locale.getDefault(), "%.1f W", telemetry.powerWatts),
                    modifier = Modifier.weight(1f)
                )
                LiveMetricMiniTile(
                    label = stringResource(R.string.metric_voltage),
                    value = String.format(Locale.getDefault(), "%.2f V", telemetry.voltageVolts),
                    modifier = Modifier.weight(1f)
                )
                LiveMetricMiniTile(
                    label = stringResource(R.string.health_temp_now),
                    value = String.format(Locale.getDefault(), "%.1f°C", telemetry.temperatureCelsius),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LiveMetricMiniTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.tabular(),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ConsumptionChartCard(
    state: OverviewUiState,
    onSelectPowerContext: (PowerContextFilter) -> Unit
) {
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
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = formatMah(state.totalMah),
                        style = MaterialTheme.typography.headlineMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${formatDurationMs(state.screenOnTimeMs)} ${stringResource(R.string.metric_sot)} · ${state.totalPercentOfCapacity}%",
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Compact power context pills matching the mockup
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(PowerContextFilter.ON_BATTERY, PowerContextFilter.ON_CHARGER).forEach { ctx ->
                        val selected = state.powerContext == ctx
                        Surface(
                            shape = PillShape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier.clickable {
                                onSelectPowerContext(
                                    if (selected) PowerContextFilter.ALL else ctx
                                )
                            }
                        ) {
                            Text(
                                text = stringResource(
                                    if (ctx == PowerContextFilter.ON_BATTERY) {
                                        R.string.context_on_battery
                                    } else {
                                        R.string.context_on_charger
                                    }
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (state.chartPoints.isNotEmpty()) {
                UsageTrendChart(
                    title = "",
                    unitLabel = stringResource(R.string.unit_mah),
                    points = state.chartPoints,
                    showTrendLine = true,
                    embedded = true
                )
            }
        }
    }
}

@Composable
private fun TimeRangePillBar(
    selected: TimeRange,
    onSelect: (TimeRange) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TimeRange.entries.forEach { range ->
            FilterChip(
                selected = selected == range,
                onClick = { onSelect(range) },
                shape = PillShape,
                label = {
                    Text(
                        text = stringResource(
                            when (range) {
                                TimeRange.TODAY -> R.string.range_today
                                TimeRange.DAYS_7 -> R.string.range_7d
                                TimeRange.DAYS_30 -> R.string.range_30d
                                TimeRange.ALL_TIME -> R.string.range_all
                                TimeRange.CUSTOM -> R.string.range_custom
                            }
                        )
                    )
                }
            )
        }
    }
}

@Composable
private fun ContextFilterAndSortRow(
    usageFilter: UsageFilter,
    sortBy: AppSortBy,
    onSelectUsageFilter: (UsageFilter) -> Unit,
    onSelectSort: (AppSortBy) -> Unit
) {
    var sortExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UsageFilter.entries.forEach { option ->
                FilterChip(
                    selected = usageFilter == option,
                    onClick = { onSelectUsageFilter(option) },
                    shape = PillShape,
                    label = { Text(stringResource(usageFilterLabelRes(option))) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.overview_top_apps),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Box {
                TextButton(onClick = { sortExpanded = true }) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(sortLabelRes(sortBy)))
                }
                DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                    AppSortBy.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(sortLabelRes(option))) },
                            onClick = {
                                onSelectSort(option)
                                sortExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppUsageRowCard(
    app: OverviewAppItem,
    shape: Shape,
    onClick: () -> Unit,
    onBrakeClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIcon(
                    packageName = app.packageName,
                    appLabel = app.appLabel,
                    isUninstalled = app.isUninstalled,
                    size = 42.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = app.appLabel,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (app.isUninstalled) {
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = stringResource(R.string.badge_uninstalled),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "${formatMah(app.displayMah)} (${app.displayPercent}%)",
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (app.anomaly != null) {
                            val finding = app.anomaly
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = if (finding.correlatedVersionName != null) {
                                        "+${finding.percentIncrease}% (v${finding.correlatedVersionName})"
                                    } else {
                                        "+${finding.percentIncrease}%"
                                    },
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        } else if (app.isNormalRange) {
                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.badge_normal_range),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onBrakeClick,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = stringResource(R.string.action_quick_brake),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Text(
                        text = formatDurationMs(app.displayTimeMs),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LinearProgressIndicator(
                progress = { app.sharePercent.coerceIn(0.02f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(PillShape),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
    }
}

private fun segmentedItemShape(index: Int, count: Int): Shape {
    if (count <= 1) return ExpressiveCardShape
    return when (index) {
        0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
        count - 1 -> RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
        else -> RoundedCornerShape(8.dp)
    }
}

private fun usageFilterLabelRes(filter: UsageFilter): Int = when (filter) {
    UsageFilter.ALL -> R.string.filter_all
    UsageFilter.FOREGROUND -> R.string.filter_foreground
    UsageFilter.BACKGROUND -> R.string.filter_background
    UsageFilter.WIFI -> R.string.filter_wifi
    UsageFilter.MOBILE -> R.string.filter_mobile
}

private fun sortLabelRes(sortBy: AppSortBy): Int = when (sortBy) {
    AppSortBy.MAH -> R.string.sort_mah
    AppSortBy.TIME -> R.string.sort_time
    AppSortBy.BACKGROUND_SHARE -> R.string.sort_bg_share
    AppSortBy.MAH_PER_HOUR -> R.string.sort_rate
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomDateRangeModal(
    onConfirm: (Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val pickerState = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = pickerState.selectedStartDateMillis
                    val end = pickerState.selectedEndDateMillis ?: start
                    if (start != null && end != null) {
                        onConfirm(start, end)
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    ) {
        DateRangePicker(state = pickerState, modifier = Modifier.weight(1f, fill = false))
    }
}

@Preview(showBackground = true, name = "Overview Light")
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Overview Dark")
@Composable
private fun OverviewScreenPreview() {
    val now = 1_765_746_000_000L
    val sampleState = OverviewUiState(
        isLoading = false,
        totalMah = 1840.0,
        totalPercentOfCapacity = 37,
        screenOnTimeMs = 15_120_000L,
        activeSource = DataSource.SHIZUKU,
        lastSnapshotMillis = now,
        shizukuReady = true,
        hasUsageAccess = true,
        liveTelemetry = LiveSensorTelemetry(
            batteryPercent = 64,
            isCharging = false,
            currentMa = 340,
            powerWatts = 1.4,
            voltageVolts = 4.08,
            temperatureCelsius = 31.2f
        ),
        etaCache = EtaSnapshotCache(
            updatedAtMillis = now,
            batteryLevelPercent = 64,
            isCharging = false,
            activeMode = EtaMode.DAILY_MIX,
            dischargingEtas = listOf(
                EtaEstimate(EtaMode.DAILY_MIX, 675L, now + 675L * 60_000L, 285.0)
            )
        ),
        chartPoints = listOf(
            ChartBarPoint("12-08", 290.0),
            ChartBarPoint("12-09", 410.0),
            ChartBarPoint("12-10", 355.0),
            ChartBarPoint("12-11", 480.0),
            ChartBarPoint("12-12", 305.0)
        ),
        apps = listOf(
            OverviewAppItem(
                packageName = "com.google.android.youtube",
                appLabel = "YouTube",
                isUninstalled = false,
                displayMah = 640.0,
                totalOnBatteryMah = 640.0,
                totalOnChargerMah = 45.0,
                foregroundTimeMs = 11_520_000L,
                backgroundTimeMs = 1_200_000L,
                displayTimeMs = 12_720_000L,
                backgroundSharePercent = 12,
                mahPerHour = 200.0,
                isNormalRange = true,
                sharePercent = 0.45f,
                displayPercent = 45
            ),
            OverviewAppItem(
                packageName = "com.instagram.android",
                appLabel = "Instagram",
                isUninstalled = false,
                displayMah = 380.0,
                totalOnBatteryMah = 380.0,
                totalOnChargerMah = 12.0,
                foregroundTimeMs = 2_700_000L,
                backgroundTimeMs = 1_800_000L,
                displayTimeMs = 4_500_000L,
                backgroundSharePercent = 32,
                mahPerHour = 340.0,
                anomaly = AnomalyFinding("com.instagram.android", "Instagram", 45, 340.0, 235.0, "312.0", now, "FOREGROUND_RATE"),
                sharePercent = 0.27f,
                displayPercent = 27
            )
        )
    )
    AkkuTheme(dynamicColor = false) {
        OverviewScreenContent(
            state = sampleState,
            snackbarHostState = remember { SnackbarHostState() },
            onRefresh = {},
            onSeedDemo = {},
            onOpenUsageAccess = {},
            onSelectTimeRange = {},
            onSelectPowerContext = {},
            onSelectEtaMode = {},
            onSelectUsageFilter = {},
            onSelectSort = {},
            onToggleMinorApps = {},
            onAppClick = {},
            onBrakeClick = {}
        )
    }
}
