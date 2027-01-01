package com.aicloset.app.ui.closet

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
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
import com.aicloset.app.ui.theme.statusBadgeColors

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
    var sortMenuExpanded by remember { mutableStateOf(false) }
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

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (uiState.isSelectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    navigationIcon = {
                        IconButton(onClick = viewModel::clearSelection) {
                            Icon(Icons.Outlined.Close, contentDescription = "Cancel selection")
                        }
                    },
                    title = {
                        Text(
                            text = "${uiState.selectedGarmentIds.size} selected",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        IconButton(onClick = viewModel::selectAllVisible) {
                            Icon(Icons.Outlined.SelectAll, contentDescription = "Select all visible")
                        }
                    }
                )
            } else {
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
            }
        },
        bottomBar = {
            if (uiState.isSelectionMode) {
                Surface(
                    tonalElevation = 3.dp,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = viewModel::bulkRetagSelected,
                            enabled = uiState.bulkRetagStatus == null,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Re-Tag", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                        Box {
                            TextButton(
                                onClick = { moveMenuExpanded = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("Move", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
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
                        TextButton(
                            onClick = { viewModel.bulkSetStatus(GarmentStatus.CLEAN) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Clean", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                        TextButton(
                            onClick = { viewModel.bulkSetStatus(GarmentStatus.IN_LAUNDRY) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.LocalLaundryService, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Laundry", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                        TextButton(
                            onClick = { showBulkDeleteConfirm = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Delete", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (!uiState.isSelectionMode) {
                ExtendedFloatingActionButton(
                    onClick = { showAddSheet = true },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text("Add Item") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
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
                                    text = "Needed for AI auto-tagging & styling — or use Add Manually (Offline).",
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
                                        text = if (uiState.importProgress.totalCount > 0) {
                                            "Background import ${uiState.importProgress.currentIndex}/${uiState.importProgress.totalCount}"
                                        } else {
                                            "Background import running"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                            TextButton(
                                                onClick = {
                                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                }
                                            ) {
                                                Text("Notify")
                                            }
                                        }
                                        TextButton(onClick = viewModel::cancelBackgroundImport) {
                                            Text("Cancel")
                                        }
                                    }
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

            uiState.bulkRetagStatus?.let { statusText ->
                item(span = { GridItemSpan(2) }) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "True-Color Re-Tag",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                !uiState.isSelectionMode &&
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
                                    text = if (candidate.effectiveTotalWearCount() == 0) {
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
                    text = "Background removal runs on-device via ML Kit with studio grey cards. AI imports run safely in the background.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                Spacer(Modifier.height(8.dp))
                ListItem(
                    headlineContent = { Text("Take Photo (AI Tag)") },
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
                    headlineContent = { Text("Pick from Gallery (AI Tag)") },
                    supportingContent = { Text("Import up to 20 photos in the background") },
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
                ListItem(
                    headlineContent = { Text("Add Manually (Offline)") },
                    supportingContent = { Text("No API key or internet required — optional on-device cutout") },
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
            title = { Text("Delete ${uiState.selectedGarmentIds.size} items?") },
            text = { Text("This permanently deletes the selected garments and their local photos.") },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GarmentCard(
    garment: GarmentEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val status = GarmentStatus.fromStringOrDefault(garment.status)
    val (badgeBg, badgeFg) = statusBadgeColors(status)
    val imagePath = garment.displayImagePath()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(20.dp)
                    )
                } else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.95f)
            ) {
                StudioGarmentStage(
                    imagePath = imagePath,
                    contentDescription = garment.name,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    contentPadding = 10.dp,
                    modifier = Modifier.fillMaxSize()
                ) {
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

                if (isSelected) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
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
                section == ClosetSection.ACTIVE -> "Tap + Add Item to take a photo, import from gallery, or add manually offline."
                section == ClosetSection.SEASONAL_STORAGE -> "Move out-of-season items here from their edit sheet or via long-press selection."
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
