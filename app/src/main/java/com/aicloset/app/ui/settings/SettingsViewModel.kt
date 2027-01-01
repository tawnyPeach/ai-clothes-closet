package com.aicloset.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aicloset.app.data.ai.ApiKeyTestResult
import com.aicloset.app.data.local.StyleFeedbackEntity
import com.aicloset.app.data.repository.ClosetRepository
import com.aicloset.app.domain.model.AppThemeMode
import com.aicloset.app.domain.model.DefaultLocations
import com.aicloset.app.domain.model.GeocodingCity
import com.aicloset.app.domain.model.LocationPreset
import com.aicloset.app.domain.model.SupportedGeminiModels
import com.aicloset.app.domain.model.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val apiKey: String = "",
    val selectedModel: String = SupportedGeminiModels.GEMINI_3_5_FLASH_LITE,
    val cityName: String = DefaultLocations.DEFAULT_CITY,
    val latitudeText: String = DefaultLocations.DEFAULT_LATITUDE.toString(),
    val longitudeText: String = DefaultLocations.DEFAULT_LONGITUDE.toString(),
    val styleNotes: String = "",
    val currencySymbol: String = "MAD",
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val studioPolishEnabled: Boolean = true,
    val morningWidgetAutoRefresh: Boolean = true,
    val morningNotificationEnabled: Boolean = false,
    val morningRefreshHour: Int = 7,
    val isTestingKey: Boolean = false,
    val apiKeyTestResult: ApiKeyTestResult? = null,
    val citySearchQuery: String = "",
    val citySearchResults: List<GeocodingCity> = emptyList(),
    val isSearchingCities: Boolean = false,
    val isLocatingGps: Boolean = false,
    val feedbackHistory: List<StyleFeedbackEntity> = emptyList(),
    val isBackingUp: Boolean = false,
    val validationError: String? = null,
    val snackbarMessage: String? = null,
    val isLoaded: Boolean = false
)

