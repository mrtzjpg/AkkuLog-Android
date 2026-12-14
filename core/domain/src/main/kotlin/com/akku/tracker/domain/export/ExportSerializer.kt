package com.akku.tracker.domain.export

import com.akku.tracker.domain.model.ChargingSession
import com.akku.tracker.domain.model.DailyAppStat
import com.akku.tracker.domain.model.ExportBackupPayload
import com.akku.tracker.domain.model.HourlyDeviceStat
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

class ExportSerializer {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun toDailyStatsCsv(stats: List<DailyAppStat>): String = buildString {
        appendLine(
            "date,packageName,appLabel,isUninstalled,foregroundTimeMs,backgroundTimeMs," +
                "foregroundMah,backgroundMah,chargingFgMah,chargingBgMah," +
                "wakelockTimeMs,wifiTimeMs,mobileTimeMs,dataSource"
        )
        for (s in stats) {
            append(csvEscape(s.date)).append(',')
            append(csvEscape(s.packageName)).append(',')
            append(csvEscape(s.appLabelCache)).append(',')
            append(s.isUninstalled).append(',')
            append(s.foregroundTimeMs).append(',')
            append(s.backgroundTimeMs).append(',')
            append(formatNum(s.foregroundMah)).append(',')
            append(formatNum(s.backgroundMah)).append(',')
            append(formatNum(s.chargingFgMah)).append(',')
            append(formatNum(s.chargingBgMah)).append(',')
            append(s.wakelockTimeMs).append(',')
            append(s.wifiTimeMs).append(',')
            append(s.mobileTimeMs).append(',')
            appendLine(s.dataSource.name)
        }
    }

    fun toHourlyDeviceCsv(stats: List<HourlyDeviceStat>): String = buildString {
        appendLine("timestampHour,screenOnMs,screenOffMs,screenOnMah,screenOffMah,avgTempCelsius,networkType,isCharging")
        for (h in stats) {
            append(h.timestampHour).append(',')
            append(h.screenOnMs).append(',')
            append(h.screenOffMs).append(',')
            append(formatNum(h.screenOnMah)).append(',')
            append(formatNum(h.screenOffMah)).append(',')
            append(String.format(Locale.US, "%.1f", h.avgTempCelsius)).append(',')
            append(h.networkType.name).append(',')
            appendLine(h.isCharging)
        }
    }

    fun toChargingSessionsCsv(sessions: List<ChargingSession>): String = buildString {
        appendLine("startTime,endTime,startLevel,endLevel,chargedMah,estimatedFullCapacityMah,maxTempCelsius,chargerType,isCompleted")
        for (c in sessions) {
            append(c.startTime).append(',')
            append(c.endTime).append(',')
            append(c.startLevel).append(',')
            append(c.endLevel).append(',')
            append(formatNum(c.chargedMah)).append(',')
            append(formatNum(c.estimatedFullCapacityMah)).append(',')
            append(String.format(Locale.US, "%.1f", c.maxTempCelsius)).append(',')
            append(c.chargerType.name).append(',')
            appendLine(c.isCompleted)
        }
    }

    fun toBackupJson(payload: ExportBackupPayload): String = json.encodeToString(payload)

    fun parseBackupJson(rawJson: String): Result<ExportBackupPayload> = runCatching {
        require(rawJson.isNotBlank()) { "Backup JSON is empty" }
        val payload = json.decodeFromString<ExportBackupPayload>(rawJson)
        require(payload.schemaVersion in 1..ExportBackupPayload.CURRENT_SCHEMA_VERSION) {
            "Unsupported backup schemaVersion=${payload.schemaVersion}"
        }
        payload
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (!needsQuotes) {
            value
        } else {
            "\"" + value.replace("\"", "\"\"") + "\""
        }
    }

    private fun formatNum(value: Double): String = String.format(Locale.US, "%.3f", value)
}
