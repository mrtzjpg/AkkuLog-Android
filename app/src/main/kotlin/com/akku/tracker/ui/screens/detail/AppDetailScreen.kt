package com.akku.tracker.ui.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.ui.components.AppBrakeBottomSheet
import com.akku.tracker.ui.components.AppIcon
import com.akku.tracker.ui.components.EmptyStateView
import com.akku.tracker.ui.components.ErrorStateView
import com.akku.tracker.ui.components.LoadingStateView
import com.akku.tracker.ui.components.UsageTrendChart
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.HeroCardShape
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

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(state.appLabel.ifBlank { state.packageName }) },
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
                    item {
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        AppIcon(
                                            packageName = state.packageName,
                                            appLabel = state.appLabel,
                                            isUninstalled = state.isUninstalled,
                                            size = 44.dp
                                        )
                                        Text(
                                            text = stringResource(R.string.detail_lifetime_title),
                                            style = MaterialTheme.typography.titleMedium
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

                                Text(
                                    text = formatMah(state.totalOnBatteryMah),
                                    style = MaterialTheme.typography.displaySmall.tabular(),
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    DetailStatChip(
                                        label = stringResource(R.string.detail_fg_rate),
                                        value = formatMahPerHour(state.fgMahPerHour),
                                        modifier = Modifier.weight(1f)
                                    )
                                    DetailStatChip(
                                        label = stringResource(R.string.detail_bg_share),
                                        value = "${state.backgroundSharePercent}%",
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    DetailStatChip(
                                        label = stringResource(R.string.detail_fg_bg_time),
                                        value = "${formatDurationMs(state.totalFgTimeMs)} / ${formatDurationMs(state.totalBgTimeMs)}",
                                        modifier = Modifier.weight(1f)
                                    )
                                    DetailStatChip(
                                        label = stringResource(R.string.detail_wifi_mobile_split),
                                        value = "${state.wifiSharePercent}% / ${state.mobileSharePercent}%",
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Text(
                                    text = stringResource(
                                        R.string.detail_on_charger_total,
                                        formatMah(state.totalOnChargerMah)
                                    ),
                                    style = MaterialTheme.typography.bodyMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Button(
                                    onClick = { showBrakeSheet = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Bolt, contentDescription = null)
                                    Text(
                                        text = stringResource(R.string.action_quick_brake),
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    state.baseline?.let { baseline ->
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = ExpressiveCardShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.detail_baseline_title),
                                        style = MaterialTheme.typography.titleMedium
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (state.trendPoints.isNotEmpty()) {
                        item {
                            UsageTrendChart(
                                title = stringResource(R.string.detail_long_term_chart),
                                unitLabel = stringResource(R.string.unit_mah),
                                points = state.trendPoints
                            )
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
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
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
private fun DetailStatChip(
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
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabular()
            )
        }
    }
}
