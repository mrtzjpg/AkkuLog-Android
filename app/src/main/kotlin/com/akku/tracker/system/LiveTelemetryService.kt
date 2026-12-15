package com.akku.tracker.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.akku.tracker.AkkuApplication
import com.akku.tracker.MainActivity
import com.akku.tracker.R
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.domain.model.BackgroundLiveTrackingMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/**
 * Optional lightweight Foreground Service for fine-grained background current & temperature tracking.
 *
 * Strictly Doze-respecting:
 * - Never acquires a CPU WakeLock and never schedules exact wake alarms.
 * - Listens to ACTION_BATTERY_CHANGED, ACTION_SCREEN_ON/OFF, ACTION_POWER_CONNECTED/DISCONNECTED,
 *   and ACTION_DEVICE_IDLE_MODE_CHANGED.
 * - Immediately pauses sampling while [PowerManager.isDeviceIdleMode] is true (Doze),
 *   flushes pending buffered points, and resumes automatically on wake/screen-on/charging.
 */
class LiveTelemetryService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var samplingJob: Job? = null
    private var stateReceiver: BroadcastReceiver? = null
    private var lastNotificationUpdateMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        startAsForeground(buildNotification(currentMa = 0, watts = 0.0, tempC = 0f, isCharging = false, pausedInDoze = false))
        registerSystemReceiver()
        startOrPauseSamplingLoop("service_create")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startOrPauseSamplingLoop("on_start_command")
        return START_STICKY
    }

    override fun onDestroy() {
        samplingJob?.cancel()
        stateReceiver?.let { runCatching { unregisterReceiver(it) } }
        stateReceiver = null
        val app = applicationContext as? AkkuApplication
        if (app != null) {
            // Flush any buffered samples on shutdown
            CoroutineScope(Dispatchers.IO).launch {
                app.container.liveTelemetryBuffer.flushPending()
            }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun registerSystemReceiver() {
        if (stateReceiver != null) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val action = intent.action ?: return
                when (action) {
                    PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED,
                    Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_SCREEN_OFF,
                    Intent.ACTION_POWER_CONNECTED,
                    Intent.ACTION_POWER_DISCONNECTED -> {
                        startOrPauseSamplingLoop(action)
                    }

                    Intent.ACTION_BATTERY_CHANGED -> {
                        // Capture event-driven sample immediately without heavy dumpsys
                        serviceScope.launch {
                            captureOnce(forceFlush = false)
                        }
                    }
                }
            }
        }
        stateReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun startOrPauseSamplingLoop(reason: String) {
        serviceScope.launch {
            val app = applicationContext as? AkkuApplication ?: return@launch
            val prefs = app.container.preferencesRepository.preferencesFlow.first()
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            val hardware = app.container.hardwareSampler.sample(prefs.effectiveDesignCapacityMah)

            val shouldKeepRunning = LiveTelemetryServiceController.shouldRunService(
                mode = prefs.backgroundLiveTrackingMode,
                isCharging = hardware.isCharging
            )
            if (!shouldKeepRunning) {
                AppLogger.i(TAG, "Stopping LiveTelemetryService (mode=${prefs.backgroundLiveTrackingMode}, charging=${hardware.isCharging})")
                app.container.liveTelemetryBuffer.flushPending()
                stopSelf()
                return@launch
            }

            if (powerManager.isDeviceIdleMode && !hardware.isCharging) {
                AppLogger.i(TAG, "Pausing live loop during Doze ($reason)")
                samplingJob?.cancel()
                samplingJob = null
                app.container.liveTelemetryBuffer.flushPending()
                updateNotification(0, 0.0, hardware.temperatureCelsius, false, pausedInDoze = true)
                return@launch
            }

            if (samplingJob?.isActive == true) return@launch
            AppLogger.i(TAG, "Starting awake live loop ($reason, charging=${hardware.isCharging}, screenOn=${hardware.isScreenOn})")

            samplingJob = serviceScope.launch {
                while (isActive) {
                    val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                    val currentSample = captureOnce(forceFlush = false)
                    if (currentSample == null) {
                        delay(5_000L)
                        continue
                    }

                    if (pm.isDeviceIdleMode && !currentSample.isCharging) {
                        app.container.liveTelemetryBuffer.flushPending()
                        updateNotification(0, 0.0, currentSample.tempCelsius, false, pausedInDoze = true)
                        samplingJob = null
                        break
                    }

                    val stepDelayMs = when {
                        currentSample.isCharging -> 2_000L
                        currentSample.isScreenOn -> 2_000L
                        else -> 5_000L
                    }
                    delay(stepDelayMs)
                }
            }
        }
    }

    private suspend fun captureOnce(forceFlush: Boolean): com.akku.tracker.domain.model.TelemetrySample? {
        val app = applicationContext as? AkkuApplication ?: return null
        val prefs = app.container.preferencesRepository.preferencesFlow.first()
        val fgPkg = if ((getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive) {
            app.container.standardProvider.resolveForegroundPackage()
        } else {
            null
        }
        val sample = app.container.hardwareSampler.sampleTelemetry(
            designCapacityMah = prefs.effectiveDesignCapacityMah,
            foregroundPackage = fgPkg
        )

        app.container.liveTelemetryBuffer.pushSample(
            sample = sample,
            isForegroundOrCharging = sample.isCharging || sample.isScreenOn,
            forceFlushNow = forceFlush
        )

        val now = sample.timestampMillis
        if (now - lastNotificationUpdateMs >= 4_000L) {
            lastNotificationUpdateMs = now
            val absMa = abs(sample.currentMa)
            val watts = (absMa / 1000.0) * (sample.voltageMv / 1000.0)
            updateNotification(
                currentMa = absMa,
                watts = watts,
                tempC = sample.tempCelsius,
                isCharging = sample.isCharging,
                pausedInDoze = sample.isDeviceIdleMode && !sample.isCharging
            )
        }
        return sample
    }

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(
        currentMa: Int,
        watts: Double,
        tempC: Float,
        isCharging: Boolean,
        pausedInDoze: Boolean
    ) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(currentMa, watts, tempC, isCharging, pausedInDoze))
    }

    private fun buildNotification(
        currentMa: Int,
        watts: Double,
        tempC: Float,
        isCharging: Boolean,
        pausedInDoze: Boolean
    ): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sign = if (isCharging) "+" else "-"
        val contentText = if (pausedInDoze) {
            getString(R.string.live_service_notif_doze)
        } else {
            String.format(Locale.getDefault(), "%s%d mA · %.1f W · %.1f °C", sign, currentMa, watts, tempC)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_battery_tile)
            .setContentTitle(getString(R.string.live_service_notif_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pi)
            .build()
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.live_service_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = getString(R.string.live_service_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "LiveTelemetrySvc"
        private const val CHANNEL_ID = "akku_live_telemetry_channel"
        private const val NOTIFICATION_ID = 4208
        const val ACTION_STOP = "com.akku.tracker.action.STOP_LIVE_TELEMETRY"
    }
}

object LiveTelemetryServiceController {

    fun shouldRunService(mode: BackgroundLiveTrackingMode, isCharging: Boolean): Boolean = when (mode) {
        BackgroundLiveTrackingMode.OFF -> false
        BackgroundLiveTrackingMode.CHARGING_ONLY -> isCharging
        BackgroundLiveTrackingMode.ACTIVE -> true
    }

    fun sync(context: Context, mode: BackgroundLiveTrackingMode, isCharging: Boolean) {
        val appCtx = context.applicationContext
        val intent = Intent(appCtx, LiveTelemetryService::class.java)
        if (shouldRunService(mode, isCharging)) {
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }.onFailure {
                AppLogger.w("LiveTelemetryCtrl", "Could not start LiveTelemetryService: ${it.message}")
            }
        } else {
            runCatching { appCtx.stopService(intent) }
        }
    }
}
