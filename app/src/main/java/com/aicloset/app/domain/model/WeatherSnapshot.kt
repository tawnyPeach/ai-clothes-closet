package com.aicloset.app.domain.model

data class WeatherSnapshot(
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val minTempC: Double?,
    val maxTempC: Double?,
    val precipitationProbability: Int,
    val windSpeedKmh: Double,
    val weatherCode: Int,
    val conditionLabel: String,
    val locationLabel: String
)

data class GeocodingCity(
    val name: String,
    val country: String? = null,
    val admin1: String? = null,
    val latitude: Double,
    val longitude: Double
) {
    val displayLabel: String
        get() = listOfNotNull(
            name.takeIf { it.isNotBlank() },
            admin1?.takeIf { it.isNotBlank() && !it.equals(name, ignoreCase = true) },
            country?.takeIf { it.isNotBlank() }
        ).joinToString(", ")
}

data class DailyForecastDay(
    val dateIso: String,
    val minTempC: Double,
    val maxTempC: Double,
    val precipitationProbabilityMax: Int,
    val weatherCode: Int,
    val conditionLabel: String
)

data class MultiDayForecast(
    val locationLabel: String,
    val days: List<DailyForecastDay>
)

object WmoWeatherCodes {
    fun labelFor(code: Int): String = when (code) {
        0 -> "Clear sky"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75 -> "Snowfall"
        77 -> "Snow grains"
        80, 81, 82 -> "Rain showers"
        85, 86 -> "Snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm with hail"
        else -> "Variable conditions"
    }
}
