package com.akku.tracker.ui.screens.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.domain.model.ProviderMode
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.tabular

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val csvExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let(viewModel::exportCsvToUri) }

    val jsonExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportBackupToUri) }

    val jsonImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::restoreBackupFromUri) }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        SnackbarHost(snackbarHostState)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.nav_settings),
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            // Data Source & Permissions
            item {
                SettingsSectionCard(title = stringResource(R.string.settings_data_source_title)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ProviderMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = state.prefs.providerMode == mode,
                                onClick = { viewModel.setProviderMode(mode) },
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
                        val shizukuLabel = when (state.shizukuAvailability) {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.shizukuAvailability == ShizukuAvailability.PERMISSION_REQUIRED) {
                                FilledTonalButton(onClick = viewModel::requestShizukuPermission) {
                                    Text(stringResource(R.string.action_grant))
                                }
                            } else if (state.shizukuAvailability != ShizukuAvailability.READY) {
                                OutlinedButton(onClick = viewModel::refreshPermissionsAndCapabilities) {
                                    Text(stringResource(R.string.action_recheck))
                                }
                            }
                        }
                    }

                    if (!state.hasUsageAccess) {
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.action_open_usage_access))
                        }
                    }

                    Text(
                        text = stringResource(
                            R.string.settings_snapshot_interval,
                            state.prefs.snapshotIntervalMinutes
                        ),
                        style = MaterialTheme.typography.bodyMedium.tabular()
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val intervals = listOf(30, 45, 60)
                        intervals.forEachIndexed { idx, mins ->
                            SegmentedButton(
                                selected = state.prefs.snapshotIntervalMinutes == mins,
                                onClick = { viewModel.setSnapshotInterval(mins) },
                                shape = SegmentedButtonDefaults.itemShape(idx, intervals.size)
                            ) {
                                Text("${mins}m", style = MaterialTheme.typography.labelLarge.tabular())
                            }
                        }
                    }
                }
            }

            // Notifications, Tile & Appearance
            item {
                SettingsSectionCard(title = stringResource(R.string.settings_system_ui_title)) {
                    SwitchSettingRow(
                        label = stringResource(R.string.settings_live_charging_notif),
                        subtitle = if (Build.VERSION.SDK_INT >= 36) {
                            stringResource(
                                if (state.canPostPromotedLiveUpdates) {
                                    R.string.settings_live_updates_active
                                } else {
                                    R.string.settings_live_updates_fallback
                                }
                            )
                        } else {
                            stringResource(R.string.settings_live_updates_legacy)
                        },
                        checked = state.prefs.liveChargingNotificationEnabled,
                        onCheckedChange = viewModel::setLiveChargingNotification
                    )

                    SwitchSettingRow(
                        label = stringResource(R.string.settings_anomaly_alerts),
                        subtitle = stringResource(R.string.settings_anomaly_alerts_desc),
                        checked = state.prefs.anomalyAlertsEnabled,
                        onCheckedChange = viewModel::setAnomalyAlerts
                    )

                    SwitchSettingRow(
                        label = stringResource(R.string.settings_tile_opens_app),
                        subtitle = stringResource(R.string.settings_tile_opens_app_desc),
                        checked = state.prefs.tileTapOpensApp,
                        onCheckedChange = viewModel::setTileTapOpensApp
                    )

                    SwitchSettingRow(
                        label = stringResource(R.string.settings_amoled_black),
                        subtitle = stringResource(R.string.settings_amoled_black_desc),
                        checked = state.prefs.amoledPitchBlack,
                        onCheckedChange = viewModel::setAmoledBlack
                    )
                }
            }

            // Language & Export / Backup
            item {
                SettingsSectionCard(title = stringResource(R.string.settings_data_language_title)) {
                    LanguageSelectorRow(
                        currentTag = state.currentLanguageTag,
                        onSelectTag = viewModel::setAppLanguage
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { csvExporter.launch("akkulog_stats.csv") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.action_export_csv))
                        }
                        FilledTonalButton(
                            onClick = { jsonExporter.launch("akkulog_backup.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.action_export_json))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { jsonImporter.launch(arrayOf("application/json")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.action_restore_backup))
                        }
                        OutlinedButton(
                            onClick = viewModel::seedDemoHistory,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.action_load_demo))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun SwitchSettingRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun LanguageSelectorRow(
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
        Text(
            text = stringResource(R.string.settings_language),
            style = MaterialTheme.typography.bodyLarge
        )
        androidx.compose.foundation.layout.Box {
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
