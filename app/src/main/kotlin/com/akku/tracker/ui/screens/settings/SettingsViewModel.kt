package com.akku.tracker.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Immutable
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.data.log.AppLogEntry
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.data.prefs.UserPreferences
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.data.shizuku.ShizukuDiagnostics
import com.akku.tracker.data.provider.PairedBluetoothDeviceInfo
import com.akku.tracker.domain.model.ActionCapability
import com.akku.tracker.domain.model.OverlaySettings
import com.akku.tracker.domain.model.BackgroundLiveTrackingMode
import com.akku.tracker.domain.model.PowerProfile
import com.akku.tracker.domain.model.ProviderMode
import com.akku.tracker.system.BatteryOverlayController
import com.akku.tracker.system.LiveTelemetryServiceController
import com.akku.tracker.system.SnapshotScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class SettingsUiState(
    val prefs: UserPreferences = UserPreferences(),
    val shizukuAvailability: ShizukuAvailability = ShizukuAvailability.NOT_RUNNING,
    val hasUsageAccess: Boolean = false,
    val canPostPromotedLiveUpdates: Boolean = false,
    val capabilities: List<ActionCapability> = emptyList(),
    val profiles: List<PowerProfile> = emptyList(),
    val currentLanguageTag: String = "",
    val statusMessage: String? = null,
    val isRunningSnapshot: Boolean = false,
    val isRunningDiagnostics: Boolean = false,
    val lastSnapshotReport: String? = null,
    val shizukuDiagnostics: ShizukuDiagnostics? = null,
    val logEntries: List<AppLogEntry> = emptyList(),
    val pairedBluetoothDevices: List<PairedBluetoothDeviceInfo> = emptyList(),
    val hasBluetoothPermission: Boolean = false
)

