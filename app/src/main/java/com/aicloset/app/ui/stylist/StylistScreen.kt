package com.aicloset.app.ui.stylist

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.aicloset.app.ui.theme.EditorialEyebrowRow
import com.aicloset.app.ui.theme.EditorialHairlineCard
import com.aicloset.app.ui.theme.EditorialHeaderBar
import com.aicloset.app.ui.theme.EditorialIconCircleButton
import com.aicloset.app.ui.theme.EditorialUnderlineTabs
import com.aicloset.app.ui.theme.LocalDarkTheme
import com.aicloset.app.ui.theme.StudioCardDark
import com.aicloset.app.ui.theme.StudioCardLight
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private val OccasionPresets = listOf(
    "Casual",
    "Office then coffee",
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
            EditorialHeaderBar(
                title = "Stylist",
                trailing = {
                    WeatherHeaderPill(
                        cityName = uiState.cityName,
                        weather = uiState.weather,
                        isLoading = uiState.isLoadingWeather,
                        error = uiState.weatherError,
                        onRefresh = viewModel::refreshWeather
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            EditorialUnderlineTabs(
                tabs = StylistMode.entries.map { it.label },
                selectedIndex = StylistMode.entries.indexOf(uiState.mode),
                onSelect = { idx -> viewModel.selectMode(StylistMode.entries[idx]) }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 16.dp,
                    bottom = 116.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!uiState.hasApiKey && uiState.mode != StylistMode.SAVED) {
                    item {
                        EditorialHairlineCard(
                            onClick = onNavigateToSettings,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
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
                                Text(
                                    text = "Add your Gemini API key in Settings to unlock AI styling.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Open",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                when (uiState.mode) {
                    StylistMode.DAILY -> {
                        // Occasion pill input + Anchor pin trigger + Quick vibe pills + CTA
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(start = 16.dp, end = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (uiState.occasion.isEmpty()) {
                                                Text(
                                                    text = "Occasion or vibe...",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                            BasicTextField(
                                                value = uiState.occasion,
                                                onValueChange = viewModel::onOccasionChanged,
                                                singleLine = true,
                                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                    color = MaterialTheme.colorScheme.onBackground
                                                ),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (uiState.occasion.isNotEmpty()) {
                                            IconButton(
                                                onClick = { viewModel.onOccasionChanged("") },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Close,
                                                    contentDescription = "Clear occasion",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (uiState.anchorGarmentIds.isNotEmpty()) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        Color.Transparent
                                                    }
                                                )
                                                .clickable { showAnchorPicker = true },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PushPin,
                                                contentDescription = "Pin anchor piece",
                                                tint = if (uiState.anchorGarmentIds.isNotEmpty()) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                // Pinned anchor pills
                                if (uiState.anchorGarmentIds.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        uiState.anchorGarmentIds.forEach { anchorId ->
                                            val g = uiState.allGarmentsById[anchorId]
                                            if (g != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .clickable { viewModel.toggleAnchorGarment(anchorId) }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Outlined.PushPin,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(
                                                            text = g.name,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Icon(
                                                            Icons.Outlined.Close,
                                                            contentDescription = "Remove",
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Quick vibe full-pill chips
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OccasionPresets.forEach { preset ->
                                        val selected = uiState.occasion.equals(preset, ignoreCase = true)
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerLowest
                                            },
                                            border = if (selected) {
                                                null
                                            } else {
                                                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            },
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable {
                                                    viewModel.onOccasionChanged(if (selected) "" else preset)
                                                }
                                        ) {
                                            Text(
                                                text = preset,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onBackground
                                                },
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = viewModel::suggestOutfits,
                                    enabled = !uiState.isGenerating,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                ) {
                                    if (uiState.isGenerating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(17.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(uiState.statusMessage ?: "Styling outfits…")
                                    } else {
                                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Suggest Outfits",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                            }
                        }

                        uiState.errorMessage?.let { error ->
                            item { ErrorBanner(error) }
                        }

                        if (uiState.outfits.isEmpty() && !uiState.isGenerating) {
                            item {
                                EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 30.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Outlined.Checkroom,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                        Text(
                                            text = "Curate today's look",
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = "Draws from ${uiState.wearableCount} clean/worn pieces, live Open-Meteo weather, recent wear history, and your Style Memory.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            item {
                                EditorialEyebrowRow(
                                    leftText = "Today's Looks",
                                    rightText = "${uiState.outfits.size} curated · ${uiState.wearableCount} wearable"
                                )
                            }
                            itemsIndexed(
                                items = uiState.outfits,
                                key = { index, outfit -> "${index}_${outfit.outfitName}" }
                            ) { index, outfit ->
                                val key = "${index}_${outfit.outfitName}"
                                OutfitCard(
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
                                EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Outlined.Luggage,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = "Capsule (${packing.packedGarments.size} pieces · ${uiState.checkedPackedIds.size} packed)",
                                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                        }
                                        Text(
                                            text = packing.summary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        packing.forecast?.days?.take(7)?.let { days ->
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                days.forEach { day ->
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                                        shape = RoundedCornerShape(12.dp)
                                                    ) {
                                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                                            Text(
                                                                day.dateIso.takeLast(5),
                                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Text(
                                                                "${day.minTempC.toInt()}°–${day.maxTempC.toInt()}°",
                                                                style = MaterialTheme.typography.labelLarge.copy(
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    fontFeatureSettings = "tnum"
                                                                )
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
                                EditorialHairlineCard(
                                    onClick = { viewModel.togglePackedItem(garment.id) },
                                    modifier = Modifier.fillMaxWidth()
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
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (path.isNotBlank() && File(path).exists()) {
                                                AsyncImage(
                                                    model = File(path),
                                                    contentDescription = garment.name,
                                                    modifier = Modifier.fillMaxSize().padding(4.dp),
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
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            itemsIndexed(packing.dayPlans, key = { idx, d -> "day_${idx}_${d.dayLabel}" }) { _, day ->
                                EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            "${day.dayLabel}: ${day.outfitName}",
                                            style = MaterialTheme.typography.headlineSmall
                                        )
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
                                    EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            EditorialEyebrowRow("Packing Notes")
                                            packing.packingTips.forEach { tip ->
                                                Text(
                                                    "• $tip",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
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
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("New Flat-Lay Look")
                            }
                        }

                        if (uiState.savedOutfits.isEmpty()) {
                            item {
                                EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.BookmarkBorder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(30.dp)
                                        )
                                        Text("No saved looks yet", style = MaterialTheme.typography.headlineSmall)
                                        Text(
                                            text = "Bookmark AI suggestions or compose your own flat-lay on the studio canvas.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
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
    }

    if (showAnchorPicker) {
        ModalBottomSheet(
            onDismissRequest = { showAnchorPicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Anchor Pieces (max 3)", style = MaterialTheme.typography.headlineSmall)
                    if (uiState.anchorGarmentIds.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearAnchors) {
                            Text("Clear", color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
                Text(
                    "Gemini will include every pinned item in all 3 outfits.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.activeGarments.forEach { g ->
                        val selected = g.id in uiState.anchorGarmentIds
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.toggleAnchorGarment(g.id) },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            label = { Text(g.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
                Button(
                    onClick = { showAnchorPicker = false },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Done")
                }
            }
        }
    }

    dislikeTarget?.let { (key, outfit) ->
        ModalBottomSheet(
            onDismissRequest = { dislikeTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("What didn't work?", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Saves locally to Style Memory so future suggestions adapt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DislikeReasons.forEach { reason ->
                        AssistChip(
                            onClick = {
                                viewModel.submitFeedback(key, outfit, isPositive = false, reason = reason)
                                dislikeTarget = null
                            },
                            shape = RoundedCornerShape(999.dp),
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
private fun WeatherHeaderPill(
    cityName: String,
    weather: WeatherSnapshot?,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit
) {
    val label = when {
        weather != null -> {
            val shortCity = weather.locationLabel.substringBefore(",").take(12)
            "$shortCity · ${String.format(Locale.US, "%.0f°", weather.temperatureC)}"
        }
        isLoading -> "Loading…"
        error != null -> "Offline"
        else -> cityName.take(12)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = !isLoading, onClick = onRefresh)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp)
            } else {
                Icon(
                    imageVector = if ((weather?.precipitationProbability ?: 0) >= 40) {
                        Icons.Outlined.WaterDrop
                    } else {
                        Icons.Outlined.WbSunny
                    },
                    contentDescription = "Refresh weather",
                    tint = if ((weather?.precipitationProbability ?: 0) >= 40) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    EditorialHairlineCard(
        containerColor = MaterialTheme.colorScheme.errorContainer,
        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.25f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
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
    EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Trip Capsule Packer", style = MaterialTheme.typography.headlineSmall)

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
                EditorialIconCircleButton(
                    icon = Icons.Outlined.Search,
                    contentDescription = "Search city",
                    onClick = onSearchCities
                )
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
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Duration", style = MaterialTheme.typography.labelLarge)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EditorialIconCircleButton(
                        icon = Icons.Outlined.Remove,
                        contentDescription = "Decrease days",
                        size = 34.dp,
                        onClick = { onAdjustDays(-1) }
                    )
                    Text(
                        "${uiState.tripDays} day${if (uiState.tripDays == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum")
                    )
                    EditorialIconCircleButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = "Increase days",
                        size = 34.dp,
                        onClick = { onAdjustDays(1) }
                    )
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
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (uiState.isGeneratingPacking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(17.dp),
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
private fun OutfitCard(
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
    EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 2×2 Studio Collage Grid (extends to extra row cleanly if >4 garments)
            val rows = outfit.garments.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { garment ->
                            StudioGarmentStage(
                                imagePath = garment.displayImagePath(),
                                contentDescription = garment.name,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = 10.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.05f)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Checkroom,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Text(
                                        garment.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Editorial outfit name + piece count
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = outfit.outfitName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text(
                        text = "${outfit.garments.size} pieces",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = outfit.reasoning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Footer: Primary Wear Today pill + circular hairline action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onWearClick,
                    enabled = !isWorn,
                    shape = RoundedCornerShape(999.dp),
                    colors = if (isWorn) {
                        ButtonDefaults.buttonColors(
                            disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Icon(
                        imageVector = if (isWorn) Icons.Outlined.CheckCircle else Icons.Outlined.Checkroom,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isWorn) "Worn Today" else "Wear Today",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }

                EditorialIconCircleButton(
                    icon = if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                    contentDescription = "Bookmark outfit",
                    active = isSaved,
                    size = 38.dp,
                    onClick = onSaveClick
                )
                EditorialIconCircleButton(
                    icon = Icons.Outlined.Share,
                    contentDescription = "Share outfit PNG",
                    size = 38.dp,
                    onClick = onShareClick
                )
                EditorialIconCircleButton(
                    icon = Icons.Outlined.Brush,
                    contentDescription = "Edit on Lookbook canvas",
                    size = 38.dp,
                    onClick = onOpenCanvas
                )
            }

            // Subtle feedback row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Style Memory feedback",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorialIconCircleButton(
                        icon = Icons.Outlined.ThumbUp,
                        contentDescription = "Like outfit",
                        active = feedbackValue == true,
                        size = 32.dp,
                        onClick = onThumbsUp
                    )
                    EditorialIconCircleButton(
                        icon = Icons.Outlined.ThumbDown,
                        contentDescription = "Dislike outfit",
                        active = feedbackValue == false,
                        tint = if (feedbackValue == false) MaterialTheme.colorScheme.error else null,
                        size = 32.dp,
                        onClick = onThumbsDown
                    )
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

    EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(saved.name, style = MaterialTheme.typography.headlineSmall)
                    if (saved.occasion.isNotBlank()) {
                        Text(
                            saved.occasion,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EditorialIconCircleButton(
                        icon = Icons.Outlined.Share,
                        contentDescription = "Share outfit image",
                        size = 34.dp,
                        onClick = onShare
                    )
                    EditorialIconCircleButton(
                        icon = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete saved look",
                        tint = MaterialTheme.colorScheme.error,
                        size = 34.dp,
                        onClick = onDelete
                    )
                }
            }

            if (placements.isNotEmpty()) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(14.dp))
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

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onEditCanvas,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Icon(Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Canvas")
                }
                Button(
                    onClick = onWearToday,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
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
        modifier = Modifier.width(88.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        StudioGarmentStage(
            imagePath = path,
            contentDescription = garment.name,
            shape = RoundedCornerShape(12.dp),
            contentPadding = 6.dp,
            modifier = Modifier.size(88.dp)
        ) {
            Icon(Icons.Outlined.Checkroom, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = garment.name,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = GarmentCategory.fromStringOrDefault(garment.category).displayName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
