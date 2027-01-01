package com.aicloset.app.ui.insights

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.SavedOutfitEntity
import com.aicloset.app.data.local.WearLogEntity
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.WardrobeAnalysisResolved
import com.aicloset.app.domain.model.WardrobeGapItemResolved
import com.aicloset.app.domain.usecase.ClosetAnalytics
import com.aicloset.app.ui.stylist.OutfitGarmentThumb
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val GapFocusPresets = listOf(
    "Balanced everyday capsule",
    "Smart casual & work",
    "Cold & rainy layering",
    "Minimalist neutrals"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel,
    onNavigateToSettings: () -> Unit,
    onStyleAroundGarment: (Long) -> Unit,
    onAddDirectlyToCloset: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var candidateUri by remember { mutableStateOf<Uri?>(null) }

    val pickCandidateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.clearPurchaseState()
            candidateUri = uri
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
                        Text("Insights", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "Gap Analyzer, stats & wear calendar",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    InsightsMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = uiState.mode == mode,
                            onClick = { viewModel.selectMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, InsightsMode.entries.size),
                            label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            when (uiState.mode) {
                InsightsMode.GAP_ANALYZER -> {
                    if (!uiState.hasApiKey) {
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
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Outlined.Key, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Text(
                                        "Add your Gemini API key in Settings to run Gap Analyzer.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = onNavigateToSettings) { Text("Settings") }
                                }
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GapFocusPresets.forEach { preset ->
                                    AssistChip(
                                        onClick = { viewModel.onFocusChanged(preset) },
                                        label = {
                                            Text(
                                                if (uiState.focus == preset) "✓ $preset" else preset
                                            )
                                        }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = viewModel::analyzeWardrobeGaps,
                                    enabled = !uiState.isAnalyzing,
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .height(50.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    if (uiState.isAnalyzing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(uiState.analysisStatus ?: "Analyzing…", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    } else {
                                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Analyze Wardrobe")
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        pickCandidateLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Icon(Icons.Outlined.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Buy Check?", maxLines = 1)
                                }
                            }
                        }
                    }

                    uiState.errorMessage?.let { err ->
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(err, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(14.dp))
                            }
                        }
                    }

                    val analysis = uiState.wardrobeAnalysis
                    if (analysis == null) {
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
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                                    Text("Discover what your closet lacks", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Gemini audits your active wardrobe against your local climate and style goals to suggest the highest-impact pieces to buy next.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            WardrobeScoreCard(analysis = analysis)
                        }

                        if (analysis.missingEssentials.isNotEmpty()) {
                            item {
                                Text(
                                    text = "What to Get Next (${analysis.missingEssentials.size})",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            items(analysis.missingEssentials, key = { "${it.title}_${it.priority}" }) { gap ->
                                GapItemCard(
                                    gap = gap,
                                    isAddedToWishlist = gap.title in uiState.addedWishlistTitles,
                                    onAddToWishlist = { viewModel.addGapToWishlist(gap) }
                                )
                            }
                        }

                        if (analysis.overrepresentedAreas.isNotEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("Skip Buying More Of", style = MaterialTheme.typography.titleSmall)
                                        analysis.overrepresentedAreas.forEach { area ->
                                            Text("• $area", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        if (analysis.seasonalNotes.isNotBlank()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text("Seasonal Coverage", style = MaterialTheme.typography.titleSmall)
                                        Text(analysis.seasonalNotes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                InsightsMode.STATS -> {
                    item {
                        StatsSection(
                            analytics = uiState.analytics,
                            currencySymbol = uiState.currencySymbol,
                            onStyleAroundGarment = onStyleAroundGarment
                        )
                    }
                }

                InsightsMode.CALENDAR -> {
                    item {
                        WearCalendarSection(
                            selectedMonth = uiState.selectedMonth,
                            selectedDate = uiState.selectedDate,
                            wearLogs = uiState.wearLogs,
                            garmentsById = uiState.allGarmentsById,
                            activeGarments = uiState.activeGarments,
                            savedOutfits = uiState.savedOutfits,
                            onChangeMonth = viewModel::changeMonth,
                            onSelectDate = viewModel::selectDate,
                            onLogOrPlan = viewModel::logOrPlanOutfit,
                            onMarkPlannedWorn = viewModel::markPlannedWorn,
                            onDeleteLog = viewModel::deleteWearLog
                        )
                    }
                }
            }
        }
    }

    candidateUri?.let { uri ->
        PurchaseCheckSheet(
            imageUri = uri,
            isEvaluating = uiState.isEvaluatingPurchase,
            result = uiState.purchaseResult,
            errorMessage = uiState.purchaseError,
            isSaving = uiState.isSavingPurchaseItem,
            onDismiss = {
                candidateUri = null
                viewModel.clearPurchaseState()
            },
            onEvaluate = { viewModel.evaluatePurchaseUri(uri) },
            onAddDirectly = {
                val chosen = uri
                candidateUri = null
                viewModel.clearPurchaseState()
                onAddDirectlyToCloset(chosen)
            },
            onSaveToSection = { section ->
                viewModel.saveEvaluatedItem(uri, section) {
                    candidateUri = null
                }
            }
        )
    }
}

@Composable
private fun WardrobeScoreCard(analysis: WardrobeAnalysisResolved) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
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
                Column {
                    Text(
                        "Versatility Score",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "${analysis.wardrobeScore} / 100",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(32.dp)
                )
            }
            LinearProgressIndicator(
                progress = { (analysis.wardrobeScore / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
            Text(
                analysis.styleSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            if (analysis.strengths.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Strengths", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    analysis.strengths.forEach { s ->
                        Text("✓ $s", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun GapItemCard(
    gap: WardrobeGapItemResolved,
    isAddedToWishlist: Boolean,
    onAddToWishlist: () -> Unit
) {
    val (prioBg, prioFg) = when (gap.priority) {
        "HIGH" -> Color(0xFFFCE2DC) to Color(0xFF8A2B18)
        "LOW" -> Color(0xFFDCEEE0) to Color(0xFF1F572D)
        else -> Color(0xFFFBEFD4) to Color(0xFF7A5207)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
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
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(prioBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("${gap.priority} PRIORITY", style = MaterialTheme.typography.labelSmall, color = prioFg)
                }
                Text(
                    "${GarmentCategory.fromStringOrDefault(gap.category).displayName} · ${gap.colorSuggestion}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(gap.title, style = MaterialTheme.typography.titleMedium)
            Text(gap.whyNeeded, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (gap.pairsWellWith.isNotEmpty()) {
                Text("Pairs with your:", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    gap.pairsWellWith.forEach { OutfitGarmentThumb(it) }
                }
            }

            FilledTonalButton(
                onClick = onAddToWishlist,
                enabled = !isAddedToWishlist,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    if (isAddedToWishlist) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isAddedToWishlist) "Added to Wishlist" else "Add to Wishlist")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsSection(
    analytics: ClosetAnalytics,
    currencySymbol: String,
    onStyleAroundGarment: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Summary tiles
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Active", analytics.activeCount.toString(), Modifier.weight(1f))
            StatTile("Boxed", analytics.seasonalCount.toString(), Modifier.weight(1f))
            StatTile("Wishlist", analytics.wishlistCount.toString(), Modifier.weight(1f))
        }

        if (analytics.pricedItemsCount > 0) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Value & Cost-Per-Wear", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Total value (${analytics.pricedItemsCount} priced): ${String.format(Locale.US, "%.0f", analytics.totalWardrobeValue)} $currencySymbol",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    analytics.averageCostPerWear?.let { avg ->
                        Text(
                            "Average cost/wear: ${String.format(Locale.US, "%.2f", avg)} $currencySymbol",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Category breakdown bars
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val maxCat = (analytics.categoryCounts.values.maxOrNull() ?: 1).coerceAtLeast(1)
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("By Category", style = MaterialTheme.typography.titleSmall)
                GarmentCategory.entries.forEach { cat ->
                    val count = analytics.categoryCounts[cat] ?: 0
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(cat.displayName, style = MaterialTheme.typography.bodyMedium)
                            Text(count.toString(), style = MaterialTheme.typography.labelMedium)
                        }
                        LinearProgressIndicator(
                            progress = { count.toFloat() / maxCat.toFloat() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Season breakdown
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Seasonal Readiness", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GarmentSeason.entries.forEach { season ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "${season.displayName}: ${analytics.seasonCounts[season] ?: 0}",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        if (analytics.topColors.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Top Colors", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        analytics.topColors.forEach { (color, count) ->
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    "$color ($count)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (analytics.mostWornItems.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Most Worn Staples", style = MaterialTheme.typography.titleSmall)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        analytics.mostWornItems.forEach { OutfitGarmentThumb(it) }
                    }
                }
            }
        }

        if (analytics.rediscoveryItems.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Needs Rotation (Unworn / 14+ Days)", style = MaterialTheme.typography.titleSmall)
                    analytics.rediscoveryItems.take(5).forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onStyleAroundGarment(item.id) }) {
                                Text("Style It")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WearCalendarSection(
    selectedMonth: YearMonth,
    selectedDate: LocalDate,
    wearLogs: List<WearLogEntity>,
    garmentsById: Map<Long, GarmentEntity>,
    activeGarments: List<GarmentEntity>,
    savedOutfits: List<SavedOutfitEntity>,
    onChangeMonth: (Long) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onLogOrPlan: (date: LocalDate, outfitName: String, itemIds: List<Long>, isPlanned: Boolean) -> Unit,
    onMarkPlannedWorn: (WearLogEntity) -> Unit,
    onDeleteLog: (WearLogEntity) -> Unit
) {
    val logsByDay = remember(wearLogs) { wearLogs.groupBy { it.dateEpochDay } }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }
    var showLogSheet by remember { mutableStateOf(false) }
    var logToDelete by remember { mutableStateOf<WearLogEntity?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onChangeMonth(-1) }) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    Text(selectedMonth.format(monthFormatter), style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { onChangeMonth(1) }) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }

                // Weekday headers
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                        Text(
                            text = d,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                val firstOfMonth = selectedMonth.atDay(1)
                val leadingEmpty = firstOfMonth.dayOfWeek.value - 1
                val daysInMonth = selectedMonth.lengthOfMonth()
                val totalCells = ((leadingEmpty + daysInMonth + 6) / 7) * 7

                for (rowStart in 0 until totalCells step 7) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (col in 0..6) {
                            val cellIndex = rowStart + col
                            val dayNum = cellIndex - leadingEmpty + 1
                            if (dayNum in 1..daysInMonth) {
                                val date = selectedMonth.atDay(dayNum)
                                val dayEntries = logsByDay[date.toEpochDay()].orEmpty()
                                val hasWorn = dayEntries.any { !it.isPlanned }
                                val hasPlanned = dayEntries.any { it.isPlanned }
                                val isSelected = date == selectedDate
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                                        )
                                        .clickable { onSelectDate(date) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (hasWorn || hasPlanned) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                if (hasWorn) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(5.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary
                                                            )
                                                    )
                                                }
                                                if (hasPlanned) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(5.dp)
                                                            .clip(CircleShape)
                                                            .border(
                                                                width = 1.dp,
                                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                                                shape = CircleShape
                                                            )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Outfits on $selectedDate", style = MaterialTheme.typography.titleMedium)
            FilledTonalButton(
                onClick = { showLogSheet = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (selectedDate.isAfter(LocalDate.now())) "Plan Outfit" else "Log / Plan")
            }
        }

        val dayLogs = logsByDay[selectedDate.toEpochDay()].orEmpty()
        if (dayLogs.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No outfit logged or planned on this date.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            dayLogs.forEach { log ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(log.outfitName, style = MaterialTheme.typography.titleSmall)
                                    if (log.isPlanned) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text(
                                                "Planned",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                log.weatherSummary?.let {
                                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { logToDelete = log }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete entry",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        val items = log.itemIds.mapNotNull { garmentsById[it] }
                        if (items.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items.forEach { OutfitGarmentThumb(it) }
                            }
                        }
                        if (log.isPlanned) {
                            Button(
                                onClick = { onMarkPlannedWorn(log) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mark Worn")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogSheet) {
        val defaultPlanned = selectedDate.isAfter(LocalDate.now())
        var isPlanned by remember(selectedDate) { mutableStateOf(defaultPlanned) }
        var outfitName by remember(selectedDate) { mutableStateOf("") }
        var pickedIds by remember(selectedDate) { mutableStateOf<Set<Long>>(emptySet()) }

        ModalBottomSheet(onDismissRequest = { showLogSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Outfit for $selectedDate", style = MaterialTheme.typography.titleLarge)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isPlanned,
                        onClick = { isPlanned = false },
                        label = { Text("Worn") }
                    )
                    FilterChip(
                        selected = isPlanned,
                        onClick = { isPlanned = true },
                        label = { Text("Plan Ahead") }
                    )
                }

                if (savedOutfits.isNotEmpty()) {
                    Text("Quick-Pick Saved Look", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        savedOutfits.forEach { saved ->
                            AssistChip(
                                onClick = {
                                    outfitName = saved.name
                                    pickedIds = saved.itemIds.toSet()
                                },
                                label = { Text(saved.name, maxLines = 1) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = outfitName,
                    onValueChange = { outfitName = it },
                    label = { Text("Outfit Name") },
                    placeholder = { Text("e.g., Friday Smart Casual") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Pick Active Garments (${pickedIds.size} selected)", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activeGarments.take(24).forEach { garment ->
                        val selected = garment.id in pickedIds
                        FilterChip(
                            selected = selected,
                            onClick = {
                                pickedIds = if (selected) pickedIds - garment.id else pickedIds + garment.id
                            },
                            label = { Text(garment.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                Button(
                    onClick = {
                        onLogOrPlan(
                            selectedDate,
                            outfitName.ifBlank { if (isPlanned) "Planned Look" else "Logged Outfit" },
                            pickedIds.toList(),
                            isPlanned
                        )
                        showLogSheet = false
                    },
                    enabled = pickedIds.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isPlanned) "Save Planned Outfit" else "Log Worn Outfit")
                }
            }
        }
    }

    logToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { logToDelete = null },
            title = { Text("Remove calendar entry?") },
            text = { Text("Delete \"${target.outfitName}\" from $selectedDate?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        logToDelete = null
                        onDeleteLog(target)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { logToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
