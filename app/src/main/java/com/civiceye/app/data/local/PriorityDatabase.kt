package com.civiceye.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * Cached JSON snapshot of a complaint's priority prediction for offline read-only display.
 * Scoped by [viewerUserId] and cleared on logout for multi-account privacy.
 */
@Entity(tableName = "priority_predictions_cache")
data class PriorityPredictionEntity(
    @PrimaryKey val cacheKey: String, // "${viewerUserId}_${complaintId}"
    val viewerUserId: String,
    val complaintId: String,
    val predictionJson: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

/** Cached JSON snapshot of the officer's priority queue for offline read-only browsing. */
@Entity(tableName = "priority_queue_cache")
data class PriorityQueueCacheEntity(
    @PrimaryKey val cacheKey: String, // "${viewerUserId}_${filterKey}"
    val viewerUserId: String,
    val responseJson: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

@Dao
interface PriorityCacheDao {
    @Query("SELECT * FROM priority_predictions_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getPrediction(cacheKey: String): PriorityPredictionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrediction(entity: PriorityPredictionEntity)

    @Query("SELECT * FROM priority_queue_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getQueue(cacheKey: String): PriorityQueueCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueue(entity: PriorityQueueCacheEntity)

    @Query("DELETE FROM priority_predictions_cache")
    suspend fun clearPredictions()

    @Query("DELETE FROM priority_queue_cache")
    suspend fun clearQueues()
}
