package com.aicloset.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.GarmentStatus

@Entity(tableName = "garments")
data class GarmentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val imagePath: String,
    val originalImagePath: String,
    val name: String,
    val category: String,
    val subcategory: String,
    val primaryColor: String,
    val secondaryColor: String? = null,
    val material: String,
    val formality: String,
    val seasons: List<String>,
    val fit: String,
    val status: String = GarmentStatus.CLEAN.name,
    val wearCount: Int = 0,
    val maxWearsBeforeWash: Int,
    val lastWornAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0")
    val useOriginalImage: Boolean = false,
    @ColumnInfo(defaultValue = "'ACTIVE'")
    val closetSection: String = ClosetSection.ACTIVE.name,
    val capsuleTag: String? = null,
    val brand: String? = null,
    val price: Double? = null,
    @ColumnInfo(defaultValue = "0")
    val totalWearCount: Int = 0
)

fun GarmentEntity.displayImagePath(): String =
    if (useOriginalImage && originalImagePath.isNotBlank()) originalImagePath else imagePath

fun GarmentEntity.effectiveTotalWearCount(): Int = maxOf(totalWearCount, wearCount)
