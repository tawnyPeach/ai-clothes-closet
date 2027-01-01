package com.aicloset.app.ui.stylist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aicloset.app.data.ai.MissingApiKeyException
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.SavedOutfitEntity
import com.aicloset.app.data.repository.ClosetRepository
import com.aicloset.app.domain.model.CanvasItemPlacement
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.domain.model.GeocodingCity
import com.aicloset.app.domain.model.OutfitSuggestion
import com.aicloset.app.domain.model.PackingListResolved
import com.aicloset.app.domain.model.SupportedGeminiModels
import com.aicloset.app.domain.model.WeatherSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

enum class StylistMode(val label: String) {
    DAILY("Daily"),
    PACKING("Packing"),
    SAVED("Lookbook")
}

data class StylistUiState(
    val mode: StylistMode = StylistMode.DAILY,
    val occasion: String = "",
    val anchorGarmentIds: List<Long> = emptyList(),
    val activeGarments: List<GarmentEntity> = emptyList(),
    val allGarmentsById: Map<Long, GarmentEntity> = emptyMap(),
    val weather: WeatherSnapshot? = null,
    val isLoadingWeather: Boolean = false,
    val weatherError: String? = null,
    val isGenerating: Boolean = false,
    val statusMessage: String? = null,
    val outfits: List<OutfitSuggestion> = emptyList(),
    val wornOutfitIndices: Set<Int> = emptySet(),
    val feedbackByOutfitKey: Map<String, Boolean> = emptyMap(),
    val savedOutfitNames: Set<String> = emptySet(),
    val savedOutfits: List<SavedOutfitEntity> = emptyList(),
    val wearableCount: Int = 0,
    val hasApiKey: Boolean = false,
    val selectedModel: String = SupportedGeminiModels.GEMINI_3_5_FLASH_LITE,
    val cityName: String = "Casablanca",
    // Packing list state
    val tripDestination: String = "",
    val tripCityResults: List<GeocodingCity> = emptyList(),
    val selectedTripCity: GeocodingCity? = null,
    val isSearchingTripCities: Boolean = false,
    val tripDays: Int = 3,
    val tripVibe: String = "",
    val isGeneratingPacking: Boolean = false,
    val packingList: PackingListResolved? = null,
    val checkedPackedIds: Set<Long> = emptySet(),
    val errorMessage: String? = null,
    val snackbarMessage: String? = null
)

private data class StylistLocalState(
    val mode: StylistMode = StylistMode.DAILY,
    val occasion: String = "",
    val anchorGarmentIds: List<Long> = emptyList(),
    val weather: WeatherSnapshot? = null,
    val isLoadingWeather: Boolean = false,
    val weatherError: String? = null,
    val isGenerating: Boolean = false,
    val statusMessage: String? = null,
    val outfits: List<OutfitSuggestion> = emptyList(),
    val wornOutfitIndices: Set<Int> = emptySet(),
    val feedbackByOutfitKey: Map<String, Boolean> = emptyMap(),
    val tripDestination: String = "",
    val tripCityResults: List<GeocodingCity> = emptyList(),
    val selectedTripCity: GeocodingCity? = null,
    val isSearchingTripCities: Boolean = false,
    val tripDays: Int = 3,
    val tripVibe: String = "",
    val isGeneratingPacking: Boolean = false,
    val packingList: PackingListResolved? = null,
    val checkedPackedIds: Set<Long> = emptySet(),
    val errorMessage: String? = null,
    val snackbarMessage: String? = null
)

