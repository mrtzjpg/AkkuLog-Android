package com.akku.tracker.domain.parser

import com.akku.tracker.domain.model.AppUsageSample
import com.akku.tracker.domain.model.DataSource

data class CheckinParseResult(
    val apps: List<AppUsageSample>,
    val screenOnMs: Long,
    val screenOffMs: Long,
    val screenOnMah: Double,
    val totalDischargedMah: Double
)

/**
 * Parses `dumpsys batterystats --checkin` CSV output into normalized per-package metrics.
 * Format: version,uid,mode,section,fields...
 */
class BatteryStatsCheckinParser {

    fun parse(
        checkinOutput: String,
        labelResolver: (String) -> String = { it }
    ): CheckinParseResult {
        if (checkinOutput.isBlank()) {
            return CheckinParseResult(emptyList(), 0L, 0L, 0.0, 0.0)
        }

        val uidToPackages = mutableMapOf<Int, MutableSet<String>>()
        val accByUidMode = mutableMapOf<UidModeKey, UidAccumulator>()
        var screenOnMs = 0L
        var batteryRealtimeMs = 0L
        var screenHardwareMah = 0.0
        var totalDischargedMah = 0.0

        checkinOutput.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            val cols = line.split(',')
            if (cols.size < 4) return@forEach

            val uid = cols[1].cleanToken().toIntOrNull() ?: return@forEach
            val mode = cols[2].cleanToken()
            val section = cols[3].cleanToken()

            when (section) {
                "uid" -> {
                    val targetUid = cols.getOrNull(4)?.cleanToken()?.toIntOrNull() ?: uid
                    val pkg = cols.getOrNull(5)?.cleanToken().takeUnless { it.isNullOrEmpty() }
                        ?: cols.getOrNull(4)?.cleanToken().orEmpty()
                    if (targetUid >= 10000 && pkg.isNotEmpty() && pkg.contains('.')) {
                        uidToPackages.getOrPut(targetUid) { linkedSetOf() }.add(pkg)
                    }
                }

                "pwi" -> {
                    val itemLabel = cols.getOrNull(4)?.cleanToken().orEmpty()
                    val mah = cols.getOrNull(5)?.cleanToken()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    if (itemLabel == "scrn") {
                        if (mode == "l" || screenHardwareMah == 0.0) {
                            screenHardwareMah = mah
                        }
                    } else if (itemLabel == "uid" && uid >= 10000) {
                        val acc = accByUidMode.getOrPut(UidModeKey(uid, mode)) { UidAccumulator() }
                        acc.totalMah += mah
                    }
                }

                "fg" -> {
                    val fgMs = cols.getOrNull(4)?.cleanToken()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                    if (uid >= 10000) {
                        val acc = accByUidMode.getOrPut(UidModeKey(uid, mode)) { UidAccumulator() }
                        acc.fgMs += fgMs
                    }
                }

                "st" -> {
                    // st,<topMs>,<fgSvcMs>,<fgMs>,<bgMs>,<cachedMs>...
                    if (uid >= 10000) {
                        val topMs = cols.getOrNull(4)?.cleanToken()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val fgMs = cols.getOrNull(6)?.cleanToken()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val bgMs = cols.getOrNull(7)?.cleanToken()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val acc = accByUidMode.getOrPut(UidModeKey(uid, mode)) { UidAccumulator() }
                        if (acc.fgMs == 0L) {
                            acc.fgMs += maxOf(topMs, fgMs)
                        }
                        acc.bgMs += bgMs
                    }
                }

                "wl" -> {
                    // wl,<name>,<fullTime>,<fullCount>,<partialTime>,<partialCount>,...
                    if (uid >= 10000) {
                        val fullMs = cols.getOrNull(5)?.cleanToken()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val partialMs = cols.getOrNull(7)?.cleanToken()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val acc = accByUidMode.getOrPut(UidModeKey(uid, mode)) { UidAccumulator() }
                        acc.wakelockMs += (fullMs + partialMs)
                    }
                }

                "nt" -> {
                    // nt,<mobRx>,<mobTx>,<wifiRx>,<wifiTx>,<mobPktRx>,<mobPktTx>,<wifiPktRx>,<wifiPktTx>,<mobActiveMs>,...
                    if (uid >= 10000) {
                        val mobBytes = (cols.getOrNull(4)?.cleanToken()?.toLongOrNull() ?: 0L) +
                            (cols.getOrNull(5)?.cleanToken()?.toLongOrNull() ?: 0L)
                        val wifiBytes = (cols.getOrNull(6)?.cleanToken()?.toLongOrNull() ?: 0L) +
                            (cols.getOrNull(7)?.cleanToken()?.toLongOrNull() ?: 0L)
                        val mobActiveMs = cols.getOrNull(12)?.cleanToken()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val acc = accByUidMode.getOrPut(UidModeKey(uid, mode)) { UidAccumulator() }
                        acc.mobileBytes += mobBytes.coerceAtLeast(0L)
                        acc.wifiBytes += wifiBytes.coerceAtLeast(0L)
                        acc.mobileActiveMs += mobActiveMs
                    }
                }

                "bt" -> {
                    // bt,<startCount>,<battRealtimeMs>,<battUptimeMs>,<totalRealtimeMs>,<totalUptimeMs>,...,<screenOnMs>
                    if (mode == "l" || batteryRealtimeMs == 0L) {
                        val battRt = cols.getOrNull(5)?.cleanToken()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        if (battRt > 0L) batteryRealtimeMs = battRt
                        val scrOn = cols.lastOrNull()?.cleanToken()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        if (scrOn > 0L) screenOnMs = scrOn
                    }
                }

                "dc" -> {
                    // dc,<screenOffDischarge>,<screenOnDischarge>,<screenDozeDischarge>,...
                    if (mode == "l" || totalDischargedMah == 0.0) {
                        val offDis = cols.getOrNull(4)?.cleanToken()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        val onDis = cols.getOrNull(5)?.cleanToken()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        if (offDis + onDis > 0.0) {
                            totalDischargedMah = offDis + onDis
                        }
                    }
                }
            }
        }

