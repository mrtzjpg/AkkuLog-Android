package com.akku.tracker.data.provider

import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.data.prefs.PreferencesRepository
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.data.shizuku.ShizukuBridge
import com.akku.tracker.domain.model.ProviderMode
import com.akku.tracker.domain.model.ProviderSnapshot
import kotlinx.coroutines.flow.first

class HybridBatteryProvider(
    private val shizukuBridge: ShizukuBridge,
    private val shizukuProvider: ShizukuBatteryProvider,
    private val standardProvider: StandardApiProvider,
    private val preferencesRepository: PreferencesRepository
) : BatteryDataProvider {

    override suspend fun captureSnapshot(preferredMode: ProviderMode): Result<ProviderSnapshot> {
        val prefs = preferencesRepository.preferencesFlow.first()
        val designMah = prefs.designCapacityMah
        AppLogger.d(TAG, "captureSnapshot(mode=$preferredMode, designMah=$designMah)")

        return when (preferredMode) {
            ProviderMode.STANDARD_API -> {
                Result.success(standardProvider.capture(designMah, fallbackReason = null))
            }

            ProviderMode.SHIZUKU -> {
                shizukuProvider.capture(designMah)
            }

            ProviderMode.AUTO -> {
                val availability = shizukuBridge.awaitAvailability()
                if (availability == ShizukuAvailability.READY) {
                    val shizukuResult = shizukuProvider.capture(designMah)
                    if (shizukuResult.isSuccess) {
                        shizukuResult
                    } else {
                        val reason = shizukuResult.exceptionOrNull()?.message ?: "Shizuku execution error"
                        AppLogger.w(TAG, "AUTO fallback to Standard API after Shizuku error: $reason")
                        Result.success(standardProvider.capture(designMah, fallbackReason = reason))
                    }
                } else {
                    AppLogger.i(TAG, "AUTO using Standard API fallback (shizukuState=${availability.name})")
                    Result.success(
                        standardProvider.capture(
                            designCapacityMah = designMah,
                            fallbackReason = availability.name
                        )
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "HybridProvider"
    }
}
