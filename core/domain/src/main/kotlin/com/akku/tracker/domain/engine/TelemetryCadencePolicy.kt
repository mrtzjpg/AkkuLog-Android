package com.akku.tracker.domain.engine

data class TelemetryCadenceInput(
    val isCharging: Boolean,
    val isScreenOn: Boolean,
    val isDeviceIdleMode: Boolean,
    val normalizedCurrentMa: Int,
    val currentTempCelsius: Float,
    val previousTempCelsius: Float?,
    val screenOffElevatedStartMillis: Long?,
    val nowMillis: Long
)

sealed interface TelemetryCadenceDecision {
    data class ScheduleAfterMinutes(
        val minutes: Int,
        val reason: String,
        val isElevatedWindow: Boolean = false
    ) : TelemetryCadenceDecision

    data object CoupledWithSnapshotOnly : TelemetryCadenceDecision
}

class TelemetryCadencePolicy {

    fun decide(input: TelemetryCadenceInput): TelemetryCadenceDecision {
        if (input.isCharging) {
            return TelemetryCadenceDecision.ScheduleAfterMinutes(
                minutes = CHARGING_INTERVAL_MIN,
                reason = "charging_curve",
                isElevatedWindow = false
            )
        }

        if (input.isDeviceIdleMode) {
            return TelemetryCadenceDecision.CoupledWithSnapshotOnly
        }

        val dischargeMa = (-input.normalizedCurrentMa).coerceAtLeast(0)
        val tempDelta = input.previousTempCelsius?.let { input.currentTempCelsius - it } ?: 0f
        val isElevated = dischargeMa >= ELEVATED_DISCHARGE_MA || tempDelta >= ELEVATED_TEMP_DELTA_C

        if (input.isScreenOn) {
            return TelemetryCadenceDecision.ScheduleAfterMinutes(
                minutes = SCREEN_ON_INTERVAL_MIN,
                reason = if (isElevated) "screen_on_elevated" else "screen_on_baseline",
                isElevatedWindow = isElevated
            )
        }

        if (isElevated) {
            val windowStart = input.screenOffElevatedStartMillis ?: input.nowMillis
            if ((input.nowMillis - windowStart) <= MAX_SCREEN_OFF_ELEVATED_WINDOW_MS) {
                return TelemetryCadenceDecision.ScheduleAfterMinutes(
                    minutes = ELEVATED_SCREEN_OFF_INTERVAL_MIN,
                    reason = "screen_off_elevated_window",
                    isElevatedWindow = true
                )
            }
        }

        return TelemetryCadenceDecision.ScheduleAfterMinutes(
            minutes = SCREEN_OFF_NORMAL_INTERVAL_MIN,
            reason = "screen_off_normal",
            isElevatedWindow = false
        )
    }

    companion object {
        const val CHARGING_INTERVAL_MIN = 2
        const val SCREEN_ON_INTERVAL_MIN = 5
        const val ELEVATED_SCREEN_OFF_INTERVAL_MIN = 5
        const val SCREEN_OFF_NORMAL_INTERVAL_MIN = 15
        const val ELEVATED_DISCHARGE_MA = 850
        const val ELEVATED_TEMP_DELTA_C = 1.2f
        const val MAX_SCREEN_OFF_ELEVATED_WINDOW_MS = 15 * 60_000L
    }
}
