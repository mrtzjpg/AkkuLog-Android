package com.akku.tracker.ui.screens.health

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.domain.model.ChargerType
import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.ui.components.ChartBarPoint
import com.akku.tracker.ui.components.EmptyStateView
import com.akku.tracker.ui.components.ErrorStateView
import com.akku.tracker.ui.components.LoadingStateView
import com.akku.tracker.ui.components.UsageTrendChart
import com.akku.tracker.ui.theme.AkkuTheme
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.HeroCardShape
import com.akku.tracker.ui.theme.ListItemCardShape
import com.akku.tracker.ui.theme.PillShape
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
    BatteryHealthScreenContent(state = state, modifier = modifier)
}

@Composable
internal fun BatteryHealthScreenContent(
    state: BatteryHealthUiState,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.nav_health),
                    style = MaterialTheme.typography.headlineMedium
                )
                Surface(
                    shape = PillShape,
                    color = if (state.liveIsCharging) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = "${state.liveLevelPercent}% · " + stringResource(
                            if (state.liveIsCharging) R.string.health_status_charging else R.string.health_status_discharging
                        ),
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(PillShape)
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

                // Battery-Guru-inspired Live Sensors Grid
                item {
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
                                text = stringResource(R.string.health_live_telemetry),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HealthStatTile(
                                    label = stringResource(R.string.metric_current),
                                    value = "${if (state.liveIsCharging) "+" else "-"}${state.liveCurrentMa} mA",
                                    modifier = Modifier.weight(1f)
                                )
                                HealthStatTile(
                                    label = stringResource(R.string.metric_power),
                                    value = String.format(Locale.getDefault(), "%.1f W", state.livePowerWatts),
                                    modifier = Modifier.weight(1f)
                                )
                                HealthStatTile(
                                    label = stringResource(R.string.metric_voltage),
                                    value = String.format(Locale.getDefault(), "%.2f V", state.liveVoltageVolts),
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
                            val totalSplit = (state.onBatteryMahTotal + state.onChargerMahTotal).coerceAtLeast(1.0)
                            val batteryShare = (state.onBatteryMahTotal / totalSplit).toFloat().coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { batteryShare },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(PillShape)
                            )
                        }
                    }
                }

                if (state.temperatureTrend.isNotEmpty()) {
                    item {
                        UsageTrendChart(
                            title = stringResource(R.string.health_temp_trend),
                            unitLabel = "°C",
                            points = state.temperatureTrend,
                            showTrendLine = true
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
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.SemiBold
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

@Preview(showBackground = true, name = "Health Light")
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Health Dark")
@Composable
private fun BatteryHealthScreenPreview() {
    val state = BatteryHealthUiState(
        isLoading = false,
        estimatedCapacityMah = 4830.0,
        designCapacityMah = 5000.0,
        healthPercent = 97,
        cycleCount = 148.4,
        currentTempCelsius = 32.4f,
        liveCurrentMa = 420,
        livePowerWatts = 1.7,
        liveVoltageVolts = 4.06,
        liveIsCharging = false,
        liveLevelPercent = 64,
        onBatteryMahTotal = 18420.0,
        onChargerMahTotal = 2310.0,
        temperatureTrend = listOf(
            ChartBarPoint("10h", 29.5),
            ChartBarPoint("12h", 31.0),
            ChartBarPoint("14h", 34.2),
            ChartBarPoint("16h", 32.1)
        ),
        chargingSessions = listOf(
            ChargingSession(1L, 1_765_700_000_000L, 1_765_705_000_000L, 20, 85, 3140.0, 4830.0, 36.2f, ChargerType.AC, true)
        )
    )
    AkkuTheme(dynamicColor = false) {
        BatteryHealthScreenContent(state = state)
    }
}
