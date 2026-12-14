package com.akku.tracker.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.akku.tracker.MainActivity
import com.akku.tracker.R
import com.akku.tracker.domain.model.ChargingEta
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Displays charging progress & ETA. Uses Android 16 (API 36) Live Updates via
 * [NotificationCompat.ProgressStyle] and `setRequestPromotedOngoing(true)` with throttling,
 * falling back cleanly to a standard ongoing progress notification on older Android versions.
 */
class ChargingLiveNotificationManager(private val context: Context) {

    private var lastUpdateMillis: Long = 0L
    private var lastPercent: Int = -1

    init {
        ensureChannel()
    }

    fun canPostPromotedLiveUpdates(): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)
    }

    fun showOrUpdate(
        levelPercent: Int,
        chargingEta: ChargingEta,
        force: Boolean = false
    ) {
        if (!hasNotificationPermission()) return

        val now = System.currentTimeMillis()
        val elapsed = now - lastUpdateMillis
        if (!force && levelPercent == lastPercent && elapsed < THROTTLE_INTERVAL_MS) {
            return
        }
        lastUpdateMillis = now
        lastPercent = levelPercent

        val timeFormatter = DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault())
        val eta80Str = chargingEta.target80AtMillis?.let {
            context.getString(R.string.notif_eta_80_short, timeFormatter.format(Date(it)))
        }
        val eta100Str = chargingEta.target100AtMillis?.let {
            context.getString(R.string.notif_eta_100_short, timeFormatter.format(Date(it)))
        } ?: context.getString(R.string.notif_charged_full)

        val chipText = eta80Str ?: eta100Str
        val contentTitle = context.getString(R.string.notif_charging_title, levelPercent)
        val contentText = buildString {
            append(eta80Str?.let { "$it · " } ?: "")
            append(eta100Str)
            append(" · ")
            append(String.format(Locale.getDefault(), "%.1f W · %.1f °C", chargingEta.powerWatts, chargingEta.temperatureCelsius))
        }

        val tapIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_charging_bolt)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setContentIntent(tapIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (Build.VERSION.SDK_INT >= 36) {
            val progressStyle = NotificationCompat.ProgressStyle()
                .setStyledByProgress(true)
                .setProgress(levelPercent.coerceIn(0, 100))
                .setProgressSegments(
                    listOf(
                        NotificationCompat.ProgressStyle.Segment(80).setColor(Color.parseColor("#34A853")),
                        NotificationCompat.ProgressStyle.Segment(20).setColor(Color.parseColor("#81C995"))
                    )
                )

            builder
                .setStyle(progressStyle)
                .setRequestPromotedOngoing(true)
                .setShortCriticalText(chipText)
        } else {
            builder.setProgress(100, levelPercent.coerceIn(0, 100), false)
        }

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
    }

    fun dismiss() {
        lastPercent = -1
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_charging_name),
                NotificationManager.IMPORTANCE_DEFAULT // Must not be IMPORTANCE_MIN for Live Updates
            ).apply {
                description = context.getString(R.string.notif_channel_charging_desc)
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    companion object {
        const val CHANNEL_ID = "charging_live_updates"
        private const val NOTIFICATION_ID = 2001
        private const val THROTTLE_INTERVAL_MS = 45_000L
    }
}
