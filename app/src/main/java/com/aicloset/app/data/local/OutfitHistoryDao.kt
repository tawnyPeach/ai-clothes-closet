package com.aicloset.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface OutfitHistoryDao {
    // Saved Outfits & Lookbook
    @Query("SELECT * FROM saved_outfits ORDER BY createdAt DESC")
    fun observeSavedOutfits(): Flow<List<SavedOutfitEntity>>

    @Query("SELECT * FROM saved_outfits ORDER BY createdAt DESC")
    suspend fun getAllSavedOutfitsSnapshot(): List<SavedOutfitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedOutfit(outfit: SavedOutfitEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedOutfits(outfits: List<SavedOutfitEntity>)

    @Update
    suspend fun updateSavedOutfit(outfit: SavedOutfitEntity)

    @Delete
    suspend fun deleteSavedOutfit(outfit: SavedOutfitEntity)

    @Query("DELETE FROM saved_outfits")
    suspend fun deleteAllSavedOutfits()

    // Wear Calendar Logs
    @Query("SELECT * FROM wear_logs ORDER BY loggedAt DESC")
    fun observeWearLogs(): Flow<List<WearLogEntity>>

    @Query("SELECT * FROM wear_logs WHERE isPlanned = 0 ORDER BY loggedAt DESC LIMIT :limit")
    suspend fun getRecentWearLogs(limit: Int = 6): List<WearLogEntity>

    @Query("SELECT * FROM wear_logs ORDER BY loggedAt DESC")
    suspend fun getAllWearLogsSnapshot(): List<WearLogEntity>

    @Query("SELECT * FROM wear_logs WHERE dateEpochDay = :epochDay AND isPlanned = 1 ORDER BY loggedAt DESC LIMIT 1")
    suspend fun getPlannedForDay(epochDay: Long): WearLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWearLog(log: WearLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWearLogs(logs: List<WearLogEntity>)

    @Update
    suspend fun updateWearLog(log: WearLogEntity)

    @Delete
    suspend fun deleteWearLog(log: WearLogEntity)

    @Query("DELETE FROM wear_logs")
    suspend fun deleteAllWearLogs()

    // Personal Style Memory Feedback
    @Query("SELECT * FROM style_feedback ORDER BY createdAt DESC")
    fun observeFeedback(): Flow<List<StyleFeedbackEntity>>

    @Query("SELECT * FROM style_feedback ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentFeedback(limit: Int = 20): List<StyleFeedbackEntity>

    @Query("SELECT * FROM style_feedback ORDER BY createdAt DESC")
    suspend fun getAllFeedbackSnapshot(): List<StyleFeedbackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeedback(feedback: StyleFeedbackEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeedbackList(feedback: List<StyleFeedbackEntity>)

    @Delete
    suspend fun deleteFeedback(feedback: StyleFeedbackEntity)

    @Query("DELETE FROM style_feedback")
    suspend fun deleteAllFeedback()
}
