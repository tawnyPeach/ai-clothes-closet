package com.aicloset.app

import com.aicloset.app.data.ai.GeminiStylistService
import com.aicloset.app.data.local.GarmentImageProcessor
import com.aicloset.app.ui.closet.replaceColorInGarmentName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V211ColorAccuracyTest {

    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    @Test
    fun analyzeArgbColorTelemetry_detectsTaupeWarmUndertone() {
        val w = 40
        val h = 40
        val pixels = IntArray(w * h) { argb(255, 0x8E, 0x83, 0x77) }

        val telemetry = GarmentImageProcessor.analyzeArgbColorTelemetry(pixels, w, h)
        assertNotNull(telemetry)
        assertEquals("#8E8377", telemetry!!.primaryHex)
        assertEquals(0x8E, telemetry.primaryR)
        assertEquals(0x83, telemetry.primaryG)
        assertEquals(0x77, telemetry.primaryB)
        assertTrue(
            "Expected taupe/warm grey-brown undertone, got: ${telemetry.primarySummary}",
            telemetry.primarySummary.contains("taupe", ignoreCase = true) ||
                telemetry.primarySummary.contains("warm grey-brown", ignoreCase = true)
        )
    }

    @Test
    fun analyzeArgbColorTelemetry_distinguishesNavyFromBlack() {
        val w = 40
        val h = 40
        val navyPixels = IntArray(w * h) { argb(255, 0x1B, 0x26, 0x3B) }
        val blackPixels = IntArray(w * h) { argb(255, 0x1B, 0x1B, 0x1D) }

        val navy = GarmentImageProcessor.analyzeArgbColorTelemetry(navyPixels, w, h)
        val black = GarmentImageProcessor.analyzeArgbColorTelemetry(blackPixels, w, h)
        assertNotNull(navy)
        assertNotNull(black)
        assertTrue(
            "Expected navy undertone for #1B263B, got: ${navy!!.primarySummary}",
            navy.primarySummary.contains("navy", ignoreCase = true)
        )
        assertTrue(
            "Expected near-black neutral for #1B1B1D, got: ${black!!.primarySummary}",
            black.primarySummary.contains("near-black", ignoreCase = true)
        )
    }

    @Test
    fun analyzeArgbColorTelemetry_ignoresSemiTransparentEdgeHalo() {
        val w = 40
        val h = 40
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x < 3 || y < 3 || x >= w - 3 || y >= h - 3) {
                // Bright green semi-transparent halo around cutout perimeter
                argb(120, 0x00, 0xFF, 0x00)
            } else {
                // Clean cream interior (#F0EBE1)
                argb(255, 0xF0, 0xEB, 0xE1)
            }
        }

        val telemetry = GarmentImageProcessor.analyzeArgbColorTelemetry(pixels, w, h)
        assertNotNull(telemetry)
        assertEquals("#F0EBE1", telemetry!!.primaryHex)
        assertTrue(
            "Expected cream/off-white undertone, got: ${telemetry.primarySummary}",
            telemetry.primarySummary.contains("cream", ignoreCase = true) ||
                telemetry.primarySummary.contains("off-white", ignoreCase = true)
        )
    }

    @Test
    fun analyzeArgbColorTelemetry_detectsSecondaryAccentColor() {
        val w = 40
        val h = 40
        val pixels = IntArray(w * h) { idx ->
            val y = idx / w
            if (y < 30) {
                argb(255, 0x1E, 0x2A, 0x44) // 75% Navy
            } else {
                argb(255, 0xF5, 0xF5, 0xF5) // 25% White
            }
        }

        val telemetry = GarmentImageProcessor.analyzeArgbColorTelemetry(pixels, w, h)
        assertNotNull(telemetry)
        assertEquals("#1E2A44", telemetry!!.primaryHex)
        assertEquals("#F5F5F5", telemetry.secondaryHex)
        assertTrue(telemetry.secondaryCoveragePct >= 12)
    }

    @Test
    fun buildTaggingPrompt_includesTelemetryAndNuancedColorGuide() {
        val prompt = GeminiStylistService.buildTaggingPrompt(
            hasReferenceImage = true,
            colorTelemetryHint = "Primary measured fabric pixel cluster (~96%): #8E8377 (R=142, G=131, B=119) — warm grey-brown / taupe / greige undertone."
        )

        assertTrue(prompt.contains("Image 1"))
        assertTrue(prompt.contains("Image 2"))
        assertTrue(prompt.contains("#C8CCD0"))
        assertTrue(prompt.contains("#8E8377"))
        assertTrue(prompt.contains("Taupe"))
        assertTrue(prompt.contains("Greige"))
    }

    @Test
    fun replaceColorInGarmentName_updatesColorWordWithoutBreakingCustomTitles() {
        assertEquals(
            "Taupe Oversized Hoodie",
            replaceColorInGarmentName("Grey Oversized Hoodie", "Grey", "Taupe")
        )
        assertEquals(
            "Olive Cotton Overshirt",
            replaceColorInGarmentName("Grey Cotton Overshirt", "grey", "Olive")
        )
        assertEquals(
            "My Favorite Grandpa Jacket",
            replaceColorInGarmentName("My Favorite Grandpa Jacket", "Grey", "Taupe")
        )
        assertEquals(
            "Dark Grey Knit Sweater",
            replaceColorInGarmentName("Warm Grey Knit Sweater", "Warm Grey", "Dark Grey")
        )
    }
}
