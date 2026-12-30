package com.civiceye.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * Room read-only offline cache for Module 12 (Admin, Analytics & Reports).
 * Cleared on logout along with all downloaded report files inside `filesDir/reports/`.
 */
@Entity(tableName = "admin_cache_entries")
data class AdminCacheEntity(
    @PrimaryKey val cacheKey: String,
    val payloadJson: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

@Dao
interface AdminCacheDao {
    @Query("SELECT * FROM admin_cache_entries WHERE cacheKey = :key LIMIT 1")
    suspend fun get(key: String): AdminCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AdminCacheEntity)

    @Query("DELETE FROM admin_cache_entries")
    suspend fun clearAll()
}
