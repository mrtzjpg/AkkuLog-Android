package com.akku.tracker.ui.screens.dashboard

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akku.tracker.R
import com.akku.tracker.data.log.LogLevel
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.data.shizuku.ShizukuDiagnostics
import com.akku.tracker.domain.model.AppSortBy
import com.akku.tracker.domain.model.PowerContextFilter
import com.akku.tracker.domain.model.PowerProfile
import com.akku.tracker.domain.model.TimeRange
import com.akku.tracker.domain.model.UsageFilter
import com.akku.tracker.ui.components.AppIcon
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.InputChip
import com.akku.tracker.domain.model.AppUsageColorGroup
import com.akku.tracker.ui.components.CategoryHourlyStackedChart
import com.akku.tracker.ui.theme.categoryColorFor
import java.time.Instant
import java.time.ZoneId
import com.akku.tracker.ui.components.EmptyStateView
import com.akku.tracker.ui.screens.overview.OverviewAppItem
import com.akku.tracker.ui.screens.overview.OverviewUiState
import com.akku.tracker.ui.screens.settings.SettingsUiState
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.ListItemCardShape
import com.akku.tracker.ui.theme.PillShape
import com.akku.tracker.ui.theme.tabular
import com.akku.tracker.ui.util.formatDurationMs
import com.akku.tracker.ui.util.formatMah
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllAppsSubmenu(
    state: OverviewUiState,
    onBack: () -> Unit,
    onSelectTimeRange: (TimeRange) -> Unit,
    onSelectPowerContext: (PowerContextFilter) -> Unit,
    onSelectUsageFilter: (UsageFilter) -> Unit,
    onSelectSort: (AppSortBy) -> Unit,
    onToggleMinorApps: () -> Unit,
    onAppClick: (String) -> Unit,
    onBrakeClick: (OverviewAppItem) -> Unit,
    onSelectHourBucket: (Long?) -> Unit = {},
    onToggleHighlightApp: (String?) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.bento_app_usage)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        AllAppsSubmenuBody(
            state = state,
            onSelectTimeRange = onSelectTimeRange,
            onSelectPowerContext = onSelectPowerContext,
            onSelectUsageFilter = onSelectUsageFilter,
            onSelectSort = onSelectSort,
            onToggleMinorApps = onToggleMinorApps,
            onAppClick = onAppClick,
            onBrakeClick = onBrakeClick,
            onSelectHourBucket = onSelectHourBucket,
            onToggleHighlightApp = onToggleHighlightApp,
            modifier = Modifier.padding(padding)
        )
    }
}

