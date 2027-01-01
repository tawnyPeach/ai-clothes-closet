package com.aicloset.app.data.repository

import com.aicloset.app.data.ai.GeminiStylistService
import com.aicloset.app.data.local.GarmentDao
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.GarmentImageProcessor
import com.aicloset.app.data.local.SettingsDataStore
import com.aicloset.app.data.remote.WeatherService
import com.aicloset.app.domain.model.OutfitSuggestion
import com.aicloset.app.domain.model.UserSettings
import com.aicloset.app.domain.model.WeatherSnapshot
import com.aicloset.app.domain.model.WearUpdateSummary
import kotlinx.coroutines.flow.Flow

class ClosetRepository(
    private val garmentDao: GarmentDao,
    private val settingsDataStore: SettingsDataStore,
    private val imageProcessor: GarmentImageProcessor,
    private val weatherService: WeatherService,
    private val geminiStylistService: GeminiStylistService
) {
    val garmentsFlow: Flow<List<GarmentEntity>> = garmentDao.observeAll()
    val settingsFlow: Flow<UserSettings> = settingsDataStore.settingsFlow

    suspend fun getCurrentSettings(): UserSettings = settingsDataStore.getCurrentSettings()

    suspend fun saveSettings(settings: UserSettings) {
        settingsDataStore.saveSettings(settings)
    }

    suspend fun insertGarment(garment: GarmentEntity): Long = garmentDao.insert(garment)

    suspend fun updateGarment(garment: GarmentEntity) {
        garmentDao.update(garment)
    }

    suspend fun deleteGarment(garment: GarmentEntity) {
        garmentDao.delete(garment)
        imageProcessor.deleteGarmentFiles(garment.imagePath, garment.originalImagePath)
    }

    suspend fun didLaundry(): Int = garmentDao.resetAllLaundry()

    suspend fun logWearForGarment(garmentId: Long): WearUpdateSummary =
        garmentDao.logWearForItems(listOf(garmentId), System.currentTimeMillis())

    suspend fun wearOutfit(itemIds: List<Long>): WearUpdateSummary =
        garmentDao.logWearForItems(itemIds, System.currentTimeMillis())

    suspend fun fetchWeather(): WeatherSnapshot {
        val settings = settingsDataStore.getCurrentSettings()
        return weatherService.fetchCurrentWeather(
            latitude = settings.latitude,
            longitude = settings.longitude,
            locationLabel = settings.cityName
        )
    }

    suspend fun suggestOutfits(
        occasion: String,
        weather: WeatherSnapshot?,
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): List<OutfitSuggestion> {
        val settings = settingsDataStore.getCurrentSettings()
        val wearable = garmentDao.getWearableGarments()
        if (wearable.isEmpty()) {
            throw IllegalStateException(
                "No clean or wearable items available. Add garments or tap Did Laundry."
            )
        }

        val garmentsById = wearable.associateBy { it.id }
        val rawSuggestions = geminiStylistService.suggestOutfits(
            apiKey = settings.geminiApiKey,
            model = settings.selectedModel,
            wearableGarments = wearable,
            weather = weather,
            occasion = occasion,
            onRetry = onRetry
        )

        return rawSuggestions.mapNotNull { dto ->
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
    }
}
