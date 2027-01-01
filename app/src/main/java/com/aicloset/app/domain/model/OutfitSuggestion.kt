package com.aicloset.app.domain.model

import com.aicloset.app.data.ai.GarmentTagResult
import com.aicloset.app.data.local.GarmentEntity
import kotlinx.serialization.Serializable

data class OutfitSuggestion(
    val outfitName: String,
    val itemIds: List<Long>,
    val garments: List<GarmentEntity>,
    val reasoning: String
)

data class BatchImportProgress(
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val stageMessage: String = "",
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val isRunning: Boolean = false
)

data class BatchImportResult(
    val importedCount: Int,
    val failedCount: Int,
    val lastErrorMessage: String? = null
)

data class WearUpdateSummary(
    val updatedCount: Int,
    val movedToLaundryNames: List<String>
)

@Serializable
data class CanvasItemPlacement(
    val garmentId: Long,
    val xFraction: Float,
    val yFraction: Float,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val zIndex: Int = 0
)

@Serializable
data class WidgetOutfitSnapshot(
    val dateEpochDay: Long,
    val locationLabel: String,
    val weatherLine: String,
    val outfitName: String,
    val itemIds: List<Long>,
    val itemNames: List<String>,
    val primaryImagePath: String? = null,
    val imagePaths: List<String> = emptyList(),
    val isWornToday: Boolean = false
) {
    fun resolvedImagePaths(): List<String> =
        imagePaths
            .filter { it.isNotBlank() }
            .ifEmpty { listOfNotNull(primaryImagePath?.takeIf { it.isNotBlank() }) }
            .take(3)
}

enum class BrushMode {
    ERASE,
    RESTORE
}

data class BrushStroke(
    val points: List<Pair<Float, Float>>,
    val radiusFraction: Float,
    val mode: BrushMode
)

data class PackingDayResolved(
    val dayLabel: String,
    val outfitName: String,
    val garments: List<GarmentEntity>
)

data class PackingListResolved(
    val summary: String,
    val forecast: MultiDayForecast?,
    val packedGarments: List<GarmentEntity>,
    val dayPlans: List<PackingDayResolved>,
    val packingTips: List<String>
)

data class WardrobeGapItemResolved(
    val title: String,
    val category: String,
    val priority: String,
    val colorSuggestion: String,
    val whyNeeded: String,
    val pairsWellWith: List<GarmentEntity>
)

data class WardrobeAnalysisResolved(
    val wardrobeScore: Int,
    val styleSummary: String,
    val strengths: List<String>,
    val missingEssentials: List<WardrobeGapItemResolved>,
    val overrepresentedAreas: List<String>,
    val seasonalNotes: String,
    val analyzedAtMillis: Long
)

data class PurchaseEvaluationResolved(
    val verdict: String,
    val compatibilityScore: Int,
    val duplicateWarning: Boolean,
    val similarItems: List<GarmentEntity>,
    val matchingItems: List<GarmentEntity>,
    val estimatedNewOutfits: Int,
    val reasoning: String,
    val detectedItem: GarmentTagResult
)
