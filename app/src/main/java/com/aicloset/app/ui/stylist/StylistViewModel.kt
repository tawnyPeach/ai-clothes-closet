package com.aicloset.app.ui.stylist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aicloset.app.data.ai.MissingApiKeyException
import com.aicloset.app.data.repository.ClosetRepository
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.domain.model.OutfitSuggestion
import com.aicloset.app.domain.model.SupportedGeminiModels
import com.aicloset.app.domain.model.WeatherSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StylistUiState(
    val occasion: String = "",
    val weather: WeatherSnapshot? = null,
    val isLoadingWeather: Boolean = false,
    val weatherError: String? = null,
    val isGenerating: Boolean = false,
    val statusMessage: String? = null,
    val outfits: List<OutfitSuggestion> = emptyList(),
    val wornOutfitIndices: Set<Int> = emptySet(),
    val wearableCount: Int = 0,
    val hasApiKey: Boolean = false,
    val selectedModel: String = SupportedGeminiModels.GEMINI_3_5_FLASH_LITE,
    val cityName: String = "Casablanca",
    val errorMessage: String? = null,
    val snackbarMessage: String? = null
)

private data class StylistLocalState(
    val occasion: String = "",
    val weather: WeatherSnapshot? = null,
    val isLoadingWeather: Boolean = false,
    val weatherError: String? = null,
    val isGenerating: Boolean = false,
    val statusMessage: String? = null,
    val outfits: List<OutfitSuggestion> = emptyList(),
    val wornOutfitIndices: Set<Int> = emptySet(),
    val errorMessage: String? = null,
    val snackbarMessage: String? = null
)

class StylistViewModel(
    private val repository: ClosetRepository
) : ViewModel() {

    private val localState = MutableStateFlow(StylistLocalState())

    val uiState: StateFlow<StylistUiState> = combine(
        localState,
        repository.garmentsFlow,
        repository.settingsFlow
    ) { state, garments, settings ->
        val wearableCount = garments.count {
            it.status == GarmentStatus.CLEAN.name || it.status == GarmentStatus.WORN.name
        }
        StylistUiState(
            occasion = state.occasion,
            weather = state.weather,
            isLoadingWeather = state.isLoadingWeather,
            weatherError = state.weatherError,
            isGenerating = state.isGenerating,
            statusMessage = state.statusMessage,
            outfits = state.outfits,
            wornOutfitIndices = state.wornOutfitIndices,
            wearableCount = wearableCount,
            hasApiKey = settings.geminiApiKey.isNotBlank(),
            selectedModel = settings.selectedModel,
            cityName = settings.cityName,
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

    fun onOccasionChanged(value: String) {
        localState.value = localState.value.copy(occasion = value)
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
                wornOutfitIndices = emptySet()
            )
            try {
                val freshWeather = runCatching { repository.fetchWeather() }.getOrElse {
                    localState.value.weather
                }
                if (freshWeather != null) {
                    localState.value = localState.value.copy(weather = freshWeather)
                }

                localState.value = localState.value.copy(
                    statusMessage = "Styling 3 outfits from your wearable items…"
                )
                val suggestions = repository.suggestOutfits(
                    occasion = localState.value.occasion,
                    weather = freshWeather,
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
                    errorMessage = if (suggestions.isEmpty()) {
                        "Gemini could not build outfits from your current wearable items."
                    } else {
                        null
                    }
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
        viewModelScope.launch {
            val summary = repository.wearOutfit(outfit.itemIds)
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