@Composable
fun AllAppsSubmenuBody(
    state: OverviewUiState,
    onSelectTimeRange: (TimeRange) -> Unit,
    onSelectPowerContext: (PowerContextFilter) -> Unit,
    onSelectUsageFilter: (UsageFilter) -> Unit,
    onSelectSort: (AppSortBy) -> Unit,
    onToggleMinorApps: () -> Unit,
    onAppClick: (String) -> Unit,
    onBrakeClick: (OverviewAppItem) -> Unit,
    modifier: Modifier = Modifier,
    showHeaderTitle: Boolean = false,
    onSelectHourBucket: (Long?) -> Unit = {},
    onToggleHighlightApp: (String?) -> Unit = {}
) {
    var sortExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showHeaderTitle) {
            item {
                Text(
                    text = stringResource(R.string.bento_app_usage),
                    style = MaterialTheme.typography.headlineMedium
                )
            }
        }
            // Time Range Pills (Aktuell / Heute / 7 Tage / 30 Tage / Gesamt)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimeRange.entries.forEach { range ->
                        FilterChip(
                            selected = state.timeRange == range,
                            onClick = { onSelectTimeRange(range) },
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

            // Summary Header Card matching screenshot 3 (image_30a661)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = formatMah(state.totalMah),
                                    style = MaterialTheme.typography.headlineMedium.tabular()
                                )
                                Text(
                                    text = "${formatDurationMs(state.screenOnTimeMs)} ${stringResource(R.string.metric_sot)} · ${state.totalPercentOfCapacity}%",
                                    style = MaterialTheme.typography.bodyMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            SingleChoiceSegmentedButtonRow {
                                val contexts = listOf(PowerContextFilter.ON_BATTERY, PowerContextFilter.ON_CHARGER)
                                contexts.forEachIndexed { idx, ctx ->
                                    SegmentedButton(
                                        selected = state.powerContext == ctx,
                                        onClick = {
                                            onSelectPowerContext(
                                                if (state.powerContext == ctx) PowerContextFilter.ALL else ctx
                                            )
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(idx, contexts.size)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (ctx == PowerContextFilter.ON_BATTERY) {
                                                    R.string.context_on_battery
                                                } else {
                                                    R.string.context_on_charger
                                                }
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // Context Filter Chips (Alle, Vordergrund, Hintergrund, WLAN, Mobilfunk)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UsageFilter.entries.forEach { option ->
                                FilterChip(
                                    selected = state.usageFilter == option,
                                    onClick = { onSelectUsageFilter(option) },
                                    shape = PillShape,
                                    label = {
                                        Text(
                                            stringResource(
                                                when (option) {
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
                }
            }

            if (state.hourlyCategoryBars.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(),
                        shape = ExpressiveCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.chart_hourly_categories_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.chart_hourly_tap_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            CategoryHourlyStackedChart(
                                bars = state.hourlyCategoryBars,
                                selectedHourBucket = state.selectedHourBucket,
                                highlightedPackage = state.highlightedPackageName,
                                onSelectHour = { hourTs -> onSelectHourBucket(hourTs) }
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppUsageColorGroup.entries.forEach { group ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(PillShape)
                                                .background(categoryColorFor(group))
                                        )
                                        Text(
                                            text = stringResource(categoryLabelRes(group)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (state.selectedHourBucket != null || state.highlightedPackageName != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    state.selectedHourBucket?.let { hourTs ->
                                        val hourNum = Instant.ofEpochMilli(hourTs).atZone(ZoneId.systemDefault()).hour
                                        InputChip(
                                            selected = true,
                                            onClick = { onSelectHourBucket(null) },
                                            label = {
                                                Text(
                                                    stringResource(
                                                        R.string.chart_hour_filter_active,
                                                        String.format(Locale.getDefault(), "%02d:00", hourNum)
                                                    )
                                                )
                                            },
                                            trailingIcon = {
                                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            }
                                        )
                                    }
                                    state.highlightedPackageName?.let { pkg ->
                                        val label = state.apps.firstOrNull { it.packageName == pkg }?.appLabel ?: pkg
                                        InputChip(
                                            selected = true,
                                            onClick = { onToggleHighlightApp(null) },
                                            label = { Text(stringResource(R.string.chart_app_highlight_active, label)) },
                                            trailingIcon = {
                                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Header + Sort Button (Akkuverbrauch (%) / Bildschirmzeit / mAh/h)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.bento_all_apps),
                        style = MaterialTheme.typography.titleMedium
                    )

                    Box {
                        TextButton(onClick = { sortExpanded = true }) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(
                                    when (state.sortBy) {
                                        AppSortBy.BATTERY_PERCENT -> R.string.sort_battery_percent
                                        AppSortBy.SCREEN_TIME -> R.string.sort_screen_time
                                        AppSortBy.MAH_PER_HOUR -> R.string.sort_rate
                                    }
                                )
                            )
                        }
                        DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                            AppSortBy.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                when (option) {
                                                    AppSortBy.BATTERY_PERCENT -> R.string.sort_battery_percent
                                                    AppSortBy.SCREEN_TIME -> R.string.sort_screen_time
                                                    AppSortBy.MAH_PER_HOUR -> R.string.sort_rate
                                                }
                                            )
                                        )
                                    },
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

            if (state.apps.isEmpty()) {
                item {
                    EmptyStateView(
                        title = stringResource(R.string.state_empty_title),
                        subtitle = stringResource(R.string.state_empty_subtitle)
                    )
                }
            } else {
                itemsIndexed(
                    items = state.apps,
                    key = { _, item -> item.packageName }
                ) { index, app ->
                    val shape = submenuItemShape(index, state.apps.size)
                    Column {
                        val isHighlighted = state.highlightedPackageName == app.packageName
                        SubmenuAppRow(
                            app = app,
                            sortBy = state.sortBy,
                            shape = shape,
                            isHighlighted = isHighlighted,
                            onRowClick = {
                                if (state.hourlyCategoryBars.isNotEmpty() && !isHighlighted) {
                                    onToggleHighlightApp(app.packageName)
                                } else {
                                    onAppClick(app.packageName)
                                }
                            },
                            onOpenDetails = { onAppClick(app.packageName) },
                            onBrakeClick = { onBrakeClick(app) }
                        )
                        if (index < state.apps.lastIndex) {
                            Spacer(Modifier.height(3.dp))
                        }
                    }
                }

                if (state.hiddenMinorAppsCount > 0) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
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

@Composable
private fun SubmenuAppRow(
    app: OverviewAppItem,
    sortBy: AppSortBy,
    shape: Shape,
    isHighlighted: Boolean,
    onRowClick: () -> Unit,
    onOpenDetails: () -> Unit,
    onBrakeClick: () -> Unit
) {
    val sortByPercent = sortBy == AppSortBy.BATTERY_PERCENT
    val sortByScreenTime = sortBy == AppSortBy.SCREEN_TIME
    val catColor = categoryColorFor(app.colorGroup)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick),
        shape = shape,
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (isHighlighted) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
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
                    size = 40.dp
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(PillShape)
                                .background(catColor)
                        )
                        Text(
                            text = app.appLabel,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${app.displayPercent} %",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            fontWeight = if (sortByPercent) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (sortByPercent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "· ${formatMah(app.displayMah)}",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (app.isBaselineCalibrating) {
                            Text(
                                text = "· " + stringResource(R.string.calibration_baseline_progress, app.baselineActiveDays.coerceIn(0, 3)),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.tertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = formatDurationMs(app.displayTimeMs),
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            fontWeight = if (sortByScreenTime) FontWeight.Bold else FontWeight.Medium,
                            color = if (sortByScreenTime) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(onClick = onOpenDetails, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = stringResource(R.string.action_open_details),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onBrakeClick, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = stringResource(R.string.action_quick_brake),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            LinearProgressIndicator(
                progress = { app.sharePercent.coerceIn(0.02f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(PillShape),
                color = catColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
    }
}

private fun categoryLabelRes(group: AppUsageColorGroup): Int = when (group) {
    AppUsageColorGroup.SYSTEM -> R.string.cat_system
    AppUsageColorGroup.SOCIAL -> R.string.cat_social
    AppUsageColorGroup.STREAMING -> R.string.cat_streaming
    AppUsageColorGroup.GAMES -> R.string.cat_games
    AppUsageColorGroup.NAVIGATION -> R.string.cat_navigation
    AppUsageColorGroup.PRODUCTIVITY -> R.string.cat_productivity
    AppUsageColorGroup.OTHER -> R.string.cat_other
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShizukuActionsSubmenu(
    state: SettingsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    onApplyProfile: (PowerProfile) -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_actions)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = onRefresh,
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text(stringResource(R.string.action_recheck))
                    }
                }
            )
        }
    ) { padding ->
        ShizukuActionsSubmenuBody(
            state = state,
            onRefresh = onRefresh,
            onRequestPermission = onRequestPermission,
            onApplyProfile = onApplyProfile,
            modifier = Modifier.padding(padding)
        )
    }
}

@Composable
fun ShizukuActionsSubmenuBody(
    state: SettingsUiState,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    onApplyProfile: (PowerProfile) -> Unit,
    modifier: Modifier = Modifier,
    showHeaderTitle: Boolean = false
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (showHeaderTitle) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.nav_actions),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    FilledTonalButton(onClick = onRefresh) {
                        Text(stringResource(R.string.action_recheck))
                    }
                }
            }
        }
            if (state.shizukuAvailability != ShizukuAvailability.READY) {
                item {
                    val (titleRes, descRes) = when (state.shizukuAvailability) {
                        ShizukuAvailability.NOT_INSTALLED ->
                            R.string.shizuku_state_not_installed to R.string.shizuku_desc_not_installed
                        ShizukuAvailability.NOT_RUNNING ->
                            R.string.shizuku_state_not_running to R.string.actions_shizuku_inactive_desc
                        ShizukuAvailability.PERMISSION_REQUIRED ->
                            R.string.shizuku_state_permission_required to R.string.shizuku_desc_permission_required
                        ShizukuAvailability.READY ->
                            R.string.shizuku_state_ready to R.string.actions_shizuku_inactive_desc
                    }
                    EmptyStateView(
                        title = stringResource(titleRes),
                        subtitle = stringResource(descRes),
                        primaryActionLabel = if (state.shizukuAvailability == ShizukuAvailability.PERMISSION_REQUIRED) {
                            stringResource(R.string.action_request_shizuku_permission)
                        } else {
                            stringResource(R.string.action_recheck)
                        },
                        onPrimaryAction = if (state.shizukuAvailability == ShizukuAvailability.PERMISSION_REQUIRED) {
                            onRequestPermission
                        } else {
                            onRefresh
                        }
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.actions_profiles_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }

            items(state.profiles, key = { it.id }) { profile ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(profile.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                profile.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onApplyProfile(profile) },
                            enabled = state.shizukuAvailability == ShizukuAvailability.READY
                        ) {
                            Text(stringResource(R.string.action_apply))
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.actions_capabilities_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }

            items(state.capabilities, key = { it.actionId }) { cap ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ListItemCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(cap.actionId, style = MaterialTheme.typography.titleMedium)
                            Text(
                                cap.reason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = PillShape,
                            color = if (cap.supported) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Text(
                                text = stringResource(
                                    if (cap.supported) R.string.status_supported else R.string.status_unsupported
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsLogSubmenu(
    state: SettingsUiState,
    onBack: () -> Unit,
    onRunSnapshotNow: () -> Unit,
    onRunShizukuDiagnostics: () -> Unit,
    onCopyLog: () -> Unit,
    onExportLog: () -> Unit,
    onClearLog: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.diag_section_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        DiagnosticsLogSubmenuBody(
            state = state,
            onRunSnapshotNow = onRunSnapshotNow,
            onRunShizukuDiagnostics = onRunShizukuDiagnostics,
            onCopyLog = onCopyLog,
            onExportLog = onExportLog,
            onClearLog = onClearLog,
            modifier = Modifier.padding(padding)
        )
    }
}

@Composable
fun DiagnosticsLogSubmenuBody(
    state: SettingsUiState,
    onRunSnapshotNow: () -> Unit,
    onRunShizukuDiagnostics: () -> Unit,
    onCopyLog: () -> Unit,
    onExportLog: () -> Unit,
    onClearLog: () -> Unit,
    modifier: Modifier = Modifier,
    showHeaderTitle: Boolean = false
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showHeaderTitle) {
            Text(
                text = stringResource(R.string.diag_section_title),
                style = MaterialTheme.typography.headlineMedium
            )
        }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRunSnapshotNow,
                    enabled = !state.isRunningSnapshot,
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.isRunningSnapshot) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(stringResource(R.string.diag_run_snapshot), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                FilledTonalButton(
                    onClick = onRunShizukuDiagnostics,
                    enabled = !state.isRunningDiagnostics,
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.isRunningDiagnostics) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(stringResource(R.string.diag_test_shizuku), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            state.lastSnapshotReport?.let { report ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ListItemCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = report,
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            state.shizukuDiagnostics?.let { diag ->
                DiagnosticsSummaryCard(diag)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onCopyLog, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.diag_copy_log), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = onExportLog, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.diag_export_log), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = onClearLog) {
                    Text(stringResource(R.string.diag_clear_log), maxLines = 1)
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .heightIn(min = 140.dp),
                shape = ExpressiveCardShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                val recentLogs = remember(state.logEntries) {
                    state.logEntries.takeLast(120).asReversed()
                }
                if (recentLogs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.diag_log_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                } else {
                    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        recentLogs.forEach { entry ->
                            val color = when (entry.level) {
                                LogLevel.ERROR -> MaterialTheme.colorScheme.error
                                LogLevel.WARN -> MaterialTheme.colorScheme.tertiary
                                LogLevel.INFO -> MaterialTheme.colorScheme.onSurface
                                LogLevel.DEBUG -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text(
                                text = "${timeFmt.format(Date(entry.timestampMillis))} ${entry.level.shortLabel}/${entry.tag}: ${entry.message}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = color
                            )
                        }
                    }
                }
            }
    }
}

@Composable
private fun DiagnosticsSummaryCard(diag: ShizukuDiagnostics) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ListItemCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        val summary = buildString {
            appendLine("State: ${diag.availability.name}")
            appendLine("Manager: ${diag.managerVersion ?: "not installed"}")
            appendLine("Binder: ${diag.pingBinder} · API: ${diag.serverVersion ?: "-"} · UID: ${diag.serverUid ?: "-"}")
            appendLine("Permission: ${diag.permissionGranted}")
            diag.idCommandOutput?.let { appendLine("id: $it") }
            if (diag.batteryStatsLines != null) {
                appendLine("batterystats --checkin: ${diag.batteryStatsLines} lines (${diag.batteryStatsBytes ?: 0} B)")
            }
            diag.lastError?.let { append("Error: $it") }
        }.trimEnd()

        Text(
            text = summary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(12.dp)
        )
    }
}

private fun submenuItemShape(index: Int, count: Int): Shape {
    if (count <= 1) return ExpressiveCardShape
    return when (index) {
        0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
        count - 1 -> RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
        else -> RoundedCornerShape(8.dp)
    }
}
