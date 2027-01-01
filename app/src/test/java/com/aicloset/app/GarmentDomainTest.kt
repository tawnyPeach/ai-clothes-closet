package com.aicloset.app

import com.aicloset.app.data.ai.GarmentTagResult
import com.aicloset.app.data.local.GarmentConverters
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.GarmentImageProcessor
import com.aicloset.app.data.local.displayImagePath
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentFit
import com.aicloset.app.domain.model.GarmentFormality
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.domain.model.computeNextWearState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GarmentDomainTest {

    @Test
    fun defaultMaxWears_matchesSpecificationPerCategory() {
        assertEquals(1, GarmentCategory.defaultMaxWears("TOP"))
        assertEquals(4, GarmentCategory.defaultMaxWears("BOTTOM"))
        assertEquals(4, GarmentCategory.defaultMaxWears("OUTERWEAR"))
        assertEquals(99, GarmentCategory.defaultMaxWears("SHOES"))
        assertEquals(99, GarmentCategory.defaultMaxWears("ACCESSORY"))
        // Unknown values fall back safely to TOP (1 wear)
        assertEquals(1, GarmentCategory.defaultMaxWears("UNKNOWN"))
    }

    @Test
    fun computeNextWearState_transitionsToWornThenLaundry() {
        val (topWears, topStatus) = computeNextWearState(currentWearCount = 0, maxWearsBeforeWash = 1)
        assertEquals(1, topWears)
        assertEquals(GarmentStatus.IN_LAUNDRY, topStatus)

        val (jeansWear1, jeansStatus1) = computeNextWearState(currentWearCount = 0, maxWearsBeforeWash = 4)
        assertEquals(1, jeansWear1)
        assertEquals(GarmentStatus.WORN, jeansStatus1)

        val (jeansWear4, jeansStatus4) = computeNextWearState(currentWearCount = 3, maxWearsBeforeWash = 4)
        assertEquals(4, jeansWear4)
        assertEquals(GarmentStatus.IN_LAUNDRY, jeansStatus4)
    }

    @Test
    fun garmentConverters_roundTripsSeasonsListAndHandlesCorruptInput() {
        val converters = GarmentConverters()
        val seasons = listOf("SPRING", "AUTUMN", "WINTER")
        val encoded = converters.fromStringList(seasons)
        assertEquals(seasons, converters.toStringList(encoded))
        assertEquals(emptyList<String>(), converters.toStringList(""))
        assertEquals(emptyList<String>(), converters.toStringList("not-valid-json"))
    }

    @Test
    fun garmentTagResult_normalizedCleansEnumsNullSecondaryAndEmptySeasons() {
        val raw = GarmentTagResult(
            name = "  Olive Overshirt  ",
            category = "outerwear",
            subcategory = " Overshirt ",
            primaryColor = " Olive ",
            secondaryColor = "none",
            material = " Cotton ",
            formality = "smart casual",
            seasons = listOf("fall", "SPRING", "invalid"),
            fit = "relaxed"
        )
        val normalized = raw.normalized()

        assertEquals("Olive Overshirt", normalized.name)
        assertEquals(GarmentCategory.OUTERWEAR.name, normalized.category)
        assertEquals("overshirt", normalized.subcategory)
        assertEquals("Olive", normalized.primaryColor)
        assertNull(normalized.secondaryColor)
        assertEquals("Cotton", normalized.material)
        assertEquals(GarmentFormality.SMART_CASUAL.name, normalized.formality)
        assertEquals(listOf(GarmentSeason.AUTUMN.name, GarmentSeason.SPRING.name), normalized.seasons)
        assertEquals(GarmentFit.RELAXED.name, normalized.fit)
    }

    @Test
    fun computeScaledDimensions_respectsAspectRatioAndMaxDimension() {
        assertEquals(768 to 1024, GarmentImageProcessor.computeScaledDimensions(3000, 4000, 1024))
        assertEquals(1024 to 768, GarmentImageProcessor.computeScaledDimensions(4000, 3000, 1024))
        assertEquals(800 to 600, GarmentImageProcessor.computeScaledDimensions(800, 600, 1024))
        assertEquals(1024 to 1024, GarmentImageProcessor.computeScaledDimensions(2048, 2048, 1024))
    }

    @Test
    fun computeInSampleSize_scalesDownLargePhotosByPowersOfTwo() {
        assertEquals(1, GarmentImageProcessor.computeInSampleSize(1200, 900, 1024))
        assertEquals(2, GarmentImageProcessor.computeInSampleSize(4000, 3000, 1024))
        assertEquals(4, GarmentImageProcessor.computeInSampleSize(8192, 6144, 1024))
    }

    @Test
    fun garmentConverters_roundTripsLongIdListAndHandlesInvalidJson() {
        val converters = GarmentConverters()
        val ids = listOf(1L, 42L, 999L)
        val encoded = converters.fromLongList(ids)
        assertEquals(ids, converters.toLongList(encoded))
        assertEquals(emptyList<Long>(), converters.toLongList("bad-json"))
    }

    @Test
    fun displayImagePath_respectsUseOriginalToggleWithSafeFallback() {
        val cutoutItem = GarmentEntity(
            id = 1L,
            imagePath = "/files/cutout.png",
            originalImagePath = "/files/orig.png",
            name = "Tee",
            category = "TOP",
            subcategory = "t-shirt",
            primaryColor = "White",
            material = "Cotton",
            formality = "CASUAL",
            seasons = listOf("SUMMER"),
            fit = "REGULAR",
            maxWearsBeforeWash = 1,
            useOriginalImage = false
        )
        assertEquals("/files/cutout.png", cutoutItem.displayImagePath())
        assertEquals(
            "/files/orig.png",
            cutoutItem.copy(useOriginalImage = true).displayImagePath()
        )
        assertEquals(
            "/files/cutout.png",
            cutoutItem.copy(useOriginalImage = true, originalImagePath = "").displayImagePath()
        )
    }
}
