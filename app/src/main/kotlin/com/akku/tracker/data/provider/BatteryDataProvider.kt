package com.akku.tracker.data.provider

import com.akku.tracker.domain.model.ProviderMode
import com.akku.tracker.domain.model.ProviderSnapshot

interface BatteryDataProvider {
    suspend fun captureSnapshot(preferredMode: ProviderMode = ProviderMode.AUTO): Result<ProviderSnapshot>
}
