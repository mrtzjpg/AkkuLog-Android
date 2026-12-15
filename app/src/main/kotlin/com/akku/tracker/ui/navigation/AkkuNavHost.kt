package com.akku.tracker.ui.navigation

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.ui.screens.health.BatteryHealthViewModel
import com.akku.tracker.ui.screens.overview.OverviewScreen
import com.akku.tracker.ui.screens.overview.OverviewViewModel
import com.akku.tracker.ui.screens.settings.SettingsViewModel

@Composable
fun AkkuNavHost(
    container: AkkuAppContainer,
    appContext: Context,
    initialPackageName: String? = null
) {
    val overviewVm: OverviewViewModel = viewModel(factory = OverviewViewModel.Factory(container))
    val healthVm: BatteryHealthViewModel = viewModel(factory = BatteryHealthViewModel.Factory(container))
    val settingsVm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(appContext, container))

    OverviewScreen(
        viewModel = overviewVm,
        healthViewModel = healthVm,
        settingsViewModel = settingsVm,
        container = container,
        initialPackageName = initialPackageName
    )
}
