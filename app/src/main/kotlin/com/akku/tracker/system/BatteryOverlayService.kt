package com.akku.tracker.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.akku.tracker.AkkuApplication
import com.akku.tracker.MainActivity
import com.akku.tracker.R
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.domain.model.OverlaySettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Floating real-time battery overlay service supporting:
 * - "Alles in einem Overlay" (collapsible, tap to expand/collapse, draggable)
 * - Modular simple overlays (Level, Current, Power, Voltage, Temperature)
 * - "Nur beim Spielen" (only visible while a CATEGORY_GAME app is in foreground)
 * - Separate Portrait & Landscape X/Y percentage positions
 * - OLED pixel shift anti-burn-in subtle offset
 * - Material You system accent or custom overlay color
 */
class BatteryOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootContainer: LinearLayout? = null
    private var primaryTextView: TextView? = null
    private var expandedTextView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var updateJob: Job? = null
    private var isExpanded = false
    private var pixelShiftStep = 0
    private var dragOffsetX = 0
    private var dragOffsetY = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        startAsForeground(buildNotification())
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startOrRestartOverlayLoop()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        scope.launch {
            val app = applicationContext as? AkkuApplication ?: return@launch
            val settings = app.container.preferencesRepository.preferencesFlow.first().overlaySettings
            applyPosition(settings)
        }
    }

    override fun onDestroy() {
        updateJob?.cancel()
        removeOverlayView()
        scope.cancel()
        super.onDestroy()
    }

    private fun startOrRestartOverlayLoop() {
        updateJob?.cancel()
        updateJob = scope.launch {
            val app = applicationContext as? AkkuApplication ?: return@launch
            ensureOverlayViewAttached()

            while (isActive) {
                val prefs = withContext(Dispatchers.IO) {
                    app.container.preferencesRepository.preferencesFlow.first()
                }
                val settings = prefs.overlaySettings
                if (!settings.anyOverlayEnabled || !Settings.canDrawOverlays(this@BatteryOverlayService)) {
                    stopSelf()
                    return@launch
                }

                val isVisibleByGameFilter = if (settings.onlyWhileGaming) {
                    withContext(Dispatchers.IO) { isForegroundAppAGame(app) }
                } else {
                    true
                }

                val container = rootContainer
                if (!isVisibleByGameFilter) {
                    container?.visibility = View.GONE
                    delay(2_000L)
                    continue
                }
                container?.visibility = View.VISIBLE

                val sample = withContext(Dispatchers.IO) {
                    app.container.hardwareSampler.sampleTelemetry(prefs.effectiveDesignCapacityMah)
                }

                applyStyling(settings)
                applyPosition(settings)
                bindTelemetryText(settings, sample)

                if (settings.oledPixelShift) {
                    pixelShiftStep = (pixelShiftStep + 1) % 40
                }
                delay(1_500L)
            }
        }
    }

    private fun isForegroundAppAGame(app: AkkuApplication): Boolean {
        val fgPkg = app.container.standardProvider.resolveForegroundPackage() ?: return false
        return runCatching {
            val info = packageManager.getApplicationInfo(fgPkg, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                info.category == ApplicationInfo.CATEGORY_GAME
            } else {
                @Suppress("DEPRECATION")
                (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            }
        }.getOrDefault(false)
    }

    private fun ensureOverlayViewAttached() {
        if (rootContainer != null) return
        val wm = windowManager ?: return

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padH = dp(10)
            val padV = dp(6)
            setPadding(padH, padV, padH, padV)
        }

        val primaryTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val expandedTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.WHITE)
            visibility = View.GONE
            setPadding(0, dp(3), 0, 0)
        }

        container.addView(primaryTv)
        container.addView(expandedTv)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(24)
            y = dp(48)
        }

        // Draggable + tap to expand/collapse for All-in-One overlay
        var startRawX = 0f
        var startRawY = 0f
        var startParamX = 0
        var startParamY = 0
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startParamX = params.x
                    startParamY = params.y
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - startRawX).roundToInt()
                    val dy = (event.rawY - startRawY).roundToInt()
                    if (abs(dx) > 6 || abs(dy) > 6) {
                        moved = true
                        dragOffsetX += dx
                        dragOffsetY += dy
                        startRawX = event.rawX
                        startRawY = event.rawY
                        params.x = startParamX + dx
                        params.y = startParamY + dy
                        startParamX = params.x
                        startParamY = params.y
                        runCatching { wm.updateViewLayout(container, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        isExpanded = !isExpanded
                    }
                    true
                }

                else -> false
            }
        }

        runCatching {
            wm.addView(container, params)
            rootContainer = container
            primaryTextView = primaryTv
            expandedTextView = expandedTv
            layoutParams = params
        }.onFailure {
            AppLogger.e(TAG, "Failed to attach overlay view", it)
            stopSelf()
        }
    }

    private fun applyStyling(settings: OverlaySettings) {
        val container = rootContainer ?: return
        val accentColor = if (settings.useSystemColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { ContextCompat.getColor(this, android.R.color.system_accent1_600) }
                .getOrDefault(settings.customColorArgb.toInt())
        } else {
            settings.customColorArgb.toInt()
        }

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(Color.argb(220, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
        }
        container.background = bg
    }

    private fun applyPosition(settings: OverlaySettings) {
        val wm = windowManager ?: return
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        val metrics = resources.displayMetrics
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val xPct = (if (isLandscape) settings.landscapeXPercent else settings.portraitXPercent).coerceIn(0, 100)
        val yPct = (if (isLandscape) settings.landscapeYPercent else settings.portraitYPercent).coerceIn(0, 100)

        val shiftX = if (settings.oledPixelShift) ((pixelShiftStep / 10) % 3 - 1) * dp(2) else 0
        val shiftY = if (settings.oledPixelShift) (((pixelShiftStep / 10) + 1) % 3 - 1) * dp(2) else 0

        val baseX = ((metrics.widthPixels * 0.78f) * (xPct / 100f)).roundToInt()
        val baseY = ((metrics.heightPixels * 0.85f) * (yPct / 100f)).roundToInt()

        params.x = (baseX + dragOffsetX + shiftX).coerceIn(0, metrics.widthPixels)
        params.y = (baseY + dragOffsetY + shiftY).coerceIn(0, metrics.heightPixels)
        runCatching { wm.updateViewLayout(container, params) }
    }

    private fun bindTelemetryText(
        settings: OverlaySettings,
        sample: com.akku.tracker.domain.model.TelemetrySample
    ) {
        val absMa = abs(sample.currentMa)
        val sign = if (sample.isCharging) "+" else "-"
        val watts = (absMa / 1000.0) * (sample.voltageMv / 1000.0)

        if (settings.allInOneEnabled) {
            primaryTextView?.text = String.format(
                Locale.getDefault(),
                "%d%% · %s%d mA",
                sample.batteryPercent,
                sign,
                absMa
            )
            if (isExpanded) {
                expandedTextView?.visibility = View.VISIBLE
                expandedTextView?.text = String.format(
                    Locale.getDefault(),
                    "%.1f W · %d mV · %.1f °C",
                    watts,
                    sample.voltageMv,
                    sample.tempCelsius
                )
            } else {
                expandedTextView?.visibility = View.GONE
            }
            return
        }

        expandedTextView?.visibility = View.GONE
        val parts = mutableListOf<String>()
        if (settings.showLevel) parts += "${sample.batteryPercent}%"
        if (settings.showCurrent) parts += "$sign$absMa mA"
        if (settings.showPower) parts += String.format(Locale.getDefault(), "%.1f W", watts)
        if (settings.showVoltage) parts += "${sample.voltageMv} mV"
        if (settings.showTemp) parts += String.format(Locale.getDefault(), "%.1f °C", sample.tempCelsius)
        primaryTextView?.text = parts.joinToString(" · ").ifBlank { "${sample.batteryPercent}%" }
    }

    private fun removeOverlayView() {
        val wm = windowManager ?: return
        rootContainer?.let { runCatching { wm.removeView(it) } }
        rootContainer = null
        primaryTextView = null
        expandedTextView = null
        layoutParams = null
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_battery_tile)
            .setContentTitle(getString(R.string.overlay_service_title))
            .setContentText(getString(R.string.overlay_service_desc))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pi)
            .build()
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.overlay_service_title),
                    NotificationManager.IMPORTANCE_MIN
                ).apply { setShowBadge(false) }
            )
        }
    }

    companion object {
        private const val TAG = "BatteryOverlaySvc"
        private const val CHANNEL_ID = "akku_overlay_channel"
        private const val NOTIFICATION_ID = 4209
        const val ACTION_STOP = "com.akku.tracker.action.STOP_OVERLAY"
    }
}

object BatteryOverlayController {
    fun sync(context: Context, settings: OverlaySettings) {
        val appCtx = context.applicationContext
        val intent = Intent(appCtx, BatteryOverlayService::class.java)
        if (settings.anyOverlayEnabled && Settings.canDrawOverlays(appCtx)) {
            runCatching { ContextCompat.startForegroundService(appCtx, intent) }
        } else {
            runCatching { appCtx.stopService(intent) }
        }
    }
}
