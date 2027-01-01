package com.aicloset.app.data.repository

import android.content.Context
import android.net.Uri
import com.aicloset.app.data.ai.ApiKeyTestResult
import com.aicloset.app.data.ai.GarmentTagResult
import com.aicloset.app.data.ai.GeminiStylistService
import com.aicloset.app.data.ai.WearHistoryPromptItem
import com.aicloset.app.data.local.BackupSummary
import com.aicloset.app.data.local.CachedWardrobeAnalysis
import com.aicloset.app.data.local.ClosetBackupManager
import com.aicloset.app.data.local.GarmentDao
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.GarmentImageProcessor
import com.aicloset.app.data.local.OutfitHistoryDao
import com.aicloset.app.data.local.SavedOutfitEntity
import com.aicloset.app.data.local.SettingsDataStore
import com.aicloset.app.data.local.StyleFeedbackEntity
import com.aicloset.app.data.local.WearLogEntity
import com.aicloset.app.data.local.displayImagePath
import com.aicloset.app.data.remote.WeatherService
import com.aicloset.app.domain.model.BrushStroke
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.domain.model.GeocodingCity
import com.aicloset.app.domain.model.OutfitSuggestion
import com.aicloset.app.domain.model.PackingDayResolved
import com.aicloset.app.domain.model.PackingListResolved
import com.aicloset.app.domain.model.PurchaseEvaluationResolved
import com.aicloset.app.domain.model.UserSettings
import com.aicloset.app.domain.model.WardrobeAnalysisResolved
import com.aicloset.app.domain.model.WardrobeGapItemResolved
import com.aicloset.app.domain.model.WearUpdateSummary
import com.aicloset.app.domain.model.WeatherSnapshot
import com.aicloset.app.domain.model.WidgetOutfitSnapshot
import com.aicloset.app.domain.usecase.StyleProfileBuilder
import com.aicloset.app.widget.MorningOutfitWidget
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class ClosetRepository(
    private val appContext: Context,
    private val garmentDao: GarmentDao,
    private val outfitHistoryDao: OutfitHistoryDao,
    private val settingsDataStore: SettingsDataStore,
    private val imageProcessor: GarmentImageProcessor,
    private val weatherService: WeatherService,
    private val geminiStylistService: GeminiStylistService,
    private val backupManager: ClosetBackupManager
) {
    val garmentsFlow: Flow<List<GarmentEntity>> = garmentDao.observeAll()
    val settingsFlow: Flow<UserSettings> = settingsDataStore.settingsFlow
    val savedOutfitsFlow: Flow<List<SavedOutfitEntity>> = outfitHistoryDao.observeSavedOutfits()
    val wearLogsFlow: Flow<List<WearLogEntity>> = outfitHistoryDao.observeWearLogs()
    val feedbackFlow: Flow<List<StyleFeedbackEntity>> = outfitHistoryDao.observeFeedback()
    val cachedWardrobeAnalysisFlow: Flow<CachedWardrobeAnalysis?> =
        settingsDataStore.cachedWardrobeAnalysisFlow

    suspend fun getCurrentSettings(): UserSettings = settingsDataStore.getCurrentSettings()

    suspend fun saveSettings(settings: UserSettings) {
        settingsDataStore.saveSettings(settings)
    }

    suspend fun testApiKey(apiKey: String, model: String): ApiKeyTestResult =
        geminiStylistService.testApiKey(apiKey, model)

    suspend fun insertGarment(garment: GarmentEntity): Long = garmentDao.insert(garment)

    suspend fun updateGarment(garment: GarmentEntity) {
        garmentDao.update(garment)
    }

    suspend fun deleteGarment(garment: GarmentEntity) {
        garmentDao.delete(garment)
        imageProcessor.deleteGarmentFiles(garment.imagePath, garment.originalImagePath)
    }

    suspend fun retagGarment(garment: GarmentEntity): GarmentEntity {
        val settings = settingsDataStore.getCurrentSettings()
        val imageBytes = imageProcessor.readImageBytes(garment.displayImagePath())
        val tags = geminiStylistService.analyzeGarmentImage(
            apiKey = settings.geminiApiKey,
            model = settings.selectedModel,
            imageBytes = imageBytes,
            mimeType = "image/png"
        )
        val updated = garment.copy(
            name = tags.name,
            category = tags.category,
            subcategory = tags.subcategory,
            primaryColor = tags.primaryColor,
            secondaryColor = tags.secondaryColor,
            material = tags.material,
            formality = tags.formality,
            seasons = tags.seasons,
            fit = tags.fit,
            maxWearsBeforeWash = GarmentCategory.defaultMaxWears(tags.category)
        )
        garmentDao.update(updated)
        return updated
    }

    suspend fun saveCutoutTouchUp(
        garment: GarmentEntity,
        strokes: List<BrushStroke>
    ): GarmentEntity {
        val newCutoutPath = imageProcessor.saveTouchedUpCutout(
            originalPath = garment.originalImagePath,
            existingCutoutPath = garment.imagePath,
            strokes = strokes
        )
        val updated = garment.copy(
            imagePath = newCutoutPath,
            useOriginalImage = false
        )
        garmentDao.update(updated)
        return updated
    }

    suspend fun didLaundry(): Int = garmentDao.resetAllLaundry()

    suspend fun logWearForGarment(garmentId: Long): WearUpdateSummary =
        garmentDao.logWearForItems(listOf(garmentId), System.currentTimeMillis())

    suspend fun wearOutfit(
        outfitName: String,
        itemIds: List<Long>,
        weatherSummary: String? = null
    ): WearUpdateSummary {
        val now = System.currentTimeMillis()
        val cleanIds = itemIds.distinct()
        val summary = garmentDao.logWearForItems(cleanIds, now)
        if (summary.updatedCount > 0) {
            val todayEpochDay = LocalDate.now().toEpochDay()
            outfitHistoryDao.insertWearLog(
                WearLogEntity(
                    dateEpochDay = todayEpochDay,
                    outfitName = outfitName.ifBlank { "Styled Outfit" },
                    itemIds = cleanIds,
                    weatherSummary = weatherSummary,
                    loggedAt = now
                )
            )
            val garments = garmentDao.getByIds(cleanIds)
            val currentSettings = settingsDataStore.getCurrentSettings()
            settingsDataStore.saveWidgetOutfitSnapshot(
                WidgetOutfitSnapshot(
                    dateEpochDay = todayEpochDay,
                    locationLabel = currentSettings.cityName,
                    weatherLine = weatherSummary ?: "Logged outfit",
                    outfitName = outfitName.ifBlank { "Styled Outfit" },
                    itemIds = cleanIds,
                    itemNames = garments.take(3).map { it.name },
                    primaryImagePath = garments.firstOrNull()?.displayImagePath(),
                    isWornToday = true
                )
            )
            MorningOutfitWidget.refreshAll(appContext)
        }
        return summary
    }

    suspend fun saveOutfit(outfit: SavedOutfitEntity): Long =
        outfitHistoryDao.insertSavedOutfit(outfit)

    suspend fun deleteSavedOutfit(outfit: SavedOutfitEntity) {
        outfitHistoryDao.deleteSavedOutfit(outfit)
    }

    suspend fun recordFeedback(
        outfitName: String,
        itemIds: List<Long>,
        isPositive: Boolean,
        reason: String? = null
    ) {
        outfitHistoryDao.insertFeedback(
            StyleFeedbackEntity(
                outfitName = outfitName,
                itemIds = itemIds.distinct(),
                isPositive = isPositive,
                reason = reason?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    suspend fun deleteFeedback(entry: StyleFeedbackEntity) {
        outfitHistoryDao.deleteFeedback(entry)
    }

    suspend fun clearAllFeedback() {
        outfitHistoryDao.deleteAllFeedback()
    }

    suspend fun fetchWeather(): WeatherSnapshot {
        val settings = settingsDataStore.getCurrentSettings()
        return weatherService.fetchCurrentWeather(
            latitude = settings.latitude,
            longitude = settings.longitude,
            locationLabel = settings.cityName
        )
    }

    suspend fun searchCities(query: String): List<GeocodingCity> =
        weatherService.searchCities(query)

    suspend fun suggestOutfits(
        occasion: String,
        weather: WeatherSnapshot?,
        anchorGarmentIds: List<Long> = emptyList(),
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): List<OutfitSuggestion> {
        val settings = settingsDataStore.getCurrentSettings()
        val wearable = garmentDao.getWearableGarments()
        if (wearable.isEmpty()) {
            throw IllegalStateException(
                "No clean or wearable items available in Active Closet. Add garments, move items from Seasonal Box, or tap Did Laundry."
            )
        }

        val allGarmentsMap = garmentDao.getAllSnapshot().associateBy { it.id }
        val recentLogs = outfitHistoryDao.getRecentWearLogs(6).map { log ->
            val dateStr = Instant.ofEpochMilli(log.loggedAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()
            WearHistoryPromptItem(date = dateStr, outfitName = log.outfitName, itemIds = log.itemIds)
        }
        val recentFeedback = outfitHistoryDao.getRecentFeedback(20)
        val styleSummary = StyleProfileBuilder.buildStyleProfileSummary(
            styleNotes = settings.styleNotes,
            feedback = recentFeedback,
            garmentsById = allGarmentsMap
        )

        val garmentsById = wearable.associateBy { it.id }
        val rawSuggestions = geminiStylistService.suggestOutfits(
            apiKey = settings.geminiApiKey,
            model = settings.selectedModel,
            wearableGarments = wearable,
            weather = weather,
            occasion = occasion,
            anchorGarmentIds = anchorGarmentIds,
            recentWearHistory = recentLogs,
            styleProfileSummary = styleSummary,
            onRetry = onRetry
        )

        val resolved = rawSuggestions.mapNotNull { dto ->
            val items = dto.itemIds.mapNotNull { garmentsById[it] }
            if (items.isEmpty()) {
                null
            } else {
                OutfitSuggestion(
                    outfitName = dto.outfitName,
                    itemIds = items.map { it.id },
                    garments = items,
                    reasoning = dto.reasoning
                )
            }
        }

        // Update the Morning Outfit Home-Screen Widget with the top suggestion.
        resolved.firstOrNull()?.let { top ->
            val weatherLine = weather?.let {
                "${String.format(Locale.US, "%.0f°C", it.temperatureC)} · ${it.conditionLabel}"
            } ?: "Ready to wear"
            settingsDataStore.saveWidgetOutfitSnapshot(
                WidgetOutfitSnapshot(
                    dateEpochDay = LocalDate.now().toEpochDay(),
                    locationLabel = weather?.locationLabel ?: settings.cityName,
                    weatherLine = weatherLine,
                    outfitName = top.outfitName,
                    itemIds = top.itemIds,
                    itemNames = top.garments.take(3).map { it.name },
                    primaryImagePath = top.garments.firstOrNull()?.displayImagePath(),
                    isWornToday = false
                )
            )
            MorningOutfitWidget.refreshAll(appContext)
        }

        return resolved
    }

    suspend fun generatePackingList(
        destination: String,
        cityCoords: GeocodingCity?,
        days: Int,
        vibe: String,
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): PackingListResolved {
        val settings = settingsDataStore.getCurrentSettings()
        val activeGarments = garmentDao.getActiveGarments()
        val allMap = garmentDao.getAllSnapshot().associateBy { it.id }
        val styleSummary = StyleProfileBuilder.buildStyleProfileSummary(
            styleNotes = settings.styleNotes,
            feedback = outfitHistoryDao.getRecentFeedback(20),
            garmentsById = allMap
        )

        val targetCity = cityCoords ?: runCatching {
            weatherService.searchCities(destination).firstOrNull()
        }.getOrNull()

        val forecast = targetCity?.let { city ->
            runCatching {
                weatherService.fetchMultiDayForecast(
                    latitude = city.latitude,
                    longitude = city.longitude,
                    days = days,
                    locationLabel = city.displayLabel
                )
            }.getOrNull()
        }

        val dto = geminiStylistService.generatePackingList(
            apiKey = settings.geminiApiKey,
            model = settings.selectedModel,
            garments = activeGarments,
            destination = targetCity?.displayLabel ?: destination,
            days = days,
            vibe = vibe,
            forecast = forecast,
            styleProfileSummary = styleSummary,
            onRetry = onRetry
        )

        val byId = activeGarments.associateBy { it.id }
        return PackingListResolved(
            summary = dto.summary,
            forecast = forecast,
            packedGarments = dto.packedItemIds.mapNotNull { byId[it] },
            dayPlans = dto.dayPlans.map { plan ->
                PackingDayResolved(
                    dayLabel = plan.dayLabel,
                    outfitName = plan.outfitName,
                    garments = plan.itemIds.mapNotNull { byId[it] }
                )
            },
            packingTips = dto.packingTips
        )
    }

    suspend fun analyzeWardrobeGaps(
        focus: String,
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): WardrobeAnalysisResolved {
        val settings = settingsDataStore.getCurrentSettings()
        val activeGarments = garmentDao.getActiveGarments()
        val allMap = garmentDao.getAllSnapshot().associateBy { it.id }
        val weather = runCatching { fetchWeather() }.getOrNull()
        val styleSummary = StyleProfileBuilder.buildStyleProfileSummary(
            styleNotes = settings.styleNotes,
            feedback = outfitHistoryDao.getRecentFeedback(20),
            garmentsById = allMap
        )

        val dto = geminiStylistService.analyzeWardrobeGaps(
            apiKey = settings.geminiApiKey,
            model = settings.selectedModel,
            garments = activeGarments,
            weather = weather,
            locationLabel = settings.cityName,
            focus = focus,
            styleProfileSummary = styleSummary,
            onRetry = onRetry
        )

        val now = System.currentTimeMillis()
        settingsDataStore.saveWardrobeAnalysisCache(dto, now)
        return resolveWardrobeAnalysis(dto, allMap, now)
    }

    fun resolveWardrobeAnalysis(
        cached: CachedWardrobeAnalysis,
        garmentsById: Map<Long, GarmentEntity>
    ): WardrobeAnalysisResolved = resolveWardrobeAnalysis(
        dto = cached.result,
        garmentsById = garmentsById,
        analyzedAtMillis = cached.analyzedAtMillis
    )

    private fun resolveWardrobeAnalysis(
        dto: com.aicloset.app.data.ai.WardrobeAnalysisResult,
        garmentsById: Map<Long, GarmentEntity>,
        analyzedAtMillis: Long
    ): WardrobeAnalysisResolved = WardrobeAnalysisResolved(
        wardrobeScore = dto.wardrobeScore,
        styleSummary = dto.styleSummary,
        strengths = dto.strengths,
        missingEssentials = dto.missingEssentials.map { gap ->
            WardrobeGapItemResolved(
                title = gap.title,
                category = gap.category,
                priority = gap.priority,
                colorSuggestion = gap.colorSuggestion,
                whyNeeded = gap.whyNeeded,
                pairsWellWith = gap.pairsWellWithIds.mapNotNull { garmentsById[it] }
            )
        },
        overrepresentedAreas = dto.overrepresentedAreas,
        seasonalNotes = dto.seasonalNotes,
        analyzedAtMillis = analyzedAtMillis
    )

    suspend fun evaluatePurchaseCandidate(
        uri: Uri,
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): PurchaseEvaluationResolved {
        val settings = settingsDataStore.getCurrentSettings()
        val processed = imageProcessor.processGarmentUri(uri)
        try {
            val allGarments = garmentDao.getAllSnapshot()
            val ownedGarments = allGarments.filter {
                ClosetSection.fromStringOrDefault(it.closetSection) != ClosetSection.WISHLIST
            }
            val byId = ownedGarments.associateBy { it.id }
            val styleSummary = StyleProfileBuilder.buildStyleProfileSummary(
                styleNotes = settings.styleNotes,
                feedback = outfitHistoryDao.getRecentFeedback(20),
                garmentsById = byId
            )

            val result = geminiStylistService.evaluatePurchaseCandidate(
                apiKey = settings.geminiApiKey,
                model = settings.selectedModel,
                imageBytes = processed.cutoutPngBytes,
                mimeType = "image/png",
                existingGarments = ownedGarments,
                styleProfileSummary = styleSummary,
                onRetry = onRetry
            )
            return PurchaseEvaluationResolved(
                verdict = result.verdict,
                compatibilityScore = result.compatibilityScore,
                duplicateWarning = result.duplicateWarning,
                similarItems = result.similarItemIds.mapNotNull { byId[it] },
                matchingItems = result.matchingItemIds.mapNotNull { byId[it] },
                estimatedNewOutfits = result.estimatedNewOutfits,
                reasoning = result.reasoning,
                detectedItem = result.detectedItem
            )
        } finally {
            imageProcessor.deleteGarmentFiles(processed.cutoutPath, processed.originalPath)
        }
    }

    suspend fun addEvaluatedItemToCloset(
        uri: Uri,
        detectedItem: GarmentTagResult,
        targetSection: ClosetSection
    ): GarmentEntity {
        val processed = imageProcessor.processGarmentUri(uri)
        val normalized = detectedItem.normalized()
        val entity = GarmentEntity(
            imagePath = processed.cutoutPath,
            originalImagePath = processed.originalPath,
            name = normalized.name,
            category = normalized.category,
            subcategory = normalized.subcategory,
            primaryColor = normalized.primaryColor,
            secondaryColor = normalized.secondaryColor,
            material = normalized.material,
            formality = normalized.formality,
            seasons = normalized.seasons,
            fit = normalized.fit,
            status = GarmentStatus.CLEAN.name,
            wearCount = 0,
            maxWearsBeforeWash = GarmentCategory.defaultMaxWears(normalized.category),
            closetSection = targetSection.name
        )
        val id = garmentDao.insert(entity)
        return entity.copy(id = id)
    }

    suspend fun addWishlistPlaceholder(gap: WardrobeGapItemResolved): Long {
        val normalizedCategory = GarmentCategory.fromStringOrDefault(gap.category)
        val entity = GarmentEntity(
            imagePath = "",
            originalImagePath = "",
            name = gap.title,
            category = normalizedCategory.name,
            subcategory = normalizedCategory.displayName.lowercase(),
            primaryColor = gap.colorSuggestion,
            secondaryColor = null,
            material = "TBD",
            formality = "CASUAL",
            seasons = listOf("SPRING", "AUTUMN"),
            fit = "REGULAR",
            status = GarmentStatus.CLEAN.name,
            wearCount = 0,
            maxWearsBeforeWash = normalizedCategory.defaultMaxWears,
            closetSection = ClosetSection.WISHLIST.name,
            capsuleTag = "Gap Analyzer"
        )
        return garmentDao.insert(entity)
    }

    suspend fun exportBackup(destinationUri: Uri): BackupSummary =
        backupManager.exportToUri(destinationUri)

    suspend fun restoreBackup(sourceUri: Uri): BackupSummary {
        val summary = backupManager.restoreFromUri(sourceUri)
        MorningOutfitWidget.refreshAll(appContext)
        return summary
    }
}
