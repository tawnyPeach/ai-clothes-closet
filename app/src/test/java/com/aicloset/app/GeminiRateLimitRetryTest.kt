package com.aicloset.app

import com.aicloset.app.data.ai.GeminiHttpException
import com.aicloset.app.data.ai.GeminiRateLimitException
import com.aicloset.app.data.ai.GeminiServiceException
import com.aicloset.app.data.ai.GeminiStylistService
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GeminiRateLimitRetryTest {

    @Test
    fun executeWith429Backoff_retriesWithExponentialDelaysThenSucceeds() = runTest {
        val recordedDelays = mutableListOf<Long>()
        val recordedAttempts = mutableListOf<Int>()
        var calls = 0

        val result = GeminiStylistService.executeWith429Backoff(
            maxRetries = 4,
            initialDelayMs = 4_000L,
            maxDelayMs = 60_000L,
            delayFn = { waitMs -> recordedDelays.add(waitMs) },
            onRetry = { attempt, _ -> recordedAttempts.add(attempt) }
        ) {
            calls++
            if (calls <= 3) {
                throw GeminiHttpException(429, "RESOURCE_EXHAUSTED", "Quota exceeded")
            }
            "ok"
        }

        assertEquals("ok", result)
        assertEquals(4, calls)
        assertEquals(listOf(1, 2, 3), recordedAttempts)
        assertEquals(listOf(4_000L, 8_000L, 16_000L), recordedDelays)
    }

    @Test
    fun executeWith429Backoff_throwsRateLimitExceptionAfterMaxRetries() = runTest {
        var calls = 0
        val recordedDelays = mutableListOf<Long>()

        try {
            GeminiStylistService.executeWith429Backoff(
                maxRetries = 2,
                initialDelayMs = 2_000L,
                maxDelayMs = 10_000L,
                delayFn = { recordedDelays.add(it) }
            ) {
                calls++
                throw GeminiHttpException(429, "RESOURCE_EXHAUSTED", "Still throttled")
            }
            fail("Expected GeminiRateLimitException")
        } catch (expected: GeminiRateLimitException) {
            assertEquals(3, calls)
            assertEquals(listOf(2_000L, 4_000L), recordedDelays)
            assertTrue(expected.message.orEmpty().contains("429"))
        }
    }

    @Test
    fun executeWith429Backoff_failsImmediatelyOnAuthErrors() = runTest {
        var calls = 0
        val recordedDelays = mutableListOf<Long>()

        try {
            GeminiStylistService.executeWith429Backoff(
                maxRetries = 4,
                initialDelayMs = 4_000L,
                delayFn = { recordedDelays.add(it) }
            ) {
                calls++
                throw GeminiHttpException(401, "UNAUTHENTICATED", "API key not valid")
            }
            fail("Expected GeminiServiceException")
        } catch (expected: GeminiServiceException) {
            assertEquals(1, calls)
            assertTrue(recordedDelays.isEmpty())
            assertEquals(401, expected.statusCode)
        }
    }

    @Test
    fun extractResponseText_skipsThinkingPartsAndConcatenatesJsonOutput() {
        val rawBody = """
            {
              "candidates": [
                {
                  "content": {
                    "role": "model",
                    "parts": [
                      { "thought": true, "text": "Let me inspect the shirt color..." },
                      { "text": "{\"name\":\"Olive " },
                      { "text": "Overshirt\"}" }
                    ]
                  },
                  "finishReason": "STOP"
                }
              ]
            }
        """.trimIndent()

        assertEquals(
            "{\"name\":\"Olive Overshirt\"}",
            GeminiStylistService.extractResponseText(rawBody)
        )
    }

    @Test
    fun parseApiError_extractsStatusAndMessageFromGoogleApiEnvelope() {
        val body429 = """
            {
              "error": {
                "code": 429,
                "message": "Resource has been exhausted.",
                "status": "RESOURCE_EXHAUSTED"
              }
            }
        """.trimIndent()
        val ex429 = GeminiStylistService.parseApiError(429, body429)
        assertEquals(429, ex429.code)
        assertEquals("RESOURCE_EXHAUSTED", ex429.status)
        assertTrue(ex429.message.orEmpty().contains("Resource has been exhausted."))

        val body401 = """
            {
              "error": {
                "code": 401,
                "message": "API key not valid.",
                "status": "UNAUTHENTICATED"
              }
            }
        """.trimIndent()
        val ex401 = GeminiStylistService.parseApiError(401, body401)
        assertEquals(401, ex401.code)
        assertTrue(GeminiStylistService.isAuthError(ex401))
    }

    @Test
    fun parseWardrobeAnalysis_clampsScoreFiltersInvalidIdsAndNormalizesPriority() {
        val raw = """
            ```json
            {
              "wardrobeScore": 140,
              "styleSummary": "Clean casual rotation.",
              "strengths": ["Strong neutrals"],
              "missingEssentials": [
                {
                  "title": "Navy Blazer",
                  "category": "outerwear",
                  "priority": "urgent",
                  "colorSuggestion": "Navy",
                  "whyNeeded": "Elevates smart casual looks.",
                  "pairsWellWithIds": [1, 999, 2, 1]
                }
              ],
              "overrepresentedAreas": ["White tees"],
              "seasonalNotes": "Light on winter knits."
            }
            ```
        """.trimIndent()

        val result = GeminiStylistService.parseWardrobeAnalysis(raw, validIds = setOf(1L, 2L))
        assertEquals(100, result.wardrobeScore)
        assertEquals(1, result.missingEssentials.size)
        assertEquals("OUTERWEAR", result.missingEssentials[0].category)
        assertEquals("MEDIUM", result.missingEssentials[0].priority)
        assertEquals(listOf(1L, 2L), result.missingEssentials[0].pairsWellWithIds)
    }

    @Test
    fun parsePurchaseEvaluation_normalizesVerdictClampsScoreAndFiltersIds() {
        val raw = """
            {
              "verdict": "buy",
              "compatibilityScore": -10,
              "duplicateWarning": false,
              "similarItemIds": [99],
              "matchingItemIds": [3, 4, 888],
              "estimatedNewOutfits": 5,
              "reasoning": "Fills a key footwear gap.",
              "detectedItem": {
                "name": "Brown Leather Loafers",
                "category": "shoes",
                "subcategory": "Loafers",
                "primaryColor": "Brown",
                "material": "Leather",
                "formality": "smart casual",
                "seasons": ["spring", "fall"],
                "fit": "regular"
              }
            }
        """.trimIndent()

        val result = GeminiStylistService.parsePurchaseEvaluation(raw, validIds = setOf(3L, 4L))
        assertEquals("BUY", result.verdict)
        assertEquals(0, result.compatibilityScore)
        assertEquals(emptyList<Long>(), result.similarItemIds)
        assertEquals(listOf(3L, 4L), result.matchingItemIds)
        assertEquals("SHOES", result.detectedItem.category)
        assertEquals("SMART_CASUAL", result.detectedItem.formality)
    }

    @Test
    fun parsePackingList_deduplicatesAndFiltersIdsAcrossDays() {
        val raw = """
            {
              "summary": "Compact 2-day capsule.",
              "packedItemIds": [1, 77],
              "dayPlans": [
                { "dayLabel": "Day 1", "outfitName": "Arrival", "itemIds": [1, 2, 999] },
                { "dayLabel": "Day 2", "outfitName": "Explore", "itemIds": [2, 3] }
              ],
              "packingTips": ["Roll knits", "  "]
            }
        """.trimIndent()

        val result = GeminiStylistService.parsePackingList(raw, validIds = setOf(1L, 2L, 3L))
        assertEquals(listOf(1L, 2L, 3L), result.packedItemIds)
        assertEquals(listOf(1L, 2L), result.dayPlans[0].itemIds)
        assertEquals(listOf("Roll knits"), result.packingTips)
    }
}
