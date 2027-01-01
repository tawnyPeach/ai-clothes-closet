package com.aicloset.app

import com.aicloset.app.data.local.ClosetBackupManifest
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.GarmentImageProcessor
import com.aicloset.app.data.remote.WeatherService
import com.aicloset.app.domain.model.AppThemeMode
import com.aicloset.app.domain.model.GeocodingCity
import com.aicloset.app.domain.model.WidgetOutfitSnapshot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V21CoreFixesTest {

    private val testJson = Json { ignoreUnknownKeys = true }

    @Test
    fun searchCitiesWithFallback_retriesWithoutLanguageForLocalSpelling() = runTest {
        val calls = mutableListOf<String?>()
        val marrakech = GeocodingCity(
            name = "Marrakech",
            country = "Morocco",
            admin1 = "Marrakesh-Safi",
            latitude = 31.6342,
            longitude = -7.9999
        )

        val result = WeatherService.searchCitiesWithFallback("Marrakech") { lang ->
            calls.add(lang)
            if (lang == null) listOf(marrakech) else emptyList()
        }

        assertEquals(listOf("en", null), calls)
        assertEquals(1, result.size)
        assertEquals("Marrakech", result.first().name)
    }

    @Test
    fun searchCitiesWithFallback_fallsBackToFrenchIfDefaultEmpty() = runTest {
        val calls = mutableListOf<String?>()
        val tanger = GeocodingCity("Tanger", "Morocco", null, 35.7595, -5.8340)

        val result = WeatherService.searchCitiesWithFallback("Tanger") { lang ->
            calls.add(lang)
            if (lang == "fr") listOf(tanger) else emptyList()
        }

        assertEquals(listOf("en", null, "fr"), calls)
        assertEquals("Tanger", result.first().name)
    }

    @Test
    fun computeBoundingRect_padsAndClampsCorrectly() {
        val w = 100
        val h = 100
        val alphas = IntArray(w * h)
        // Put an opaque 20x20 square at (30..49, 40..59)
        for (y in 40..59) {
            for (x in 30..49) {
                alphas[y * w + x] = 255
            }
        }

        val rect = GarmentImageProcessor.computeBoundingRect(
            alphaGrid = alphas,
            width = w,
            height = h,
            paddingPx = 10
        )

        assertNotNull(rect)
        assertEquals(20, rect!![0]) // left = 30 - 10
        assertEquals(30, rect[1])   // top = 40 - 10
        assertEquals(60, rect[2])   // right = 49 + 1 + 10
        assertEquals(70, rect[3])   // bottom = 59 + 1 + 10
    }

    @Test
    fun computeBoundingRect_returnsNullWhenAllTransparent() {
        val alphas = IntArray(50 * 50)
        assertNull(GarmentImageProcessor.computeBoundingRect(alphas, 50, 50, paddingPx = 8))
    }

    @Test
    fun buildStudioPromptForGarment_includesKeyAttributesAndGreyBackground() {
        val garment = GarmentEntity(
            imagePath = "",
            originalImagePath = "",
            name = "Olive Linen Overshirt",
            category = "OUTERWEAR",
            subcategory = "overshirt",
            primaryColor = "Olive",
            secondaryColor = "Beige",
            material = "Linen",
            formality = "SMART_CASUAL",
            seasons = listOf("SPRING", "AUTUMN"),
            fit = "RELAXED",
            maxWearsBeforeWash = 4
        )

        val prompt = GarmentImageProcessor.buildStudioPromptForGarment(garment)
        assertTrue(prompt.contains("Olive"))
        assertTrue(prompt.contains("Beige"))
        assertTrue(prompt.contains("Linen"))
        assertTrue(prompt.contains("relaxed fit"))
        assertTrue(prompt.contains("#ECEEF0"))
    }

    @Test
    fun backupManifestV2_deserializesWithV3Defaults() {
        val v2Json = """
            {
              "version": 2,
              "exportedAtMillis": 1700000000000,
              "settings": {
                "selectedModel": "gemini-3.5-flash-lite",
                "cityName": "Casablanca",
                "latitude": 33.5731,
                "longitude": -7.5898,
                "styleNotes": "Earth tones",
                "currencySymbol": "MAD"
              },
              "garments": [
                {
                  "id": 1,
                  "imageFileName": "cutout_1.png",
                  "originalImageFileName": "orig_1.png",
                  "name": "Black Tee",
                  "category": "TOP",
                  "subcategory": "t-shirt",
                  "primaryColor": "Black",
                  "material": "Cotton",
                  "formality": "CASUAL",
                  "seasons": ["SUMMER"],
                  "fit": "REGULAR",
                  "status": "CLEAN",
                  "wearCount": 3,
                  "maxWearsBeforeWash": 1,
                  "createdAt": 1700000000000
                }
              ],
              "wearLogs": [
                {
                  "id": 1,
                  "dateEpochDay": 20000,
                  "outfitName": "Casual Friday",
                  "itemIds": [1],
                  "loggedAt": 1700000000000
                }
              ]
            }
        """.trimIndent()

        val manifest = testJson.decodeFromString<ClosetBackupManifest>(v2Json)
        assertEquals(2, manifest.version)
        assertEquals(AppThemeMode.SYSTEM.name, manifest.settings.themeMode)
        assertTrue(manifest.settings.studioPolishEnabled)
        assertEquals(0, manifest.garments.first().totalWearCount)
        assertEquals(false, manifest.wearLogs.first().isPlanned)
    }

    @Test
    fun widgetOutfitSnapshot_resolvedImagePathsFallsBackToPrimary() {
        val legacy = WidgetOutfitSnapshot(
            dateEpochDay = 20000L,
            locationLabel = "Casablanca",
            weatherLine = "22°C · Sunny",
            outfitName = "Morning Casual",
            itemIds = listOf(1L),
            itemNames = listOf("White Tee"),
            primaryImagePath = "/files/white_tee.png"
        )
        assertEquals(listOf("/files/white_tee.png"), legacy.resolvedImagePaths())

        val multi = legacy.copy(
            imagePaths = listOf("/files/1.png", "/files/2.png", "/files/3.png", "/files/4.png")
        )
        assertEquals(listOf("/files/1.png", "/files/2.png", "/files/3.png"), multi.resolvedImagePaths())
    }

    @Test
    fun roomSchemaV3_matchesMigration2To3Columns() {
        val schemaFile = listOf(
            File("schemas/com.aicloset.app.data.local.ClosetDatabase/3.json"),
            File("app/schemas/com.aicloset.app.data.local.ClosetDatabase/3.json")
        ).firstOrNull { it.exists() }
        assertNotNull("Expected exported Room schema 3.json to exist", schemaFile)

        val content = schemaFile!!.readText()
        assertTrue(content.contains("\"version\": 3"))
        assertTrue(content.contains("`totalWearCount` INTEGER NOT NULL DEFAULT 0"))
        assertTrue(content.contains("`isPlanned` INTEGER NOT NULL DEFAULT 0"))
    }
}
