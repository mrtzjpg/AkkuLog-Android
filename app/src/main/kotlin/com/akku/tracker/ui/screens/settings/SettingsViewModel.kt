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
import com.akku.tracker.data.prefs.UserPreferences
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.domain.model.ActionCapability
import com.akku.tracker.domain.model.PowerProfile
import com.akku.tracker.domain.model.ProviderMode
import com.akku.tracker.system.SnapshotScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
    val statusMessage: String? = null
)

class SettingsViewModel(
    private val appContext: Context,
    private val container: AkkuAppContainer
) : ViewModel() {

    private val capabilitiesFlow = MutableStateFlow<List<ActionCapability>>(emptyList())
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val shizukuStatusFlow = MutableStateFlow(container.shizukuBridge.checkAvailability())
    private val usageAccessFlow = MutableStateFlow(container.standardProvider.hasUsageAccessPermission())
    private val promotedStatusFlow = MutableStateFlow(container.chargingLiveNotificationManager.canPostPromotedLiveUpdates())

    val uiState: StateFlow<SettingsUiState> = combine(
        container.preferencesRepository.preferencesFlow,
        container.preferencesRepository.powerProfilesFlow,
        shizukuStatusFlow,
        usageAccessFlow,
        promotedStatusFlow,
        capabilitiesFlow,
        statusMessageFlow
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

        val currentTag = AppCompatDelegate.getApplicationLocales().toLanguageTags()

        SettingsUiState(
            prefs = prefs,
            shizukuAvailability = shizuku,
            hasUsageAccess = usageAccess,
            canPostPromotedLiveUpdates = promoted,
            capabilities = caps,
            profiles = profiles,
            currentLanguageTag = currentTag,
            statusMessage = msg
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
        shizukuStatusFlow.value = container.shizukuBridge.checkAvailability()
        usageAccessFlow.value = container.standardProvider.hasUsageAccessPermission()
        promotedStatusFlow.value = container.chargingLiveNotificationManager.canPostPromotedLiveUpdates()
        viewModelScope.launch {
            capabilitiesFlow.value = container.shizukuPowerActionsManager.probeCapabilities()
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
            SnapshotScheduler.schedulePeriodic(appContext, minutes)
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

    class Factory(
        private val context: Context,
        private val container: AkkuAppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(context.applicationContext, container) as T
    }
}
