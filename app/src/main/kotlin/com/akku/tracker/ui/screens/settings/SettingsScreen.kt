package com.akku.tracker.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.data.log.AppLogEntry
import com.akku.tracker.data.log.LogLevel
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.data.shizuku.ShizukuDiagnostics
import com.akku.tracker.domain.model.BackgroundLiveTrackingMode
import com.akku.tracker.domain.model.ProviderMode
import com.akku.tracker.ui.theme.AkkuTheme
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.ListItemCardShape
import com.akku.tracker.ui.theme.tabular
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val copiedMsg = stringResource(R.string.diag_log_copied)

    val csvExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let(viewModel::exportCsvToUri) }

    val jsonExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportBackupToUri) }

    val jsonImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::restoreBackupFromUri) }

    val logExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let(viewModel::exportLogToUri) }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    SettingsScreenContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onSetProviderMode = viewModel::setProviderMode,
        onRequestShizukuPermission = viewModel::requestShizukuPermission,
        onRefreshPermissions = viewModel::refreshPermissionsAndCapabilities,
        onOpenUsageAccess = {
            runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        },
        onSetSnapshotInterval = viewModel::setSnapshotInterval,
        onSetManualCapacity = viewModel::setManualCapacityOverride,
        onResetManualCapacity = viewModel::resetManualCapacityOverride,
        onSetBackgroundLiveMode = viewModel::setBackgroundLiveTrackingMode,
        onSetLiveChargingNotification = viewModel::setLiveChargingNotification,
        onSetAnomalyAlerts = viewModel::setAnomalyAlerts,
        onSetTileTapOpensApp = viewModel::setTileTapOpensApp,
        onSetAmoledBlack = viewModel::setAmoledBlack,
        onSetAppLanguage = viewModel::setAppLanguage,
        onExportCsv = { csvExporter.launch("akkulog_stats.csv") },
        onExportJson = { jsonExporter.launch("akkulog_backup.json") },
        onRestoreJson = { jsonImporter.launch(arrayOf("application/json")) },
        onSeedDemo = viewModel::seedDemoHistory,
        onResetTracking = viewModel::resetAllTrackingData,
        onRunSnapshotNow = viewModel::runManualSnapshotNow,
        onRunShizukuDiagnostics = viewModel::runShizukuDiagnostics,
        onCopyLog = {
            val text = viewModel.getDiagnosticLogText()
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("AkkuLog Diagnostics", text))
            scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
        },
        onExportLog = { logExporter.launch("akkulog_diagnostics.txt") },
        onClearLog = viewModel::clearDiagnosticLog,
        modifier = modifier
    )
}

