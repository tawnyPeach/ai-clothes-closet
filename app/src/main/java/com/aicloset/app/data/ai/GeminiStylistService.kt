package com.aicloset.app.data.ai

import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentFit
import com.aicloset.app.domain.model.GarmentFormality
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.SupportedGeminiModels
import com.aicloset.app.domain.model.WeatherSnapshot
import com.google.genai.kotlin.Client
import com.google.genai.kotlin.GenAiApiException
import com.google.genai.kotlin.types.Blob
import com.google.genai.kotlin.types.Content
import com.google.genai.kotlin.types.GenerateContentConfig
import com.google.genai.kotlin.types.HttpOptions
import com.google.genai.kotlin.types.Part
import com.google.genai.kotlin.types.Schema
import com.google.genai.kotlin.types.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.min

/**
 * Isolates all calls to the official Google Gen AI Kotlin SDK.
 */
class GeminiStylistService {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun analyzeGarmentImage(
        apiKey: String,
        model: String,
        imageBytes: ByteArray,
        mimeType: String = "image/png",
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): GarmentTagResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) throw MissingApiKeyException()

        val selectedModel = SupportedGeminiModels.normalize(model)

        executeWith429Backoff(onRetry = onRetry) {
            Client(
                apiKey = trimmedKey,
                httpOptions = HttpOptions(timeout = REQUEST_TIMEOUT_MS)
            ).use { client ->
                val content = Content(
                    role = "user",
                    parts = listOf(
                        Part(text = TAGGING_PROMPT),
                        Part(inlineData = Blob(mimeType = mimeType, data = imageBytes))
                    )
                )
                val config = GenerateContentConfig(
                    systemInstruction = Content.fromText(TAGGING_SYSTEM_INSTRUCTION),
                    temperature = 0.2,
                    responseMimeType = "application/json",
                    responseSchema = GARMENT_TAG_SCHEMA
                )
                val response = client.models.generateContent(
                    model = selectedModel,
                    content = content,
                    config = config
                )
                val rawText = response.text?.trim()
                    ?: throw GeminiServiceException(message = "Gemini returned an empty garment analysis.")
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
        }
    }

    suspend fun suggestOutfits(
        apiKey: String,
        model: String,
        wearableGarments: List<GarmentEntity>,
        weather: WeatherSnapshot?,
        occasion: String,
        onRetry: ((attempt: Int, waitMs: Long) -> Unit)? = null
    ): List<OutfitSuggestionDto> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) throw MissingApiKeyException()
        if (wearableGarments.isEmpty()) {
            throw GeminiServiceException(message = "No clean or wearable items are available in your closet.")
        }

        val selectedModel = SupportedGeminiModels.normalize(model)
        val validIds = wearableGarments.map { it.id }.toSet()

        val inventoryJson = json.encodeToString(
            wearableGarments.map { item ->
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

        val weatherSummary = if (weather != null) {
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

        val cleanOccasion = occasion.trim().ifBlank { "Everyday versatile styling" }
        val prompt = """
            Suggest exactly 3 complete, distinct outfits using ONLY garment IDs from the closet inventory below.
            If the closet has fewer items in a category, make the best realistic combinations possible using available IDs.

            Occasion / vibe: $cleanOccasion
            Weather: $weatherSummary

            Closet inventory (CLEAN & WORN items only):
            $inventoryJson

            Rules:
            - Every itemId MUST exist in the closet inventory above.
            - Prefer matching categories sensibly (e.g., TOP + BOTTOM + SHOES, plus OUTERWEAR/ACCESSORY when weather calls for layering).
            - Keep each outfit's reasoning to 2 concise sentences covering color harmony, weather fit, and layering.
        """.trimIndent()

        executeWith429Backoff(onRetry = onRetry) {
            Client(
                apiKey = trimmedKey,
                httpOptions = HttpOptions(timeout = REQUEST_TIMEOUT_MS)
            ).use { client ->
                val config = GenerateContentConfig(
                    systemInstruction = Content.fromText(STYLIST_SYSTEM_INSTRUCTION),
                    temperature = 0.7,
                    responseMimeType = "application/json",
                    responseSchema = OUTFITS_SCHEMA
                )
                val response = client.models.generateContent(
                    model = selectedModel,
                    text = prompt,
                    config = config
                )
                val rawText = response.text?.trim()
                    ?: throw GeminiServiceException(message = "Gemini returned empty outfit suggestions.")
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
        }
    }

    private fun stripMarkdownFences(text: String): String {
        val trimmed = text.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    private fun formatTemp(value: Double): String =
        String.format(Locale.US, "%.1f°C", value)

    companion object {
        private const val REQUEST_TIMEOUT_MS = 60_000
        const val BATCH_IMPORT_DELAY_MS = 4_000L

        private const val TAGGING_SYSTEM_INSTRUCTION =
            "You are a precise fashion cataloging assistant. Inspect a single garment photo and return only valid JSON matching the provided schema."

        private val TAGGING_PROMPT = """
            Analyze the garment in this image and extract accurate wardrobe metadata:
            - name: concise descriptive title (e.g., "Olive Cotton Overshirt", "White Leather Sneakers").
            - category: one of TOP, BOTTOM, OUTERWEAR, SHOES, ACCESSORY.
            - subcategory: specific lowercase garment type (e.g., "t-shirt", "jeans", "overshirt", "sneakers", "hoodie", "loafers", "cap").
            - primaryColor: main visible color name (e.g., "Olive", "Navy", "Off-White", "Charcoal").
            - secondaryColor: secondary accent/pattern color if prominent, otherwise null.
            - material: best estimate of primary fabric/material (e.g., "Cotton", "Denim", "Wool", "Leather", "Linen").
            - formality: one of CASUAL, SMART_CASUAL, FORMAL, SPORT.
            - seasons: list of applicable seasons from SPRING, SUMMER, AUTUMN, WINTER.
            - fit: one of SLIM, REGULAR, RELAXED, OVERSIZED.
        """.trimIndent()

        private const val STYLIST_SYSTEM_INSTRUCTION =
            "You are a sharp personal wardrobe stylist. Always return valid JSON matching the schema with exactly 3 wearable outfit suggestions. Keep each reasoning to 2 concise sentences covering color harmony, weather fit, and layering."

        private val GARMENT_TAG_SCHEMA = Schema(
            type = Type.OBJECT,
            properties = mapOf(
                "name" to Schema(
                    type = Type.STRING,
                    description = "Concise descriptive garment name, e.g. Olive Cotton Overshirt"
                ),
                "category" to Schema(
                    type = Type.STRING,
                    format = "enum",
                    enum = GarmentCategory.entries.map { it.name },
                    description = "Top-level garment category"
                ),
                "subcategory" to Schema(
                    type = Type.STRING,
                    description = "Specific lowercase type such as t-shirt, jeans, overshirt, sneakers"
                ),
                "primaryColor" to Schema(
                    type = Type.STRING,
                    description = "Primary color of the garment"
                ),
                "secondaryColor" to Schema(
                    type = Type.STRING,
                    nullable = true,
                    description = "Secondary color if clearly visible, otherwise null"
                ),
                "material" to Schema(
                    type = Type.STRING,
                    description = "Likely primary fabric or material"
                ),
                "formality" to Schema(
                    type = Type.STRING,
                    format = "enum",
                    enum = GarmentFormality.entries.map { it.name },
                    description = "Formality level"
                ),
                "seasons" to Schema(
                    type = Type.ARRAY,
                    items = Schema(
                        type = Type.STRING,
                        format = "enum",
                        enum = GarmentSeason.entries.map { it.name }
                    ),
                    description = "Applicable seasons for this garment"
                ),
                "fit" to Schema(
                    type = Type.STRING,
                    format = "enum",
                    enum = GarmentFit.entries.map { it.name },
                    description = "Garment silhouette or fit"
                )
            ),
            required = listOf(
                "name",
                "category",
                "subcategory",
                "primaryColor",
                "material",
                "formality",
                "seasons",
                "fit"
            )
        )

        private val OUTFITS_SCHEMA = Schema(
            type = Type.OBJECT,
            properties = mapOf(
                "outfits" to Schema(
                    type = Type.ARRAY,
                    minItems = 1,
                    maxItems = 3,
                    description = "Exactly 3 curated outfits",
                    items = Schema(
                        type = Type.OBJECT,
                        properties = mapOf(
                            "outfitName" to Schema(
                                type = Type.STRING,
                                description = "Short memorable name for the outfit"
                            ),
                            "itemIds" to Schema(
                                type = Type.ARRAY,
                                items = Schema(type = Type.INTEGER),
                                description = "Garment IDs from the provided closet inventory"
                            ),
                            "reasoning" to Schema(
                                type = Type.STRING,
                                description = "Two concise sentences on color harmony, weather fit, and layering"
                            )
                        ),
                        required = listOf("outfitName", "itemIds", "reasoning")
                    )
                )
            ),
            required = listOf("outfits")
        )

        internal fun isRateLimitError(throwable: Throwable): Boolean {
            if (throwable is GenAiApiException && throwable.code == 429) return true
            val msg = throwable.message.orEmpty()
            return msg.contains("429") || msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true)
        }

        internal fun isAuthError(throwable: Throwable): Boolean {
            if (throwable is GenAiApiException && (throwable.code == 401 || throwable.code == 403)) {
                return true
            }
            if (throwable is GeminiServiceException && (throwable.statusCode == 401 || throwable.statusCode == 403)) {
                return true
            }
            val msg = throwable.message.orEmpty()
            return msg.contains("API_KEY_INVALID", ignoreCase = true) ||
                msg.contains("API key not valid", ignoreCase = true)
        }

        /**
         * Retries HTTP 429 / RESOURCE_EXHAUSTED responses with exponential backoff.
         * Non-429 errors (e.g. invalid API key 401/403 or bad request 400) fail immediately.
         */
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
                    } else if (error is GenAiApiException) {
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
