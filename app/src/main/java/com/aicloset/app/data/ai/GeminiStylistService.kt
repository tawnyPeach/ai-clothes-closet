package com.aicloset.app.data.ai

import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentFit
import com.aicloset.app.domain.model.GarmentFormality
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.MultiDayForecast
import com.aicloset.app.domain.model.SupportedGeminiModels
import com.aicloset.app.domain.model.WeatherSnapshot
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.Closeable
import java.util.Base64
import java.util.Locale
import kotlin.math.min

/**
 * Isolates all calls to the official Gemini Developer REST API (v1beta).
 *
 * Calling the REST API via Ktor allows user-supplied API keys stored locally in DataStore
 * (BYOK, no backend server) to work on Android without hitting google-genai-kotlin-android's
 * hardcoded runtime block against client-side API keys.
 */
class GeminiStylistService(
    private val httpClient: HttpClient = createDefaultHttpClient()
) : Closeable {

    suspend fun testApiKey(
        apiKey: String,
        model: String
    ): ApiKeyTestResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) {
            return@withContext ApiKeyTestResult(false, "Please enter a Gemini API key first.")
        }
        val selectedModel = SupportedGeminiModels.normalize(model)
        val url = "$GEMINI_API_BASE_URL/v1beta/models/$selectedModel"
        try {
            val response = httpClient.get(url) {
                header("x-goog-api-key", trimmedKey)
            }
            val body = response.bodyAsText()
            if (response.status.isSuccess()) {
                ApiKeyTestResult(true, "Connected! Model $selectedModel is ready.")
            } else {
                val err = parseApiError(response.status.value, body)
                ApiKeyTestResult(false, "Failed (${err.code}): ${err.message}")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (error: Throwable) {
            ApiKeyTestResult(false, "Connection error: ${error.message ?: "Unknown error"}")
        }
    }

    suspend fun analyzeGarmentImage(
        apiKey: String,
        model: String,
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg",
        referenceImageBytes: ByteArray? = null,
        referenceMimeType: String = "image/jpeg",
        colorTelemetryHint: String? = null,
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): GarmentTagResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) throw MissingApiKeyException()

        val selectedModel = SupportedGeminiModels.normalize(model)
        val encodedImage = Base64.getEncoder().encodeToString(imageBytes)

        val parts = buildList {
            add(
                GeminiPartDto(
                    text = buildTaggingPrompt(
                        hasReferenceImage = referenceImageBytes != null,
                        colorTelemetryHint = colorTelemetryHint
                    )
                )
            )
            add(
                GeminiPartDto(
                    inlineData = GeminiBlobDto(
                        mimeType = mimeType,
                        data = encodedImage
                    )
                )
            )
            if (referenceImageBytes != null) {
                add(
                    GeminiPartDto(
                        inlineData = GeminiBlobDto(
                            mimeType = referenceMimeType,
                            data = Base64.getEncoder().encodeToString(referenceImageBytes)
                        )
                    )
                )
            }
        }

        val request = GeminiGenerateContentRequest(
            systemInstruction = GeminiContentDto(
                parts = listOf(GeminiPartDto(text = TAGGING_SYSTEM_INSTRUCTION))
            ),
            contents = listOf(
                GeminiContentDto(
                    role = "user",
                    parts = parts
                )
            ),
            generationConfig = GeminiGenerationConfigDto(
                temperature = 0.0,
                responseMimeType = "application/json",
                responseSchema = GARMENT_TAG_SCHEMA
            )
        )

        val rawText = executeWith429Backoff(onRetry = onRetry) {
            postGenerateContent(
                apiKey = trimmedKey,
                model = selectedModel,
                request = request
            )
        }

        val cleanedJson = stripMarkdownFences(rawText)
        val parsed = runCatching {
            json.decodeFromString<GarmentTagResult>(cleanedJson)
        }.getOrElse { error ->
            throw GeminiServiceException(
                message = "Failed to parse garment metadata JSON: ${error.message}",
                cause = error
            )
        }
        parsed.normalized()
    }

    suspend fun suggestOutfits(
        apiKey: String,
        model: String,
        wearableGarments: List<GarmentEntity>,
        weather: WeatherSnapshot?,
        occasion: String,
        anchorGarmentIds: List<Long> = emptyList(),
        recentWearHistory: List<WearHistoryPromptItem> = emptyList(),
        styleProfileSummary: String = "",
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): List<OutfitSuggestionDto> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) throw MissingApiKeyException()
        if (wearableGarments.isEmpty()) {
            throw GeminiServiceException(message = "No clean or wearable items are available in your active closet.")
        }

        val selectedModel = SupportedGeminiModels.normalize(model)
        val validIds = wearableGarments.map { it.id }.toSet()
        val inventoryJson = encodeInventory(wearableGarments)
        val weatherSummary = formatWeatherSummary(weather)
        val cleanOccasion = occasion.trim().ifBlank { "Everyday versatile styling" }

        val validAnchors = anchorGarmentIds.distinct().filter { it in validIds }
        val anchorBlock = if (validAnchors.isNotEmpty()) {
            val anchorNames = wearableGarments.filter { it.id in validAnchors }.joinToString(", ") { "${it.name} (id=${it.id})" }
            "Anchor pieces (MUST be included in ALL 3 outfits): $anchorNames."
        } else {
            ""
        }

        val historyBlock = if (recentWearHistory.isNotEmpty()) {
            "Recently worn outfits (avoid repeating exact combinations back-to-back):\n" +
                json.encodeToString(recentWearHistory.take(6))
        } else {
            ""
        }

        val profileBlock = if (styleProfileSummary.isNotBlank()) {
            "Personal style memory:\n$styleProfileSummary"
        } else {
            ""
        }

        val prompt = buildString {
            appendLine("Suggest exactly 3 complete, distinct outfits using ONLY garment IDs from the closet inventory below.")
            appendLine("If the closet has fewer items in a category, make the best realistic combinations possible using available IDs.")
            appendLine()
            appendLine("Occasion / vibe: $cleanOccasion")
            appendLine("Weather: $weatherSummary")
            if (anchorBlock.isNotBlank()) {
                appendLine()
                appendLine(anchorBlock)
            }
            if (profileBlock.isNotBlank()) {
                appendLine()
                appendLine(profileBlock)
            }
            if (historyBlock.isNotBlank()) {
                appendLine()
                appendLine(historyBlock)
            }
            appendLine()
            appendLine("Closet inventory (CLEAN & WORN active items only):")
            appendLine(inventoryJson)
            appendLine()
            appendLine("Rules:")
            appendLine("- Every itemId MUST exist in the closet inventory above.")
            appendLine("- Prefer matching categories sensibly (e.g., TOP + BOTTOM + SHOES, plus OUTERWEAR/ACCESSORY when weather calls for layering).")
            appendLine("- Keep each outfit's reasoning to 2 concise sentences covering color harmony, weather fit, and layering.")
        }

        val request = GeminiGenerateContentRequest(
            systemInstruction = GeminiContentDto(
                parts = listOf(GeminiPartDto(text = STYLIST_SYSTEM_INSTRUCTION))
            ),
            contents = listOf(
                GeminiContentDto(
                    role = "user",
                    parts = listOf(GeminiPartDto(text = prompt))
                )
            ),
            generationConfig = GeminiGenerationConfigDto(
                temperature = 0.7,
                responseMimeType = "application/json",
                responseSchema = OUTFITS_SCHEMA
            )
        )

        val rawText = executeWith429Backoff(onRetry = onRetry) {
            postGenerateContent(
                apiKey = trimmedKey,
                model = selectedModel,
                request = request
            )
        }

        val cleanedJson = stripMarkdownFences(rawText)
        val parsed = runCatching {
            json.decodeFromString<OutfitSuggestionsResponse>(cleanedJson)
        }.getOrElse { error ->
            throw GeminiServiceException(
                message = "Failed to parse outfit suggestions JSON: ${error.message}",
                cause = error
            )
        }

        parsed.outfits
            .mapNotNull { outfit ->
                val filteredIds = outfit.itemIds.distinct().filter { it in validIds }
                if (filteredIds.isEmpty()) {
                    null
                } else {
                    outfit.copy(
                        outfitName = outfit.outfitName.trim().ifBlank { "Styled Outfit" },
                        itemIds = filteredIds,
                        reasoning = outfit.reasoning.trim()
                    )
                }
            }
            .take(3)
    }

    suspend fun generatePackingList(
        apiKey: String,
        model: String,
        garments: List<GarmentEntity>,
        destination: String,
        days: Int,
        vibe: String,
        forecast: MultiDayForecast?,
        styleProfileSummary: String = "",
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): PackingListResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) throw MissingApiKeyException()
        if (garments.isEmpty()) {
            throw GeminiServiceException(message = "Add items to your closet before generating a packing list.")
        }

        val selectedModel = SupportedGeminiModels.normalize(model)
        val validIds = garments.map { it.id }.toSet()
        val forecastBlock = if (forecast != null && forecast.days.isNotEmpty()) {
            forecast.days.joinToString("\n") { day ->
                "- ${day.dateIso}: ${formatTemp(day.minTempC)}–${formatTemp(day.maxTempC)}, ${day.conditionLabel}, rain ${day.precipitationProbabilityMax}%"
            }
        } else {
            "Multi-day forecast unavailable; pack versatile layering pieces."
        }

        val prompt = buildString {
            appendLine("Create a compact, versatile capsule packing list from the user's closet for a $days-day trip to $destination.")
            appendLine("Trip vibe / activities: ${vibe.trim().ifBlank { "Casual sightseeing and comfortable evenings" }}")
            appendLine("Forecast:")
            appendLine(forecastBlock)
            if (styleProfileSummary.isNotBlank()) {
                appendLine()
                appendLine("Personal style memory:\n$styleProfileSummary")
            }
            appendLine()
            appendLine("Available closet items:")
            appendLine(encodeInventory(garments))
            appendLine()
            appendLine("Rules:")
            appendLine("- Reuse bottoms, outerwear, and shoes smartly across days to minimize luggage.")
            appendLine("- Every itemId in packedItemIds and dayPlans MUST exist in the closet inventory above.")
            appendLine("- Produce exactly ${days.coerceIn(1, 14)} day plans.")
        }

        val request = GeminiGenerateContentRequest(
            systemInstruction = GeminiContentDto(
                parts = listOf(GeminiPartDto(text = PACKING_SYSTEM_INSTRUCTION))
            ),
            contents = listOf(
                GeminiContentDto(
                    role = "user",
                    parts = listOf(GeminiPartDto(text = prompt))
                )
            ),
            generationConfig = GeminiGenerationConfigDto(
                temperature = 0.5,
                responseMimeType = "application/json",
                responseSchema = PACKING_LIST_SCHEMA
            )
        )

        val rawText = executeWith429Backoff(onRetry = onRetry) {
            postGenerateContent(trimmedKey, selectedModel, request)
        }
        parsePackingList(rawText, validIds)
    }

    suspend fun analyzeWardrobeGaps(
        apiKey: String,
        model: String,
        garments: List<GarmentEntity>,
        weather: WeatherSnapshot?,
        locationLabel: String,
        focus: String,
        styleProfileSummary: String = "",
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): WardrobeAnalysisResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) throw MissingApiKeyException()
        if (garments.isEmpty()) {
            throw GeminiServiceException(message = "Add some garments first so Gemini can analyze your wardrobe gaps.")
        }

        val selectedModel = SupportedGeminiModels.normalize(model)
        val validIds = garments.map { it.id }.toSet()
        val cleanFocus = focus.trim().ifBlank { "Balanced everyday versatile capsule" }

        val prompt = buildString {
            appendLine("Audit this wardrobe and tell the user clearly what they lack, what they should buy next, and what they already have plenty of.")
            appendLine("Location / climate context: $locationLabel. ${formatWeatherSummary(weather)}")
            appendLine("Focus / goal: $cleanFocus")
            if (styleProfileSummary.isNotBlank()) {
                appendLine()
                appendLine("Personal style memory:\n$styleProfileSummary")
            }
            appendLine()
            appendLine("Full active wardrobe inventory (${garments.size} items):")
            appendLine(encodeInventory(garments))
            appendLine()
            appendLine("Rules:")
            appendLine("- Give a realistic versatility score from 0 to 100 based on category balance, neutral anchors, layering, shoes, and seasonal coverage.")
            appendLine("- Suggest 3 to 6 concrete missingEssentials ordered from HIGH to LOW priority, referencing real existing garment IDs in pairsWellWithIds.")
            appendLine("- Highlight overrepresentedAreas where the user should avoid buying more right now.")
        }

        val request = GeminiGenerateContentRequest(
            systemInstruction = GeminiContentDto(
                parts = listOf(GeminiPartDto(text = WARDROBE_GAP_SYSTEM_INSTRUCTION))
            ),
            contents = listOf(
                GeminiContentDto(
                    role = "user",
                    parts = listOf(GeminiPartDto(text = prompt))
                )
            ),
            generationConfig = GeminiGenerationConfigDto(
                temperature = 0.4,
                responseMimeType = "application/json",
                responseSchema = WARDROBE_GAP_SCHEMA
            )
        )

        val rawText = executeWith429Backoff(onRetry = onRetry) {
            postGenerateContent(trimmedKey, selectedModel, request)
        }
        parseWardrobeAnalysis(rawText, validIds)
    }

    suspend fun evaluatePurchaseCandidate(
        apiKey: String,
        model: String,
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg",
        existingGarments: List<GarmentEntity>,
        styleProfileSummary: String = "",
        referenceImageBytes: ByteArray? = null,
        referenceMimeType: String = "image/jpeg",
        colorTelemetryHint: String? = null,
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): PurchaseEvaluationResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) throw MissingApiKeyException()

        val selectedModel = SupportedGeminiModels.normalize(model)
        val validIds = existingGarments.map { it.id }.toSet()
        val encodedImage = Base64.getEncoder().encodeToString(imageBytes)

        val prompt = buildString {
            appendLine("The user is thinking about buying the garment shown in Image 1 (isolated on a neutral mid-grey #C8CCD0 reference backdrop). Compare it carefully against their existing wardrobe below and give an honest Should I Buy This? verdict.")
            if (referenceImageBytes != null) {
                appendLine("Image 2 is the unmodified original photo — use it only to read room/lighting context for accurate color constancy.")
            }
            if (!colorTelemetryHint.isNullOrBlank()) {
                appendLine()
                appendLine("On-device pixel color measurement of the unmodified garment: $colorTelemetryHint")
            }
            if (styleProfileSummary.isNotBlank()) {
                appendLine()
                appendLine("Personal style memory:\n$styleProfileSummary")
            }
            appendLine()
            appendLine("Existing owned wardrobe (${existingGarments.size} items):")
            appendLine(if (existingGarments.isEmpty()) "[]" else encodeInventory(existingGarments))
            appendLine()
            appendLine("Rules:")
            appendLine("- verdict: BUY (strong gap filler, many outfits), CONSIDER (nice-to-have or mild overlap), or SKIP (near-duplicate or poor match).")
            appendLine("- Set duplicateWarning=true and list overlapping IDs in similarItemIds if they already own something very similar.")
            appendLine("- List existing IDs that pair cleanly with this candidate in matchingItemIds.")
            appendLine("- Only use garment IDs that exist in the inventory above.")
            appendLine("- Fill detectedItem accurately using nuanced fashion color names (e.g., Taupe, Greige, Warm Grey, Charcoal, Cream, Beige, Camel, Navy, Olive, Sage, Burgundy — do not flatten warm grey-brown to plain Grey).")
        }

        val parts = buildList {
            add(GeminiPartDto(text = prompt))
            add(GeminiPartDto(inlineData = GeminiBlobDto(mimeType = mimeType, data = encodedImage)))
            if (referenceImageBytes != null) {
                add(
                    GeminiPartDto(
                        inlineData = GeminiBlobDto(
                            mimeType = referenceMimeType,
                            data = Base64.getEncoder().encodeToString(referenceImageBytes)
                        )
                    )
                )
            }
        }

        val request = GeminiGenerateContentRequest(
            systemInstruction = GeminiContentDto(
                parts = listOf(GeminiPartDto(text = PURCHASE_EVAL_SYSTEM_INSTRUCTION))
            ),
            contents = listOf(
                GeminiContentDto(
                    role = "user",
                    parts = parts
                )
            ),
            generationConfig = GeminiGenerationConfigDto(
                temperature = 0.2,
                responseMimeType = "application/json",
                responseSchema = PURCHASE_EVAL_SCHEMA
            )
        )

        val rawText = executeWith429Backoff(onRetry = onRetry) {
            postGenerateContent(trimmedKey, selectedModel, request)
        }
        parsePurchaseEvaluation(rawText, validIds)
    }

    private suspend fun postGenerateContent(
        apiKey: String,
        model: String,
        request: GeminiGenerateContentRequest
    ): String {
        val url = "$GEMINI_API_BASE_URL/v1beta/models/$model:generateContent"
        val bodyJson = json.encodeToString(request)

        val response = httpClient.post(url) {
            header("x-goog-api-key", apiKey)
            contentType(ContentType.Application.Json)
            setBody(bodyJson)
        }

        val responseBody = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw parseApiError(response.status.value, responseBody)
        }

        return extractResponseText(responseBody)
    }

    private fun encodeInventory(garments: List<GarmentEntity>): String = json.encodeToString(
        garments.map { item ->
            CompactClosetItemDto(
                id = item.id,
                name = item.name,
                category = item.category,
                subcategory = item.subcategory,
                primaryColor = item.primaryColor,
                secondaryColor = item.secondaryColor,
                material = item.material,
                formality = item.formality,
                seasons = item.seasons,
                fit = item.fit,
                status = item.status
            )
        }
    )

    private fun formatWeatherSummary(weather: WeatherSnapshot?): String = if (weather != null) {
        buildString {
            append("Location: ${weather.locationLabel}. ")
            append("Current temperature: ${formatTemp(weather.temperatureC)} (feels like ${formatTemp(weather.apparentTemperatureC)}). ")
            if (weather.minTempC != null && weather.maxTempC != null) {
                append("Today's range: ${formatTemp(weather.minTempC)} to ${formatTemp(weather.maxTempC)}. ")
            }
            append("Precipitation probability: ${weather.precipitationProbability}%. ")
            append("Wind: ${String.format(Locale.US, "%.0f", weather.windSpeedKmh)} km/h. ")
            append("Conditions: ${weather.conditionLabel}.")
        }
    } else {
        "Weather unavailable (choose versatile, balanced layering)."
    }

    private fun formatTemp(value: Double): String =
        String.format(Locale.US, "%.1f°C", value)

    override fun close() {
        httpClient.close()
    }

    companion object {
        private const val GEMINI_API_BASE_URL = "https://generativelanguage.googleapis.com"
        private const val REQUEST_TIMEOUT_MS = 60_000L
        const val BATCH_IMPORT_DELAY_MS = 4_000L

        @OptIn(ExperimentalSerializationApi::class)
        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            encodeDefaults = false
            explicitNulls = false
        }

        private fun createDefaultHttpClient(): HttpClient = HttpClient(OkHttp) {
            install(HttpTimeout) {
                requestTimeoutMillis = REQUEST_TIMEOUT_MS
                connectTimeoutMillis = 15_000L
                socketTimeoutMillis = REQUEST_TIMEOUT_MS
            }
        }

        private const val TAGGING_SYSTEM_INSTRUCTION =
            "You are a precise fashion cataloging assistant and color specialist. Inspect garment photos carefully, preserve nuanced fashion undertones (such as Taupe, Greige, Warm Grey, Slate, Charcoal, Cream, Beige, Navy, Olive, Sage), and return only valid JSON matching the provided schema."

        internal fun buildTaggingPrompt(
            hasReferenceImage: Boolean,
            colorTelemetryHint: String?
        ): String = buildString {
            appendLine("Analyze the garment and extract accurate wardrobe metadata.")
            appendLine()
            if (hasReferenceImage) {
                appendLine("Images provided:")
                appendLine("- Image 1: Unmodified garment cutout placed on a neutral mid-grey (#C8CCD0) reference backdrop. Compare the garment directly against this neutral grey to read its true undertone.")
                appendLine("- Image 2: Unmodified original photo. Use it ONLY to judge room/ambient lighting temperature (color constancy) so warm yellow indoor bulbs or cool shade do not trick you.")
            } else {
                appendLine("Image provided:")
                appendLine("- Image 1: Unmodified garment cutout placed on a neutral mid-grey (#C8CCD0) reference backdrop. Compare the garment directly against this neutral grey to read its true undertone.")
            }
            if (!colorTelemetryHint.isNullOrBlank()) {
                appendLine()
                appendLine("On-device pixel color measurement (measured directly from the unmodified interior fabric pixels):")
                appendLine(colorTelemetryHint)
                appendLine("Trust this measured warm/cool undertone when lighting looks neutral or studio-lit; adjust only if Image 2 clearly shows strong warm/cool ambient room tint.")
            }
            appendLine()
            appendLine("Color accuracy rules (CRITICAL):")
            appendLine("- Name the true, nuanced fashion color — DO NOT flatten subtle undertones down to plain \"Grey\", \"Brown\", \"Blue\", or \"White\".")
            appendLine("- Greys & Neutrals: distinguish Black, Charcoal, Dark Grey, Heather Grey, Light Grey, Slate (cool blue-grey), and Taupe / Greige / Warm Grey / Stone (grey mixed with warm brown or beige undertone).")
            appendLine("- Whites & Earth Tones: distinguish White, Off-White, Cream, Ecru, Beige, Sand, Khaki, Camel, Tan, Brown, Chocolate, Espresso.")
            appendLine("- Blues & Greens: distinguish Navy, Dark Denim, Denim Blue, Blue, Light Blue, Dusty Blue, Olive, Sage, Forest Green, Teal.")
            appendLine("- Warm & Accent Shades: distinguish Burgundy, Maroon, Red, Rust, Terracotta, Mustard, Blush, Dusty Pink, Plum, Lavender.")
            appendLine("- Always keep the color adjective in `name` identical to `primaryColor` (e.g., \"Taupe Oversized Hoodie\", NOT \"Grey Oversized Hoodie\").")
            appendLine()
            appendLine("Fields to extract:")
            appendLine("- name: concise descriptive title matching primaryColor (e.g., \"Taupe Cotton Hoodie\", \"Olive Cotton Overshirt\", \"White Leather Sneakers\").")
            appendLine("- category: one of TOP, BOTTOM, OUTERWEAR, SHOES, ACCESSORY.")
            appendLine("- subcategory: specific lowercase garment type (e.g., \"t-shirt\", \"jeans\", \"overshirt\", \"sneakers\", \"hoodie\", \"loafers\", \"cap\").")
            appendLine("- primaryColor: exact nuanced main visible color name (e.g., \"Taupe\", \"Greige\", \"Warm Grey\", \"Charcoal\", \"Navy\", \"Off-White\", \"Olive\").")
            appendLine("- secondaryColor: secondary accent/pattern color if prominent, otherwise null.")
            appendLine("- material: best estimate of primary fabric/material (e.g., \"Cotton\", \"Denim\", \"Wool\", \"Leather\", \"Linen\").")
            appendLine("- formality: one of CASUAL, SMART_CASUAL, FORMAL, SPORT.")
            appendLine("- seasons: list of applicable seasons from SPRING, SUMMER, AUTUMN, WINTER.")
            appendLine("- fit: one of SLIM, REGULAR, RELAXED, OVERSIZED.")
        }.trim()

        private const val STYLIST_SYSTEM_INSTRUCTION =
            "You are a sharp personal wardrobe stylist. Always return valid JSON matching the schema with exactly 3 wearable outfit suggestions. Keep each reasoning to 2 concise sentences covering color harmony, weather fit, and layering."

        private const val PACKING_SYSTEM_INSTRUCTION =
            "You are an expert capsule travel packer. Minimize items by reusing versatile bottoms, outerwear, and shoes. Return only valid JSON matching the schema."

        private const val WARDROBE_GAP_SYSTEM_INSTRUCTION =
            "You are an honest, practical wardrobe architect. Identify missing capsule essentials, overrepresented items, and seasonal gaps strictly from the user's real closet. Return only valid JSON matching the schema."

        private const val PURCHASE_EVAL_SYSTEM_INSTRUCTION =
            "You are a smart, anti-regret shopping advisor. Evaluate a garment photo against the user's actual owned wardrobe for duplicates, compatibility, and versatility. Return only valid JSON matching the schema."

        private val GARMENT_TAG_SCHEMA: JsonObject = buildJsonObject {
            put("type", "OBJECT")
            put(
                "properties",
                buildJsonObject {
                    put("name", stringSchema("Concise descriptive garment name matching primaryColor, e.g. Taupe Cotton Hoodie"))
                    put("category", enumSchema(GarmentCategory.entries.map { it.name }, "Top-level garment category"))
                    put("subcategory", stringSchema("Specific lowercase type such as t-shirt, jeans, overshirt, sneakers"))
                    put("primaryColor", stringSchema("Exact nuanced fashion color preserving undertones (e.g. Taupe, Greige, Warm Grey, Charcoal, Cream, Navy, Olive — avoid flattening to plain Grey)"))
                    put(
                        "secondaryColor",
                        buildJsonObject {
                            put("type", "STRING")
                            put("nullable", true)
                            put("description", "Secondary color if clearly visible, otherwise null")
                        }
                    )
                    put("material", stringSchema("Likely primary fabric or material"))
                    put("formality", enumSchema(GarmentFormality.entries.map { it.name }, "Formality level"))
                    put(
                        "seasons",
                        buildJsonObject {
                            put("type", "ARRAY")
                            put("items", enumSchema(GarmentSeason.entries.map { it.name }, "Season"))
                            put("description", "Applicable seasons for this garment")
                        }
                    )
                    put("fit", enumSchema(GarmentFit.entries.map { it.name }, "Garment silhouette or fit"))
                }
            )
            put(
                "required",
                JsonArray(
                    listOf(
                        "name",
                        "category",
                        "subcategory",
                        "primaryColor",
                        "material",
                        "formality",
                        "seasons",
                        "fit"
                    ).map { JsonPrimitive(it) }
                )
            )
        }

        private val OUTFITS_SCHEMA: JsonObject = buildJsonObject {
            put("type", "OBJECT")
            put(
                "properties",
                buildJsonObject {
                    put(
                        "outfits",
                        buildJsonObject {
                            put("type", "ARRAY")
                            put("minItems", 1)
                            put("maxItems", 3)
                            put("description", "Exactly 3 curated outfits")
                            put(
                                "items",
                                buildJsonObject {
                                    put("type", "OBJECT")
                                    put(
                                        "properties",
                                        buildJsonObject {
                                            put("outfitName", stringSchema("Short memorable name for the outfit"))
                                            put("itemIds", intArraySchema("Garment IDs from the provided closet inventory"))
                                            put(
                                                "reasoning",
                                                stringSchema("Two concise sentences on color harmony, weather fit, and layering")
                                            )
                                        }
                                    )
                                    put(
                                        "required",
                                        JsonArray(listOf("outfitName", "itemIds", "reasoning").map { JsonPrimitive(it) })
                                    )
                                }
                            )
                        }
                    )
                }
            )
            put("required", JsonArray(listOf(JsonPrimitive("outfits"))))
        }

        private val PACKING_LIST_SCHEMA: JsonObject = buildJsonObject {
            put("type", "OBJECT")
            put(
                "properties",
                buildJsonObject {
                    put("summary", stringSchema("Concise 1-2 sentence overview of the travel capsule"))
                    put("packedItemIds", intArraySchema("Deduplicated garment IDs to pack"))
                    put(
                        "dayPlans",
                        buildJsonObject {
                            put("type", "ARRAY")
                            put(
                                "items",
                                buildJsonObject {
                                    put("type", "OBJECT")
                                    put(
                                        "properties",
                                        buildJsonObject {
                                            put("dayLabel", stringSchema("e.g., Day 1 - Arrival"))
                                            put("outfitName", stringSchema("Short outfit title"))
                                            put("itemIds", intArraySchema("Garment IDs worn that day"))
                                        }
                                    )
                                    put(
                                        "required",
                                        JsonArray(listOf("dayLabel", "outfitName", "itemIds").map { JsonPrimitive(it) })
                                    )
                                }
                            )
                        }
                    )
                    put("packingTips", stringArraySchema("2-4 practical packing and layering tips"))
                }
            )
            put(
                "required",
                JsonArray(listOf("summary", "packedItemIds", "dayPlans", "packingTips").map { JsonPrimitive(it) })
            )
        }

        private val WARDROBE_GAP_SCHEMA: JsonObject = buildJsonObject {
            put("type", "OBJECT")
            put(
                "properties",
                buildJsonObject {
                    put(
                        "wardrobeScore",
                        buildJsonObject {
                            put("type", "INTEGER")
                            put("description", "Overall versatility & balance score 0 to 100")
                        }
                    )
                    put("styleSummary", stringSchema("2 concise sentences summarizing the user's current wardrobe vibe and versatility"))
                    put("strengths", stringArraySchema("2-4 specific strengths of this wardrobe"))
                    put(
                        "missingEssentials",
                        buildJsonObject {
                            put("type", "ARRAY")
                            put(
                                "items",
                                buildJsonObject {
                                    put("type", "OBJECT")
                                    put(
                                        "properties",
                                        buildJsonObject {
                                            put("title", stringSchema("Specific recommended item to buy, e.g. Navy Wool Blazer"))
                                            put("category", enumSchema(GarmentCategory.entries.map { it.name }, "Garment category"))
                                            put("priority", enumSchema(listOf("HIGH", "MEDIUM", "LOW"), "Gap priority"))
                                            put("colorSuggestion", stringSchema("Best versatile color(s)"))
                                            put("whyNeeded", stringSchema("Concise 1-2 sentences explaining what gap this fills"))
                                            put("pairsWellWithIds", intArraySchema("Existing garment IDs this pairs with"))
                                        }
                                    )
                                    put(
                                        "required",
                                        JsonArray(
                                            listOf("title", "category", "priority", "colorSuggestion", "whyNeeded", "pairsWellWithIds")
                                                .map { JsonPrimitive(it) }
                                        )
                                    )
                                }
                            )
                        }
                    )
                    put("overrepresentedAreas", stringArraySchema("Categories or colors they already have plenty of"))
                    put("seasonalNotes", stringSchema("1-2 sentences about seasonal readiness and gaps"))
                }
            )
            put(
                "required",
                JsonArray(
                    listOf(
                        "wardrobeScore",
                        "styleSummary",
                        "strengths",
                        "missingEssentials",
                        "overrepresentedAreas",
                        "seasonalNotes"
                    ).map { JsonPrimitive(it) }
                )
            )
        }

        private val PURCHASE_EVAL_SCHEMA: JsonObject = buildJsonObject {
            put("type", "OBJECT")
            put(
                "properties",
                buildJsonObject {
                    put("verdict", enumSchema(listOf("BUY", "CONSIDER", "SKIP"), "Purchase recommendation"))
                    put(
                        "compatibilityScore",
                        buildJsonObject {
                            put("type", "INTEGER")
                            put("description", "How well it integrates with the closet, 0 to 100")
                        }
                    )
                    put(
                        "duplicateWarning",
                        buildJsonObject {
                            put("type", "BOOLEAN")
                            put("description", "True if user already owns a very similar item")
                        }
                    )
                    put("similarItemIds", intArraySchema("Existing garment IDs that are similar/duplicates"))
                    put("matchingItemIds", intArraySchema("Existing garment IDs that pair nicely with this item"))
                    put(
                        "estimatedNewOutfits",
                        buildJsonObject {
                            put("type", "INTEGER")
                            put("description", "Estimated number of new wearable outfit combinations unlocked")
                        }
                    )
                    put("reasoning", stringSchema("2-3 concise sentences explaining the verdict honestly"))
                    put("detectedItem", GARMENT_TAG_SCHEMA)
                }
            )
            put(
                "required",
                JsonArray(
                    listOf(
                        "verdict",
                        "compatibilityScore",
                        "duplicateWarning",
                        "similarItemIds",
                        "matchingItemIds",
                        "estimatedNewOutfits",
                        "reasoning",
                        "detectedItem"
                    ).map { JsonPrimitive(it) }
                )
            )
        }

        private fun stringSchema(description: String): JsonObject = buildJsonObject {
            put("type", "STRING")
            put("description", description)
        }

        private fun intArraySchema(description: String): JsonObject = buildJsonObject {
            put("type", "ARRAY")
            put("items", buildJsonObject { put("type", "INTEGER") })
            put("description", description)
        }

        private fun stringArraySchema(description: String): JsonObject = buildJsonObject {
            put("type", "ARRAY")
            put("items", buildJsonObject { put("type", "STRING") })
            put("description", description)
        }

        private fun enumSchema(values: List<String>, description: String): JsonObject = buildJsonObject {
            put("type", "STRING")
            put("format", "enum")
            put("enum", JsonArray(values.map { JsonPrimitive(it) }))
            put("description", description)
        }

        internal fun stripMarkdownFences(text: String): String {
            val trimmed = text.trim()
            if (!trimmed.startsWith("```")) return trimmed
            return trimmed
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        }

        internal fun parsePackingList(
            rawText: String,
            validIds: Set<Long>
        ): PackingListResult {
            val cleaned = stripMarkdownFences(rawText)
            val parsed = runCatching {
                json.decodeFromString<PackingListResult>(cleaned)
            }.getOrElse { error ->
                throw GeminiServiceException(
                    message = "Failed to parse packing list JSON: ${error.message}",
                    cause = error
                )
            }

            val dayPlans = parsed.dayPlans.map { day ->
                day.copy(
                    dayLabel = day.dayLabel.trim().ifBlank { "Day" },
                    outfitName = day.outfitName.trim().ifBlank { "Travel Look" },
                    itemIds = day.itemIds.distinct().filter { it in validIds }
                )
            }
            val packedIds = (parsed.packedItemIds + dayPlans.flatMap { it.itemIds })
                .distinct()
                .filter { it in validIds }
            return parsed.copy(
                summary = parsed.summary.trim(),
                packedItemIds = packedIds,
                dayPlans = dayPlans,
                packingTips = parsed.packingTips.map { it.trim() }.filter { it.isNotBlank() }
            )
        }

        internal fun parseWardrobeAnalysis(
            rawText: String,
            validIds: Set<Long>
        ): WardrobeAnalysisResult {
            val cleaned = stripMarkdownFences(rawText)
            val parsed = runCatching {
                json.decodeFromString<WardrobeAnalysisResult>(cleaned)
            }.getOrElse { error ->
                throw GeminiServiceException(
                    message = "Failed to parse wardrobe gap analysis JSON: ${error.message}",
                    cause = error
                )
            }

            val normalizedItems = parsed.missingEssentials.map { gap ->
                val normalizedPriority = when (gap.priority.trim().uppercase()) {
                    "HIGH", "MEDIUM", "LOW" -> gap.priority.trim().uppercase()
                    else -> "MEDIUM"
                }
                gap.copy(
                    title = gap.title.trim().ifBlank { "Wardrobe Essential" },
                    category = GarmentCategory.fromStringOrDefault(gap.category).name,
                    priority = normalizedPriority,
                    colorSuggestion = gap.colorSuggestion.trim().ifBlank { "Neutral" },
                    whyNeeded = gap.whyNeeded.trim(),
                    pairsWellWithIds = gap.pairsWellWithIds.distinct().filter { it in validIds }
                )
            }
            return parsed.copy(
                wardrobeScore = parsed.wardrobeScore.coerceIn(0, 100),
                styleSummary = parsed.styleSummary.trim(),
                strengths = parsed.strengths.map { it.trim() }.filter { it.isNotBlank() },
                missingEssentials = normalizedItems,
                overrepresentedAreas = parsed.overrepresentedAreas.map { it.trim() }.filter { it.isNotBlank() },
                seasonalNotes = parsed.seasonalNotes.trim()
            )
        }

        internal fun parsePurchaseEvaluation(
            rawText: String,
            validIds: Set<Long>
        ): PurchaseEvaluationResult {
            val cleaned = stripMarkdownFences(rawText)
            val parsed = runCatching {
                json.decodeFromString<PurchaseEvaluationResult>(cleaned)
            }.getOrElse { error ->
                throw GeminiServiceException(
                    message = "Failed to parse purchase evaluation JSON: ${error.message}",
                    cause = error
                )
            }
            val normalizedVerdict = when (parsed.verdict.trim().uppercase()) {
                "BUY", "CONSIDER", "SKIP" -> parsed.verdict.trim().uppercase()
                else -> "CONSIDER"
            }
            return parsed.copy(
                verdict = normalizedVerdict,
                compatibilityScore = parsed.compatibilityScore.coerceIn(0, 100),
                similarItemIds = parsed.similarItemIds.distinct().filter { it in validIds },
                matchingItemIds = parsed.matchingItemIds.distinct().filter { it in validIds },
                estimatedNewOutfits = parsed.estimatedNewOutfits.coerceAtLeast(0),
                reasoning = parsed.reasoning.trim(),
                detectedItem = parsed.detectedItem.normalized()
            )
        }

        internal fun extractResponseText(rawBody: String): String {
            val parsed = runCatching {
                json.decodeFromString<GeminiGenerateContentResponse>(rawBody)
            }.getOrElse { error ->
                throw GeminiServiceException(
                    message = "Failed to decode Gemini response: ${error.message}",
                    cause = error
                )
            }

            val parts = parsed.candidates.firstOrNull()?.content?.parts.orEmpty()
            val text = parts
                .filter { it.thought != true }
                .mapNotNull { it.text }
                .joinToString("")
                .trim()

            if (text.isEmpty()) {
                val blockReason = parsed.promptFeedback?.blockReason
                val message = if (!blockReason.isNullOrBlank()) {
                    "Gemini blocked the response ($blockReason)."
                } else {
                    "Gemini returned an empty response."
                }
                throw GeminiServiceException(message = message)
            }
            return text
        }

        internal fun parseApiError(statusCode: Int, rawBody: String): GeminiHttpException {
            val envelope = runCatching {
                json.decodeFromString<GeminiErrorEnvelope>(rawBody)
            }.getOrNull()
            val errorBody = envelope?.error
            val status = errorBody?.status?.takeIf { it.isNotBlank() } ?: "HTTP_$statusCode"
            val message = errorBody?.message?.takeIf { it.isNotBlank() }
                ?: rawBody.trim().take(240).ifBlank { "Request failed with HTTP $statusCode." }
            return GeminiHttpException(code = statusCode, status = status, message = message)
        }

        internal fun isRateLimitError(throwable: Throwable): Boolean {
            if (throwable is GeminiHttpException && throwable.code == 429) return true
            val msg = throwable.message.orEmpty()
            return msg.contains("429") || msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true)
        }

        internal fun isAuthError(throwable: Throwable): Boolean {
            if (throwable is GeminiHttpException && (throwable.code == 401 || throwable.code == 403)) {
                return true
            }
            if (throwable is GeminiServiceException && (throwable.statusCode == 401 || throwable.statusCode == 403)) {
                return true
            }
            val msg = throwable.message.orEmpty()
            return msg.contains("API_KEY_INVALID", ignoreCase = true) ||
                msg.contains("API key not valid", ignoreCase = true)
        }

        internal suspend fun <T> executeWith429Backoff(
            maxRetries: Int = 4,
            initialDelayMs: Long = 4_000L,
            maxDelayMs: Long = 60_000L,
            delayFn: suspend (Long) -> Unit = { delay(it) },
            onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null,
            block: suspend () -> T
        ): T {
            var attempt = 0
            while (true) {
                try {
                    return block()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (error: Throwable) {
                    if (isRateLimitError(error)) {
                        if (attempt >= maxRetries) {
                            throw GeminiRateLimitException(
                                message = "Gemini API rate limit (HTTP 429) exceeded after ${attempt + 1} attempts.",
                                cause = error
                            )
                        }
                        val waitMs = min(maxDelayMs, initialDelayMs * (1L shl attempt))
                        attempt++
                        onRetry?.invoke(attempt, waitMs)
                        delayFn(waitMs)
                    } else if (error is GeminiHttpException) {
                        throw GeminiServiceException(
                            statusCode = error.code,
                            message = error.message ?: "Gemini API error (${error.code}).",
                            cause = error
                        )
                    } else {
                        throw error
                    }
                }
            }
        }
    }
}