@Composable
internal fun SettingsScreenContent(
    state: SettingsUiState,
    snackbarHostState: SnackbarHostState,
    onSetProviderMode: (ProviderMode) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onSetSnapshotInterval: (Int) -> Unit,
    onSetManualCapacity: (Double) -> Unit = {},
    onResetManualCapacity: () -> Unit = {},
    onSetBackgroundLiveMode: (BackgroundLiveTrackingMode) -> Unit = {},
    onSetLiveChargingNotification: (Boolean) -> Unit,
    onSetAnomalyAlerts: (Boolean) -> Unit,
    onSetTileTapOpensApp: (Boolean) -> Unit,
    onSetAmoledBlack: (Boolean) -> Unit,
    onSetAppLanguage: (String) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onRestoreJson: () -> Unit,
    onSeedDemo: () -> Unit,
    onResetTracking: () -> Unit,
    onRunSnapshotNow: () -> Unit,
    onRunShizukuDiagnostics: () -> Unit,
    onCopyLog: () -> Unit,
    onExportLog: () -> Unit,
    onClearLog: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                                FilledTonalButton(onClick = onRequestShizukuPermission) {
                                    Text(stringResource(R.string.action_grant))
                                }
                            } else if (state.shizukuAvailability != ShizukuAvailability.READY) {
                                OutlinedButton(onClick = onRefreshPermissions) {
                                    Text(stringResource(R.string.action_recheck))
                                }
                            }
                        }
                    }

                    if (!state.hasUsageAccess) {
                        OutlinedButton(
                            onClick = onOpenUsageAccess,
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
                        val intervals = listOf(15, 30, 45, 60)
                        intervals.forEachIndexed { idx, mins ->
                            SegmentedButton(
                                selected = state.prefs.snapshotIntervalMinutes == mins,
                                onClick = { onSetSnapshotInterval(mins) },
                                shape = SegmentedButtonDefaults.itemShape(idx, intervals.size)
                            ) {
                                Text("${mins}m", style = MaterialTheme.typography.labelLarge.tabular())
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text(
                        text = stringResource(R.string.settings_bg_live_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.settings_bg_live_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val liveModes = listOf(
                            BackgroundLiveTrackingMode.OFF to R.string.bg_live_mode_off,
                            BackgroundLiveTrackingMode.CHARGING_ONLY to R.string.bg_live_mode_charging,
                            BackgroundLiveTrackingMode.ACTIVE to R.string.bg_live_mode_active
                        )
                        liveModes.forEachIndexed { idx, (mode, labelRes) ->
                            SegmentedButton(
                                selected = state.prefs.backgroundLiveTrackingMode == mode,
                                onClick = { onSetBackgroundLiveMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, liveModes.size)
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    var capacityInput by remember(state.prefs.effectiveDesignCapacityMah) {
                        mutableStateOf(state.prefs.effectiveDesignCapacityMah.toInt().toString())
                    }
                    Text(
                        text = stringResource(R.string.settings_manual_capacity_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.settings_manual_capacity_desc) + " · " +
                            stringResource(R.string.capacity_source_label, state.prefs.capacitySource.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = capacityInput,
                            onValueChange = { txt -> capacityInput = txt.filter { it.isDigit() }.take(5) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            suffix = { Text("mAh") },
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                capacityInput.toDoubleOrNull()?.takeIf { it in 1000.0..20000.0 }?.let {
                                    onSetManualCapacity(it)
                                }
                            }
                        ) {
                            Text(stringResource(R.string.settings_manual_capacity_apply))
                        }
                    }
                    if (state.prefs.manualCapacityOverrideMah != null) {
                        OutlinedButton(
                            onClick = onResetManualCapacity,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.settings_manual_capacity_reset))
                        }
                    }
                }
            }

            // Diagnostics & In-App Debug Log
            item {
                SettingsSectionCard(title = stringResource(R.string.diag_section_title)) {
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
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = stringResource(R.string.diag_run_snapshot),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        FilledTonalButton(
                            onClick = onRunShizukuDiagnostics,
                            enabled = !state.isRunningDiagnostics,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (state.isRunningDiagnostics) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = stringResource(R.string.diag_test_shizuku),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    state.lastSnapshotReport?.let { report ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ListItemCardShape,
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Text(
                                text = report,
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    state.shizukuDiagnostics?.let { diag ->
                        ShizukuDiagnosticsSummaryBox(diag)
                    }

                    // Action row for Log
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCopyLog,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.diag_copy_log), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onExportLog,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.diag_export_log), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onClearLog
                        ) {
                            Text(stringResource(R.string.diag_clear_log), maxLines = 1)
                        }
                    }

                    // Inline scrollable log viewer (latest 80 entries)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp, max = 240.dp),
                        shape = ListItemCardShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        val recentLogs = remember(state.logEntries) {
                            state.logEntries.takeLast(80).asReversed()
                        }
                        if (recentLogs.isEmpty()) {
                            Text(
                                text = stringResource(R.string.diag_log_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        } else {
                            val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
                            Column(
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                        onCheckedChange = onSetLiveChargingNotification
                    )

                    SwitchSettingRow(
                        label = stringResource(R.string.settings_anomaly_alerts),
                        subtitle = stringResource(R.string.settings_anomaly_alerts_desc),
                        checked = state.prefs.anomalyAlertsEnabled,
                        onCheckedChange = onSetAnomalyAlerts
                    )

                    SwitchSettingRow(
                        label = stringResource(R.string.settings_tile_opens_app),
                        subtitle = stringResource(R.string.settings_tile_opens_app_desc),
                        checked = state.prefs.tileTapOpensApp,
                        onCheckedChange = onSetTileTapOpensApp
                    )

                    SwitchSettingRow(
                        label = stringResource(R.string.settings_amoled_black),
                        subtitle = stringResource(R.string.settings_amoled_black_desc),
                        checked = state.prefs.amoledPitchBlack,
                        onCheckedChange = onSetAmoledBlack
                    )
                }
            }

            // Language & Export / Backup
            item {
                SettingsSectionCard(title = stringResource(R.string.settings_data_language_title)) {
                    LanguageSelectorRow(
                        currentTag = state.currentLanguageTag,
                        onSelectTag = onSetAppLanguage
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onExportCsv,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.action_export_csv))
                        }
                        FilledTonalButton(
                            onClick = onExportJson,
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
                            onClick = onRestoreJson,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.action_restore_backup))
                        }
                        OutlinedButton(
                            onClick = onSeedDemo,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.action_load_demo))
                        }
                    }

                    OutlinedButton(
                        onClick = onResetTracking,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.action_reset_tracking))
                    }
                }
            }
        }
    }
}

@Composable
private fun ShizukuDiagnosticsSummaryBox(diag: ShizukuDiagnostics) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ListItemCardShape,
        color = MaterialTheme.colorScheme.surfaceContainer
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

@Preview(showBackground = true, name = "Settings Light")
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Settings Dark")
@Composable
private fun SettingsScreenPreview() {
    val state = SettingsUiState(
        shizukuAvailability = ShizukuAvailability.READY,
        hasUsageAccess = true,
        lastSnapshotReport = "Source: SHIZUKU · Apps: 42 · Deltas: 18 · Versions: 112",
        logEntries = listOf(
            AppLogEntry(1L, 1_765_746_000_000L, LogLevel.INFO, "AkkuShizuku", "evaluateCurrentState: READY (api=13, uid=2000)"),
            AppLogEntry(2L, 1_765_746_001_000L, LogLevel.INFO, "ShizukuProvider", "Shizuku dumpsys parsed: rawLines=2840, parsedApps=42")
        )
    )
    AkkuTheme(dynamicColor = false) {
        SettingsScreenContent(
            state = state,
            snackbarHostState = remember { SnackbarHostState() },
            onSetProviderMode = {},
            onRequestShizukuPermission = {},
            onRefreshPermissions = {},
            onOpenUsageAccess = {},
            onSetSnapshotInterval = {},
            onSetLiveChargingNotification = {},
            onSetAnomalyAlerts = {},
            onSetTileTapOpensApp = {},
            onSetAmoledBlack = {},
            onSetAppLanguage = {},
            onExportCsv = {},
            onExportJson = {},
            onRestoreJson = {},
            onSeedDemo = {},
            onResetTracking = {},
            onRunSnapshotNow = {},
            onRunShizukuDiagnostics = {},
            onCopyLog = {},
            onExportLog = {},
            onClearLog = {}
        )
    }
}
