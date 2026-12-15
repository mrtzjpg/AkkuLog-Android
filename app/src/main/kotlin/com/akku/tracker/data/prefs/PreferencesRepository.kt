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
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.EtaSnapshotCache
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
    val amoledPitchBlack: Boolean = false,
    val liveChargingNotificationEnabled: Boolean = true,
    val anomalyAlertsEnabled: Boolean = true,
    val anomalyThresholdPercent: Int = 35,
    val activeEtaMode: EtaMode = EtaMode.DAILY_MIX,
    val tileTapOpensApp: Boolean = false,
    val designCapacityMah: Double = 5000.0,
    val lastActiveSource: DataSource = DataSource.STANDARD_API,
    val lastSnapshotMillis: Long = 0L,
    val lastFallbackReason: String? = null
)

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
            amoledPitchBlack = prefs[KEY_AMOLED_BLACK] ?: false,
            liveChargingNotificationEnabled = prefs[KEY_LIVE_CHARGING_NOTIF] ?: true,
            anomalyAlertsEnabled = prefs[KEY_ANOMALY_ALERTS] ?: true,
            anomalyThresholdPercent = prefs[KEY_ANOMALY_THRESHOLD] ?: 35,
            activeEtaMode = prefs[KEY_ACTIVE_ETA_MODE]?.let {
                runCatching { EtaMode.valueOf(it) }.getOrNull()
            } ?: EtaMode.DAILY_MIX,
            tileTapOpensApp = prefs[KEY_TILE_OPENS_APP] ?: false,
            designCapacityMah = prefs[KEY_DESIGN_CAPACITY_MAH] ?: 5000.0,
            lastActiveSource = prefs[KEY_LAST_SOURCE]?.let {
                runCatching { DataSource.valueOf(it) }.getOrNull()
            } ?: DataSource.STANDARD_API,
            lastSnapshotMillis = prefs[KEY_LAST_SNAPSHOT_MS] ?: 0L,
            lastFallbackReason = prefs[KEY_LAST_FALLBACK_REASON]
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
            if (uah > 0L) {
                prefs[KEY_ACTIVE_CHARGE_START_UAH] = uah
            } else {
                prefs.remove(KEY_ACTIVE_CHARGE_START_UAH)
            }
        }
    }

    suspend fun setProviderMode(mode: ProviderMode) {
        context.akkuDataStore.edit { it[KEY_PROVIDER_MODE] = mode.name }
    }

    suspend fun setSnapshotIntervalMinutes(minutes: Int) {
        context.akkuDataStore.edit { it[KEY_INTERVAL_MINUTES] = minutes.coerceIn(15, 60) }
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
            if (fallbackReason == null) {
                prefs.remove(KEY_LAST_FALLBACK_REASON)
            } else {
                prefs[KEY_LAST_FALLBACK_REASON] = fallbackReason
            }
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
        private val KEY_AMOLED_BLACK = booleanPreferencesKey("amoled_pitch_black")
        private val KEY_LIVE_CHARGING_NOTIF = booleanPreferencesKey("live_charging_notif")
        private val KEY_ANOMALY_ALERTS = booleanPreferencesKey("anomaly_alerts")
        private val KEY_ANOMALY_THRESHOLD = intPreferencesKey("anomaly_threshold_pct")
        private val KEY_ACTIVE_ETA_MODE = stringPreferencesKey("active_eta_mode")
        private val KEY_TILE_OPENS_APP = booleanPreferencesKey("tile_opens_app")
        private val KEY_DESIGN_CAPACITY_MAH = doublePreferencesKey("design_capacity_mah")
        private val KEY_LAST_SOURCE = stringPreferencesKey("last_active_source")
        private val KEY_LAST_SNAPSHOT_MS = longPreferencesKey("last_snapshot_ms")
        private val KEY_LAST_FALLBACK_REASON = stringPreferencesKey("last_fallback_reason")
        private val KEY_ETA_CACHE = stringPreferencesKey("eta_snapshot_cache")
        private val KEY_POWER_PROFILES = stringPreferencesKey("power_profiles")
        private val KEY_ACTIVE_CHARGE_START_UAH = longPreferencesKey("active_charge_start_uah")
    }
}
