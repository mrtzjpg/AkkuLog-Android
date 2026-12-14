package com.akku.tracker.ui.util

import java.text.DateFormat
import java.util.Date
import java.util.Locale

fun formatDurationMinutes(minutes: Long): String {
    val safe = minutes.coerceAtLeast(0L)
    val h = safe / 60L
    val m = safe % 60L
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

fun formatDurationParts(millis: Long): Pair<Long, Long> {
    val totalMinutes = (millis / 60_000L).coerceAtLeast(0L)
    return (totalMinutes / 60L) to (totalMinutes % 60L)
}

fun formatDurationMs(millis: Long): String = formatDurationMinutes(millis / 60_000L)

fun formatMah(mah: Double): String = String.format(Locale.getDefault(), "%.0f mAh", mah.coerceAtLeast(0.0))

fun formatMahPerHour(rate: Double): String = String.format(Locale.getDefault(), "%.0f mAh/h", rate.coerceAtLeast(0.0))

fun formatClockTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return "—"
    return DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(epochMillis))
}

fun formatDateTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return "—"
    return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault())
        .format(Date(epochMillis))
}
