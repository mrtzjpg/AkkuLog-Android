package com.akku.tracker.data.shizuku

import android.os.Build
import com.akku.tracker.domain.model.ActionCapability
import com.akku.tracker.domain.model.PowerProfile
import kotlin.math.roundToInt

data class PowerActionOutcome(
    val actionId: String,
    val success: Boolean,
    val detail: String
)

/**
 * Executes best-effort non-root Shizuku power actions and verifies device capabilities
 * before exposing controls as supported.
 */
class ShizukuPowerActionsManager(
    private val bridge: ShizukuBridge
) {

    suspend fun probeCapabilities(): List<ActionCapability> {
        val availability = bridge.awaitAvailability()
        if (availability != ShizukuAvailability.READY) {
            val reason = "Shizuku state: ${availability.name}"
            return listOf(
                ActionCapability("force_stop", "action_force_stop", false, reason),
                ActionCapability("standby_bucket", "action_standby_bucket", false, reason),
                ActionCapability("background_ops", "action_restrict_bg", false, reason),
                ActionCapability("brightness_limit", "action_brightness_limit", false, reason),
                ActionCapability("network_mode", "action_network_mode", false, reason)
            )
        }

        val forceStopOk = bridge.runCommand("cmd", "activity", "help").isSuccess
        val bucketSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            bridge.runCommand("cmd", "usagestats", "help").isSuccess
        val appOpsOk = bridge.runCommand("cmd", "appops", "help").isSuccess
        val brightnessCheck = bridge.runCommand("settings", "get", "system", "screen_brightness_mode")
        val brightnessOk = brightnessCheck.isSuccess
        val networkCheck = bridge.runCommand("cmd", "connectivity", "help")
        val networkSupported = networkCheck.isSuccess

        return listOf(
            ActionCapability(
                actionId = "force_stop",
                labelKey = "action_force_stop",
                supported = forceStopOk,
                reason = if (forceStopOk) "am force-stop ready" else "Restricted by OEM policy"
            ),
            ActionCapability(
                actionId = "standby_bucket",
                labelKey = "action_standby_bucket",
                supported = bucketSupported,
                reason = if (bucketSupported) "am set-standby-bucket ready" else "Requires Android 9+ UsageStats shell"
            ),
            ActionCapability(
                actionId = "background_ops",
                labelKey = "action_restrict_bg",
                supported = appOpsOk,
                reason = if (appOpsOk) "appops RUN_ANY_IN_BACKGROUND ready" else "AppOps shell restricted"
            ),
            ActionCapability(
                actionId = "brightness_limit",
                labelKey = "action_brightness_limit",
                supported = brightnessOk,
                reason = if (brightnessOk) "settings put screen_brightness ready" else "System settings write blocked"
            ),
            ActionCapability(
                actionId = "network_mode",
                labelKey = "action_network_mode",
                supported = networkSupported,
                reason = if (networkSupported) "Best-effort data saver / Wi-Fi preference" else "Carrier or SELinux policy blocks radio control"
            )
        )
    }

    suspend fun forceStopApp(packageName: String): PowerActionOutcome {
        val result = bridge.runCommand("am", "force-stop", packageName)
        return PowerActionOutcome(
            actionId = "force_stop",
            success = result.isSuccess,
            detail = result.getOrElse { it.message ?: "Failed" }
        )
    }

    suspend fun setStandbyBucket(packageName: String, bucket: String): PowerActionOutcome {
        val safeBucket = if (bucket == "restricted") "restricted" else "rare"
        val result = bridge.runCommand("am", "set-standby-bucket", packageName, safeBucket)
        return PowerActionOutcome(
            actionId = "standby_bucket",
            success = result.isSuccess,
            detail = result.getOrElse { it.message ?: "Failed" }
        )
    }

    suspend fun restrictBackground(packageName: String, restrict: Boolean): PowerActionOutcome {
        val mode = if (restrict) "ignore" else "allow"
        val result = bridge.runCommand("cmd", "appops", "set", packageName, "RUN_ANY_IN_BACKGROUND", mode)
        return PowerActionOutcome(
            actionId = "background_ops",
            success = result.isSuccess,
            detail = result.getOrElse { it.message ?: "Failed" }
        )
    }

    suspend fun applyProfile(profile: PowerProfile): List<PowerActionOutcome> {
        val outcomes = mutableListOf<PowerActionOutcome>()
        profile.brightnessLimitPercent?.let { percent ->
            val rawBrightness = ((percent.coerceIn(10, 100) / 100.0) * 255.0).roundToInt()
            bridge.runCommand("settings", "put", "system", "screen_brightness_mode", "0")
            val res = bridge.runCommand("settings", "put", "system", "screen_brightness", rawBrightness.toString())
            outcomes += PowerActionOutcome("brightness_limit", res.isSuccess, "Brightness <= $percent%")
        }
        if (profile.preferWifiOrRestrictData) {
            val res = bridge.runCommand("cmd", "netpolicy", "set", "restrict-background", "true")
            outcomes += PowerActionOutcome("network_mode", res.isSuccess, "Data saver enabled")
        }
        for (pkg in profile.targetPackages) {
            outcomes += setStandbyBucket(pkg, "restricted")
            outcomes += restrictBackground(pkg, restrict = true)
        }
        return outcomes
    }
}
