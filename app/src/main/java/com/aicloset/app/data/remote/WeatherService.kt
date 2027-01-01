package com.aicloset.app.data.remote

import com.aicloset.app.domain.model.DailyForecastDay
import com.aicloset.app.domain.model.GeocodingCity
import com.aicloset.app.domain.model.MultiDayForecast
import com.aicloset.app.domain.model.WeatherSnapshot
import com.aicloset.app.domain.model.WmoWeatherCodes
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.Closeable
import java.util.Locale

class WeatherService(
    private val httpClient: HttpClient = createDefaultHttpClient()
) : Closeable {

    suspend fun fetchCurrentWeather(
        latitude: Double,
        longitude: Double,
        locationLabel: String
    ): WeatherSnapshot = withContext(Dispatchers.IO) {
        val rawJson = httpClient.get(OPEN_METEO_FORECAST_URL) {
            parameter("latitude", String.format(Locale.US, "%.4f", latitude))
            parameter("longitude", String.format(Locale.US, "%.4f", longitude))
            parameter("current", "temperature_2m,apparent_temperature,weather_code,wind_speed_10m")
            parameter("hourly", "precipitation_probability")
            parameter("daily", "temperature_2m_max,temperature_2m_min,precipitation_probability_max")
            parameter("forecast_days", 1)
            parameter("timezone", "auto")
        }.bodyAsText()

        parseOpenMeteoResponse(rawJson = rawJson, locationLabel = locationLabel)
    }

    suspend fun fetchMultiDayForecast(
        latitude: Double,
        longitude: Double,
        days: Int,
        locationLabel: String
    ): MultiDayForecast = withContext(Dispatchers.IO) {
        val clampedDays = days.coerceIn(1, 14)
        val rawJson = httpClient.get(OPEN_METEO_FORECAST_URL) {
            parameter("latitude", String.format(Locale.US, "%.4f", latitude))
            parameter("longitude", String.format(Locale.US, "%.4f", longitude))
            parameter("daily", "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max")
            parameter("forecast_days", clampedDays)
            parameter("timezone", "auto")
        }.bodyAsText()

        parseMultiDayForecastResponse(rawJson = rawJson, locationLabel = locationLabel)
    }

    suspend fun searchCities(query: String): List<GeocodingCity> = withContext(Dispatchers.IO) {
        searchCitiesWithFallback(query) { lang ->
            val rawJson = httpClient.get(OPEN_METEO_GEOCODING_URL) {
                parameter("name", query.trim())
                parameter("count", 6)
                if (lang != null) parameter("language", lang)
                parameter("format", "json")
            }.bodyAsText()
            parseGeocodingResponse(rawJson)
        }
    }

    override fun close() {
        httpClient.close()
    }

    companion object {
        private const val OPEN_METEO_FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
        private const val OPEN_METEO_GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search"

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        private fun createDefaultHttpClient(): HttpClient = HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(json)
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000L
                connectTimeoutMillis = 10_000L
                socketTimeoutMillis = 15_000L
            }
        }

        internal fun parseOpenMeteoResponse(
            rawJson: String,
            locationLabel: String
        ): WeatherSnapshot {
            val dto = json.decodeFromString<OpenMeteoResponse>(rawJson)
            val current = dto.current
                ?: throw IllegalStateException("Open-Meteo response did not contain current weather.")

            val currentHourPrefix = current.time?.take(13)
            val matchedIndex = if (currentHourPrefix != null && dto.hourly != null) {
                dto.hourly.time.indexOfFirst { it.startsWith(currentHourPrefix) }
            } else {
                -1
            }

            val currentPrecipProb = matchedIndex
                .takeIf { it >= 0 }
                ?.let { idx -> dto.hourly?.precipitationProbability?.getOrNull(idx) }
                ?: dto.daily?.precipitationProbabilityMax?.firstOrNull()
                ?: 0

            val weatherCode = current.weatherCode
            return WeatherSnapshot(
                temperatureC = current.temperature2m,
                apparentTemperatureC = current.apparentTemperature ?: current.temperature2m,
                minTempC = dto.daily?.temperature2mMin?.firstOrNull(),
                maxTempC = dto.daily?.temperature2mMax?.firstOrNull(),
                precipitationProbability = currentPrecipProb.coerceIn(0, 100),
                windSpeedKmh = current.windSpeed10m,
                weatherCode = weatherCode,
                conditionLabel = WmoWeatherCodes.labelFor(weatherCode),
                locationLabel = locationLabel.ifBlank { "Selected Location" }
            )
        }

        internal fun parseGeocodingResponse(rawJson: String): List<GeocodingCity> {
            val dto = runCatching {
                json.decodeFromString<GeocodingResponseDto>(rawJson)
            }.getOrElse { return emptyList() }
            return dto.results
                .filter { it.name.isNotBlank() }
                .map {
                    GeocodingCity(
                        name = it.name,
                        country = it.country,
                        admin1 = it.admin1,
                        latitude = it.latitude,
                        longitude = it.longitude
                    )
                }
        }

        internal fun parseMultiDayForecastResponse(
            rawJson: String,
            locationLabel: String
        ): MultiDayForecast {
            val dto = json.decodeFromString<MultiDayOpenMeteoResponse>(rawJson)
            val daily = dto.daily ?: return MultiDayForecast(locationLabel, emptyList())
            val count = daily.time.size
            val days = (0 until count).map { i ->
                val code = daily.weatherCode.getOrNull(i) ?: 0
                DailyForecastDay(
                    dateIso = daily.time[i],
                    minTempC = daily.temperature2mMin.getOrNull(i) ?: 15.0,
                    maxTempC = daily.temperature2mMax.getOrNull(i) ?: 22.0,
                    precipitationProbabilityMax = (daily.precipitationProbabilityMax.getOrNull(i) ?: 0)
                        .coerceIn(0, 100),
                    weatherCode = code,
                    conditionLabel = WmoWeatherCodes.labelFor(code)
                )
            }
            return MultiDayForecast(
                locationLabel = locationLabel.ifBlank { "Destination" },
                days = days
            )
        }

        internal suspend fun searchCitiesWithFallback(
            query: String,
            fetcher: suspend (language: String?) -> List<GeocodingCity>
        ): List<GeocodingCity> {
            val clean = query.trim()
            if (clean.length < 2) return emptyList()
            val languages = listOf("en", null, "fr")
            for (lang in languages) {
                val results = fetcher(lang)
                if (results.isNotEmpty()) return results
            }
            return emptyList()
        }
    }
}
