package com.aicloset.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aicloset.app.data.ai.WardrobeAnalysisResult
import com.aicloset.app.domain.model.AppThemeMode
import com.aicloset.app.domain.model.DefaultLocations
import com.aicloset.app.domain.model.SupportedGeminiModels
import com.aicloset.app.domain.model.UserSettings
import com.aicloset.app.domain.model.WidgetOutfitSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ai_closet_settings"
)

data class CachedWardrobeAnalysis(
    val result: WardrobeAnalysisResult,
    val analyzedAtMillis: Long
)

class SettingsDataStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private object Keys {
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val SELECTED_MODEL = stringPreferencesKey("selected_model")
        val CITY_NAME = stringPreferencesKey("city_name")
        val LATITUDE = doublePreferencesKey("latitude")
        val LONGITUDE = doublePreferencesKey("longitude")
        val STYLE_NOTES = stringPreferencesKey("style_notes")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val STUDIO_POLISH_ENABLED = booleanPreferencesKey("studio_polish_enabled")
        val MORNING_WIDGET_AUTO_REFRESH = booleanPreferencesKey("morning_widget_auto_refresh")
        val MORNING_NOTIFICATION_ENABLED = booleanPreferencesKey("morning_notification_enabled")
        val MORNING_REFRESH_HOUR = intPreferencesKey("morning_refresh_hour")
        val CACHED_WARDROBE_ANALYSIS_JSON = stringPreferencesKey("cached_wardrobe_analysis_json")
        val CACHED_WARDROBE_ANALYSIS_AT = longPreferencesKey("cached_wardrobe_analysis_at")
        val WIDGET_OUTFIT_JSON = stringPreferencesKey("widget_outfit_json")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        UserSettings(
            geminiApiKey = prefs[Keys.GEMINI_API_KEY].orEmpty(),
            selectedModel = SupportedGeminiModels.normalize(prefs[Keys.SELECTED_MODEL]),
            cityName = prefs[Keys.CITY_NAME]?.takeIf { it.isNotBlank() }
                ?: DefaultLocations.DEFAULT_CITY,
            latitude = prefs[Keys.LATITUDE] ?: DefaultLocations.DEFAULT_LATITUDE,
            longitude = prefs[Keys.LONGITUDE] ?: DefaultLocations.DEFAULT_LONGITUDE,
            styleNotes = prefs[Keys.STYLE_NOTES].orEmpty(),
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL]?.takeIf { it.isNotBlank() } ?: "MAD",
            themeMode = AppThemeMode.fromStringOrDefault(prefs[Keys.THEME_MODE]),
            studioPolishEnabled = prefs[Keys.STUDIO_POLISH_ENABLED] ?: true,
            morningWidgetAutoRefresh = prefs[Keys.MORNING_WIDGET_AUTO_REFRESH] ?: true,
            morningNotificationEnabled = prefs[Keys.MORNING_NOTIFICATION_ENABLED] ?: false,
            morningRefreshHour = (prefs[Keys.MORNING_REFRESH_HOUR] ?: 7).coerceIn(5, 11)
        )
    }

    val cachedWardrobeAnalysisFlow: Flow<CachedWardrobeAnalysis?> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[Keys.CACHED_WARDROBE_ANALYSIS_JSON] ?: return@map null
        val timestamp = prefs[Keys.CACHED_WARDROBE_ANALYSIS_AT] ?: 0L
        runCatching {
            CachedWardrobeAnalysis(
                result = json.decodeFromString<WardrobeAnalysisResult>(raw),
                analyzedAtMillis = timestamp
            )
        }.getOrNull()
    }

    val widgetOutfitFlow: Flow<WidgetOutfitSnapshot?> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[Keys.WIDGET_OUTFIT_JSON] ?: return@map null
        runCatching { json.decodeFromString<WidgetOutfitSnapshot>(raw) }.getOrNull()
    }

    suspend fun getCurrentSettings(): UserSettings = settingsFlow.first()

    suspend fun getWidgetOutfitSnapshot(): WidgetOutfitSnapshot? = widgetOutfitFlow.first()

    suspend fun saveSettings(settings: UserSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.GEMINI_API_KEY] = settings.geminiApiKey.trim()
            prefs[Keys.SELECTED_MODEL] = SupportedGeminiModels.normalize(settings.selectedModel)
            prefs[Keys.CITY_NAME] = settings.cityName.trim()
                .ifBlank { DefaultLocations.DEFAULT_CITY }
            prefs[Keys.LATITUDE] = settings.latitude
            prefs[Keys.LONGITUDE] = settings.longitude
            prefs[Keys.STYLE_NOTES] = settings.styleNotes.trim()
            prefs[Keys.CURRENCY_SYMBOL] = settings.currencySymbol.trim().ifBlank { "MAD" }
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.STUDIO_POLISH_ENABLED] = settings.studioPolishEnabled
            prefs[Keys.MORNING_WIDGET_AUTO_REFRESH] = settings.morningWidgetAutoRefresh
            prefs[Keys.MORNING_NOTIFICATION_ENABLED] = settings.morningNotificationEnabled
            prefs[Keys.MORNING_REFRESH_HOUR] = settings.morningRefreshHour.coerceIn(5, 11)
        }
    }

    suspend fun saveWardrobeAnalysisCache(result: WardrobeAnalysisResult, analyzedAtMillis: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.CACHED_WARDROBE_ANALYSIS_JSON] = json.encodeToString(result)
            prefs[Keys.CACHED_WARDROBE_ANALYSIS_AT] = analyzedAtMillis
        }
    }

    suspend fun saveWidgetOutfitSnapshot(snapshot: WidgetOutfitSnapshot?) {
        context.settingsDataStore.edit { prefs ->
            if (snapshot == null) {
                prefs.remove(Keys.WIDGET_OUTFIT_JSON)
            } else {
                prefs[Keys.WIDGET_OUTFIT_JSON] = json.encodeToString(snapshot)
            }
        }
    }
}
