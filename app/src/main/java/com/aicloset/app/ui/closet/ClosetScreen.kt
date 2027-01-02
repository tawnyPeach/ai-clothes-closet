package com.aicloset.app.ui.closet

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.displayImagePath
import com.aicloset.app.data.local.effectiveTotalWearCount
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.ClosetSortOption
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.ui.theme.EditorialEyebrowRow
import com.aicloset.app.ui.theme.EditorialHairlineCard
import com.aicloset.app.ui.theme.EditorialHeaderBar
import com.aicloset.app.ui.theme.EditorialIconCircleButton
import com.aicloset.app.ui.theme.EditorialStatusDot
import com.aicloset.app.ui.theme.EditorialStatusPill
import com.aicloset.app.ui.theme.EditorialUnderlineTabs
import com.aicloset.app.ui.theme.statusDotColor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ClosetScreen(
    viewModel: ClosetViewModel,
    onNavigateToSettings: () -> Unit,
    onStyleAroundGarment: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    var showAddSheet by remember { mutableStateOf(false) }
    var showManualAddSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var moveMenuExpanded by remember { mutableStateOf(false) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var editingGarment by remember { mutableStateOf<GarmentEntity?>(null) }
    var brushingGarment by remember { mutableStateOf<GarmentEntity?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        viewModel.onCameraCaptureResult(success)
    }

    val pickMultipleMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importImages(uris)
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeSnackbar()
    }

    val hasSheetFilterOrSort = uiState.selectedCategory != null ||
        uiState.selectedSeason != null ||
        uiState.selectedStatus != null ||
        uiState.sortOption != ClosetSortOption.NEWEST

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp)
            )
        },
        topBar = {
            if (uiState.isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditorialIconCircleButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Cancel selection",
                        onClick = viewModel::clearSelection
                    )
                    Text(
                        text = "${uiState.selectedGarmentIds.size} selected",
                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f).padding(start = 6.dp)
                    )
                    EditorialIconCircleButton(
                        icon = Icons.Outlined.SelectAll,
                        contentDescription = "Select all visible",
                        onClick = viewModel::selectAllVisible
                    )
                }
            } else {
                EditorialHeaderBar(
                    title = "Closet",
                    trailing = {
                        val laundryDot = if (uiState.laundryCount > 0) {
                            statusDotColor(GarmentStatus.IN_LAUNDRY)
                        } else {
                            statusDotColor(GarmentStatus.CLEAN)
                        }
                        EditorialStatusPill(
                            text = if (uiState.laundryCount > 0) {
                                "Laundry (${uiState.laundryCount})"
                            } else {
                                "Did Laundry"
                            },
                            dotColor = laundryDot,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            contentColor = MaterialTheme.colorScheme.onBackground,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            onClick = viewModel::didLaundry
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Underline section tabs: Active | Box | Wishlist
                val sectionTabs = listOf(
                    "Active (${uiState.activeCount})",
                    "Box (${uiState.seasonalCount})",
                    "Wishlist (${uiState.wishlistCount})"
                )
                EditorialUnderlineTabs(
                    tabs = sectionTabs,
                    selectedIndex = ClosetSection.entries.indexOf(uiState.selectedSection),
                    onSelect = { idx -> viewModel.selectSection(ClosetSection.entries[idx]) }
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 14.dp,
                        bottom = 144.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // Single sleek pill search bar + Filter/Sort modal trigger
                    item(span = { GridItemSpan(2) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 16.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (uiState.searchQuery.isEmpty()) {
                                            Text(
                                                text = "Search wardrobe...",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        BasicTextField(
                                            value = uiState.searchQuery,
                                            onValueChange = viewModel::onSearchQueryChanged,
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onBackground
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (uiState.searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { viewModel.onSearchQueryChanged("") },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Clear search",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable { showFilterSheet = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Tune,
                                            contentDescription = "Filter & sort",
                                            tint = if (hasSheetFilterOrSort) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(19.dp)
                                        )
                                        if (hasSheetFilterOrSort) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(top = 6.dp, end = 6.dp)
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.tertiary)
                                            )
                                        }
                                    }
                                }
                            }

                            // Compact active filter pill strip (only visible when filters are active)
                            if (uiState.selectedCategory != null || uiState.selectedSeason != null || uiState.selectedStatus != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    uiState.selectedCategory?.let { cat ->
                                        ActiveFilterPill(
                                            label = cat.displayName,
                                            onRemove = { viewModel.toggleCategoryFilter(cat) }
                                        )
                                    }
                                    uiState.selectedSeason?.let { season ->
                                        ActiveFilterPill(
                                            label = season.displayName,
                                            onRemove = { viewModel.toggleSeasonFilter(season) }
                                        )
                                    }
                                    uiState.selectedStatus?.let { status ->
                                        ActiveFilterPill(
                                            label = status.displayName,
                                            onRemove = { viewModel.toggleStatusFilter(status) }
                                        )
                                    }
                                    TextButton(
                                        onClick = viewModel::clearFilters,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            "Clear all",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!uiState.hasApiKey) {
                        item(span = { GridItemSpan(2) }) {
                            EditorialHairlineCard(
                                onClick = onNavigateToSettings,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Key,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Connect your Gemini API key",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = "Enable AI auto-tagging & styling, or add items manually offline.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Setup",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.importProgress.isRunning) {
                        item(span = { GridItemSpan(2) }) {
                            AnimatedVisibility(visible = uiState.importProgress.isRunning) {
                                EditorialHairlineCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (uiState.importProgress.totalCount > 0) {
                                                    "Background import ${uiState.importProgress.currentIndex}/${uiState.importProgress.totalCount}"
                                                } else {
                                                    "Background import running"
                                                },
                                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onBackground,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                                    TextButton(
                                                        onClick = {
                                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                    ) {
                                                        Text("Notify", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                }
                                                TextButton(
                                                    onClick = viewModel::cancelBackgroundImport,
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        "Cancel",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.tertiary
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = uiState.importProgress.stageMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        val fraction = if (uiState.importProgress.totalCount > 0) {
                                            ((uiState.importProgress.completedCount + uiState.importProgress.failedCount).toFloat() /
                                                uiState.importProgress.totalCount.toFloat()).coerceIn(0f, 1f)
                                        } else 0f
                                        if (fraction > 0f) {
                                            LinearProgressIndicator(
                                                progress = { fraction },
                                                color = MaterialTheme.colorScheme.secondary,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                color = MaterialTheme.colorScheme.secondary,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    uiState.bulkRetagStatus?.let { statusText ->
                        item(span = { GridItemSpan(2) }) {
                            EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "True-Color Re-Tag",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    LinearProgressIndicator(
                                        color = MaterialTheme.colorScheme.secondary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                }
                            }
                        }
                    }

                    // Quiet editorial rediscovery nudge
                    if (
                        !uiState.isSelectionMode &&
                        uiState.selectedSection == ClosetSection.ACTIVE &&
                        !uiState.hasActiveFilters &&
                        uiState.rediscoveryCandidate != null
                    ) {
                        val candidate = uiState.rediscoveryCandidate!!
                        item(span = { GridItemSpan(2) }) {
                            EditorialHairlineCard(
                                onClick = { onStyleAroundGarment(candidate.id) },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Rediscover · ${candidate.name}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (candidate.effectiveTotalWearCount() == 0) {
                                                "Unworn piece — tap to style around it"
                                            } else {
                                                "Unworn for 2+ weeks — tap to rotate back in"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "Style →",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.filteredGarments.isEmpty()) {
                        item(span = { GridItemSpan(2) }) {
                            EmptyClosetPlaceholder(
                                section = uiState.selectedSection,
                                hasFilters = uiState.hasActiveFilters,
                                onClearFilters = viewModel::clearFilters,
                                onAddItem = { showAddSheet = true }
                            )
                        }
                    } else {
                        items(
                            items = uiState.filteredGarments,
                            key = { it.id }
                        ) { garment ->
                            val isSelected = garment.id in uiState.selectedGarmentIds
                            GarmentCard(
                                garment = garment,
                                isSelected = isSelected,
                                onClick = {
                                    if (uiState.isSelectionMode) {
                                        viewModel.toggleSelection(garment.id)
                                    } else {
                                        editingGarment = garment
                                    }
                                },
                                onLongClick = { viewModel.toggleSelection(garment.id) }
                            )
                        }
                    }
                }
            }

            // Floating ink-black + Add pill FAB (or floating bulk selection action pill) above bottom nav pill
            if (uiState.isSelectionMode) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 84.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BulkActionItem(
                            icon = Icons.Outlined.Refresh,
                            label = "Re-Tag",
                            enabled = uiState.bulkRetagStatus == null,
                            onClick = viewModel::bulkRetagSelected
                        )
                        Box {
                            BulkActionItem(
                                icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                                label = "Move",
                                onClick = { moveMenuExpanded = true }
                            )
                            DropdownMenu(
                                expanded = moveMenuExpanded,
                                onDismissRequest = { moveMenuExpanded = false }
                            ) {
                                ClosetSection.entries.forEach { sec ->
                                    DropdownMenuItem(
                                        text = { Text(sec.displayName) },
                                        onClick = {
                                            moveMenuExpanded = false
                                            viewModel.bulkMoveToSection(sec)
                                        }
                                    )
                                }
                            }
                        }
                        BulkActionItem(
                            icon = Icons.Outlined.CheckCircle,
                            label = "Clean",
                            onClick = { viewModel.bulkSetStatus(GarmentStatus.CLEAN) }
                        )
                        BulkActionItem(
                            icon = Icons.Outlined.LocalLaundryService,
                            label = "Laundry",
                            onClick = { viewModel.bulkSetStatus(GarmentStatus.IN_LAUNDRY) }
                        )
                        BulkActionItem(
                            icon = Icons.Outlined.DeleteOutline,
                            label = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { showBulkDeleteConfirm = true }
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 20.dp, bottom = 86.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showAddSheet = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Add",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }

    // Filter & Sort Modal Sheet (replaces stacked filter chips on canvas)
    if (showFilterSheet) {
        val filterSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = filterSheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Filter & Sort",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    EditorialIconCircleButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Close",
                        onClick = { showFilterSheet = false }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorialEyebrowRow("Category")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GarmentCategory.entries.forEach { category ->
                            EditorialSelectableChip(
                                label = category.displayName,
                                selected = uiState.selectedCategory == category,
                                onClick = { viewModel.toggleCategoryFilter(category) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorialEyebrowRow("Season")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GarmentSeason.entries.forEach { season ->
                            EditorialSelectableChip(
                                label = season.displayName,
                                selected = uiState.selectedSeason == season,
                                onClick = { viewModel.toggleSeasonFilter(season) }
                            )
                        }
                    }
                }

                if (uiState.selectedSection == ClosetSection.ACTIVE) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorialEyebrowRow("Status")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GarmentStatus.entries.forEach { status ->
                                EditorialSelectableChip(
                                    label = status.displayName,
                                    selected = uiState.selectedStatus == status,
                                    onClick = { viewModel.toggleStatusFilter(status) }
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorialEyebrowRow("Sort By")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ClosetSortOption.entries.forEach { option ->
                            EditorialSelectableChip(
                                label = option.displayName,
                                selected = uiState.sortOption == option,
                                onClick = { viewModel.selectSortOption(option) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.clearFilters()
                            viewModel.selectSortOption(ClosetSortOption.NEWEST)
                        },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Reset")
                    }
                    Button(
                        onClick = { showFilterSheet = false },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                    ) {
                        Text("Show Results (${uiState.filteredGarments.size})")
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Add to Closet",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
                Text(
                    text = "On-device ML Kit cuts out the background while keeping true garment colors untouched. Batch AI imports run safely in the background.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text("Take Photo (AI Tag)", style = MaterialTheme.typography.titleSmall) },
                    supportingContent = { Text("Snap a garment flat-lay or hanger photo", style = MaterialTheme.typography.bodySmall) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        val uri = viewModel.prepareCameraCapture()
                        takePictureLauncher.launch(uri)
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 20.dp))
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text("Pick from Gallery (AI Tag)", style = MaterialTheme.typography.titleSmall) },
                    supportingContent = { Text("Import up to 20 photos in the background", style = MaterialTheme.typography.bodySmall) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        pickMultipleMediaLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 20.dp))
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text("Add Manually (Offline)", style = MaterialTheme.typography.titleSmall) },
                    supportingContent = { Text("No API key or internet required — optional on-device cutout", style = MaterialTheme.typography.bodySmall) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Outlined.EditNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        showManualAddSheet = true
                    }
                )
            }
        }
    }

    if (showManualAddSheet) {
        ManualAddGarmentSheet(
            currencySymbol = uiState.currencySymbol,
            isSaving = uiState.isSavingManual,
            onPrepareCameraUri = viewModel::prepareEphemeralCameraUri,
            onDismiss = { showManualAddSheet = false },
            onSave = { garment, photoUri ->
                viewModel.saveManualGarment(garment, photoUri) {
                    showManualAddSheet = false
                }
            }
        )
    }

    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            title = { Text("Delete ${uiState.selectedGarmentIds.size} items?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("This permanently deletes the selected garments and their local photos.", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBulkDeleteConfirm = false
                        viewModel.bulkDeleteSelected()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    editingGarment?.let { selected ->
        GarmentEditSheet(
            garment = selected,
            currencySymbol = uiState.currencySymbol,
            isRetagging = uiState.isRetagging,
            isReplacingPhoto = uiState.isReplacingPhoto,
            onPrepareCameraUri = viewModel::prepareEphemeralCameraUri,
            onDismiss = { editingGarment = null },
            onSave = viewModel::updateGarment,
            onLogWear = viewModel::logSingleWear,
            onDelete = viewModel::deleteGarment,
            onRetagWithAi = { target ->
                viewModel.retagGarment(target) { updated ->
                    editingGarment = updated
                }
            },
            onReplacePhoto = { target, uri ->
                viewModel.replaceGarmentPhoto(target, uri) { updated ->
                    editingGarment = updated
                }
            },
            onCopyStudioPrompt = viewModel::showMessage,
            onOpenBrush = { target ->
                brushingGarment = target
            },
            onStyleAroundThis = { target ->
                onStyleAroundGarment(target.id)
            }
        )
    }

    brushingGarment?.let { target ->
        CutoutBrushDialog(
            garment = target,
            isSaving = uiState.isSavingBrush,
            onDismiss = { brushingGarment = null },
            onResetFromOriginal = { item ->
                viewModel.resetCutoutFromOriginal(item) { updated ->
                    editingGarment = updated
                    brushingGarment = updated
                }
            },
            onSave = { strokes ->
                viewModel.saveCutoutTouchUp(target, strokes) { updated ->
                    editingGarment = updated
                    brushingGarment = null
                }
            }
        )
    }
}

@Composable
private fun ActiveFilterPill(
    label: String,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onRemove)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Icon(Icons.Outlined.Close, contentDescription = "Remove $label", modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
private fun EditorialSelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            labelColor = MaterialTheme.colorScheme.onBackground
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
private fun BulkActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = tint)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GarmentCard(
    garment: GarmentEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val status = GarmentStatus.fromStringOrDefault(garment.status)
    val isWishlist = ClosetSection.fromStringOrDefault(garment.closetSection) == ClosetSection.WISHLIST
    val imagePath = garment.displayImagePath()
    val wearTotal = garment.effectiveTotalWearCount()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.78f)
                .clip(RoundedCornerShape(16.dp))
                .then(
                    if (isSelected) {
                        Modifier.border(
                            width = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(16.dp)
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            StudioGarmentStage(
                imagePath = imagePath,
                contentDescription = garment.name,
                shape = RoundedCornerShape(16.dp),
                contentPadding = 12.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Checkroom,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = garment.primaryColor,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Quiet 8dp status dot in top-right (or subtle Wishlist badge)
            if (isWishlist) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Wish",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                EditorialStatusDot(
                    status = status,
                    size = 9.dp,
                    withRing = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(11.dp)
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = garment.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "${garment.primaryColor} · ${wearTotal}×",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyClosetPlaceholder(
    section: ClosetSection,
    hasFilters: Boolean,
    onClearFilters: () -> Unit,
    onAddItem: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Checkroom,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Text(
            text = when {
                hasFilters -> "No pieces match these filters"
                section == ClosetSection.ACTIVE -> "Your wardrobe awaits"
                section == ClosetSection.SEASONAL_STORAGE -> "Seasonal Box is empty"
                else -> "Wishlist is empty"
            },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = when {
                hasFilters -> "Try clearing search or adjusting your filters."
                section == ClosetSection.ACTIVE -> "Tap + Add to photograph garments, import from your gallery, or log items offline."
                section == ClosetSection.SEASONAL_STORAGE -> "Move out-of-season pieces here from their detail sheet or via long-press selection."
                else -> "Save missing essentials from Insights or share a store link to evaluate."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (hasFilters) {
            OutlinedButton(
                onClick = onClearFilters,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text("Clear Filters")
            }
        } else if (section == ClosetSection.ACTIVE) {
            Button(
                onClick = onAddItem,
                shape = RoundedCornerShape(999.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add First Piece")
            }
        }
    }
}
