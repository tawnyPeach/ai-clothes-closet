package com.aicloset.app.ui.navigation

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.aicloset.app.ui.theme.LocalDarkTheme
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        NavHost(
            navController = navController,
            startDestination = BottomNavDestination.CLOSET.route,
            modifier = Modifier.fillMaxSize()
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

        FloatingPillNavBar(
            destinations = BottomNavDestination.entries,
            isSelected = { dest ->
                currentDestination?.hierarchy?.any { it.route == dest.route } == true
            },
            onSelect = navigateToTab,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        )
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

@Composable
private fun FloatingPillNavBar(
    destinations: List<BottomNavDestination>,
    isSelected: (BottomNavDestination) -> Boolean,
    onSelect: (BottomNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val darkTheme = LocalDarkTheme.current
    val activePillBg = if (darkTheme) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEach { destination ->
                val selected = isSelected(destination)
                val tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) activePillBg else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(destination) }
                        )
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = destination.label,
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = destination.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
