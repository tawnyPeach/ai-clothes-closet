package com.aicloset.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_outfits")
data class SavedOutfitEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val itemIds: List<Long>,
    val reasoning: String = "",
    val occasion: String = "",
    val isFavorite: Boolean = true,
    val canvasLayoutJson: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "wear_logs")
data class WearLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val dateEpochDay: Long,
    val outfitName: String,
    val itemIds: List<Long>,
    val weatherSummary: String? = null,
    val loggedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0")
    val isPlanned: Boolean = false
)

@Entity(tableName = "style_feedback")
data class StyleFeedbackEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val outfitName: String,
    val itemIds: List<Long>,
    val isPositive: Boolean,
    val reason: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
