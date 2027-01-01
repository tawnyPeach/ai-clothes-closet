package com.aicloset.app.data.ai

import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentFit
import com.aicloset.app.domain.model.GarmentFormality
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.SupportedGeminiModels
import com.aicloset.app.domain.model.WeatherSnapshot
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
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
 * Isolates all calls to the official Gemini Developer REST API (v1beta generateContent).
 *
 * Calling the REST API via Ktor allows user-supplied API keys stored locally in DataStore
 * (BYOK, no backend server) to work on Android without hitting google-genai-kotlin-android's
 * hardcoded runtime block against client-side API keys.
 */
class GeminiStylistService(
    private val httpClient: HttpClient = createDefaultHttpClient()
) : Closeable {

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
        val encodedImage = Base64.getEncoder().encodeToString(imageBytes)

        val request = GeminiGenerateContentRequest(
            systemInstruction = GeminiContentDto(
                parts = listOf(GeminiPartDto(text = TAGGING_SYSTEM_INSTRUCTION))
            ),
            contents = listOf(
                GeminiContentDto(
                    role = "user",
                    parts = listOf(
                        GeminiPartDto(text = TAGGING_PROMPT),
                        GeminiPartDto(
                            inlineData = GeminiBlobDto(
                                mimeType = mimeType,
                                data = encodedImage
                            )
                        )
                    )
                )
            ),
            generationConfig = GeminiGenerationConfigDto(
                temperature = 0.2,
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

    override fun close() {
        httpClient.close()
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

        private val GARMENT_TAG_SCHEMA: JsonObject = buildJsonObject {
            put("type", "OBJECT")
            put(
                "properties",
                buildJsonObject {
                    put("name", stringSchema("Concise descriptive garment name, e.g. Olive Cotton Overshirt"))
                    put("category", enumSchema(GarmentCategory.entries.map { it.name }, "Top-level garment category"))
                    put("subcategory", stringSchema("Specific lowercase type such as t-shirt, jeans, overshirt, sneakers"))
                    put("primaryColor", stringSchema("Primary color of the garment"))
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
                                            put(
                                                "itemIds",
                                                buildJsonObject {
                                                    put("type", "ARRAY")
                                                    put(
                                                        "items",
                                                        buildJsonObject { put("type", "INTEGER") }
                                                    )
                                                    put("description", "Garment IDs from the provided closet inventory")
                                                }
                                            )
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

        private fun stringSchema(description: String): JsonObject = buildJsonObject {
            put("type", "STRING")
            put("description", description)
        }

        private fun enumSchema(values: List<String>, description: String): JsonObject = buildJsonObject {
            put("type", "STRING")
            put("format", "enum")
            put("enum", JsonArray(values.map { JsonPrimitive(it) }))
            put("description", description)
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
