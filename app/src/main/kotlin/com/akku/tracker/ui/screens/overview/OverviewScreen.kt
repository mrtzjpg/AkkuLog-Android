package com.akku.tracker.ui.screens.overview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.domain.model.AppSortBy
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.EtaSnapshotCache
import com.akku.tracker.domain.model.PowerContextFilter
import com.akku.tracker.domain.model.TimeRange
import com.akku.tracker.domain.model.UsageFilter
import com.akku.tracker.ui.components.AppBrakeBottomSheet
import com.akku.tracker.ui.components.EmptyStateView
import com.akku.tracker.ui.components.ErrorStateView
import com.akku.tracker.ui.components.LoadingStateView
import com.akku.tracker.ui.components.ProviderStatusBadge
import com.akku.tracker.ui.components.UsageTrendChart
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.HeroCardShape
import com.akku.tracker.ui.theme.ListItemCardShape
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

    Column(modifier = modifier.fillMaxSize()) {
        SnackbarHost(hostState = snackbarHostState)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                OverviewTopBar(onRefresh = viewModel::triggerManualSnapshot)
            }

            item {
                EtaSummaryCard(
                    etaCache = state.etaCache,
                    onSelectEtaMode = viewModel::selectEtaMode
                )
            }

            item {
                HeroConsumptionCard(
                    state = state,
                    onSelectPowerContext = viewModel::selectPowerContext
                )
            }

            item {
                TimeRangePillBar(
                    selected = state.timeRange,
                    onSelect = { range ->
                        if (range == TimeRange.CUSTOM) {
                            showDatePicker = true
                        } else {
                            viewModel.selectTimeRange(range)
                        }
                    }
                )
            }

            item {
                FilterChipsRow(
                    selected = state.usageFilter,
                    onSelect = viewModel::selectUsageFilter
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
                            onRetry = viewModel::triggerManualSnapshot
                        )
                    }
                }

                state.apps.isEmpty() -> {
                    item {
                        EmptyStateView(
                            title = stringResource(R.string.state_empty_title),
                            subtitle = stringResource(R.string.state_empty_subtitle),
                            primaryActionLabel = stringResource(R.string.action_capture_now),
                            onPrimaryAction = viewModel::triggerManualSnapshot,
                            secondaryActionLabel = stringResource(R.string.action_load_demo),
                            onSecondaryAction = viewModel::seedDemoData
                        )
                    }
                }

                else -> {
                    if (state.chartPoints.isNotEmpty()) {
                        item {
                            UsageTrendChart(
                                title = stringResource(R.string.overview_chart_title),
                                unitLabel = stringResource(R.string.unit_mah),
                                points = state.chartPoints
                            )
                        }
                    }

                    item {
                        TopAppsHeader(
                            sortBy = state.sortBy,
                            onSelectSort = viewModel::selectSortBy
                        )
                    }

                    items(
                        items = state.apps,
                        key = { it.packageName }
                    ) { app ->
                        AppUsageRowCard(
                            app = app,
                            onClick = { onAppClick(app.packageName) },
                            onBrakeClick = { brakeTarget = app }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewTopBar(onRefresh: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.nav_overview),
            style = MaterialTheme.typography.headlineMedium
        )
        IconButton(onClick = onRefresh) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.action_capture_now)
            )
        }
    }
}

