package com.aicloset.app.ui.insights

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.aicloset.app.ui.theme.EditorialEyebrowRow
import com.aicloset.app.ui.theme.EditorialHairlineCard
import com.aicloset.app.ui.theme.EditorialHeaderBar
import com.aicloset.app.ui.theme.EditorialIconCircleButton
import com.aicloset.app.ui.theme.EditorialUnderlineTabs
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

private val OrderedInsightsTabs = listOf(
    InsightsMode.STATS,
    InsightsMode.CALENDAR,
    InsightsMode.GAP_ANALYZER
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
    val headerMonthFmt = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()) }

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
                title = "Insights",
                trailing = {
                    Text(
                        text = uiState.selectedMonth.format(headerMonthFmt),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                tabs = OrderedInsightsTabs.map { it.label },
                selectedIndex = OrderedInsightsTabs.indexOf(uiState.mode).coerceAtLeast(0),
                onSelect = { idx -> viewModel.selectMode(OrderedInsightsTabs[idx]) }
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
                when (uiState.mode) {
                    InsightsMode.STATS -> {
                        item {
                            TypographicStatStrip(
                                analytics = uiState.analytics,
                                currencySymbol = uiState.currencySymbol
                            )
                        }

                        item {
                            val analysis = uiState.wardrobeAnalysis
                            if (analysis != null) {
                                WardrobeScoreCard(analysis = analysis)
                            } else {
                                EditorialHairlineCard(
                                    onClick = { viewModel.selectMode(InsightsMode.GAP_ANALYZER) },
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
                                            Text("Wardrobe Score", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "— / 100",
                                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { 0f },
                                            color = MaterialTheme.colorScheme.secondary,
                                            trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Run an AI audit to score versatility and spot gaps.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f).padding(end = 10.dp)
                                            )
                                            OutlinedButton(
                                                onClick = { viewModel.selectMode(InsightsMode.GAP_ANALYZER) },
                                                shape = RoundedCornerShape(999.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text("Audit", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        uiState.wardrobeAnalysis?.missingEssentials?.take(3)?.takeIf { it.isNotEmpty() }?.let { previewGaps ->
                            item {
                                EditorialEyebrowRow(
                                    leftText = "Missing Essentials",
                                    rightText = "${uiState.wardrobeAnalysis?.missingEssentials?.size ?: 0} found"
                                )
                            }
                            items(previewGaps, key = { "preview_${it.title}_${it.priority}" }) { gap ->
                                CompactGapRowCard(
                                    gap = gap,
                                    isAddedToWishlist = gap.title in uiState.addedWishlistTitles,
                                    onAddToWishlist = { viewModel.addGapToWishlist(gap) }
                                )
                            }
                        }

                        item {
                            StatsDetailCards(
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

                    InsightsMode.GAP_ANALYZER -> {
                        if (!uiState.hasApiKey) {
                            item {
                                EditorialHairlineCard(
                                    onClick = onNavigateToSettings,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Key,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            "Add your Gemini API key in Settings to run Wardrobe Gaps.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "Settings",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GapFocusPresets.forEach { preset ->
                                        val selected = uiState.focus == preset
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
                                                .clickable { viewModel.onFocusChanged(preset) }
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

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = viewModel::analyzeWardrobeGaps,
                                        enabled = !uiState.isAnalyzing,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .height(48.dp)
                                    ) {
                                        if (uiState.isAnalyzing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                uiState.analysisStatus ?: "Analyzing…",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else {
                                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Analyze Wardrobe", maxLines = 1)
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            pickCandidateLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .weight(0.95f)
                                            .height(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Buy Check?", maxLines = 1)
                                    }
                                }
                            }
                        }

                        uiState.errorMessage?.let { err ->
                            item {
                                EditorialHairlineCard(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.25f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }

                        val analysis = uiState.wardrobeAnalysis
                        if (analysis == null) {
                            item {
                                EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(30.dp)
                                        )
                                        Text(
                                            "Discover what your closet lacks",
                                            style = MaterialTheme.typography.headlineSmall,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            "Gemini audits your active wardrobe against your local climate and style goals to suggest high-impact pieces to buy next.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            item { WardrobeScoreCard(analysis = analysis) }

                            if (analysis.missingEssentials.isNotEmpty()) {
                                item {
                                    EditorialEyebrowRow(
                                        leftText = "Missing Essentials",
                                        rightText = "${analysis.missingEssentials.size} suggestions"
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
                                    EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            EditorialEyebrowRow("Skip Buying More Of")
                                            analysis.overrepresentedAreas.forEach { area ->
                                                Text(
                                                    "• $area",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (analysis.seasonalNotes.isNotBlank()) {
                                item {
                                    EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            EditorialEyebrowRow("Seasonal Coverage")
                                            Text(
                                                analysis.seasonalNotes,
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
private fun TypographicStatStrip(
    analytics: ClosetAnalytics,
    currencySymbol: String
) {
    val avgText = analytics.averageCostPerWear?.let {
        "${String.format(Locale.US, "%.0f", it)} $currencySymbol"
    } ?: "—"

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatStripColumn(
                value = analytics.activeCount.toString(),
                label = "Active Items",
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(40.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            StatStripColumn(
                value = avgText,
                label = "Avg Cost/Wear",
                modifier = Modifier.weight(1.2f)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(40.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            StatStripColumn(
                value = analytics.rediscoveryItems.size.toString(),
                label = "Unworn 14d+",
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun StatStripColumn(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 25.sp,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun WardrobeScoreCard(analysis: WardrobeAnalysisResolved) {
    EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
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
                    "Wardrobe Score",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    "${analysis.wardrobeScore}/100",
                    style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            LinearProgressIndicator(
                progress = { (analysis.wardrobeScore / 100f).coerceIn(0f, 1f) },
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
            Text(
                analysis.styleSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (analysis.strengths.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    analysis.strengths.forEach { s ->
                        Text(
                            "✓ $s",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactGapRowCard(
    gap: WardrobeGapItemResolved,
    isAddedToWishlist: Boolean,
    onAddToWishlist: () -> Unit
) {
    val (prioBg, prioFg, prioLabel) = priorityBadgeStyle(gap.priority)
    EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Checkroom,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(prioBg)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(prioLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = prioFg)
                }
                Text(
                    gap.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${GarmentCategory.fromStringOrDefault(gap.category).displayName} · ${gap.colorSuggestion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onAddToWishlist,
                enabled = !isAddedToWishlist,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isAddedToWishlist) "Added" else "+ Wishlist",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1
                )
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
    val (prioBg, prioFg, prioLabel) = priorityBadgeStyle(gap.priority)
    EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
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
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(prioLabel, style = MaterialTheme.typography.labelSmall, color = prioFg)
                }
                Text(
                    "${GarmentCategory.fromStringOrDefault(gap.category).displayName} · ${gap.colorSuggestion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(gap.title, style = MaterialTheme.typography.headlineSmall)
            Text(
                gap.whyNeeded,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (gap.pairsWellWith.isNotEmpty()) {
                EditorialEyebrowRow("Pairs Well With")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    gap.pairsWellWith.forEach { OutfitGarmentThumb(it) }
                }
            }

            OutlinedButton(
                onClick = onAddToWishlist,
                enabled = !isAddedToWishlist,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Icon(
                    if (isAddedToWishlist) Icons.Outlined.BookmarkAdded else Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isAddedToWishlist) "Added to Wishlist" else "+ Wishlist")
            }
        }
    }
}

@Composable
private fun priorityBadgeStyle(priority: String): Triple<Color, Color, String> = when (priority.uppercase()) {
    "HIGH" -> Triple(
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.onTertiaryContainer,
        "High Priority"
    )
    "LOW" -> Triple(
        MaterialTheme.colorScheme.surfaceContainer,
        MaterialTheme.colorScheme.onSurfaceVariant,
        "Low Priority"
    )
    else -> Triple(
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer,
        "Medium Priority"
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsDetailCards(
    analytics: ClosetAnalytics,
    currencySymbol: String,
    onStyleAroundGarment: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (analytics.pricedItemsCount > 0) {
            EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EditorialEyebrowRow("Wardrobe Value", rightText = "${analytics.pricedItemsCount} priced")
                    Text(
                        "${String.format(Locale.US, "%.0f", analytics.totalWardrobeValue)} $currencySymbol",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    analytics.averageCostPerWear?.let { avg ->
                        Text(
                            "Average cost/wear: ${String.format(Locale.US, "%.2f", avg)} $currencySymbol",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
            val maxCat = (analytics.categoryCounts.values.maxOrNull() ?: 1).coerceAtLeast(1)
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialEyebrowRow("By Category", rightText = "${analytics.activeCount + analytics.seasonalCount} owned")
                GarmentCategory.entries.forEach { cat ->
                    val count = analytics.categoryCounts[cat] ?: 0
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(cat.displayName, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                count.toString(),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { count.toFloat() / maxCat.toFloat() },
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                }
            }
        }

        EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialEyebrowRow("Seasonal Readiness")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GarmentSeason.entries.forEach { season ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                "${season.displayName} · ${analytics.seasonCounts[season] ?: 0}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        if (analytics.topColors.isNotEmpty()) {
            EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorialEyebrowRow("Top Palette")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        analytics.topColors.forEach { (color, count) ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    "$color ($count)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (analytics.mostWornItems.isNotEmpty()) {
            EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditorialEyebrowRow("Most Worn Staples")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        analytics.mostWornItems.forEach { OutfitGarmentThumb(it) }
                    }
                }
            }
        }

        if (analytics.rediscoveryItems.isNotEmpty()) {
            EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EditorialEyebrowRow("Needs Rotation", rightText = "Unworn 14d+")
                    analytics.rediscoveryItems.take(5).forEachIndexed { idx, item ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            TextButton(onClick = { onStyleAroundGarment(item.id) }) {
                                Text("Style →", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                            }
                        }
                    }
                }
            }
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

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialIconCircleButton(
                        icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                        size = 34.dp,
                        onClick = { onChangeMonth(-1) }
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            selectedMonth.format(monthFormatter),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary))
                                Text("Worn", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
                                Text("Planned", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    EditorialIconCircleButton(
                        icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "Next month",
                        size = 34.dp,
                        onClick = { onChangeMonth(1) }
                    )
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
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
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
                                                            .background(
                                                                if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.tertiary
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
            Text(
                selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())),
                style = MaterialTheme.typography.headlineSmall
            )
            Button(
                onClick = { showLogSheet = true },
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    if (selectedDate.isAfter(LocalDate.now())) "Plan Outfit" else "Log / Plan",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        val dayLogs = logsByDay[selectedDate.toEpochDay()].orEmpty()
        if (dayLogs.isEmpty()) {
            EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No outfit logged or planned on this date.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp)
                )
            }
        } else {
            dayLogs.forEach { log ->
                EditorialHairlineCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(log.outfitName, style = MaterialTheme.typography.headlineSmall)
                                    if (log.isPlanned) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.tertiaryContainer,
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text(
                                                "Planned",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                log.weatherSummary?.let {
                                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            EditorialIconCircleButton(
                                icon = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete entry",
                                tint = MaterialTheme.colorScheme.error,
                                size = 34.dp,
                                onClick = { logToDelete = log }
                            )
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
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.fillMaxWidth().height(44.dp)
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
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

        ModalBottomSheet(
            onDismissRequest = { showLogSheet = false },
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
                Text("Outfit for $selectedDate", style = MaterialTheme.typography.headlineSmall)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isPlanned,
                        onClick = { isPlanned = false },
                        shape = RoundedCornerShape(999.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        label = { Text("Worn") }
                    )
                    FilterChip(
                        selected = isPlanned,
                        onClick = { isPlanned = true },
                        shape = RoundedCornerShape(999.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        label = { Text("Plan Ahead") }
                    )
                }

                if (savedOutfits.isNotEmpty()) {
                    EditorialEyebrowRow("Quick-Pick Saved Look")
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
                                shape = RoundedCornerShape(999.dp),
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

                EditorialEyebrowRow("Active Garments", rightText = "${pickedIds.size} selected")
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
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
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
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(if (isPlanned) "Save Planned Outfit" else "Log Worn Outfit")
                }
            }
        }
    }

    logToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { logToDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            title = { Text("Remove calendar entry?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("Delete \"${target.outfitName}\" from $selectedDate?", style = MaterialTheme.typography.bodyMedium) },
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
                TextButton(onClick = { logToDelete = null }) { Text("Cancel") }
            }
        )
    }
}