class StylistViewModel(
    private val repository: ClosetRepository
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }
    private val localState = MutableStateFlow(StylistLocalState())

    val uiState: StateFlow<StylistUiState> = combine(
        localState,
        repository.garmentsFlow,
        repository.savedOutfitsFlow,
        repository.settingsFlow
    ) { state, garments, savedOutfits, settings ->
        val activeGarments = garments.filter {
            ClosetSection.fromStringOrDefault(it.closetSection) == ClosetSection.ACTIVE
        }
        val wearableCount = activeGarments.count {
            it.status == GarmentStatus.CLEAN.name || it.status == GarmentStatus.WORN.name
        }
        val validAnchors = state.anchorGarmentIds.filter { id ->
            activeGarments.any { it.id == id }
        }
        StylistUiState(
            mode = state.mode,
            occasion = state.occasion,
            anchorGarmentIds = validAnchors,
            activeGarments = activeGarments,
            allGarmentsById = garments.associateBy { it.id },
            weather = state.weather,
            isLoadingWeather = state.isLoadingWeather,
            weatherError = state.weatherError,
            isGenerating = state.isGenerating,
            statusMessage = state.statusMessage,
            outfits = state.outfits,
            wornOutfitIndices = state.wornOutfitIndices,
            feedbackByOutfitKey = state.feedbackByOutfitKey,
            savedOutfitNames = savedOutfits.map { it.name }.toSet(),
            savedOutfits = savedOutfits,
            wearableCount = wearableCount,
            hasApiKey = settings.geminiApiKey.isNotBlank(),
            selectedModel = settings.selectedModel,
            cityName = settings.cityName,
            tripDestination = state.tripDestination,
            tripCityResults = state.tripCityResults,
            selectedTripCity = state.selectedTripCity,
            isSearchingTripCities = state.isSearchingTripCities,
            tripDays = state.tripDays,
            tripVibe = state.tripVibe,
            isGeneratingPacking = state.isGeneratingPacking,
            packingList = state.packingList,
            checkedPackedIds = state.checkedPackedIds,
            errorMessage = state.errorMessage,
            snackbarMessage = state.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StylistUiState()
    )

    init {
        refreshWeather()
    }

    fun selectMode(mode: StylistMode) {
        localState.value = localState.value.copy(mode = mode, errorMessage = null)
    }

    fun onOccasionChanged(value: String) {
        localState.value = localState.value.copy(occasion = value)
    }

    fun setAnchorGarment(garmentId: Long) {
        val current = localState.value.anchorGarmentIds
        val updated = if (garmentId in current) current else (current + garmentId).take(3)
        localState.value = localState.value.copy(
            mode = StylistMode.DAILY,
            anchorGarmentIds = updated,
            snackbarMessage = "Anchored piece selected. Tap Suggest Outfits!"
        )
    }

    fun toggleAnchorGarment(garmentId: Long) {
        val current = localState.value.anchorGarmentIds
        val updated = if (garmentId in current) {
            current - garmentId
        } else {
            (current + garmentId).take(3)
        }
        localState.value = localState.value.copy(anchorGarmentIds = updated)
    }

    fun clearAnchors() {
        localState.value = localState.value.copy(anchorGarmentIds = emptyList())
    }

    fun refreshWeather() {
        if (localState.value.isLoadingWeather) return
        viewModelScope.launch {
            localState.value = localState.value.copy(isLoadingWeather = true, weatherError = null)
            try {
                val snapshot = repository.fetchWeather()
                localState.value = localState.value.copy(
                    weather = snapshot,
                    isLoadingWeather = false,
                    weatherError = null
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: Throwable) {
                localState.value = localState.value.copy(
                    isLoadingWeather = false,
                    weatherError = error.message ?: "Unable to fetch weather."
                )
            }
        }
    }

    fun suggestOutfits() {
        if (localState.value.isGenerating) return
        viewModelScope.launch {
            localState.value = localState.value.copy(
                isGenerating = true,
                errorMessage = null,
                statusMessage = "Checking local weather…",
                wornOutfitIndices = emptySet(),
                feedbackByOutfitKey = emptyMap()
            )
            try {
                val freshWeather = runCatching { repository.fetchWeather() }.getOrElse {
                    localState.value.weather
                }
                if (freshWeather != null) {
                    localState.value = localState.value.copy(weather = freshWeather)
                }

                localState.value = localState.value.copy(
                    statusMessage = "Styling 3 outfits with your Style Memory…"
                )
                val suggestions = repository.suggestOutfits(
                    occasion = localState.value.occasion,
                    weather = freshWeather,
                    anchorGarmentIds = localState.value.anchorGarmentIds,
                    onRetry = { attempt, waitMs ->
                        localState.value = localState.value.copy(
                            statusMessage = "Rate limit (429). Retry #$attempt in ${waitMs / 1000}s…"
                        )
                    }
                )
                localState.value = localState.value.copy(
                    outfits = suggestions,
                    isGenerating = false,
                    statusMessage = null,
                    snackbarMessage = if (suggestions.isNotEmpty()) {
                        "Updated Today's Outfit widget with your top look."
                    } else null,
                    errorMessage = if (suggestions.isEmpty()) {
                        "Gemini could not build outfits from your current wearable items."
                    } else null
                )
            } catch (ce: CancellationException) {
                localState.value = localState.value.copy(isGenerating = false, statusMessage = null)
                throw ce
            } catch (missing: MissingApiKeyException) {
                localState.value = localState.value.copy(
                    isGenerating = false,
                    statusMessage = null,
                    errorMessage = missing.message
                )
            } catch (error: Throwable) {
                localState.value = localState.value.copy(
                    isGenerating = false,
                    statusMessage = null,
                    errorMessage = error.message ?: "Unable to generate outfit suggestions."
                )
            }
        }
    }

    fun wearOutfitToday(index: Int, outfit: OutfitSuggestion) {
        if (index in localState.value.wornOutfitIndices) return
        val wSummary = localState.value.weather?.let {
            "${String.format(Locale.US, "%.0f°C", it.temperatureC)} · ${it.conditionLabel}"
        }
        viewModelScope.launch {
            val summary = repository.wearOutfit(
                outfitName = outfit.outfitName,
                itemIds = outfit.itemIds,
                weatherSummary = wSummary
            )
            val updatedIndices = localState.value.wornOutfitIndices + index
            val laundryNote = if (summary.movedToLaundryNames.isNotEmpty()) {
                " Moved to laundry: ${summary.movedToLaundryNames.joinToString(", ")}."
            } else {
                ""
            }
            localState.value = localState.value.copy(
                wornOutfitIndices = updatedIndices,
                snackbarMessage = "Logged \"${outfit.outfitName}\" (${summary.updatedCount} items).$laundryNote"
            )
        }
    }

    fun wearSavedOutfitToday(saved: SavedOutfitEntity) {
        val wSummary = localState.value.weather?.let {
            "${String.format(Locale.US, "%.0f°C", it.temperatureC)} · ${it.conditionLabel}"
        }
        viewModelScope.launch {
            val summary = repository.wearOutfit(
                outfitName = saved.name,
                itemIds = saved.itemIds,
                weatherSummary = wSummary
            )
            val laundryNote = if (summary.movedToLaundryNames.isNotEmpty()) {
                " Laundry: ${summary.movedToLaundryNames.joinToString(", ")}."
            } else ""
            localState.value = localState.value.copy(
                snackbarMessage = "Logged \"${saved.name}\" (${summary.updatedCount} items).$laundryNote"
            )
        }
    }

    fun saveSuggestedOutfit(outfit: OutfitSuggestion) {
        viewModelScope.launch {
            repository.saveOutfit(
                SavedOutfitEntity(
                    name = outfit.outfitName,
                    itemIds = outfit.itemIds,
                    reasoning = outfit.reasoning,
                    occasion = localState.value.occasion.trim(),
                    isFavorite = true
                )
            )
            localState.value = localState.value.copy(
                snackbarMessage = "Saved \"${outfit.outfitName}\" to Lookbook."
            )
        }
    }

    fun saveCanvasOutfit(
        existingId: Long = 0L,
        name: String,
        placements: List<CanvasItemPlacement>
    ) {
        if (placements.isEmpty()) return
        viewModelScope.launch {
            val layoutJson = json.encodeToString(placements)
            repository.saveOutfit(
                SavedOutfitEntity(
                    id = existingId,
                    name = name.trim().ifBlank { "Custom Flat-Lay Look" },
                    itemIds = placements.map { it.garmentId }.distinct(),
                    reasoning = "Curated manually on the Lookbook canvas.",
                    isFavorite = true,
                    canvasLayoutJson = layoutJson
                )
            )
            localState.value = localState.value.copy(
                mode = StylistMode.SAVED,
                snackbarMessage = "Saved look \"$name\" to Lookbook."
            )
        }
    }

    fun deleteSavedOutfit(outfit: SavedOutfitEntity) {
        viewModelScope.launch {
            repository.deleteSavedOutfit(outfit)
            localState.value = localState.value.copy(
                snackbarMessage = "Removed \"${outfit.name}\" from Lookbook."
            )
        }
    }

    fun submitFeedback(
        key: String,
        outfit: OutfitSuggestion,
        isPositive: Boolean,
        reason: String? = null
    ) {
        viewModelScope.launch {
            repository.recordFeedback(
                outfitName = outfit.outfitName,
                itemIds = outfit.itemIds,
                isPositive = isPositive,
                reason = reason
            )
            localState.value = localState.value.copy(
                feedbackByOutfitKey = localState.value.feedbackByOutfitKey + (key to isPositive),
                snackbarMessage = if (isPositive) {
                    "Saved to Style Memory: liked \"${outfit.outfitName}\"."
                } else {
                    "Noted! Stylist will avoid this pattern."
                }
            )
        }
    }

    // Packing List controls
    fun onTripDestinationChanged(value: String) {
        localState.value = localState.value.copy(
            tripDestination = value,
            selectedTripCity = null
        )
    }

    fun searchTripCities() {
        val query = localState.value.tripDestination.trim()
        if (query.length < 2) return
        viewModelScope.launch {
            localState.value = localState.value.copy(isSearchingTripCities = true)
            val results = runCatching { repository.searchCities(query) }.getOrDefault(emptyList())
            localState.value = localState.value.copy(
                tripCityResults = results,
                isSearchingTripCities = false,
                snackbarMessage = if (results.isEmpty()) "No matching cities found." else null
            )
        }
    }

    fun selectTripCity(city: GeocodingCity) {
        localState.value = localState.value.copy(
            tripDestination = city.displayLabel,
            selectedTripCity = city,
            tripCityResults = emptyList()
        )
    }

    fun adjustTripDays(delta: Int) {
        val next = (localState.value.tripDays + delta).coerceIn(1, 14)
        localState.value = localState.value.copy(tripDays = next)
    }

    fun onTripVibeChanged(value: String) {
        localState.value = localState.value.copy(tripVibe = value)
    }

    fun generatePackingList() {
        val destination = localState.value.tripDestination.trim()
        if (destination.isBlank()) {
            localState.value = localState.value.copy(errorMessage = "Enter a destination city first.")
            return
        }
        if (localState.value.isGeneratingPacking) return
        viewModelScope.launch {
            localState.value = localState.value.copy(
                isGeneratingPacking = true,
                errorMessage = null,
                checkedPackedIds = emptySet()
            )
            try {
                val result = repository.generatePackingList(
                    destination = destination,
                    cityCoords = localState.value.selectedTripCity,
                    days = localState.value.tripDays,
                    vibe = localState.value.tripVibe
                )
                localState.value = localState.value.copy(
                    packingList = result,
                    isGeneratingPacking = false
                )
            } catch (ce: CancellationException) {
                localState.value = localState.value.copy(isGeneratingPacking = false)
                throw ce
            } catch (error: Throwable) {
                localState.value = localState.value.copy(
                    isGeneratingPacking = false,
                    errorMessage = error.message ?: "Failed to generate packing list."
                )
            }
        }
    }

    fun togglePackedItem(garmentId: Long) {
        val current = localState.value.checkedPackedIds
        localState.value = localState.value.copy(
            checkedPackedIds = if (garmentId in current) current - garmentId else current + garmentId
        )
    }

    fun shareOutfitCard(
        context: android.content.Context,
        title: String,
        subtitle: String?,
        garments: List<GarmentEntity>,
        placements: List<CanvasItemPlacement> = emptyList()
    ) {
        if (garments.isEmpty()) return
        viewModelScope.launch {
            try {
                val uri = repository.renderShareableOutfitCard(
                    title = title,
                    subtitle = subtitle,
                    garments = garments,
                    placements = placements
                )
                com.aicloset.app.data.local.OutfitShareRenderer.shareOutfitPng(context, uri, title)
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: Throwable) {
                localState.value = localState.value.copy(
                    snackbarMessage = "Could not render share card: ${error.message ?: "Unknown error"}"
                )
            }
        }
    }

    fun decodeCanvasLayout(jsonStr: String?): List<CanvasItemPlacement> {
        if (jsonStr.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<CanvasItemPlacement>>(jsonStr) }
            .getOrElse { emptyList() }
    }

    fun consumeSnackbar() {
        localState.value = localState.value.copy(snackbarMessage = null)
    }

    class Factory(
        private val repository: ClosetRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StylistViewModel(repository) as T
        }
    }
}