class SettingsViewModel(
    private val repository: ClosetRepository
) : ViewModel() {

    private val localState = MutableStateFlow(SettingsUiState())

    val uiState: StateFlow<SettingsUiState> = combine(
        localState,
        repository.feedbackFlow
    ) { local, feedback ->
        local.copy(feedbackHistory = feedback)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    init {
        viewModelScope.launch {
            val saved = repository.settingsFlow.first()
            localState.value = localState.value.copy(
                apiKey = saved.geminiApiKey,
                selectedModel = saved.selectedModel,
                cityName = saved.cityName,
                latitudeText = saved.latitude.toString(),
                longitudeText = saved.longitude.toString(),
                styleNotes = saved.styleNotes,
                currencySymbol = saved.currencySymbol,
                themeMode = saved.themeMode,
                studioPolishEnabled = saved.studioPolishEnabled,
                morningWidgetAutoRefresh = saved.morningWidgetAutoRefresh,
                morningNotificationEnabled = saved.morningNotificationEnabled,
                morningRefreshHour = saved.morningRefreshHour,
                isLoaded = true
            )
        }
    }

    fun onApiKeyChanged(value: String) {
        localState.value = localState.value.copy(
            apiKey = value,
            apiKeyTestResult = null,
            validationError = null
        )
    }

    fun onModelSelected(modelId: String) {
        localState.value = localState.value.copy(
            selectedModel = SupportedGeminiModels.normalize(modelId),
            apiKeyTestResult = null,
            validationError = null
        )
    }

    fun testApiKey() {
        val current = localState.value
        if (current.isTestingKey) return
        viewModelScope.launch {
            localState.value = current.copy(isTestingKey = true, apiKeyTestResult = null)
            val result = repository.testApiKey(current.apiKey, current.selectedModel)
            localState.value = localState.value.copy(
                isTestingKey = false,
                apiKeyTestResult = result
            )
        }
    }

    fun onCitySearchQueryChanged(value: String) {
        localState.value = localState.value.copy(citySearchQuery = value)
    }

    fun searchCities() {
        val query = localState.value.citySearchQuery.trim()
        if (query.length < 2) return
        viewModelScope.launch {
            localState.value = localState.value.copy(isSearchingCities = true)
            val results = runCatching { repository.searchCities(query) }.getOrDefault(emptyList())
            localState.value = localState.value.copy(
                citySearchResults = results,
                isSearchingCities = false,
                snackbarMessage = if (results.isEmpty()) "No cities found for \"$query\"." else null
            )
        }
    }

    fun useCurrentGpsLocation() {
        if (localState.value.isLocatingGps) return
        viewModelScope.launch {
            localState.value = localState.value.copy(isLocatingGps = true)
            val resolved = runCatching { repository.getCurrentGpsLocation() }.getOrNull()
            if (resolved != null) {
                localState.value = localState.value.copy(
                    isLocatingGps = false,
                    cityName = resolved.cityName,
                    latitudeText = resolved.latitude.toString(),
                    longitudeText = resolved.longitude.toString(),
                    validationError = null,
                    snackbarMessage = "Updated location to ${resolved.cityName}. Tap Save Settings to persist."
                )
            } else {
                localState.value = localState.value.copy(
                    isLocatingGps = false,
                    snackbarMessage = "Could not get GPS location. Make sure Location is enabled or search your city."
                )
            }
        }
    }

    fun applyGeocodingCity(city: GeocodingCity) {
        localState.value = localState.value.copy(
            cityName = city.name,
            latitudeText = city.latitude.toString(),
            longitudeText = city.longitude.toString(),
            citySearchResults = emptyList(),
            citySearchQuery = city.displayLabel,
            validationError = null
        )
    }

    fun onCityNameChanged(value: String) {
        localState.value = localState.value.copy(cityName = value, validationError = null)
    }

    fun onLatitudeChanged(value: String) {
        localState.value = localState.value.copy(latitudeText = value, validationError = null)
    }

    fun onLongitudeChanged(value: String) {
        localState.value = localState.value.copy(longitudeText = value, validationError = null)
    }

    fun onStyleNotesChanged(value: String) {
        localState.value = localState.value.copy(styleNotes = value)
    }

    fun onCurrencySelected(currency: String) {
        localState.value = localState.value.copy(currencySymbol = currency)
    }

    fun onThemeModeSelected(mode: AppThemeMode) {
        localState.value = localState.value.copy(themeMode = mode)
        persistPreferenceUpdate { it.copy(themeMode = mode) }
    }

    fun onStudioPolishToggled(enabled: Boolean) {
        localState.value = localState.value.copy(studioPolishEnabled = enabled)
        persistPreferenceUpdate { it.copy(studioPolishEnabled = enabled) }
    }

    fun onMorningAutoRefreshToggled(enabled: Boolean) {
        localState.value = localState.value.copy(morningWidgetAutoRefresh = enabled)
        persistPreferenceUpdate { it.copy(morningWidgetAutoRefresh = enabled) }
    }

    fun onMorningNotificationToggled(enabled: Boolean) {
        localState.value = localState.value.copy(morningNotificationEnabled = enabled)
        persistPreferenceUpdate { it.copy(morningNotificationEnabled = enabled) }
    }

    fun onMorningRefreshHourSelected(hour: Int) {
        val safeHour = hour.coerceIn(5, 11)
        localState.value = localState.value.copy(morningRefreshHour = safeHour)
        persistPreferenceUpdate { it.copy(morningRefreshHour = safeHour) }
    }

    private fun persistPreferenceUpdate(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            val current = repository.getCurrentSettings()
            repository.saveSettings(transform(current))
        }
    }

    fun applyLocationPreset(preset: LocationPreset) {
        localState.value = localState.value.copy(
            cityName = preset.cityName,
            latitudeText = preset.latitude.toString(),
            longitudeText = preset.longitude.toString(),
            validationError = null
        )
    }

    fun saveSettings() {
        val current = localState.value
        val lat = current.latitudeText.trim().replace(",", ".").toDoubleOrNull()
        val lon = current.longitudeText.trim().replace(",", ".").toDoubleOrNull()

        if (lat == null || lat !in -90.0..90.0) {
            localState.value = current.copy(validationError = "Latitude must be a number between -90 and 90.")
            return
        }
        if (lon == null || lon !in -180.0..180.0) {
            localState.value = current.copy(validationError = "Longitude must be a number between -180 and 180.")
            return
        }

        viewModelScope.launch {
            val cleanCity = current.cityName.trim().ifBlank { DefaultLocations.DEFAULT_CITY }
            repository.saveSettings(
                UserSettings(
                    geminiApiKey = current.apiKey.trim(),
                    selectedModel = SupportedGeminiModels.normalize(current.selectedModel),
                    cityName = cleanCity,
                    latitude = lat,
                    longitude = lon,
                    styleNotes = current.styleNotes.trim(),
                    currencySymbol = current.currencySymbol,
                    themeMode = current.themeMode,
                    studioPolishEnabled = current.studioPolishEnabled,
                    morningWidgetAutoRefresh = current.morningWidgetAutoRefresh,
                    morningNotificationEnabled = current.morningNotificationEnabled,
                    morningRefreshHour = current.morningRefreshHour.coerceIn(5, 11)
                )
            )
            localState.value = localState.value.copy(
                apiKey = current.apiKey.trim(),
                cityName = cleanCity,
                validationError = null,
                snackbarMessage = "Settings saved locally on device."
            )
        }
    }

    fun showMessage(message: String) {
        localState.value = localState.value.copy(snackbarMessage = message)
    }

    fun deleteFeedback(entry: StyleFeedbackEntity) {
        viewModelScope.launch {
            repository.deleteFeedback(entry)
        }
    }

    fun clearAllFeedback() {
        viewModelScope.launch {
            repository.clearAllFeedback()
            localState.value = localState.value.copy(snackbarMessage = "Cleared learned outfit feedback.")
        }
    }

    fun exportBackup(destinationUri: Uri) {
        if (localState.value.isBackingUp) return
        viewModelScope.launch {
            localState.value = localState.value.copy(isBackingUp = true)
            try {
                val summary = repository.exportBackup(destinationUri)
                localState.value = localState.value.copy(
                    isBackingUp = false,
                    snackbarMessage = "Backup saved: ${summary.garmentCount} items, ${summary.imageFileCount} images, ${summary.savedOutfitCount} looks."
                )
            } catch (ce: CancellationException) {
                localState.value = localState.value.copy(isBackingUp = false)
                throw ce
            } catch (error: Throwable) {
                localState.value = localState.value.copy(
                    isBackingUp = false,
                    snackbarMessage = "Backup failed: ${error.message ?: "Unknown error"}"
                )
            }
        }
    }

    fun restoreBackup(sourceUri: Uri) {
        if (localState.value.isBackingUp) return
        viewModelScope.launch {
            localState.value = localState.value.copy(isBackingUp = true)
            try {
                val summary = repository.restoreBackup(sourceUri)
                val saved = repository.getCurrentSettings()
                localState.value = localState.value.copy(
                    isBackingUp = false,
                    selectedModel = saved.selectedModel,
                    cityName = saved.cityName,
                    latitudeText = saved.latitude.toString(),
                    longitudeText = saved.longitude.toString(),
                    styleNotes = saved.styleNotes,
                    currencySymbol = saved.currencySymbol,
                    themeMode = saved.themeMode,
                    studioPolishEnabled = saved.studioPolishEnabled,
                    morningWidgetAutoRefresh = saved.morningWidgetAutoRefresh,
                    morningNotificationEnabled = saved.morningNotificationEnabled,
                    morningRefreshHour = saved.morningRefreshHour,
                    snackbarMessage = "Restored ${summary.garmentCount} items, ${summary.savedOutfitCount} looks, ${summary.wearLogCount} logs."
                )
            } catch (ce: CancellationException) {
                localState.value = localState.value.copy(isBackingUp = false)
                throw ce
            } catch (error: Throwable) {
                localState.value = localState.value.copy(
                    isBackingUp = false,
                    snackbarMessage = "Restore failed: ${error.message ?: "Invalid archive"}"
                )
            }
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
            return SettingsViewModel(repository) as T
        }
    }
}