        val apps = buildAppSamples(uidToPackages, accByUidMode, labelResolver)
        val screenOffMs = (batteryRealtimeMs - screenOnMs).coerceAtLeast(0L)
        return CheckinParseResult(
            apps = apps,
            screenOnMs = screenOnMs,
            screenOffMs = screenOffMs,
            screenOnMah = screenHardwareMah,
            totalDischargedMah = totalDischargedMah
        )
    }

    private fun String.cleanToken(): String = trim().removeSurrounding("\"")

    private fun buildAppSamples(
        uidToPackages: Map<Int, Set<String>>,
        accByUidMode: Map<UidModeKey, UidAccumulator>,
        labelResolver: (String) -> String
    ): List<AppUsageSample> {
        val result = mutableListOf<AppUsageSample>()
        for ((uid, packages) in uidToPackages) {
            if (uid < 10000 || packages.isEmpty()) continue
            val acc = accByUidMode[UidModeKey(uid, "l")]
                ?: accByUidMode[UidModeKey(uid, "u")]
                ?: accByUidMode[UidModeKey(uid, "c")]
                ?: continue

            // Shared UIDs split energy evenly across packages of that UID
            val share = 1.0 / packages.size
            val fgShareRatio = computeFgEnergyRatio(acc)
            val totalAppMah = acc.totalMah * share
            val fgMah = totalAppMah * fgShareRatio
            val bgMah = (totalAppMah - fgMah).coerceAtLeast(0.0)

            val activeTotalMs = ((acc.fgMs + acc.bgMs) * share).toLong()
            val (wifiMs, mobileMs) = allocateNetworkTime(acc, activeTotalMs, share)

            for (pkg in packages) {
                result.add(
                    AppUsageSample(
                        packageName = pkg,
                        appLabel = labelResolver(pkg),
                        rawFgMah = fgMah,
                        rawBgMah = bgMah,
                        rawFgMs = (acc.fgMs * share).toLong(),
                        rawBgMs = (acc.bgMs * share).toLong(),
                        rawWakelockMs = (acc.wakelockMs * share).toLong(),
                        rawWifiMs = wifiMs,
                        rawMobileMs = mobileMs,
                        dataSource = DataSource.SHIZUKU
                    )
                )
            }
        }
        return result.sortedByDescending { it.rawFgMah + it.rawBgMah }
    }

    private fun computeFgEnergyRatio(acc: UidAccumulator): Double {
        val fgWeight = acc.fgMs.toDouble()
        val bgWeight = (acc.bgMs * 0.35) + (acc.wakelockMs * 0.50)
        val totalWeight = fgWeight + bgWeight
        if (totalWeight <= 0.0) {
            return if (acc.fgMs > 0L) 1.0 else 0.0
        }
        return (fgWeight / totalWeight).coerceIn(0.0, 1.0)
    }

    private fun allocateNetworkTime(
        acc: UidAccumulator,
        activeTotalMs: Long,
        share: Double
    ): Pair<Long, Long> {
        val totalBytes = acc.wifiBytes + acc.mobileBytes
        if (totalBytes <= 0L) {
            val mobMs = (acc.mobileActiveMs * share).toLong().coerceAtMost(activeTotalMs)
            return 0L to mobMs
        }
        val mobileRatio = acc.mobileBytes.toDouble() / totalBytes.toDouble()
        val mobileMs = maxOf(
            (acc.mobileActiveMs * share).toLong(),
            (activeTotalMs * mobileRatio).toLong()
        ).coerceAtMost(activeTotalMs)
        val wifiMs = (activeTotalMs - mobileMs).coerceAtLeast(0L)
        return wifiMs to mobileMs
    }

    private data class UidModeKey(val uid: Int, val mode: String)

    private class UidAccumulator {
        var totalMah: Double = 0.0
        var fgMs: Long = 0L
        var bgMs: Long = 0L
        var wakelockMs: Long = 0L
        var wifiBytes: Long = 0L
        var mobileBytes: Long = 0L
        var mobileActiveMs: Long = 0L
    }
}
