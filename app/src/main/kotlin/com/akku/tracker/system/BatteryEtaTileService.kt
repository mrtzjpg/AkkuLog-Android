package com.akku.tracker.system

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.akku.tracker.AkkuApplication
import com.akku.tracker.MainActivity
import com.akku.tracker.R
import com.akku.tracker.domain.model.EtaMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class BatteryEtaTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        refreshTileFromCache()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext as? AkkuApplication ?: return
        serviceScope.launch {
            val prefs = app.container.preferencesRepository.preferencesFlow.first()
            if (prefs.tileTapOpensApp) {
                openApp()
            } else {
                val nextMode = when (prefs.activeEtaMode) {
                    EtaMode.LIVE_TREND -> EtaMode.DAILY_MIX
                    EtaMode.DAILY_MIX -> EtaMode.PURE_STANDBY
                    EtaMode.PURE_STANDBY -> EtaMode.LIVE_TREND
                }
                app.container.preferencesRepository.setActiveEtaMode(nextMode)
                app.container.snapshotCoordinator.refreshFastDeviceEtaOnly()
                refreshTileFromCache()
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun refreshTileFromCache() {
        val app = applicationContext as? AkkuApplication ?: return
        val tile = qsTile ?: return
        serviceScope.launch {
            val cache = app.container.preferencesRepository.getEtaCache()
            val timeFmt = DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault())

            tile.label = getString(R.string.tile_eta_label)
            if (cache == null) {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.tile_eta_no_data)
                }
            } else if (cache.isCharging) {
                tile.state = Tile.STATE_ACTIVE
                val charging = cache.chargingEta
                val subtitleText = when {
                    charging?.target80AtMillis != null ->
                        getString(R.string.notif_eta_80_short, timeFmt.format(Date(charging.target80AtMillis!!)))
                    charging?.target100AtMillis != null ->
                        getString(R.string.notif_eta_100_short, timeFmt.format(Date(charging.target100AtMillis!!)))
                    else -> getString(R.string.notif_charged_full)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = subtitleText
                }
            } else {
                tile.state = Tile.STATE_ACTIVE
                val eta = cache.currentDischargingEta()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = if (eta != null) {
                        getString(R.string.tile_eta_until, timeFmt.format(Date(eta.estimatedEmptyAtMillis)))
                    } else {
                        "${cache.batteryLevelPercent}%"
                    }
                }
            }
            tile.updateTile()
        }
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                10,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        fun requestRefresh(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, BatteryEtaTileService::class.java)
                )
            }
        }
    }
}
