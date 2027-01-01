package com.aicloset.app.data.remote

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

    override fun close() {
        httpClient.close()
    }

    companion object {
        private const val OPEN_METEO_FORECAST_URL = "https://api.open-meteo.com/v1/forecast"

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

            // Match the current time's hour prefix (e.g. "2027-01-01T03") against hourly.time.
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
    }
}
