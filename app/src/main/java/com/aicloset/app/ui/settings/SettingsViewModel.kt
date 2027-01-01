package com.aicloset.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aicloset.app.data.repository.ClosetRepository
import com.aicloset.app.domain.model.DefaultLocations
import com.aicloset.app.domain.model.LocationPreset
import com.aicloset.app.domain.model.SupportedGeminiModels
import com.aicloset.app.domain.model.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class SettingsUiState(
    val apiKey: String = "",
    val selectedModel: String = SupportedGeminiModels.GEMINI_3_5_FLASH_LITE,
    val cityName: String = DefaultLocations.DEFAULT_CITY,
    val latitudeText: String = DefaultLocations.DEFAULT_LATITUDE.toString(),
    val longitudeText: String = DefaultLocations.DEFAULT_LONGITUDE.toString(),
    val validationError: String? = null,
    val snackbarMessage: String? = null,
    val isLoaded: Boolean = false
)

class SettingsViewModel(
    private val repository: ClosetRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = repository.settingsFlow.first()
            _uiState.value = SettingsUiState(
                apiKey = saved.geminiApiKey,
                selectedModel = saved.selectedModel,
                cityName = saved.cityName,
                latitudeText = saved.latitude.toString(),
                longitudeText = saved.longitude.toString(),
                isLoaded = true
            )
        }
    }

    fun onApiKeyChanged(value: String) {
        _uiState.value = _uiState.value.copy(apiKey = value, validationError = null)
    }

    fun onModelSelected(modelId: String) {
        _uiState.value = _uiState.value.copy(
            selectedModel = SupportedGeminiModels.normalize(modelId),
            validationError = null
        )
    }

    fun onCityNameChanged(value: String) {
        _uiState.value = _uiState.value.copy(cityName = value, validationError = null)
    }

    fun onLatitudeChanged(value: String) {
        _uiState.value = _uiState.value.copy(latitudeText = value, validationError = null)
    }

    fun onLongitudeChanged(value: String) {
        _uiState.value = _uiState.value.copy(longitudeText = value, validationError = null)
    }

    fun applyLocationPreset(preset: LocationPreset) {
        _uiState.value = _uiState.value.copy(
            cityName = preset.cityName,
            latitudeText = preset.latitude.toString(),
            longitudeText = preset.longitude.toString(),
            validationError = null
        )
    }

    fun saveSettings() {
        val current = _uiState.value
        val lat = current.latitudeText.trim().replace(",", ".").toDoubleOrNull()
        val lon = current.longitudeText.trim().replace(",", ".").toDoubleOrNull()

        if (lat == null || lat !in -90.0..90.0) {
            _uiState.value = current.copy(validationError = "Latitude must be a number between -90 and 90.")
            return
        }
        if (lon == null || lon !in -180.0..180.0) {
            _uiState.value = current.copy(validationError = "Longitude must be a number between -180 and 180.")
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
                    longitude = lon
                )
            )
            _uiState.value = _uiState.value.copy(
                apiKey = current.apiKey.trim(),
                cityName = cleanCity,
                validationError = null,
                snackbarMessage = "Settings saved locally on device."
            )
        }
    }

    fun consumeSnackbar() {
        _uiState.value = _uiState.value.copy(snackbarMessage = null)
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
