package com.akku.tracker.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.akku.tracker.MainActivity
import com.akku.tracker.R
import com.akku.tracker.domain.model.AnomalyFinding
import java.util.concurrent.ConcurrentHashMap

class AnomalyNotificationManager(private val context: Context) {

    private val lastNotifiedByPkg = ConcurrentHashMap<String, Long>()

    init {
        ensureChannel()
    }

    fun notifyIfNeeded(finding: AnomalyFinding) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val now = System.currentTimeMillis()
        val prev = lastNotifiedByPkg[finding.packageName] ?: 0L
        if (now - prev < COOLDOWN_MS) return
        lastNotifiedByPkg[finding.packageName] = now

        val title = context.getString(R.string.notif_anomaly_title, finding.appLabel)
        val body = if (finding.correlatedVersionName != null) {
            context.getString(
                R.string.anomaly_since_update,
                finding.percentIncrease,
                finding.correlatedVersionName
            )
        } else {
            context.getString(R.string.anomaly_above_baseline, finding.percentIncrease)
        }

        val intent = PendingIntent.getActivity(
            context,
            finding.packageName.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_PACKAGE_NAME, finding.packageName)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_battery_tile)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(
            NOTIFICATION_BASE_ID + (finding.packageName.hashCode() and 0x0FFF),
            notification
        )
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_anomaly_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_anomaly_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "battery_anomalies"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        private const val NOTIFICATION_BASE_ID = 3000
        private const val COOLDOWN_MS = 12L * 3_600_000L
    }
}
