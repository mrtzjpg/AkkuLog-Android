package com.akku.tracker.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.R
import com.akku.tracker.ui.screens.actions.ActionsScreen
import com.akku.tracker.ui.screens.detail.AppDetailScreen
import com.akku.tracker.ui.screens.detail.AppDetailViewModel
import com.akku.tracker.ui.screens.health.BatteryHealthScreen
import com.akku.tracker.ui.screens.health.BatteryHealthViewModel
import com.akku.tracker.ui.screens.overview.OverviewScreen
import com.akku.tracker.ui.screens.overview.OverviewViewModel
import com.akku.tracker.ui.screens.settings.SettingsScreen
import com.akku.tracker.ui.screens.settings.SettingsViewModel

sealed class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
) {
    data object Overview : TopLevelDestination("overview", R.string.nav_overview, Icons.Rounded.Bolt)
    data object Health : TopLevelDestination("health", R.string.nav_health, Icons.Rounded.BatteryChargingFull)
    data object Actions : TopLevelDestination("actions", R.string.nav_actions, Icons.Rounded.FlashOn)
    data object Settings : TopLevelDestination("settings", R.string.nav_settings, Icons.Rounded.Tune)
}

@Composable
fun AkkuNavHost(
    container: AkkuAppContainer,
    appContext: android.content.Context,
    initialPackageName: String? = null
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val topLevelItems = listOf(
        TopLevelDestination.Overview,
        TopLevelDestination.Health,
        TopLevelDestination.Actions,
        TopLevelDestination.Settings
    )
    val showBottomBar = topLevelItems.any { it.route == currentRoute }

    val startRoute = if (!initialPackageName.isNullOrBlank()) {
        "app_detail/${Uri.encode(initialPackageName)}"
    } else {
        TopLevelDestination.Overview.route
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topLevelItems.forEach { dest ->
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(stringResource(dest.labelRes), maxLines = 1) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startRoute,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopLevelDestination.Overview.route) {
                val vm: OverviewViewModel = viewModel(factory = OverviewViewModel.Factory(container))
                OverviewScreen(
                    viewModel = vm,
                    onAppClick = { pkg -> navController.navigate("app_detail/${Uri.encode(pkg)}") }
                )
            }

            composable(TopLevelDestination.Health.route) {
                val vm: BatteryHealthViewModel = viewModel(factory = BatteryHealthViewModel.Factory(container))
                BatteryHealthScreen(viewModel = vm)
            }

            composable(TopLevelDestination.Actions.route) {
                val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(appContext, container)
                )
                ActionsScreen(viewModel = vm)
            }

            composable(TopLevelDestination.Settings.route) {
                val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(appContext, container)
                )
                SettingsScreen(viewModel = vm)
            }

            composable(
                route = "app_detail/{packageName}",
                arguments = listOf(navArgument("packageName") { type = NavType.StringType })
            ) { entry ->
                val pkg = Uri.decode(entry.arguments?.getString("packageName").orEmpty())
                val vm: AppDetailViewModel = viewModel(
                    factory = AppDetailViewModel.Factory(pkg, container)
                )
                AppDetailScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
