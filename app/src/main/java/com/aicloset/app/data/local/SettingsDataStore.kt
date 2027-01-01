package com.aicloset.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aicloset.app.domain.model.DefaultLocations
import com.aicloset.app.domain.model.SupportedGeminiModels
import com.aicloset.app.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ai_closet_settings"
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val SELECTED_MODEL = stringPreferencesKey("selected_model")
        val CITY_NAME = stringPreferencesKey("city_name")
        val LATITUDE = doublePreferencesKey("latitude")
        val LONGITUDE = doublePreferencesKey("longitude")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        UserSettings(
            geminiApiKey = prefs[Keys.GEMINI_API_KEY].orEmpty(),
            selectedModel = SupportedGeminiModels.normalize(prefs[Keys.SELECTED_MODEL]),
            cityName = prefs[Keys.CITY_NAME]?.takeIf { it.isNotBlank() }
                ?: DefaultLocations.DEFAULT_CITY,
            latitude = prefs[Keys.LATITUDE] ?: DefaultLocations.DEFAULT_LATITUDE,
            longitude = prefs[Keys.LONGITUDE] ?: DefaultLocations.DEFAULT_LONGITUDE
        )
    }

    suspend fun getCurrentSettings(): UserSettings = settingsFlow.first()

    suspend fun saveSettings(settings: UserSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.GEMINI_API_KEY] = settings.geminiApiKey.trim()
            prefs[Keys.SELECTED_MODEL] = SupportedGeminiModels.normalize(settings.selectedModel)
            prefs[Keys.CITY_NAME] = settings.cityName.trim()
                .ifBlank { DefaultLocations.DEFAULT_CITY }
            prefs[Keys.LATITUDE] = settings.latitude
            prefs[Keys.LONGITUDE] = settings.longitude
        }
    }
}
