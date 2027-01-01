package com.aicloset.app.domain.usecase

import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.effectiveTotalWearCount
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentSeason

data class CostPerWearItem(
    val garment: GarmentEntity,
    val costPerWear: Double
)

data class ClosetAnalytics(
    val totalCount: Int,
    val activeCount: Int,
    val seasonalCount: Int,
    val wishlistCount: Int,
    val categoryCounts: Map<GarmentCategory, Int>,
    val seasonCounts: Map<GarmentSeason, Int>,
    val topColors: List<Pair<String, Int>>,
    val totalWardrobeValue: Double,
    val pricedItemsCount: Int,
    val averageCostPerWear: Double?,
    val mostWornItems: List<GarmentEntity>,
    val bestValueItems: List<CostPerWearItem>,
    val rediscoveryItems: List<GarmentEntity>
)

object ClosetAnalyticsCalculator {
    private const val REDISCOVERY_DAYS_MS = 14L * 24L * 60L * 60L * 1000L

    fun calculate(
        garments: List<GarmentEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): ClosetAnalytics {
        val active = garments.filter {
            ClosetSection.fromStringOrDefault(it.closetSection) == ClosetSection.ACTIVE
        }
        val seasonal = garments.filter {
            ClosetSection.fromStringOrDefault(it.closetSection) == ClosetSection.SEASONAL_STORAGE
        }
        val wishlist = garments.filter {
            ClosetSection.fromStringOrDefault(it.closetSection) == ClosetSection.WISHLIST
        }

        val owned = active + seasonal

        val categoryCounts = GarmentCategory.entries.associateWith { cat ->
            owned.count { GarmentCategory.fromStringOrDefault(it.category) == cat }
        }

        val seasonCounts = GarmentSeason.entries.associateWith { season ->
            owned.count { item ->
                item.seasons.any { GarmentSeason.fromStringOrNull(it) == season }
            }
        }

        val topColors = owned
            .groupingBy { it.primaryColor.trim().replaceFirstChar(Char::uppercase) }
            .eachCount()
            .entries
            .filter { it.key.isNotBlank() }
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key to it.value }

        val priced = owned.filter { (it.price ?: 0.0) > 0.0 }
        val totalValue = priced.sumOf { it.price ?: 0.0 }

        val costPerWearList = priced
            .filter { it.effectiveTotalWearCount() > 0 }
            .map { item ->
                CostPerWearItem(
                    garment = item,
                    costPerWear = (item.price ?: 0.0) / item.effectiveTotalWearCount().toDouble()
                )
            }
            .sortedBy { it.costPerWear }

        val avgCostPerWear = if (costPerWearList.isNotEmpty()) {
            costPerWearList.map { it.costPerWear }.average()
        } else {
            null
        }

        val mostWorn = owned
            .filter { it.effectiveTotalWearCount() > 0 }
            .sortedByDescending { it.effectiveTotalWearCount() }
            .take(5)

        val rediscoveryCutoff = nowMillis - REDISCOVERY_DAYS_MS
        val rediscovery = active
            .filter { item ->
                val last = item.lastWornAt
                item.effectiveTotalWearCount() == 0 || (last != null && last < rediscoveryCutoff)
            }
            .sortedWith(
                compareBy<GarmentEntity> { it.lastWornAt ?: 0L }
                    .thenBy { it.effectiveTotalWearCount() }
            )
            .take(8)

        return ClosetAnalytics(
            totalCount = garments.size,
            activeCount = active.size,
            seasonalCount = seasonal.size,
            wishlistCount = wishlist.size,
            categoryCounts = categoryCounts,
            seasonCounts = seasonCounts,
            topColors = topColors,
            totalWardrobeValue = totalValue,
            pricedItemsCount = priced.size,
            averageCostPerWear = avgCostPerWear,
            mostWornItems = mostWorn,
            bestValueItems = costPerWearList.take(5),
            rediscoveryItems = rediscovery
        )
    }
}
