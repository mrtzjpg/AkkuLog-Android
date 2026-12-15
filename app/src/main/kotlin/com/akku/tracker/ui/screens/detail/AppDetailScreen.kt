package com.akku.tracker.ui.screens.detail

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.domain.model.AppBaseline
import com.akku.tracker.domain.model.AppVersionRecord
import com.akku.tracker.ui.components.AppBrakeBottomSheet
import com.akku.tracker.ui.components.AppIcon
import com.akku.tracker.ui.components.ChartBarPoint
import com.akku.tracker.ui.components.EmptyStateView
import com.akku.tracker.ui.components.ErrorStateView
import com.akku.tracker.ui.components.LoadingStateView
import com.akku.tracker.ui.components.UsageTrendChart
import com.akku.tracker.ui.theme.AkkuTheme
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.ListItemCardShape
import com.akku.tracker.ui.theme.PillShape
import com.akku.tracker.ui.theme.tabular
import com.akku.tracker.ui.util.formatDateTime
import com.akku.tracker.ui.util.formatDurationMs
import com.akku.tracker.ui.util.formatMah
import com.akku.tracker.ui.util.formatMahPerHour

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(
    viewModel: AppDetailViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showBrakeSheet by remember { mutableStateOf(false) }

    LaunchedEffect(state.actionFeedback) {
        state.actionFeedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearFeedback()
        }
    }

    if (showBrakeSheet) {
        AppBrakeBottomSheet(
            appLabel = state.appLabel,
            packageName = state.packageName,
            shizukuReady = state.shizukuReady,
            onForceStop = {
                viewModel.forceStop()
                showBrakeSheet = false
            },
            onSetStandbyRare = {
                viewModel.setStandbyBucket("rare")
                showBrakeSheet = false
            },
            onSetStandbyRestricted = {
                viewModel.setStandbyBucket("restricted")
                showBrakeSheet = false
            },
            onRestrictBackground = {
                viewModel.restrictBackground()
                showBrakeSheet = false
            },
            onDismiss = { showBrakeSheet = false }
        )
    }

    AppDetailScreenContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onOpenBrakeSheet = { showBrakeSheet = true },
        onForceStop = viewModel::forceStop,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppDetailScreenContent(
    state: AppDetailUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpenBrakeSheet: () -> Unit,
    onForceStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.appLabel.ifBlank { state.packageName },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (!state.isLoading && state.errorMessage == null) {
                Surface(
                    tonalElevation = 3.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenBrakeSheet,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_standby_restrict_short),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onForceStop,
                            enabled = state.shizukuReady,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_stop_app_short),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when {
                state.isLoading -> {
                    item { LoadingStateView(stringResource(R.string.state_loading_usage)) }
                }

                state.errorMessage != null -> {
                    item {
                        ErrorStateView(
                            title = stringResource(R.string.state_error_title),
                            message = state.errorMessage.orEmpty(),
                            onRetry = onBack
                        )
                    }
                }

                else -> {
                    // Header with icon, version & since-install subtitle
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            AppIcon(
                                packageName = state.packageName,
                                appLabel = state.appLabel,
                                isUninstalled = state.isUninstalled,
                                size = 52.dp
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
                            if (state.isUninstalled) {
                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = stringResource(R.string.badge_uninstalled),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 3-Column Expressive Metric Trio (Total / Active Rate / Background %)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TrioMetricColumn(
                                value = formatMah(state.totalOnBatteryMah),
                                label = stringResource(R.string.detail_total_label),
                                highlighted = true,
                                modifier = Modifier.weight(1f)
                            )
                            TrioMetricColumn(
                                value = formatMahPerHour(state.fgMahPerHour),
                                label = stringResource(R.string.detail_active_label),
                                modifier = Modifier.weight(1f)
                            )
                            TrioMetricColumn(
                                value = "${state.backgroundSharePercent}%",
                                label = stringResource(R.string.detail_bg_label),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Baseline & Network context pill
                    state.baseline?.let { baseline ->
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = ExpressiveCardShape,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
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
                                        style = MaterialTheme.typography.bodyMedium.tabular(),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }

                    // Long-term combined bar + curve chart
                    if (state.trendPoints.isNotEmpty()) {
                        item {
                            UsageTrendChart(
                                title = stringResource(R.string.detail_long_term_chart),
                                unitLabel = stringResource(R.string.unit_mah),
                                points = state.trendPoints,
                                showTrendLine = true
                            )
                        }
                    }

                    // Grouped metric rows matching the mockup
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ExpressiveCardShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                DetailMetricListRow(
                                    icon = Icons.Rounded.PhoneAndroid,
                                    label = stringResource(R.string.metric_fg_time),
                                    value = formatDurationMs(state.totalFgTimeMs)
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                                DetailMetricListRow(
                                    icon = Icons.Rounded.VisibilityOff,
                                    label = stringResource(R.string.metric_bg_time),
                                    value = formatDurationMs(state.totalBgTimeMs)
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                                DetailMetricListRow(
                                    icon = Icons.Rounded.Alarm,
                                    label = stringResource(R.string.metric_wakelocks),
                                    value = formatDurationMs(state.totalWakelockMs)
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                                DetailMetricListRow(
                                    icon = Icons.Rounded.Wifi,
                                    label = stringResource(R.string.detail_wifi_mobile_split),
                                    value = "${state.wifiSharePercent}% / ${state.mobileSharePercent}%"
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                                DetailMetricListRow(
                                    icon = Icons.Rounded.BatteryChargingFull,
                                    label = stringResource(R.string.context_on_charger),
                                    value = formatMah(state.totalOnChargerMah)
                                )
                            }
                        }
                    }

                    item {
                        Text(
                            text = stringResource(R.string.detail_update_history),
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    if (state.versions.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = stringResource(R.string.detail_no_updates_title),
                                subtitle = stringResource(R.string.detail_no_updates_subtitle)
                            )
                        }
                    } else {
                        items(state.versions) { ver ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = ListItemCardShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "v${ver.versionName} (${ver.versionCode})",
                                        style = MaterialTheme.typography.titleMedium.tabular()
                                    )
                                    Text(
                                        text = formatDateTime(ver.lastUpdateTime),
                                        style = MaterialTheme.typography.bodyMedium.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun TrioMetricColumn(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = ListItemCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.tabular(),
                fontWeight = FontWeight.Bold,
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
private fun DetailMetricListRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.tabular(),
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Preview(showBackground = true, name = "App Detail Light")
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "App Detail Dark")
@Composable
private fun AppDetailScreenPreview() {
    val state = AppDetailUiState(
        isLoading = false,
        packageName = "com.google.android.youtube",
        appLabel = "YouTube",
        latestVersionName = "19.42.34",
        totalOnBatteryMah = 1240.0,
        totalOnChargerMah = 115.0,
        totalFgTimeMs = 11_520_000L,
        totalBgTimeMs = 3_840_000L,
        totalWakelockMs = 720_000L,
        fgMahPerHour = 387.0,
        backgroundSharePercent = 12,
        wifiSharePercent = 76,
        mobileSharePercent = 24,
        baseline = AppBaseline("com.google.android.youtube", 360.0, 340.0, 410.0, 18.0, 14, false, 290.0, 15.0),
        versions = listOf(AppVersionRecord("com.google.android.youtube", 194234L, "19.42.34", 1_765_700_000_000L, 1_765_600_000_000L)),
        trendPoints = listOf(
            ChartBarPoint("Mo", 160.0, 20.0),
            ChartBarPoint("Di", 120.0, 15.0),
            ChartBarPoint("Mi", 190.0, 25.0),
            ChartBarPoint("Do", 140.0, 18.0),
            ChartBarPoint("Fr", 230.0, 30.0)
        ),
        shizukuReady = true
    )
    AkkuTheme(dynamicColor = false) {
        AppDetailScreenContent(
            state = state,
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onOpenBrakeSheet = {},
            onForceStop = {}
        )
    }
}
