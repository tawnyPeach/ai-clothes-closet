package com.aicloset.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aicloset.app.AppContainer
import com.aicloset.app.ui.closet.ClosetScreen
import com.aicloset.app.ui.closet.ClosetViewModel
import com.aicloset.app.ui.settings.SettingsScreen
import com.aicloset.app.ui.settings.SettingsViewModel
import com.aicloset.app.ui.stylist.StylistScreen
import com.aicloset.app.ui.stylist.StylistViewModel

enum class BottomNavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    CLOSET("closet", "Closet", Icons.Outlined.Checkroom),
    STYLIST("stylist", "Stylist", Icons.Outlined.AutoAwesome),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings)
}

@Composable
fun ClosetNavHost(appContainer: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val navigateToSettings: () -> Unit = {
        navController.navigate(BottomNavDestination.SETTINGS.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                BottomNavDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any {
                        it.route == destination.route
                    } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(destination.icon, contentDescription = destination.label) },
                        label = { Text(destination.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = BottomNavDestination.CLOSET.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(BottomNavDestination.CLOSET.route) {
                val vm: ClosetViewModel = viewModel(
                    factory = ClosetViewModel.Factory(
                        repository = appContainer.closetRepository,
                        importGarmentsUseCase = appContainer.importGarmentsUseCase,
                        imageProcessor = appContainer.imageProcessor
                    )
                )
                ClosetScreen(
                    viewModel = vm,
                    onNavigateToSettings = navigateToSettings
                )
            }

            composable(BottomNavDestination.STYLIST.route) {
                val vm: StylistViewModel = viewModel(
                    factory = StylistViewModel.Factory(
                        repository = appContainer.closetRepository
                    )
                )
                StylistScreen(
                    viewModel = vm,
                    onNavigateToSettings = navigateToSettings
                )
            }

            composable(BottomNavDestination.SETTINGS.route) {
                val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        repository = appContainer.closetRepository
                    )
                )
                SettingsScreen(viewModel = vm)
            }
        }
    }
}
