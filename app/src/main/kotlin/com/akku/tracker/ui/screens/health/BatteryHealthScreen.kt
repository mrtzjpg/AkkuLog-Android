package com.akku.tracker.ui.screens.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.ui.components.EmptyStateView
import com.akku.tracker.ui.components.ErrorStateView
import com.akku.tracker.ui.components.LoadingStateView
import com.akku.tracker.ui.components.UsageTrendChart
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.HeroCardShape
import com.akku.tracker.ui.theme.ListItemCardShape
import com.akku.tracker.ui.theme.tabular
import com.akku.tracker.ui.util.formatDateTime
import com.akku.tracker.ui.util.formatMah
import java.util.Locale

@Composable
fun BatteryHealthScreen(
    viewModel: BatteryHealthViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_health),
                style = MaterialTheme.typography.headlineMedium
            )
        }

        when {
            state.isLoading -> {
                item { LoadingStateView(stringResource(R.string.state_loading_usage)) }
            }

            state.errorMessage != null -> {
                item {
                    ErrorStateView(
                        title = stringResource(R.string.state_error_title),
                        message = state.errorMessage.orEmpty(),
                        onRetry = {}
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
                            Text(
                                text = stringResource(R.string.health_capacity_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${state.healthPercent}%",
                                    style = MaterialTheme.typography.displaySmall.tabular(),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${formatMah(state.estimatedCapacityMah)} / ${formatMah(state.designCapacityMah)}",
                                    style = MaterialTheme.typography.titleMedium.tabular()
                                )
                            }
                            LinearProgressIndicator(
                                progress = { state.healthPercent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HealthStatTile(
                                    label = stringResource(R.string.health_cycles),
                                    value = String.format(Locale.getDefault(), "%.1f", state.cycleCount),
                                    modifier = Modifier.weight(1f)
                                )
                                HealthStatTile(
                                    label = stringResource(R.string.health_temp_now),
                                    value = String.format(Locale.getDefault(), "%.1f °C", state.currentTempCelsius),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = ExpressiveCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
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
                                HealthStatTile(
                                    label = stringResource(R.string.context_on_battery),
                                    value = formatMah(state.onBatteryMahTotal),
                                    modifier = Modifier.weight(1f)
                                )
                                HealthStatTile(
                                    label = stringResource(R.string.context_on_charger),
                                    value = formatMah(state.onChargerMahTotal),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (state.temperatureTrend.isNotEmpty()) {
                    item {
                        UsageTrendChart(
                            title = stringResource(R.string.health_temp_trend),
                            unitLabel = "°C",
                            points = state.temperatureTrend
                        )
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.health_charging_sessions),
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                if (state.chargingSessions.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = stringResource(R.string.health_no_sessions_title),
                            subtitle = stringResource(R.string.health_no_sessions_subtitle)
                        )
                    }
                } else {
                    items(state.chargingSessions, key = { it.id }) { session ->
                        ChargingSessionRow(session)
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthStatTile(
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

@Composable
private fun ChargingSessionRow(session: ChargingSession) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ListItemCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${session.startLevel}% → ${session.endLevel}% (${session.chargerType.name})",
                    style = MaterialTheme.typography.titleMedium.tabular()
                )
                Text(
                    text = "+${formatMah(session.chargedMah)}",
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDateTime(session.startTime),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(Locale.getDefault(), "%.1f °C", session.maxTempCelsius),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
