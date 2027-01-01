package com.aicloset.app.ui.stylist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.SavedOutfitEntity
import com.aicloset.app.data.local.displayImagePath
import com.aicloset.app.domain.model.CanvasItemPlacement
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.OutfitSuggestion
import com.aicloset.app.domain.model.WeatherSnapshot
import com.aicloset.app.ui.closet.StudioGarmentStage
import com.aicloset.app.ui.theme.LocalDarkTheme
import com.aicloset.app.ui.theme.StudioCardDark
import com.aicloset.app.ui.theme.StudioCardLight
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private val OccasionPresets = listOf(
    "Office then coffee",
    "Casual weekend",
    "Evening out",
    "Rainy commute"
)

private val DislikeReasons = listOf(
    "Too warm",
    "Too cold",
    "Color clash",
    "Not my vibe",
    "Too formal"
)

private data class CanvasSession(
    val existingId: Long = 0L,
    val title: String,
    val placements: List<CanvasItemPlacement>
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StylistScreen(
    viewModel: StylistViewModel,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showAnchorPicker by remember { mutableStateOf(false) }
    var dislikeTarget by remember { mutableStateOf<Pair<String, OutfitSuggestion>?>(null) }
    var canvasSession by remember { mutableStateOf<CanvasSession?>(null) }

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
                            text = "AI Stylist",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "${uiState.wearableCount} wearable · ${uiState.selectedModel}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Segmented mode switcher: Daily | Packing | Lookbook
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    StylistMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = uiState.mode == mode,
                            onClick = { viewModel.selectMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = StylistMode.entries.size
                            ),
                            label = {
                                Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        )
                    }
                }
            }

            if (!uiState.hasApiKey && uiState.mode != StylistMode.SAVED) {
                item {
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
                            Text(
                                text = "Add your Gemini API key in Settings to unlock AI styling.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onNavigateToSettings) {
                                Text("Open")
                            }
                        }
                    }
                }
            }

            when (uiState.mode) {
                StylistMode.DAILY -> {
                    item {
                        WeatherBannerCard(
                            cityName = uiState.cityName,
                            weather = uiState.weather,
                            isLoading = uiState.isLoadingWeather,
                            error = uiState.weatherError,
                            onRefresh = viewModel::refreshWeather
                        )
                    }

                    // Anchor Pieces ("Style Around This")
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Anchor Pieces (optional)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row {
                                    if (uiState.anchorGarmentIds.isNotEmpty()) {
                                        TextButton(onClick = viewModel::clearAnchors) {
                                            Text("Clear")
                                        }
                                    }
                                    TextButton(onClick = { showAnchorPicker = true }) {
                                        Icon(Icons.Outlined.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Pick Piece")
                                    }
                                }
                            }
                            if (uiState.anchorGarmentIds.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    uiState.anchorGarmentIds.forEach { anchorId ->
                                        val g = uiState.allGarmentsById[anchorId]
                                        if (g != null) {
                                            InputChip(
                                                selected = true,
                                                onClick = { viewModel.toggleAnchorGarment(anchorId) },
                                                label = { Text(g.name) },
                                                trailingIcon = {
                                                    Icon(Icons.Outlined.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = uiState.occasion,
                                onValueChange = viewModel::onOccasionChanged,
                                label = { Text("Occasion or vibe (optional)") },
                                placeholder = { Text("e.g., office then coffee, casual weekend") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OccasionPresets.forEach { preset ->
                                    AssistChip(
                                        onClick = { viewModel.onOccasionChanged(preset) },
                                        label = { Text(preset) }
                                    )
                                }
                            }

                            Button(
                                onClick = viewModel::suggestOutfits,
                                enabled = !uiState.isGenerating,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                if (uiState.isGenerating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(uiState.statusMessage ?: "Styling outfits…")
                                } else {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Suggest Outfits")
                                }
                            }
                        }
                    }

                    uiState.errorMessage?.let { error ->
                        item { ErrorBanner(error) }
                    }

                    if (uiState.outfits.isEmpty() && !uiState.isGenerating) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.Checkroom, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                                    Text("Ready to style today's look", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Uses only CLEAN/WORN active items, live Open-Meteo weather, recent wear history, and your Style Memory.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = uiState.outfits,
                            key = { index, outfit -> "${index}_${outfit.outfitName}" }
                        ) { index, outfit ->
                            val key = "${index}_${outfit.outfitName}"
                            OutfitCard(
                                index = index + 1,
                                outfit = outfit,
                                isWorn = index in uiState.wornOutfitIndices,
                                isSaved = outfit.outfitName in uiState.savedOutfitNames,
                                feedbackValue = uiState.feedbackByOutfitKey[key],
                                onWearClick = { viewModel.wearOutfitToday(index, outfit) },
                                onSaveClick = { viewModel.saveSuggestedOutfit(outfit) },
                                onThumbsUp = { viewModel.submitFeedback(key, outfit, true) },
                                onThumbsDown = { dislikeTarget = key to outfit },
                                onShareClick = {
                                    val wSub = uiState.weather?.let {
                                        "${it.locationLabel} · ${String.format(Locale.US, "%.0f°C", it.temperatureC)} ${it.conditionLabel}"
                                    }
                                    viewModel.shareOutfitCard(
                                        context = context,
                                        title = outfit.outfitName,
                                        subtitle = wSub,
                                        garments = outfit.garments
                                    )
                                },
                                onOpenCanvas = {
                                    val autoPlacements = outfit.garments.mapIndexed { idx, g ->
                                        CanvasItemPlacement(
                                            garmentId = g.id,
                                            xFraction = (0.28f + (idx % 3) * 0.22f).coerceIn(0.18f, 0.82f),
                                            yFraction = (0.28f + (idx / 3) * 0.30f).coerceIn(0.20f, 0.78f),
                                            scale = 1f,
                                            zIndex = idx
                                        )
                                    }
                                    canvasSession = CanvasSession(
                                        title = outfit.outfitName,
                                        placements = autoPlacements
                                    )
                                }
                            )
                        }
                    }
                }

                StylistMode.PACKING -> {
                    item {
                        PackingListControls(
                            uiState = uiState,
                            onDestinationChange = viewModel::onTripDestinationChanged,
                            onSearchCities = viewModel::searchTripCities,
                            onSelectCity = viewModel::selectTripCity,
                            onAdjustDays = viewModel::adjustTripDays,
                            onVibeChange = viewModel::onTripVibeChanged,
                            onGenerate = viewModel::generatePackingList
                        )
                    }

                    uiState.errorMessage?.let { error ->
                        item { ErrorBanner(error) }
                    }

                    uiState.packingList?.let { packing ->
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.Luggage, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                        Text(
                                            text = "Capsule (${packing.packedGarments.size} items · ${uiState.checkedPackedIds.size} packed)",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Text(
                                        text = packing.summary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    packing.forecast?.days?.take(7)?.let { days ->
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            days.forEach { day ->
                                                Surface(
                                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                                        Text(day.dateIso.takeLast(5), style = MaterialTheme.typography.labelSmall)
                                                        Text(
                                                            "${day.minTempC.toInt()}°–${day.maxTempC.toInt()}°",
                                                            style = MaterialTheme.typography.labelMedium
                                                        )
                                                        Text(
                                                            "${day.precipitationProbabilityMax}% rain",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        items(packing.packedGarments, key = { "pack_${it.id}" }) { garment ->
                            val checked = garment.id in uiState.checkedPackedIds
                            val path = garment.displayImagePath()
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.togglePackedItem(garment.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { viewModel.togglePackedItem(garment.id) }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (path.isNotBlank() && File(path).exists()) {
                                            AsyncImage(
                                                model = File(path),
                                                contentDescription = garment.name,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Fit
                                            )
                                        } else {
                                            Icon(Icons.Outlined.Checkroom, contentDescription = null)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(garment.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${garment.primaryColor} · ${GarmentCategory.fromStringOrDefault(garment.category).displayName}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        itemsIndexed(packing.dayPlans, key = { idx, d -> "day_${idx}_${d.dayLabel}" }) { _, day ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("${day.dayLabel}: ${day.outfitName}", style = MaterialTheme.typography.titleSmall)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        day.garments.forEach { g -> OutfitGarmentThumb(g) }
                                    }
                                }
                            }
                        }

                        if (packing.packingTips.isNotEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("Packing Tips", style = MaterialTheme.typography.titleSmall)
                                        packing.packingTips.forEach { tip ->
                                            Text("• $tip", style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                StylistMode.SAVED -> {
                    item {
                        Button(
                            onClick = {
                                canvasSession = CanvasSession(
                                    title = "New Flat-Lay Look",
                                    placements = emptyList()
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("New Flat-Lay Look")
                        }
                    }

                    if (uiState.savedOutfits.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, modifier = Modifier.size(32.dp))
                                    Text("No saved looks yet", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Bookmark AI suggestions or build your own flat-lay outfit on the canvas.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(uiState.savedOutfits, key = { it.id }) { saved ->
                            val decodedPlacements = viewModel.decodeCanvasLayout(saved.canvasLayoutJson)
                            SavedOutfitCard(
                                saved = saved,
                                garmentsById = uiState.allGarmentsById,
                                placements = decodedPlacements,
                                onWearToday = { viewModel.wearSavedOutfitToday(saved) },
                                onShare = {
                                    val items = saved.itemIds.mapNotNull { uiState.allGarmentsById[it] }
                                    viewModel.shareOutfitCard(
                                        context = context,
                                        title = saved.name,
                                        subtitle = saved.occasion.ifBlank { "Lookbook Flat-Lay" },
                                        garments = items,
                                        placements = decodedPlacements
                                    )
                                },
                                onEditCanvas = {
                                    val placements = decodedPlacements.ifEmpty {
                                        saved.itemIds.mapIndexed { idx, id ->
                                            CanvasItemPlacement(
                                                garmentId = id,
                                                xFraction = (0.28f + (idx % 3) * 0.22f).coerceIn(0.18f, 0.82f),
                                                yFraction = (0.28f + (idx / 3) * 0.30f).coerceIn(0.20f, 0.78f),
                                                zIndex = idx
                                            )
                                        }
                                    }
                                    canvasSession = CanvasSession(
                                        existingId = saved.id,
                                        title = saved.name,
                                        placements = placements
                                    )
                                },
                                onDelete = { viewModel.deleteSavedOutfit(saved) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAnchorPicker) {
        ModalBottomSheet(onDismissRequest = { showAnchorPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Select up to 3 Anchor Pieces", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Gemini will include every pinned item in all 3 outfits.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.activeGarments.forEach { g ->
                        val selected = g.id in uiState.anchorGarmentIds
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.toggleAnchorGarment(g.id) },
                            label = { Text(g.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
                Button(
                    onClick = { showAnchorPicker = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Done")
                }
            }
        }
    }

    dislikeTarget?.let { (key, outfit) ->
        ModalBottomSheet(onDismissRequest = { dislikeTarget = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("What didn't work?", style = MaterialTheme.typography.titleLarge)
                Text(
                    "This saves locally to Style Memory so future suggestions improve.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DislikeReasons.forEach { reason ->
                        AssistChip(
                            onClick = {
                                viewModel.submitFeedback(key, outfit, isPositive = false, reason = reason)
                                dislikeTarget = null
                            },
                            label = { Text(reason) }
                        )
                    }
                }
            }
        }
    }

    canvasSession?.let { session ->
        LookbookCanvasDialog(
            initialTitle = session.title,
            initialPlacements = session.placements,
            availableGarments = uiState.activeGarments,
            onDismiss = { canvasSession = null },
            onShare = { title, placements ->
                val items = placements.mapNotNull { uiState.allGarmentsById[it.garmentId] }
                viewModel.shareOutfitCard(
                    context = context,
                    title = title,
                    subtitle = "Lookbook Flat-Lay",
                    garments = items,
                    placements = placements
                )
            },
            onSave = { title, placements ->
                viewModel.saveCanvasOutfit(
                    existingId = session.existingId,
                    name = title,
                    placements = placements
                )
                canvasSession = null
            }
        )
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun PackingListControls(
    uiState: StylistUiState,
    onDestinationChange: (String) -> Unit,
    onSearchCities: () -> Unit,
    onSelectCity: (com.aicloset.app.domain.model.GeocodingCity) -> Unit,
    onAdjustDays: (Int) -> Unit,
    onVibeChange: (String) -> Unit,
    onGenerate: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Trip Capsule Packer", style = MaterialTheme.typography.titleMedium)

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.tripDestination,
                    onValueChange = onDestinationChange,
                    label = { Text("Destination City") },
                    placeholder = { Text("e.g., Marrakesh, Lisbon, Tokyo") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onSearchCities, enabled = !uiState.isSearchingTripCities) {
                    if (uiState.isSearchingTripCities) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Search, contentDescription = "Search city")
                    }
                }
            }

            if (uiState.tripCityResults.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    uiState.tripCityResults.forEach { city ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCity(city) }
                        ) {
                            Text(
                                text = city.displayLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Duration", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onAdjustDays(-1) }) {
                        Icon(Icons.Outlined.Remove, contentDescription = "Decrease days")
                    }
                    Text("${uiState.tripDays} day${if (uiState.tripDays == 1) "" else "s"}", style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = { onAdjustDays(1) }) {
                        Icon(Icons.Outlined.Add, contentDescription = "Increase days")
                    }
                }
            }

            OutlinedTextField(
                value = uiState.tripVibe,
                onValueChange = onVibeChange,
                label = { Text("Trip vibe / plans (optional)") },
                placeholder = { Text("e.g., Sightseeing + 1 nice dinner") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = onGenerate,
                enabled = !uiState.isGeneratingPacking,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (uiState.isGeneratingPacking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Building capsule…")
                } else {
                    Icon(Icons.Outlined.Luggage, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Generate Packing List")
                }
            }
        }
    }
}

@Composable
private fun WeatherBannerCard(
    cityName: String,
    weather: WeatherSnapshot?,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if ((weather?.precipitationProbability ?: 0) >= 40) {
                    Icons.Outlined.WaterDrop
                } else {
                    Icons.Outlined.WbSunny
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = weather?.locationLabel ?: cityName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                when {
                    weather != null -> {
                        val tempStr = String.format(Locale.US, "%.1f°C", weather.temperatureC)
                        val feelsStr = String.format(Locale.US, "%.1f°C", weather.apparentTemperatureC)
                        Text(
                            text = "$tempStr · ${weather.conditionLabel}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Feels $feelsStr · Rain ${weather.precipitationProbability}% · Wind ${String.format(Locale.US, "%.0f", weather.windSpeedKmh)} km/h",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    isLoading -> {
                        Text("Loading Open-Meteo weather…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    error != null -> {
                        Text("Weather offline — tap refresh to retry", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
            IconButton(onClick = onRefresh, enabled = !isLoading) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh weather", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

@Composable
private fun OutfitCard(
    index: Int,
    outfit: OutfitSuggestion,
    isWorn: Boolean,
    isSaved: Boolean,
    feedbackValue: Boolean?,
    onWearClick: () -> Unit,
    onSaveClick: () -> Unit,
    onThumbsUp: () -> Unit,
    onThumbsDown: () -> Unit,
    onShareClick: () -> Unit,
    onOpenCanvas: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$index. ${outfit.outfitName}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onShareClick) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share outfit image")
                }
                IconButton(onClick = onOpenCanvas) {
                    Icon(Icons.Outlined.Brush, contentDescription = "Open on Lookbook canvas")
                }
                IconButton(onClick = onSaveClick) {
                    Icon(
                        imageVector = if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Bookmark outfit",
                        tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                outfit.garments.forEach { garment -> OutfitGarmentThumb(garment = garment) }
            }

            Text(
                text = outfit.reasoning,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onThumbsUp) {
                        Icon(
                            imageVector = Icons.Outlined.ThumbUp,
                            contentDescription = "Like outfit",
                            tint = if (feedbackValue == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onThumbsDown) {
                        Icon(
                            imageVector = Icons.Outlined.ThumbDown,
                            contentDescription = "Dislike outfit",
                            tint = if (feedbackValue == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = onWearClick,
                    enabled = !isWorn,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = if (isWorn) Icons.Outlined.CheckCircle else Icons.Outlined.Checkroom,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isWorn) "Logged Today" else "Wear This Outfit Today")
                }
            }
        }
    }
}

@Composable
private fun SavedOutfitCard(
    saved: SavedOutfitEntity,
    garmentsById: Map<Long, GarmentEntity>,
    placements: List<CanvasItemPlacement>,
    onWearToday: () -> Unit,
    onShare: () -> Unit,
    onEditCanvas: () -> Unit,
    onDelete: () -> Unit
) {
    val items = saved.itemIds.mapNotNull { garmentsById[it] }
    val darkTheme = LocalDarkTheme.current
    val density = LocalDensity.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(saved.name, style = MaterialTheme.typography.titleMedium)
                    if (saved.occasion.isNotBlank()) {
                        Text(saved.occasion, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share outfit image")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete saved look", tint = MaterialTheme.colorScheme.error)
                }
            }

            if (placements.isNotEmpty()) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (darkTheme) StudioCardDark else StudioCardLight)
                        .clickable(onClick = onEditCanvas)
                ) {
                    val boardW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val boardH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val baseSizeDp = 64.dp
                    val baseSizePx = with(density) { baseSizeDp.toPx() }

                    placements.sortedBy { it.zIndex }.forEach { placement ->
                        val garment = garmentsById[placement.garmentId] ?: return@forEach
                        val imgPath = garment.displayImagePath()
                        Box(
                            modifier = Modifier
                                .zIndex(placement.zIndex.toFloat())
                                .offset {
                                    IntOffset(
                                        x = (placement.xFraction * boardW - baseSizePx / 2f).roundToInt(),
                                        y = (placement.yFraction * boardH - baseSizePx / 2f).roundToInt()
                                    )
                                }
                                .size(baseSizeDp)
                                .graphicsLayer(
                                    scaleX = placement.scale,
                                    scaleY = placement.scale,
                                    rotationZ = placement.rotationDeg
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (imgPath.isNotBlank() && File(imgPath).exists()) {
                                AsyncImage(
                                    model = File(imgPath),
                                    contentDescription = garment.name,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Icon(Icons.Outlined.Checkroom, contentDescription = null)
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items.forEach { OutfitGarmentThumb(it) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onEditCanvas, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Canvas")
                }
                Button(onClick = onWearToday, modifier = Modifier.weight(1f)) {
                    Text("Wear Today")
                }
            }
        }
    }
}

@Composable
internal fun OutfitGarmentThumb(garment: GarmentEntity) {
    val path = garment.displayImagePath()
    Column(
        modifier = Modifier.width(94.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        StudioGarmentStage(
            imagePath = path,
            contentDescription = garment.name,
            shape = RoundedCornerShape(14.dp),
            contentPadding = 6.dp,
            modifier = Modifier.size(94.dp)
        ) {
            Icon(Icons.Outlined.Checkroom, contentDescription = null)
        }
        Text(
            text = garment.name,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = GarmentCategory.fromStringOrDefault(garment.category).displayName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
