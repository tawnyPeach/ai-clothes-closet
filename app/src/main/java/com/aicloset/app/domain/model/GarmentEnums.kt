package com.aicloset.app.domain.model

enum class GarmentCategory(val displayName: String, val defaultMaxWears: Int) {
    TOP("Top", 1),
    BOTTOM("Bottom", 4),
    OUTERWEAR("Outerwear", 4),
    SHOES("Shoes", 99),
    ACCESSORY("Accessory", 99);

    companion object {
        fun fromStringOrDefault(value: String?): GarmentCategory {
            val normalized = value?.trim()?.uppercase()?.replace("-", "_")?.replace(" ", "_")
            return entries.firstOrNull { it.name == normalized } ?: TOP
        }

        fun defaultMaxWears(category: String?): Int =
            fromStringOrDefault(category).defaultMaxWears
    }
}

enum class GarmentFormality(val displayName: String) {
    CASUAL("Casual"),
    SMART_CASUAL("Smart Casual"),
    FORMAL("Formal"),
    SPORT("Sport");

    companion object {
        fun fromStringOrDefault(value: String?): GarmentFormality {
            val normalized = value?.trim()?.uppercase()?.replace("-", "_")?.replace(" ", "_")
            return entries.firstOrNull { it.name == normalized } ?: CASUAL
        }
    }
}

enum class GarmentSeason(val displayName: String) {
    SPRING("Spring"),
    SUMMER("Summer"),
    AUTUMN("Autumn"),
    WINTER("Winter");

    companion object {
        fun fromStringOrNull(value: String?): GarmentSeason? {
            val normalized = value?.trim()?.uppercase()?.replace("-", "_")?.replace(" ", "_")
            return when (normalized) {
                "FALL" -> AUTUMN
                else -> entries.firstOrNull { it.name == normalized }
            }
        }
    }
}

enum class GarmentFit(val displayName: String) {
    SLIM("Slim"),
    REGULAR("Regular"),
    RELAXED("Relaxed"),
    OVERSIZED("Oversized");

    companion object {
        fun fromStringOrDefault(value: String?): GarmentFit {
            val normalized = value?.trim()?.uppercase()?.replace("-", "_")?.replace(" ", "_")
            return entries.firstOrNull { it.name == normalized } ?: REGULAR
        }
    }
}

enum class GarmentStatus(val displayName: String) {
    CLEAN("Clean"),
    WORN("Worn"),
    IN_LAUNDRY("In Laundry");

    companion object {
        fun fromStringOrDefault(value: String?): GarmentStatus {
            val normalized = value?.trim()?.uppercase()?.replace("-", "_")?.replace(" ", "_")
            return entries.firstOrNull { it.name == normalized } ?: CLEAN
        }
    }
}

enum class ClosetSection(val displayName: String) {
    ACTIVE("Active Closet"),
    SEASONAL_STORAGE("Seasonal Box"),
    WISHLIST("Wishlist");

    companion object {
        fun fromStringOrDefault(value: String?): ClosetSection {
            val normalized = value?.trim()?.uppercase()?.replace("-", "_")?.replace(" ", "_")
            return entries.firstOrNull { it.name == normalized } ?: ACTIVE
        }
    }
}

enum class ClosetSortOption(val displayName: String) {
    NEWEST("Newest"),
    MOST_WORN("Most Worn"),
    LEAST_WORN("Least Worn"),
    NAME_AZ("Name A–Z")
}

/**
 * Pure domain calculation for the next wear count and status when wearing a garment.
 */
fun computeNextWearState(
    currentWearCount: Int,
    maxWearsBeforeWash: Int
): Pair<Int, GarmentStatus> {
    val nextWearCount = currentWearCount + 1
    val safeThreshold = maxWearsBeforeWash.coerceAtLeast(1)
    val nextStatus = if (nextWearCount >= safeThreshold) {
        GarmentStatus.IN_LAUNDRY
    } else {
        GarmentStatus.WORN
    }
    return nextWearCount to nextStatus
}
