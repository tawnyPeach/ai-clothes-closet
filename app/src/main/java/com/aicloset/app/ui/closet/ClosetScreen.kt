package com.aicloset.app.ui.closet

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.displayImagePath
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.ClosetSortOption
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.ui.theme.statusBadgeColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClosetScreen(
    viewModel: ClosetViewModel,
    onNavigateToSettings: () -> Unit,
    onStyleAroundGarment: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddSheet by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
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

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text(
                            text = "My Closet",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "${uiState.activeCount} active · ${uiState.seasonalCount} boxed · ${uiState.wishlistCount} wishlist",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = viewModel::didLaundry,
                        modifier = Modifier.padding(end = 12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocalLaundryService,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (uiState.laundryCount > 0) "Laundry (${uiState.laundryCount})" else "Did Laundry",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddSheet = true },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("Add Item") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 96.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!uiState.hasApiKey) {
                item(span = { GridItemSpan(2) }) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onNavigateToSettings)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Add your Gemini API key",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "Required for auto-tagging, Gap Analyzer, and outfit styling.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            TextButton(onClick = onNavigateToSettings) {
                                Text("Settings")
                            }
                        }
                    }
                }
            }

            if (uiState.importProgress.isRunning) {
                item(span = { GridItemSpan(2) }) {
                    AnimatedVisibility(visible = uiState.importProgress.isRunning) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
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
                                        text = "Importing ${uiState.importProgress.currentIndex}/${uiState.importProgress.totalCount}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "${uiState.importProgress.completedCount} saved",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = uiState.importProgress.stageMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                val fraction = if (uiState.importProgress.totalCount > 0) {
                                    ((uiState.importProgress.completedCount + uiState.importProgress.failedCount).toFloat() /
                                        uiState.importProgress.totalCount.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                if (fraction > 0f) {
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
            }

            // Section selector: Active Closet | Seasonal Box | Wishlist
            item(span = { GridItemSpan(2) }) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ClosetSection.entries.forEachIndexed { index, sec ->
                        val shortLabel = when (sec) {
                            ClosetSection.ACTIVE -> "Active (${uiState.activeCount})"
                            ClosetSection.SEASONAL_STORAGE -> "Box (${uiState.seasonalCount})"
                            ClosetSection.WISHLIST -> "Wish (${uiState.wishlistCount})"
                        }
                        SegmentedButton(
                            selected = uiState.selectedSection == sec,
                            onClick = { viewModel.selectSection(sec) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ClosetSection.entries.size
                            ),
                            label = {
                                Text(
                                    text = shortLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }
            }

            // Search bar + Sort menu
            item(span = { GridItemSpan(2) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        placeholder = { Text("Search name, color, fabric, capsule…") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    )

                    Box {
                        FilledTonalButton(
                            onClick = { sortMenuExpanded = true },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
                        ) {
                            Icon(Icons.Outlined.SwapVert, contentDescription = "Sort", modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            ClosetSortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (option == uiState.sortOption) "✓ ${option.displayName}" else option.displayName
                                        )
                                    },
                                    onClick = {
                                        viewModel.selectSortOption(option)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Rediscovery nudge card
            if (
                uiState.selectedSection == ClosetSection.ACTIVE &&
                !uiState.hasActiveFilters &&
                uiState.rediscoveryCandidate != null
            ) {
                val candidate = uiState.rediscoveryCandidate!!
                item(span = { GridItemSpan(2) }) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Rediscover a piece",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = if (candidate.wearCount == 0) {
                                        "\"${candidate.name}\" hasn't been worn yet."
                                    } else {
                                        "\"${candidate.name}\" hasn't been worn in 2+ weeks."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = { onStyleAroundGarment(candidate.id) }) {
                                Text("Style It")
                            }
                        }
                    }
                }
            }

            // Filter rows: Category, Season, Status
            item(span = { GridItemSpan(2) }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterRow(label = "Category") {
                        if (uiState.hasActiveFilters) {
                            FilterChip(
                                selected = false,
                                onClick = viewModel::clearFilters,
                                label = { Text("Clear") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                        GarmentCategory.entries.forEach { category ->
                            FilterChip(
                                selected = uiState.selectedCategory == category,
                                onClick = { viewModel.toggleCategoryFilter(category) },
                                label = { Text(category.displayName) }
                            )
                        }
                    }

                    FilterRow(label = "Season") {
                        GarmentSeason.entries.forEach { season ->
                            FilterChip(
                                selected = uiState.selectedSeason == season,
                                onClick = { viewModel.toggleSeasonFilter(season) },
                                label = { Text(season.displayName) }
                            )
                        }
                    }

                    if (uiState.selectedSection == ClosetSection.ACTIVE) {
                        FilterRow(label = "Status") {
                            GarmentStatus.entries.forEach { status ->
                                FilterChip(
                                    selected = uiState.selectedStatus == status,
                                    onClick = { viewModel.toggleStatusFilter(status) },
                                    label = { Text(status.displayName) }
                                )
                            }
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
                    GarmentCard(
                        garment = garment,
                        onClick = { editingGarment = garment }
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Add to Closet",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                Text(
                    text = "Background removal runs on-device via ML Kit. Gemini automatically tags category, color, material, and season.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                Spacer(Modifier.height(8.dp))
                ListItem(
                    headlineContent = { Text("Take Photo") },
                    supportingContent = { Text("Snap a garment flat-lay or hanger photo") },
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
                ListItem(
                    headlineContent = { Text("Pick from Gallery") },
                    supportingContent = { Text("Select one or multiple photos (imported sequentially)") },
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
            }
        }
    }

    editingGarment?.let { selected ->
        GarmentEditSheet(
            garment = selected,
            currencySymbol = uiState.currencySymbol,
            isRetagging = uiState.isRetagging,
            onDismiss = { editingGarment = null },
            onSave = viewModel::updateGarment,
            onLogWear = viewModel::logSingleWear,
            onDelete = viewModel::deleteGarment,
            onRetagWithAi = { target ->
                viewModel.retagGarment(target) { updated ->
                    editingGarment = updated
                }
            },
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
private fun FilterRow(
    label: String,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 2.dp)
        )
        content()
    }
}

@Composable
private fun GarmentCard(
    garment: GarmentEntity,
    onClick: () -> Unit
) {
    val status = GarmentStatus.fromStringOrDefault(garment.status)
    val (badgeBg, badgeFg) = statusBadgeColors(status)
    val imagePath = garment.displayImagePath()
    val hasImage = imagePath.isNotBlank() && File(imagePath).exists()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.95f)
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                if (hasImage) {
                    AsyncImage(
                        model = File(imagePath),
                        contentDescription = garment.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Checkroom,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = garment.primaryColor,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (ClosetSection.fromStringOrDefault(garment.closetSection) == ClosetSection.WISHLIST) {
                            "Wishlist"
                        } else {
                            status.displayName
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = garment.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${garment.primaryColor} · ${garment.subcategory}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${garment.wearCount}/${garment.maxWearsBeforeWash}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
            .padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Checkroom,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        }
        Text(
            text = when {
                hasFilters -> "No items match these filters"
                section == ClosetSection.ACTIVE -> "Your closet is empty"
                section == ClosetSection.SEASONAL_STORAGE -> "Seasonal Box is empty"
                else -> "Wishlist is empty"
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Text(
            text = when {
                hasFilters -> "Try clearing search or filter chips."
                section == ClosetSection.ACTIVE -> "Tap + Add Item to take a photo or import garments from your gallery."
                section == ClosetSection.SEASONAL_STORAGE -> "Move out-of-season items here from their edit sheet."
                else -> "Save missing essentials from Gap Analyzer or Share-to-Closet."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (hasFilters) {
            FilledTonalButton(onClick = onClearFilters) {
                Text("Clear Filters")
            }
        } else if (section == ClosetSection.ACTIVE) {
            FilledTonalButton(onClick = onAddItem) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add First Item")
            }
        }
    }
}
