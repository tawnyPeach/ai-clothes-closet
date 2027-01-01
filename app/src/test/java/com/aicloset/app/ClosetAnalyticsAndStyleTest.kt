package com.aicloset.app

import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.StyleFeedbackEntity
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.usecase.ClosetAnalyticsCalculator
import com.aicloset.app.domain.usecase.StyleProfileBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClosetAnalyticsAndStyleTest {

    @Test
    fun analyticsCalculator_computesCountsCostPerWearAndRediscovery() {
        val now = 100L * 24L * 60L * 60L * 1000L
        val twentyDaysAgo = now - (20L * 24L * 60L * 60L * 1000L)
        val twoDaysAgo = now - (2L * 24L * 60L * 60L * 1000L)

        val garments = listOf(
            sampleGarment(id = 1, name = "Olive Overshirt", category = "OUTERWEAR", color = "Olive", wearCount = 5, price = 500.0, lastWornAt = twoDaysAgo),
            sampleGarment(id = 2, name = "Black Jeans", category = "BOTTOM", color = "Black", wearCount = 2, price = 400.0, lastWornAt = twentyDaysAgo),
            sampleGarment(id = 3, name = "White Tee", category = "TOP", color = "White", wearCount = 0, price = null, lastWornAt = null),
            sampleGarment(id = 4, name = "Heavy Coat", category = "OUTERWEAR", color = "Black", section = ClosetSection.SEASONAL_STORAGE, wearCount = 1, price = 900.0, lastWornAt = twentyDaysAgo),
            sampleGarment(id = 5, name = "Suede Loafers", category = "SHOES", color = "Brown", section = ClosetSection.WISHLIST, wearCount = 0, price = 800.0, lastWornAt = null)
        )

        val stats = ClosetAnalyticsCalculator.calculate(garments, nowMillis = now)

        assertEquals(5, stats.totalCount)
        assertEquals(3, stats.activeCount)
        assertEquals(1, stats.seasonalCount)
        assertEquals(1, stats.wishlistCount)
        assertEquals(2, stats.categoryCounts[GarmentCategory.OUTERWEAR])
        assertEquals(4, stats.seasonCounts[GarmentSeason.AUTUMN])
        assertEquals(1800.0, stats.totalWardrobeValue, 0.001)
        assertEquals(3, stats.pricedItemsCount)
        // Best value: Olive Overshirt = 100.0/wear, Black Jeans = 200.0/wear, Heavy Coat = 900.0/wear
        assertEquals(1L, stats.bestValueItems.first().garment.id)
        assertEquals(100.0, stats.bestValueItems.first().costPerWear, 0.001)
        assertEquals(1L, stats.mostWornItems.first().id)
        // Rediscovery includes active items worn 0 times or >14 days ago (id 3 and id 2)
        val rediscoveryIds = stats.rediscoveryItems.map { it.id }.toSet()
        assertEquals(setOf(2L, 3L), rediscoveryIds)
    }

    @Test
    fun styleProfileBuilder_formatsManualNotesLikesAndDislikes() {
        val g1 = sampleGarment(id = 1, name = "Olive Overshirt", category = "OUTERWEAR", color = "Olive")
        val g2 = sampleGarment(id = 2, name = "Navy Chinos", category = "BOTTOM", color = "Navy")
        val feedback = listOf(
            StyleFeedbackEntity(outfitName = "Weekend Walk", itemIds = listOf(1L, 2L), isPositive = true),
            StyleFeedbackEntity(outfitName = "Hot Layer", itemIds = listOf(1L), isPositive = false, reason = "Too warm")
        )

        val summary = StyleProfileBuilder.buildStyleProfileSummary(
            styleNotes = "Relaxed earth tones",
            feedback = feedback,
            garmentsById = mapOf(1L to g1, 2L to g2)
        )

        assertTrue(summary.contains("Relaxed earth tones"))
        assertTrue(summary.contains("Weekend Walk"))
        assertTrue(summary.contains("Olive Overshirt, Navy Chinos"))
        assertTrue(summary.contains("Hot Layer"))
        assertTrue(summary.contains("Too warm"))
    }

    @Test
    fun laundryReset_preservesLifetimeStatsAndCostPerWear() {
        val now = 100L * 24L * 60L * 60L * 1000L
        val yesterday = now - (1L * 24L * 60L * 60L * 1000L)

        // Simulates a T-shirt that was worn 6 times lifetime, then washed (wearCount reset to 0)
        val washedTee = sampleGarment(
            id = 10,
            name = "Washed White Tee",
            category = "TOP",
            color = "White",
            wearCount = 0,
            totalWearCount = 6,
            price = 300.0,
            lastWornAt = yesterday
        )

        val stats = ClosetAnalyticsCalculator.calculate(listOf(washedTee), nowMillis = now)

        assertEquals(1, stats.bestValueItems.size)
        assertEquals(50.0, stats.bestValueItems.first().costPerWear, 0.001)
        assertEquals(10L, stats.mostWornItems.first().id)
        assertTrue("Recently worn washed tee must not be flagged as unworn rediscovery", stats.rediscoveryItems.isEmpty())
    }

    private fun sampleGarment(
        id: Long,
        name: String,
        category: String,
        color: String,
        section: ClosetSection = ClosetSection.ACTIVE,
        wearCount: Int = 0,
        totalWearCount: Int = wearCount,
        price: Double? = null,
        lastWornAt: Long? = null
    ) = GarmentEntity(
        id = id,
        imagePath = "/files/$id.png",
        originalImagePath = "/files/orig_$id.png",
        name = name,
        category = category,
        subcategory = category.lowercase(),
        primaryColor = color,
        material = "Cotton",
        formality = "CASUAL",
        seasons = listOf("AUTUMN"),
        fit = "REGULAR",
        wearCount = wearCount,
        totalWearCount = totalWearCount,
        maxWearsBeforeWash = 4,
        lastWornAt = lastWornAt,
        closetSection = section.name,
        price = price
    )
}
