package com.aicloset.app

import com.aicloset.app.data.remote.WeatherService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenMeteoParserTest {

    @Test
    fun parseOpenMeteoResponse_matchesCurrentHourPrecipitationAndCondition() {
        val sampleJson = """
            {
              "latitude": 33.54781,
              "longitude": -7.5575795,
              "timezone": "Africa/Casablanca",
              "current": {
                "time": "2027-01-01T03:30",
                "interval": 900,
                "temperature_2m": 10.3,
                "apparent_temperature": 9.1,
                "weather_code": 1,
                "wind_speed_10m": 4.6
              },
              "hourly": {
                "time": ["2027-01-01T02:00", "2027-01-01T03:00", "2027-01-01T04:00"],
                "precipitation_probability": [5, 35, 60]
              },
              "daily": {
                "temperature_2m_max": [16.7],
                "temperature_2m_min": [8.9],
                "precipitation_probability_max": [80]
              }
            }
        """.trimIndent()

        val snapshot = WeatherService.parseOpenMeteoResponse(sampleJson, "Casablanca")

        assertEquals("Casablanca", snapshot.locationLabel)
        assertEquals(10.3, snapshot.temperatureC, 0.001)
        assertEquals(9.1, snapshot.apparentTemperatureC, 0.001)
        assertEquals(8.9, snapshot.minTempC!!, 0.001)
        assertEquals(16.7, snapshot.maxTempC!!, 0.001)
        assertEquals(35, snapshot.precipitationProbability)
        assertEquals(4.6, snapshot.windSpeedKmh, 0.001)
        assertEquals(1, snapshot.weatherCode)
        assertEquals("Mainly clear", snapshot.conditionLabel)
    }

    @Test
    fun parseOpenMeteoResponse_fallsBackToDailyMaxWhenCurrentHourMissing() {
        val sampleJson = """
            {
              "current": {
                "time": "2027-01-01T15:15",
                "temperature_2m": 18.0,
                "weather_code": 61,
                "wind_speed_10m": 12.0
              },
              "hourly": {
                "time": ["2027-01-01T00:00"],
                "precipitation_probability": [0]
              },
              "daily": {
                "precipitation_probability_max": [70]
              }
            }
        """.trimIndent()

        val snapshot = WeatherService.parseOpenMeteoResponse(sampleJson, "Rabat")

        assertEquals(70, snapshot.precipitationProbability)
        assertEquals(18.0, snapshot.apparentTemperatureC, 0.001)
        assertEquals("Rain", snapshot.conditionLabel)
    }

    @Test
    fun parseGeocodingResponse_parsesCitiesAndHandlesEmptyResults() {
        val validJson = """
            {
              "results": [
                {
                  "name": "Marrakesh",
                  "latitude": 31.63416,
                  "longitude": -7.99994,
                  "country": "Morocco",
                  "admin1": "Marrakesh-Safi"
                }
              ]
            }
        """.trimIndent()
        val cities = WeatherService.parseGeocodingResponse(validJson)
        assertEquals(1, cities.size)
        assertEquals("Marrakesh", cities[0].name)
        assertEquals("Marrakesh, Marrakesh-Safi, Morocco", cities[0].displayLabel)

        val emptyCities = WeatherService.parseGeocodingResponse("""{"generationtime_ms":0.07}""")
        assertTrue(emptyCities.isEmpty())
    }

    @Test
    fun parseMultiDayForecastResponse_parsesDailyArray() {
        val raw = """
            {
              "daily": {
                "time": ["2027-01-02", "2027-01-03"],
                "weather_code": [0, 61],
                "temperature_2m_max": [21.5, 17.0],
                "temperature_2m_min": [11.0, 9.5],
                "precipitation_probability_max": [5, 75]
              }
            }
        """.trimIndent()
        val forecast = WeatherService.parseMultiDayForecastResponse(raw, "Marrakesh")
        assertEquals("Marrakesh", forecast.locationLabel)
        assertEquals(2, forecast.days.size)
        assertEquals("Clear sky", forecast.days[0].conditionLabel)
        assertEquals(75, forecast.days[1].precipitationProbabilityMax)
        assertEquals("Rain", forecast.days[1].conditionLabel)
    }
}
