package com.aicloset.app.domain.model

import com.aicloset.app.data.local.GarmentEntity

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