class SettingsViewModel(
    private val appContext: Context,
    private val container: AkkuAppContainer
) : ViewModel() {

    private val capabilitiesFlow = MutableStateFlow<List<ActionCapability>>(emptyList())
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val usageAccessFlow = MutableStateFlow(container.standardProvider.hasUsageAccessPermission())
    private val promotedStatusFlow = MutableStateFlow(container.chargingLiveNotificationManager.canPostPromotedLiveUpdates())
    private val isRunningSnapshotFlow = MutableStateFlow(false)
    private val isRunningDiagnosticsFlow = MutableStateFlow(false)
    private val lastSnapshotReportFlow = MutableStateFlow<String?>(null)
    private val shizukuDiagnosticsFlow = MutableStateFlow<ShizukuDiagnostics?>(null)
    private val btDevicesFlow = MutableStateFlow<List<PairedBluetoothDeviceInfo>>(emptyList())
    private val btPermFlow = MutableStateFlow(container.bluetoothInspector.hasConnectPermission())

    private val diagBundleFlow = combine(
        isRunningSnapshotFlow,
        isRunningDiagnosticsFlow,
        lastSnapshotReportFlow,
        shizukuDiagnosticsFlow,
        AppLogger.entriesFlow,
        btDevicesFlow,
        btPermFlow
    ) { vals ->
        @Suppress("UNCHECKED_CAST")
        DiagBundle(
            isRunningSnapshot = vals[0] as Boolean,
            isRunningDiagnostics = vals[1] as Boolean,
            lastSnapshotReport = vals[2] as String?,
            shizukuDiagnostics = vals[3] as ShizukuDiagnostics?,
            logEntries = vals[4] as List<AppLogEntry>,
            btDevices = vals[5] as List<PairedBluetoothDeviceInfo>,
            hasBtPerm = vals[6] as Boolean
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        container.preferencesRepository.preferencesFlow,
        container.preferencesRepository.powerProfilesFlow,
        container.shizukuBridge.availabilityFlow,
        usageAccessFlow,
        promotedStatusFlow,
        capabilitiesFlow,
        statusMessageFlow,
        diagBundleFlow
    ) { values ->
        val prefs = values[0] as UserPreferences
        @Suppress("UNCHECKED_CAST")
        val profiles = values[1] as List<PowerProfile>
        val shizuku = values[2] as ShizukuAvailability
        val usageAccess = values[3] as Boolean
        val promoted = values[4] as Boolean
        @Suppress("UNCHECKED_CAST")
        val caps = values[5] as List<ActionCapability>
        val msg = values[6] as String?
        val diag = values[7] as DiagBundle

        val currentTag = AppCompatDelegate.getApplicationLocales().toLanguageTags()

        SettingsUiState(
            prefs = prefs,
            shizukuAvailability = shizuku,
            hasUsageAccess = usageAccess,
            canPostPromotedLiveUpdates = promoted,
            capabilities = caps,
            profiles = profiles,
            currentLanguageTag = currentTag,
            statusMessage = msg,
            isRunningSnapshot = diag.isRunningSnapshot,
            isRunningDiagnostics = diag.isRunningDiagnostics,
            lastSnapshotReport = diag.lastSnapshotReport,
            shizukuDiagnostics = diag.shizukuDiagnostics,
            logEntries = diag.logEntries,
            pairedBluetoothDevices = diag.btDevices,
            hasBluetoothPermission = diag.hasBtPerm
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState()
    )

    init {
        refreshPermissionsAndCapabilities()
    }

    fun refreshPermissionsAndCapabilities() {
        usageAccessFlow.value = container.standardProvider.hasUsageAccessPermission()
        promotedStatusFlow.value = container.chargingLiveNotificationManager.canPostPromotedLiveUpdates()
        refreshBluetoothDevices()
        viewModelScope.launch {
            container.shizukuBridge.awaitAvailability()
            capabilitiesFlow.value = container.shizukuPowerActionsManager.probeCapabilities()
        }
    }

    fun refreshBluetoothDevices() {
        val hasPerm = container.bluetoothInspector.hasConnectPermission()
        btPermFlow.value = hasPerm
        if (hasPerm) {
            viewModelScope.launch(Dispatchers.IO) {
                btDevicesFlow.value = container.bluetoothInspector.listPairedDevices()
            }
        } else {
            btDevicesFlow.value = emptyList()
        }
    }

    fun updateOverlaySettings(updated: OverlaySettings) {
        viewModelScope.launch {
            container.preferencesRepository.updateOverlaySettings(updated)
            BatteryOverlayController.sync(appContext, updated)
        }
    }

    fun setFullChargeReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setFullChargeReminderEnabled(enabled)
        }
    }

    fun setBatteryInUseSinceMillis(millis: Long?) {
        viewModelScope.launch {
            container.preferencesRepository.setBatteryInUseSinceMillis(millis)
        }
    }

    fun dismissDailyTipToday() {
        viewModelScope.launch {
            val todayIso = java.time.LocalDate.now().toString()
            container.preferencesRepository.setDailyTipDismissedDate(todayIso)
        }
    }

    fun setManualCapacityOverride(mah: Double) {
        viewModelScope.launch {
            val clamped = mah.coerceIn(1000.0, 20000.0)
            container.preferencesRepository.setManualCapacityOverrideMah(clamped)
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
            statusMessageFlow.value = "Design capacity: ${clamped.toInt()} mAh (Manual)"
        }
    }

    fun resetManualCapacityOverride() {
        viewModelScope.launch {
            container.preferencesRepository.setManualCapacityOverrideMah(null)
            val detected = container.snapshotCoordinator.detectAndPersistCapacity()
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
            statusMessageFlow.value = "Auto capacity: ${detected.toInt()} mAh"
        }
    }

    fun runManualSnapshotNow() {
        if (isRunningSnapshotFlow.value) return
        viewModelScope.launch {
            isRunningSnapshotFlow.value = true
            usageAccessFlow.value = container.standardProvider.hasUsageAccessPermission()
            val result = container.snapshotCoordinator.runSnapshotDetailed("settings_manual_test")
            result.fold(
                onSuccess = { summary ->
                    val report = buildString {
                        append("Source: ${summary.source.name}")
                        append(" · Apps: ${summary.capturedApps}")
                        append(" · Deltas: ${summary.writtenDeltas}")
                        append(" · Versions: ${summary.versionsSynced}")
                        if (summary.resetCount > 0) append(" · Resets: ${summary.resetCount}")
                        if (!summary.fallbackReason.isNullOrBlank()) {
                            append("\nFallback: ${summary.fallbackReason}")
                        }
                    }
                    lastSnapshotReportFlow.value = report
                    statusMessageFlow.value = "Snapshot OK (${summary.source.name}: ${summary.capturedApps} apps)"
                },
                onFailure = { err ->
                    val msg = "${err.javaClass.simpleName}: ${err.message}"
                    lastSnapshotReportFlow.value = "ERROR: $msg"
                    statusMessageFlow.value = msg
                }
            )
            isRunningSnapshotFlow.value = false
        }
    }

    fun runShizukuDiagnostics() {
        if (isRunningDiagnosticsFlow.value) return
        viewModelScope.launch {
            isRunningDiagnosticsFlow.value = true
            usageAccessFlow.value = container.standardProvider.hasUsageAccessPermission()
            val result = container.shizukuBridge.runDiagnostics()
            shizukuDiagnosticsFlow.value = result
            capabilitiesFlow.value = container.shizukuPowerActionsManager.probeCapabilities()
            statusMessageFlow.value = "Shizuku: ${result.availability.name}" +
                (result.batteryStatsLines?.let { " ($it batterystats lines)" } ?: "")
            isRunningDiagnosticsFlow.value = false
        }
    }

    fun getDiagnosticLogText(): String = AppLogger.formatAllAsText()

    fun clearDiagnosticLog() {
        AppLogger.clear()
        statusMessageFlow.value = "Log cleared"
    }

    fun exportLogToUri(uri: Uri) {
        viewModelScope.launch {
            val text = AppLogger.formatAllAsText()
            writeToUri(uri, text)
            statusMessageFlow.value = "Diagnostic log exported"
        }
    }

    fun requestShizukuPermission() {
        container.shizukuBridge.requestPermission()
    }

    fun setProviderMode(mode: ProviderMode) {
        viewModelScope.launch {
            container.preferencesRepository.setProviderMode(mode)
        }
    }

    fun setSnapshotInterval(minutes: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setSnapshotIntervalMinutes(minutes)
            SnapshotScheduler.scheduleNext(appContext, minutes)
        }
    }

    fun setBackgroundLiveTrackingMode(mode: BackgroundLiveTrackingMode) {
        viewModelScope.launch {
            container.preferencesRepository.setBackgroundLiveTrackingMode(mode)
            val isCharging = container.hardwareSampler.sample().isCharging
            LiveTelemetryServiceController.sync(appContext, mode, isCharging)
        }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setAmoledPitchBlack(enabled) }
    }

    fun setLiveChargingNotification(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setLiveChargingNotificationEnabled(enabled)
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
        }
    }

    fun setAnomalyAlerts(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setAnomalyAlertsEnabled(enabled) }
    }

    fun setTileTapOpensApp(opensApp: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setTileTapOpensApp(opensApp) }
    }

    fun applyProfile(profile: PowerProfile) {
        viewModelScope.launch {
            val outcomes = container.shizukuPowerActionsManager.applyProfile(profile)
            val okCount = outcomes.count { it.success }
            statusMessageFlow.value = "${profile.name}: $okCount/${outcomes.size}"
        }
    }

    fun setAppLanguage(languageTag: String) {
        val locales = if (languageTag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(languageTag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun exportCsvToUri(uri: Uri) {
        viewModelScope.launch {
            val csv = container.batteryRepository.exportDailyCsv()
            writeToUri(uri, csv)
            statusMessageFlow.value = "CSV exported"
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val json = container.batteryRepository.exportBackupJson()
            writeToUri(uri, json)
            statusMessageFlow.value = "Backup exported"
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val raw = readFromUri(uri)
            val res = container.batteryRepository.restoreBackupJson(raw)
            statusMessageFlow.value = res.fold(
                onSuccess = { count -> "Restored $count rows" },
                onFailure = { err -> err.message ?: "Restore failed" }
            )
        }
    }


    fun resetAllTrackingData() {
        viewModelScope.launch {
            container.batteryRepository.resetAllTrackingData()
            container.preferencesRepository.recordSnapshotStatus(
                source = container.preferencesRepository.preferencesFlow.first().lastActiveSource,
                timestampMillis = 0L,
                fallbackReason = null
            )
            container.snapshotCoordinator.runSnapshotDetailed("reset_baseline")
            statusMessageFlow.value = "Tracking reset & baseline captured"
        }
    }

    fun seedDemoHistory() {
        viewModelScope.launch {
            container.batteryRepository.seedDemoHistoryIfEmpty(force = true)
            container.snapshotCoordinator.refreshFastDeviceEtaOnly()
            statusMessageFlow.value = "Demo history loaded"
        }
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    private suspend fun writeToUri(uri: Uri, content: String) = withContext(Dispatchers.IO) {
        appContext.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(content.toByteArray(Charsets.UTF_8))
        }
    }

    private suspend fun readFromUri(uri: Uri): String = withContext(Dispatchers.IO) {
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            stream.bufferedReader(Charsets.UTF_8).readText()
        }.orEmpty()
    }

    private data class DiagBundle(
        val isRunningSnapshot: Boolean,
        val isRunningDiagnostics: Boolean,
        val lastSnapshotReport: String?,
        val shizukuDiagnostics: ShizukuDiagnostics?,
        val logEntries: List<AppLogEntry>,
        val btDevices: List<PairedBluetoothDeviceInfo>,
        val hasBtPerm: Boolean
    )

    class Factory(
        private val context: Context,
        private val container: AkkuAppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(context.applicationContext, container) as T
    }
}