@Composable
private fun EtaSummaryCard(
    etaCache: EtaSnapshotCache?,
    onSelectEtaMode: (EtaMode) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (etaCache == null) {
                Text(
                    text = stringResource(R.string.eta_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = stringResource(R.string.tile_eta_no_data),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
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
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.eta_charging_header, etaCache.batteryLevelPercent),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (ch != null) {
                        Text(
                            text = String.format(Locale.getDefault(), "%.1f W · %.1f °C", ch.powerWatts, ch.temperatureCelsius),
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { etaCache.batteryLevelPercent / 100f },
                    modifier = Modifier.fillMaxWidth()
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
                            color = MaterialTheme.colorScheme.onPrimaryContainer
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
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            } else {
                val activeEta = etaCache.currentDischargingEta()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.eta_remaining_title, etaCache.batteryLevelPercent),
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (activeEta != null) {
                                stringResource(
                                    R.string.eta_duration_clock,
                                    formatDurationMinutes(activeEta.remainingMinutes),
                                    formatClockTime(activeEta.estimatedEmptyAtMillis)
                                )
                            } else {
                                "—"
                            },
                            style = MaterialTheme.typography.headlineMedium.tabular(),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (activeEta != null) {
                        Text(
                            text = formatMahPerHour(activeEta.drainRateMahPerHour),
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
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
        }
    }
}

@Composable
private fun HeroConsumptionCard(
    state: OverviewUiState,
    onSelectPowerContext: (PowerContextFilter) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = HeroCardShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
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

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = formatMah(state.totalMah),
                    style = MaterialTheme.typography.displaySmall.tabular()
                )
                Text(
                    text = "(${state.totalPercentOfCapacity}%)",
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricTile(
                    label = stringResource(R.string.metric_sot),
                    value = formatDurationMs(state.screenOnTimeMs),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = stringResource(R.string.metric_screen_off_drain),
                    value = formatMah(state.screenOffDrainMah),
                    modifier = Modifier.weight(1f)
                )
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                PowerContextFilter.entries.forEachIndexed { idx, ctx ->
                    SegmentedButton(
                        selected = state.powerContext == ctx,
                        onClick = { onSelectPowerContext(ctx) },
                        shape = SegmentedButtonDefaults.itemShape(idx, PowerContextFilter.entries.size)
                    ) {
                        Text(
                            text = stringResource(
                                when (ctx) {
                                    PowerContextFilter.ON_BATTERY -> R.string.context_on_battery
                                    PowerContextFilter.ON_CHARGER -> R.string.context_on_charger
                                    PowerContextFilter.ALL -> R.string.filter_all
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

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = ListItemCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabular()
            )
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
private fun FilterChipsRow(
    selected: UsageFilter,
    onSelect: (UsageFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        UsageFilter.entries.forEach { filter ->
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = {
                    Text(
                        text = stringResource(
                            when (filter) {
                                UsageFilter.ALL -> R.string.filter_all
                                UsageFilter.FOREGROUND -> R.string.filter_foreground
                                UsageFilter.BACKGROUND -> R.string.filter_background
                                UsageFilter.WIFI -> R.string.filter_wifi
                                UsageFilter.MOBILE -> R.string.filter_mobile
                            }
                        )
                    )
                }
            )
        }
    }
}

@Composable
private fun TopAppsHeader(
    sortBy: AppSortBy,
    onSelectSort: (AppSortBy) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.overview_top_apps),
            style = MaterialTheme.typography.titleLarge
        )

        androidx.compose.foundation.layout.Box {
            TextButton(onClick = { expanded = true }) {
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(
                        when (sortBy) {
                            AppSortBy.MAH -> R.string.sort_mah
                            AppSortBy.TIME -> R.string.sort_time
                            AppSortBy.BACKGROUND_SHARE -> R.string.sort_bg_share
                            AppSortBy.MAH_PER_HOUR -> R.string.sort_rate
                        }
                    )
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                AppSortBy.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    when (option) {
                                        AppSortBy.MAH -> R.string.sort_mah
                                        AppSortBy.TIME -> R.string.sort_time
                                        AppSortBy.BACKGROUND_SHARE -> R.string.sort_bg_share
                                        AppSortBy.MAH_PER_HOUR -> R.string.sort_rate
                                    }
                                )
                            )
                        },
                        onClick = {
                            onSelectSort(option)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppUsageRowCard(
    app: OverviewAppItem,
    onClick: () -> Unit,
    onBrakeClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = ListItemCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = app.appLabel,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                        text = "${formatDurationMs(app.displayTimeMs)} · ${stringResource(R.string.bg_share_format, app.backgroundSharePercent)}",
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatMah(app.displayMah),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = onBrakeClick) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = stringResource(R.string.action_quick_brake),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { app.sharePercent },
                modifier = Modifier.fillMaxWidth()
            )

            app.anomaly?.let { finding ->
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (finding.correlatedVersionName != null) {
                                stringResource(
                                    R.string.anomaly_since_update,
                                    finding.percentIncrease,
                                    finding.correlatedVersionName!!
                                )
                            } else {
                                stringResource(R.string.anomaly_above_baseline, finding.percentIncrease)
                            },
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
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
