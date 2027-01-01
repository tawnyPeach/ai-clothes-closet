package com.aicloset.app

import com.aicloset.app.data.ai.GeminiRateLimitException
import com.aicloset.app.data.ai.GeminiServiceException
import com.aicloset.app.data.ai.GeminiStylistService
import com.google.genai.kotlin.ClientException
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
                throw ClientException(429, "RESOURCE_EXHAUSTED", "Quota exceeded")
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
                throw ClientException(429, "RESOURCE_EXHAUSTED", "Still throttled")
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
                throw ClientException(401, "UNAUTHENTICATED", "API key not valid")
            }
            fail("Expected GeminiServiceException")
        } catch (expected: GeminiServiceException) {
            assertEquals(1, calls)
            assertTrue(recordedDelays.isEmpty())
            assertEquals(401, expected.statusCode)
        }
    }
}
