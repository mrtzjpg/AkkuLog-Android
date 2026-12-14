package com.akku.tracker.ui.screens.overview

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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.domain.model.AppSortBy
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.EtaSnapshotCache
import com.akku.tracker.domain.model.PowerContextFilter
import com.akku.tracker.domain.model.TimeRange
import com.akku.tracker.domain.model.UsageFilter
import com.akku.tracker.ui.components.AppBrakeBottomSheet
import com.akku.tracker.ui.components.AppIcon
import com.akku.tracker.ui.components.EmptyStateView
import com.akku.tracker.ui.components.ErrorStateView
import com.akku.tracker.ui.components.LoadingStateView
import com.akku.tracker.ui.components.ProviderStatusBadge
import com.akku.tracker.ui.components.UsageTrendChart
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.PillShape
import com.akku.tracker.ui.theme.tabular
import com.akku.tracker.ui.util.formatClockTime
import com.akku.tracker.ui.util.formatDurationMinutes
import com.akku.tracker.ui.util.formatDurationMs
import com.akku.tracker.ui.util.formatDurationParts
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OverviewTopBar(
                    state = state,
                    onRefresh = viewModel::triggerManualSnapshot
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
                        EtaSummaryCard(
                            etaCache = state.etaCache,
                            onSelectEtaMode = viewModel::selectEtaMode
                        )
                    }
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
                        HeroScreenTimeBlock(
                            state = state,
                            onSelectPowerContext = viewModel::selectPowerContext
                        )
                    }

                    item {
                        EtaSummaryCard(
                            etaCache = state.etaCache,
                            onSelectEtaMode = viewModel::selectEtaMode
                        )
                    }

                    item {
                        AppsFilterHeader(
                            usageFilter = state.usageFilter,
                            sortBy = state.sortBy,
                            onSelectUsageFilter = viewModel::selectUsageFilter,
                            onSelectSort = viewModel::selectSortBy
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
                                onBrakeClick = { brakeTarget = app }
                            )
                            if (index < state.apps.lastIndex) {
                                Spacer(Modifier.height(2.dp))
                            }
                        }
                    }

                    if (state.hiddenMinorAppsCount > 0) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(onClick = viewModel::toggleShowMinorApps) {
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
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.nav_overview),
                style = MaterialTheme.typography.headlineMedium
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
        }

        IconButton(onClick = onRefresh) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.action_capture_now)
            )
        }
    }
}

@Composable
private fun HeroScreenTimeBlock(
    state: OverviewUiState,
    onSelectPowerContext: (PowerContextFilter) -> Unit
) {
    val (hours, minutes) = remember(state.screenOnTimeMs) {
        formatDurationParts(state.screenOnTimeMs)
    }
    val hoursLabel = stringResource(R.string.unit_hours_short)
    val minsLabel = stringResource(R.string.unit_minutes_short)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.metric_sot),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val heroText = buildAnnotatedString {
            if (hours > 0L) {
                withStyle(SpanStyle(fontSize = 46.sp, fontWeight = FontWeight.Normal)) {
                    append(hours.toString())
                }
                withStyle(SpanStyle(fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                    append(" $hoursLabel ")
                }
            }
            withStyle(SpanStyle(fontSize = 46.sp, fontWeight = FontWeight.Normal)) {
                append(minutes.toString())
            }
            withStyle(SpanStyle(fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                append(" $minsLabel")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = heroText,
                style = MaterialTheme.typography.displayLarge.tabular()
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${formatMah(state.totalMah)} (${state.totalPercentOfCapacity}%)",
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${stringResource(R.string.metric_screen_off_drain)}: ${formatMah(state.screenOffDrainMah)}",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
            modifier = Modifier.padding(18.dp),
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
                            style = MaterialTheme.typography.titleLarge.tabular(),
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
private fun AppsFilterHeader(
    usageFilter: UsageFilter,
    sortBy: AppSortBy,
    onSelectUsageFilter: (UsageFilter) -> Unit,
    onSelectSort: (AppSortBy) -> Unit
) {
    var filterExpanded by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.overview_top_apps),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Pixel-style pill dropdown for app category / usage filtering
            Box {
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.clickable { filterExpanded = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (usageFilter == UsageFilter.ALL) {
                                stringResource(R.string.filter_by_apps)
                            } else {
                                stringResource(usageFilterLabelRes(usageFilter))
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                DropdownMenu(expanded = filterExpanded, onDismissRequest = { filterExpanded = false }) {
                    UsageFilter.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(usageFilterLabelRes(option))) },
                            onClick = {
                                onSelectUsageFilter(option)
                                filterExpanded = false
                            }
                        )
                    }
                }
            }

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
                horizontalArrangement = Arrangement.spacedBy(14.dp)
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
                        text = stringResource(
                            R.string.app_screen_time_format,
                            formatDurationMs(app.foregroundTimeMs)
                        ),
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(
                            R.string.app_background_time_format,
                            formatDurationMs(app.backgroundTimeMs)
                        ),
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${app.displayPercent} %",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = onBrakeClick,
                            modifier = Modifier.size(32.dp)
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
                        text = formatMah(app.displayMah),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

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

private fun segmentedItemShape(index: Int, count: Int): Shape {
    if (count <= 1) return ExpressiveCardShape
    return when (index) {
        0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
        count - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
        else -> RoundedCornerShape(6.dp)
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
