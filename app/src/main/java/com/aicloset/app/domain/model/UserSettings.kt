package com.aicloset.app.domain.model

data class GeminiModelOption(
    val id: String,
    val label: String,
    val description: String
)

object SupportedGeminiModels {
    const val GEMINI_3_5_FLASH_LITE = "gemini-3.5-flash-lite"
    const val GEMINI_3_8_FLASH = "gemini-3.8-flash"

    val options: List<GeminiModelOption> = listOf(
        GeminiModelOption(
            id = GEMINI_3_5_FLASH_LITE,
            label = "Gemini 3.5 Flash-Lite",
            description = "Fastest & lowest cost (default)"
        ),
        GeminiModelOption(
            id = GEMINI_3_8_FLASH,
            label = "Gemini 3.8 Flash",
            description = "Higher reasoning for nuanced styling"
        )
    )

    fun normalize(modelId: String?): String =
        if (options.any { it.id == modelId }) modelId!! else GEMINI_3_5_FLASH_LITE
}

data class LocationPreset(
    val cityName: String,
    val latitude: Double,
    val longitude: Double
)

object DefaultLocations {
    const val DEFAULT_CITY = "Casablanca"
    const val DEFAULT_LATITUDE = 33.5731
    const val DEFAULT_LONGITUDE = -7.5898

    val presets: List<LocationPreset> = listOf(
        LocationPreset("Casablanca", 33.5731, -7.5898),
        LocationPreset("Marrakesh", 31.6342, -7.9999),
        LocationPreset("Rabat", 34.0209, -6.8416),
        LocationPreset("Paris", 48.8566, 2.3522),
        LocationPreset("London", 51.5072, -0.1276),
        LocationPreset("New York", 40.7128, -74.0060)
    )
}

object SupportedCurrencies {
    val options: List<String> = listOf("MAD", "$", "€", "£")
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromStringOrDefault(raw: String?): AppThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

data class UserSettings(
    val geminiApiKey: String = "",
    val selectedModel: String = SupportedGeminiModels.GEMINI_3_5_FLASH_LITE,
    val cityName: String = DefaultLocations.DEFAULT_CITY,
    val latitude: Double = DefaultLocations.DEFAULT_LATITUDE,
    val longitude: Double = DefaultLocations.DEFAULT_LONGITUDE,
    val styleNotes: String = "",
    val currencySymbol: String = "MAD",
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val studioPolishEnabled: Boolean = true,
    val morningWidgetAutoRefresh: Boolean = true,
    val morningNotificationEnabled: Boolean = false,
    val morningRefreshHour: Int = 7
)
