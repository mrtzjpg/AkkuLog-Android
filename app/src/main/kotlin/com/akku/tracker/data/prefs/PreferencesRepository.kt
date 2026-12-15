package com.akku.tracker.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.akku.tracker.domain.model.BackgroundLiveTrackingMode
import com.akku.tracker.domain.model.CapacitySource
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.DetectedBatteryCapacity
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.EtaSnapshotCache
import com.akku.tracker.domain.model.OverlaySettings
import com.akku.tracker.domain.model.PowerProfile
import com.akku.tracker.domain.model.ProviderMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.akkuDataStore: DataStore<Preferences> by preferencesDataStore(name = "akku_prefs")

data class UserPreferences(
    val providerMode: ProviderMode = ProviderMode.AUTO,
    val snapshotIntervalMinutes: Int = 30,
    val backgroundLiveTrackingMode: BackgroundLiveTrackingMode = BackgroundLiveTrackingMode.CHARGING_ONLY,
    val amoledPitchBlack: Boolean = false,
    val liveChargingNotificationEnabled: Boolean = true,
    val anomalyAlertsEnabled: Boolean = true,
    val anomalyThresholdPercent: Int = 35,
    val activeEtaMode: EtaMode = EtaMode.DAILY_MIX,
    val tileTapOpensApp: Boolean = false,
    val designCapacityMah: Double = 5000.0,
    val manualCapacityOverrideMah: Double? = null,
    val capacitySource: CapacitySource = CapacitySource.DEFAULT,
    val hardwareFullCapacityMah: Double? = null,
    val hardwareCycleCount: Double? = null,
    val lastActiveSource: DataSource = DataSource.STANDARD_API,
    val lastSnapshotMillis: Long = 0L,
    val lastFallbackReason: String? = null,
    val overlaySettings: OverlaySettings = OverlaySettings(),
    val fullChargeReminderEnabled: Boolean = true,
    val batteryInUseSinceMillis: Long? = null,
    val dailyTipDismissedDateIso: String? = null
) {
    val effectiveDesignCapacityMah: Double
        get() = manualCapacityOverrideMah?.takeIf { it in 1000.0..20000.0 } ?: designCapacityMah
}

class PreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val preferencesFlow: Flow<UserPreferences> = context.akkuDataStore.data.map { prefs ->
        UserPreferences(
            providerMode = prefs[KEY_PROVIDER_MODE]?.let {
                runCatching { ProviderMode.valueOf(it) }.getOrNull()
            } ?: ProviderMode.AUTO,
            snapshotIntervalMinutes = (prefs[KEY_INTERVAL_MINUTES] ?: 30).coerceIn(15, 60),
            backgroundLiveTrackingMode = prefs[KEY_BG_LIVE_TRACKING_MODE]?.let {
                runCatching { BackgroundLiveTrackingMode.valueOf(it) }.getOrNull()
            } ?: BackgroundLiveTrackingMode.CHARGING_ONLY,
            amoledPitchBlack = prefs[KEY_AMOLED_BLACK] ?: false,
            liveChargingNotificationEnabled = prefs[KEY_LIVE_CHARGING_NOTIF] ?: true,
            anomalyAlertsEnabled = prefs[KEY_ANOMALY_ALERTS] ?: true,
            anomalyThresholdPercent = prefs[KEY_ANOMALY_THRESHOLD] ?: 35,
            activeEtaMode = prefs[KEY_ACTIVE_ETA_MODE]?.let {
                runCatching { EtaMode.valueOf(it) }.getOrNull()
            } ?: EtaMode.DAILY_MIX,
            tileTapOpensApp = prefs[KEY_TILE_OPENS_APP] ?: false,
            designCapacityMah = prefs[KEY_DESIGN_CAPACITY_MAH] ?: 5000.0,
            manualCapacityOverrideMah = prefs[KEY_MANUAL_CAPACITY_OVERRIDE_MAH],
            capacitySource = prefs[KEY_CAPACITY_SOURCE]?.let {
                runCatching { CapacitySource.valueOf(it) }.getOrNull()
            } ?: CapacitySource.DEFAULT,
            hardwareFullCapacityMah = prefs[KEY_HW_FULL_CAP_MAH],
            hardwareCycleCount = prefs[KEY_HW_CYCLE_COUNT],
            lastActiveSource = prefs[KEY_LAST_SOURCE]?.let {
                runCatching { DataSource.valueOf(it) }.getOrNull()
            } ?: DataSource.STANDARD_API,
            lastSnapshotMillis = prefs[KEY_LAST_SNAPSHOT_MS] ?: 0L,
            lastFallbackReason = prefs[KEY_LAST_FALLBACK_REASON],
            overlaySettings = prefs[KEY_OVERLAY_SETTINGS]?.let { raw ->
                runCatching { json.decodeFromString<OverlaySettings>(raw) }.getOrNull()
            } ?: OverlaySettings(),
            fullChargeReminderEnabled = prefs[KEY_FULL_CHARGE_REMINDER] ?: true,
            batteryInUseSinceMillis = prefs[KEY_BATTERY_IN_USE_SINCE],
            dailyTipDismissedDateIso = prefs[KEY_DAILY_TIP_DISMISSED_DATE]
        )
    }

    val etaCacheFlow: Flow<EtaSnapshotCache?> = context.akkuDataStore.data.map { prefs ->
        prefs[KEY_ETA_CACHE]?.let { raw ->
            runCatching { json.decodeFromString<EtaSnapshotCache>(raw) }.getOrNull()
        }
    }

    val powerProfilesFlow: Flow<List<PowerProfile>> = context.akkuDataStore.data.map { prefs ->
        val raw = prefs[KEY_POWER_PROFILES]
        if (raw.isNullOrBlank()) {
            defaultProfiles()
        } else {
            runCatching { json.decodeFromString<List<PowerProfile>>(raw) }
                .getOrElse { defaultProfiles() }
        }
    }

    suspend fun getEtaCache(): EtaSnapshotCache? = etaCacheFlow.first()

    suspend fun updateEtaCache(cache: EtaSnapshotCache) {
        context.akkuDataStore.edit { prefs ->
            prefs[KEY_ETA_CACHE] = json.encodeToString(cache)
        }
    }

    suspend fun getActiveChargeStartCounterUah(): Long =
        context.akkuDataStore.data.first()[KEY_ACTIVE_CHARGE_START_UAH] ?: 0L

    suspend fun setActiveChargeStartCounterUah(uah: Long) {
        context.akkuDataStore.edit { prefs ->
            if (uah > 0L) prefs[KEY_ACTIVE_CHARGE_START_UAH] = uah else prefs.remove(KEY_ACTIVE_CHARGE_START_UAH)
        }
    }

    suspend fun getScreenOffElevatedStartMillis(): Long? =
        context.akkuDataStore.data.first()[KEY_SCREEN_OFF_ELEVATED_START_MS]

    suspend fun setScreenOffElevatedStartMillis(millis: Long?) {
        context.akkuDataStore.edit { prefs ->
            if (millis == null) prefs.remove(KEY_SCREEN_OFF_ELEVATED_START_MS)
            else prefs[KEY_SCREEN_OFF_ELEVATED_START_MS] = millis
        }
    }

    suspend fun setManualCapacityOverrideMah(mah: Double?) {
        context.akkuDataStore.edit { prefs ->
            if (mah == null) {
                prefs.remove(KEY_MANUAL_CAPACITY_OVERRIDE_MAH)
            } else {
                val clamped = mah.coerceIn(1000.0, 20000.0)
                prefs[KEY_MANUAL_CAPACITY_OVERRIDE_MAH] = clamped
                prefs[KEY_DESIGN_CAPACITY_MAH] = clamped
                prefs[KEY_CAPACITY_SOURCE] = CapacitySource.MANUAL.name
            }
        }
    }

    suspend fun saveDetectedCapacity(detected: DetectedBatteryCapacity) {
        context.akkuDataStore.edit { prefs ->
            prefs[KEY_DESIGN_CAPACITY_MAH] = detected.designCapacityMah
            prefs[KEY_CAPACITY_SOURCE] = detected.source.name
            if (detected.hardwareFullCapacityMah != null) prefs[KEY_HW_FULL_CAP_MAH] = detected.hardwareFullCapacityMah
            else prefs.remove(KEY_HW_FULL_CAP_MAH)
            if (detected.hardwareCycleCount != null) prefs[KEY_HW_CYCLE_COUNT] = detected.hardwareCycleCount
            else prefs.remove(KEY_HW_CYCLE_COUNT)
        }
    }

    suspend fun setProviderMode(mode: ProviderMode) {
        context.akkuDataStore.edit { it[KEY_PROVIDER_MODE] = mode.name }
    }

    suspend fun setSnapshotIntervalMinutes(minutes: Int) {
        context.akkuDataStore.edit { it[KEY_INTERVAL_MINUTES] = minutes.coerceIn(15, 60) }
    }

    suspend fun setBackgroundLiveTrackingMode(mode: BackgroundLiveTrackingMode) {
        context.akkuDataStore.edit { it[KEY_BG_LIVE_TRACKING_MODE] = mode.name }
    }

    suspend fun setAmoledPitchBlack(enabled: Boolean) {
        context.akkuDataStore.edit { it[KEY_AMOLED_BLACK] = enabled }
    }

    suspend fun setLiveChargingNotificationEnabled(enabled: Boolean) {
        context.akkuDataStore.edit { it[KEY_LIVE_CHARGING_NOTIF] = enabled }
    }

    suspend fun setAnomalyAlertsEnabled(enabled: Boolean) {
        context.akkuDataStore.edit { it[KEY_ANOMALY_ALERTS] = enabled }
    }

    suspend fun setActiveEtaMode(mode: EtaMode) {
        context.akkuDataStore.edit { prefs ->
            prefs[KEY_ACTIVE_ETA_MODE] = mode.name
            val existing = prefs[KEY_ETA_CACHE]?.let {
                runCatching { json.decodeFromString<EtaSnapshotCache>(it) }.getOrNull()
            }
            if (existing != null) {
                prefs[KEY_ETA_CACHE] = json.encodeToString(existing.copy(activeMode = mode))
            }
        }
    }

    suspend fun setTileTapOpensApp(opensApp: Boolean) {
        context.akkuDataStore.edit { it[KEY_TILE_OPENS_APP] = opensApp }
    }

    suspend fun recordSnapshotStatus(
        source: DataSource,
        timestampMillis: Long,
        fallbackReason: String?
    ) {
        context.akkuDataStore.edit { prefs ->
            prefs[KEY_LAST_SOURCE] = source.name
            prefs[KEY_LAST_SNAPSHOT_MS] = timestampMillis
            if (fallbackReason == null) prefs.remove(KEY_LAST_FALLBACK_REASON)
            else prefs[KEY_LAST_FALLBACK_REASON] = fallbackReason
        }
    }

    suspend fun updateOverlaySettings(settings: OverlaySettings) {
        context.akkuDataStore.edit { it[KEY_OVERLAY_SETTINGS] = json.encodeToString(settings) }
    }

    suspend fun setFullChargeReminderEnabled(enabled: Boolean) {
        context.akkuDataStore.edit { it[KEY_FULL_CHARGE_REMINDER] = enabled }
    }

    suspend fun setBatteryInUseSinceMillis(millis: Long?) {
        context.akkuDataStore.edit { prefs ->
            if (millis == null) prefs.remove(KEY_BATTERY_IN_USE_SINCE)
            else prefs[KEY_BATTERY_IN_USE_SINCE] = millis
        }
    }

    suspend fun setDailyTipDismissedDate(dateIso: String?) {
        context.akkuDataStore.edit { prefs ->
            if (dateIso == null) prefs.remove(KEY_DAILY_TIP_DISMISSED_DATE)
            else prefs[KEY_DAILY_TIP_DISMISSED_DATE] = dateIso
        }
    }

    suspend fun savePowerProfiles(profiles: List<PowerProfile>) {
        context.akkuDataStore.edit { it[KEY_POWER_PROFILES] = json.encodeToString(profiles) }
    }

    private fun defaultProfiles(): List<PowerProfile> = listOf(
        PowerProfile(
            id = "on_the_go",
            name = "On-the-Go Saver",
            description = "Cap brightness at 45%, restrict background data, throttle heavy apps",
            brightnessLimitPercent = 45,
            preferWifiOrRestrictData = true,
            targetPackages = emptyList()
        )
    )

    companion object {
        private val KEY_PROVIDER_MODE = stringPreferencesKey("provider_mode")
        private val KEY_INTERVAL_MINUTES = intPreferencesKey("snapshot_interval_min")
        private val KEY_BG_LIVE_TRACKING_MODE = stringPreferencesKey("bg_live_tracking_mode")
        private val KEY_AMOLED_BLACK = booleanPreferencesKey("amoled_pitch_black")
        private val KEY_LIVE_CHARGING_NOTIF = booleanPreferencesKey("live_charging_notif")
        private val KEY_ANOMALY_ALERTS = booleanPreferencesKey("anomaly_alerts")
        private val KEY_ANOMALY_THRESHOLD = intPreferencesKey("anomaly_threshold_pct")
        private val KEY_ACTIVE_ETA_MODE = stringPreferencesKey("active_eta_mode")
        private val KEY_TILE_OPENS_APP = booleanPreferencesKey("tile_opens_app")
        private val KEY_DESIGN_CAPACITY_MAH = doublePreferencesKey("design_capacity_mah")
        private val KEY_MANUAL_CAPACITY_OVERRIDE_MAH = doublePreferencesKey("manual_capacity_override_mah")
        private val KEY_CAPACITY_SOURCE = stringPreferencesKey("capacity_source")
        private val KEY_HW_FULL_CAP_MAH = doublePreferencesKey("hw_full_cap_mah")
        private val KEY_HW_CYCLE_COUNT = doublePreferencesKey("hw_cycle_count")
        private val KEY_LAST_SOURCE = stringPreferencesKey("last_active_source")
        private val KEY_LAST_SNAPSHOT_MS = longPreferencesKey("last_snapshot_ms")
        private val KEY_LAST_FALLBACK_REASON = stringPreferencesKey("last_fallback_reason")
        private val KEY_ETA_CACHE = stringPreferencesKey("eta_snapshot_cache")
        private val KEY_POWER_PROFILES = stringPreferencesKey("power_profiles")
        private val KEY_ACTIVE_CHARGE_START_UAH = longPreferencesKey("active_charge_start_uah")
        private val KEY_SCREEN_OFF_ELEVATED_START_MS = longPreferencesKey("screen_off_elevated_start_ms")
        private val KEY_OVERLAY_SETTINGS = stringPreferencesKey("overlay_settings_json")
        private val KEY_FULL_CHARGE_REMINDER = booleanPreferencesKey("full_charge_reminder_enabled")
        private val KEY_BATTERY_IN_USE_SINCE = longPreferencesKey("battery_in_use_since_ms")
        private val KEY_DAILY_TIP_DISMISSED_DATE = stringPreferencesKey("daily_tip_dismissed_date")
    }
}
