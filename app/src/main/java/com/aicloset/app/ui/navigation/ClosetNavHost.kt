package com.aicloset.app.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.aicloset.app.ui.insights.InsightsScreen
import com.aicloset.app.ui.insights.InsightsViewModel
import com.aicloset.app.ui.insights.PurchaseCheckSheet
import com.aicloset.app.ui.settings.SettingsScreen
import com.aicloset.app.ui.settings.SettingsViewModel
import com.aicloset.app.ui.stylist.StylistScreen
import com.aicloset.app.ui.stylist.StylistViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class BottomNavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    CLOSET("closet", "Closet", Icons.Outlined.Checkroom),
    STYLIST("stylist", "Stylist", Icons.Outlined.AutoAwesome),
    INSIGHTS("insights", "Insights", Icons.Outlined.Insights),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings)
}

@Composable
fun ClosetNavHost(
    appContainer: AppContainer,
    sharedImageUriFlow: StateFlow<Uri?> = MutableStateFlow(null),
    onConsumeSharedUri: () -> Unit = {},
    sharedMultipleUrisFlow: StateFlow<List<Uri>> = MutableStateFlow(emptyList()),
    onConsumeSharedMultipleUris: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val sharedImageUri by sharedImageUriFlow.collectAsStateWithLifecycle()
    val sharedMultipleUris by sharedMultipleUrisFlow.collectAsStateWithLifecycle()

    // Activity-scoped ViewModels allow cross-tab coordination (e.g. Style Around This -> Stylist, Share -> PurchaseCheckSheet)
    val closetVm: ClosetViewModel = viewModel(
        factory = ClosetViewModel.Factory(
            appContext = appContainer.appContext,
            repository = appContainer.closetRepository,
            imageProcessor = appContainer.imageProcessor
        )
    )
    val stylistVm: StylistViewModel = viewModel(
        factory = StylistViewModel.Factory(repository = appContainer.closetRepository)
    )
    val insightsVm: InsightsViewModel = viewModel(
        factory = InsightsViewModel.Factory(repository = appContainer.closetRepository)
    )
    val settingsVm: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(repository = appContainer.closetRepository)
    )

    val navigateToTab: (BottomNavDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val styleAroundGarment: (Long) -> Unit = { garmentId ->
        stylistVm.setAnchorGarment(garmentId)
        navigateToTab(BottomNavDestination.STYLIST)
    }

    LaunchedEffect(sharedImageUri) {
        if (sharedImageUri != null) {
            insightsVm.clearPurchaseState()
        }
    }

    LaunchedEffect(sharedMultipleUris) {
        if (sharedMultipleUris.isNotEmpty()) {
            closetVm.importImages(sharedMultipleUris)
            onConsumeSharedMultipleUris()
            navigateToTab(BottomNavDestination.CLOSET)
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
                        onClick = { navigateToTab(destination) },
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
                ClosetScreen(
                    viewModel = closetVm,
                    onNavigateToSettings = { navigateToTab(BottomNavDestination.SETTINGS) },
                    onStyleAroundGarment = styleAroundGarment
                )
            }

            composable(BottomNavDestination.STYLIST.route) {
                StylistScreen(
                    viewModel = stylistVm,
                    onNavigateToSettings = { navigateToTab(BottomNavDestination.SETTINGS) }
                )
            }

            composable(BottomNavDestination.INSIGHTS.route) {
                InsightsScreen(
                    viewModel = insightsVm,
                    onNavigateToSettings = { navigateToTab(BottomNavDestination.SETTINGS) },
                    onStyleAroundGarment = styleAroundGarment,
                    onAddDirectlyToCloset = { uri ->
                        closetVm.importImages(listOf(uri))
                        navigateToTab(BottomNavDestination.CLOSET)
                    }
                )
            }

            composable(BottomNavDestination.SETTINGS.route) {
                SettingsScreen(viewModel = settingsVm)
            }
        }
    }

    // Share-to-Closet ("Should I Buy This?") sheet triggered from other apps
    sharedImageUri?.let { uri ->
        val insightsState by insightsVm.uiState.collectAsStateWithLifecycle()
        PurchaseCheckSheet(
            imageUri = uri,
            isEvaluating = insightsState.isEvaluatingPurchase,
            result = insightsState.purchaseResult,
            errorMessage = insightsState.purchaseError,
            isSaving = insightsState.isSavingPurchaseItem,
            onDismiss = {
                insightsVm.clearPurchaseState()
                onConsumeSharedUri()
            },
            onEvaluate = { insightsVm.evaluatePurchaseUri(uri) },
            onAddDirectly = {
                closetVm.importImages(listOf(uri))
                insightsVm.clearPurchaseState()
                onConsumeSharedUri()
                navigateToTab(BottomNavDestination.CLOSET)
            },
            onSaveToSection = { section ->
                insightsVm.saveEvaluatedItem(uri, section) {
                    onConsumeSharedUri()
                    navigateToTab(BottomNavDestination.CLOSET)
                }
            }
        )
    }
}
