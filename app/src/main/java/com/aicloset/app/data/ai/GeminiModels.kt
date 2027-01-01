package com.aicloset.app.data.ai

import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentFit
import com.aicloset.app.domain.model.GarmentFormality
import com.aicloset.app.domain.model.GarmentSeason
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class GarmentTagResult(
    val name: String = "Clothing Item",
    val category: String = GarmentCategory.TOP.name,
    val subcategory: String = "garment",
    val primaryColor: String = "Neutral",
    val secondaryColor: String? = null,
    val material: String = "Cotton",
    val formality: String = GarmentFormality.CASUAL.name,
    val seasons: List<String> = emptyList(),
    val fit: String = GarmentFit.REGULAR.name
) {
    fun normalized(): GarmentTagResult {
        val safeCategory = GarmentCategory.fromStringOrDefault(category)
        val safeFormality = GarmentFormality.fromStringOrDefault(formality)
        val safeFit = GarmentFit.fromStringOrDefault(fit)
        val safeSeasons = seasons
            .mapNotNull { GarmentSeason.fromStringOrNull(it)?.name }
            .distinct()
            .ifEmpty {
                listOf(
                    GarmentSeason.SPRING.name,
                    GarmentSeason.AUTUMN.name
                )
            }
        val cleanName = name.trim().ifBlank {
            "${primaryColor.trim().ifBlank { "Classic" }} ${subcategory.trim().ifBlank { safeCategory.displayName }}"
        }
        val cleanSecondary = secondaryColor?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true) && !it.equals("none", ignoreCase = true)
        }
        return copy(
            name = cleanName,
            category = safeCategory.name,
            subcategory = subcategory.trim().lowercase().ifBlank { safeCategory.displayName.lowercase() },
            primaryColor = primaryColor.trim().ifBlank { "Neutral" },
            secondaryColor = cleanSecondary,
            material = material.trim().ifBlank { "Unknown" },
            formality = safeFormality.name,
            seasons = safeSeasons,
            fit = safeFit.name
        )
    }
}

@Serializable
data class CompactClosetItemDto(
    val id: Long,
    val name: String,
    val category: String,
    val subcategory: String,
    val primaryColor: String,
    val secondaryColor: String? = null,
    val material: String,
    val formality: String,
    val seasons: List<String>,
    val fit: String,
    val status: String
)

@Serializable
data class OutfitSuggestionDto(
    val outfitName: String = "Daily Outfit",
    val itemIds: List<Long> = emptyList(),
    val reasoning: String = ""
)

@Serializable
data class OutfitSuggestionsResponse(
    val outfits: List<OutfitSuggestionDto> = emptyList()
)

// Internal DTOs matching the official Gemini Developer REST API (v1beta/models/{model}:generateContent)

@Serializable
internal data class GeminiGenerateContentRequest(
    val systemInstruction: GeminiContentDto? = null,
    val contents: List<GeminiContentDto>,
    val generationConfig: GeminiGenerationConfigDto? = null
)

@Serializable
internal data class GeminiContentDto(
    val role: String? = null,
    val parts: List<GeminiPartDto> = emptyList()
)

@Serializable
internal data class GeminiPartDto(
    val text: String? = null,
    val inlineData: GeminiBlobDto? = null,
    val thought: Boolean? = null
)

@Serializable
internal data class GeminiBlobDto(
    val mimeType: String,
    val data: String
)

@Serializable
internal data class GeminiGenerationConfigDto(
    val temperature: Double? = null,
    val responseMimeType: String? = null,
    val responseSchema: JsonObject? = null
)

@Serializable
internal data class GeminiGenerateContentResponse(
    val candidates: List<GeminiCandidateDto> = emptyList(),
    val promptFeedback: GeminiPromptFeedbackDto? = null
)

@Serializable
internal data class GeminiCandidateDto(
    val content: GeminiContentDto? = null,
    val finishReason: String? = null
)

@Serializable
internal data class GeminiPromptFeedbackDto(
    val blockReason: String? = null
)

@Serializable
internal data class GeminiErrorEnvelope(
    val error: GeminiErrorBody? = null
)

@Serializable
internal data class GeminiErrorBody(
    val code: Int? = null,
    val message: String? = null,
    val status: String? = null
)

class GeminiHttpException(
    val code: Int,
    val status: String,
    message: String
) : RuntimeException("$code $status: $message")

class MissingApiKeyException(
    message: String = "Please add your Gemini API key in Settings before using AI features."
) : IllegalStateException(message)

class GeminiRateLimitException(
    message: String = "Gemini API rate limit (HTTP 429) reached. Please wait a moment and try again.",
    cause: Throwable? = null
) : RuntimeException(message, cause)

class GeminiServiceException(
    val statusCode: Int? = null,
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)
