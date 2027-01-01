package com.aicloset.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.domain.model.WearUpdateSummary
import com.aicloset.app.domain.model.computeNextWearState
import kotlinx.coroutines.flow.Flow

@Dao
interface GarmentDao {
    @Query("SELECT * FROM garments ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<GarmentEntity>>

    @Query("SELECT * FROM garments ORDER BY createdAt DESC")
    suspend fun getAllSnapshot(): List<GarmentEntity>

    @Query("SELECT * FROM garments WHERE closetSection = 'ACTIVE' ORDER BY createdAt DESC")
    suspend fun getActiveGarments(): List<GarmentEntity>

    @Query("SELECT * FROM garments WHERE status IN ('CLEAN', 'WORN') AND closetSection = 'ACTIVE' ORDER BY createdAt DESC")
    suspend fun getWearableGarments(): List<GarmentEntity>

    @Query("SELECT * FROM garments WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<GarmentEntity>

    @Query("SELECT * FROM garments WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): GarmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(garment: GarmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(garments: List<GarmentEntity>)

    @Update
    suspend fun update(garment: GarmentEntity)

    @Delete
    suspend fun delete(garment: GarmentEntity)

    @Query("DELETE FROM garments")
    suspend fun deleteAll()

    @Query("UPDATE garments SET status = 'CLEAN', wearCount = 0 WHERE status = 'IN_LAUNDRY'")
    suspend fun resetAllLaundry(): Int

    @Transaction
    suspend fun logWearForItems(ids: List<Long>, wornAt: Long): WearUpdateSummary {
        if (ids.isEmpty()) return WearUpdateSummary(updatedCount = 0, movedToLaundryNames = emptyList())
        val items = getByIds(ids.distinct())
        val movedToLaundry = mutableListOf<String>()
        for (item in items) {
            val (nextWearCount, nextStatus) = computeNextWearState(
                currentWearCount = item.wearCount,
                maxWearsBeforeWash = item.maxWearsBeforeWash
            )
            if (nextStatus == GarmentStatus.IN_LAUNDRY) {
                movedToLaundry.add(item.name)
            }
            update(
                item.copy(
                    wearCount = nextWearCount,
                    status = nextStatus.name,
                    lastWornAt = wornAt
                )
            )
        }
        return WearUpdateSummary(
            updatedCount = items.size,
            movedToLaundryNames = movedToLaundry
        )
    }
}
