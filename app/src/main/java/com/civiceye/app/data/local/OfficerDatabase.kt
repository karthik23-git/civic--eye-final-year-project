package com.civiceye.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Read-only offline Room cache for Module 5 Officer complaint queue & review details.
 * Scoped by [cachedForUserId] so switching accounts or logging out never leaks queue items.
 */
@Entity(
    tableName = "officer_complaints",
    indices = [Index("cachedForUserId"), Index("departmentId")],
)
data class OfficerComplaintEntity(
    @PrimaryKey val id: String,
    val complaintCode: String,
    val citizenName: String,
    val citizenCategoryId: String,
    val citizenCategory: String,
    val aiCategory: String?,
    val aiConfidence: Float?,
    val needsManualReview: Boolean,
    val finalCategoryId: String?,
    val finalCategory: String,
    val departmentId: String,
    val departmentName: String,
    val priority: String?,
    val status: String,
    val area: String,
    val district: String,
    val createdAt: String,
    val updatedAt: String,
    val photoUrlsJson: String,
    val annotatedPhotoUrl: String?,
    val latitude: Double,
    val longitude: Double,
    val description: String,
    val rejectionReason: String?,
    val cachedForUserId: String,
    val cachedAtMillis: Long = System.currentTimeMillis(),
)

/** Immutable cached history entries attached to a complaint. */
@Entity(
    tableName = "officer_complaint_history",
    indices = [Index("complaintId")],
)
data class OfficerHistoryEntity(
    @PrimaryKey val id: String,
    val complaintId: String,
    val action: String,
    val fromStatus: String?,
    val toStatus: String,
    val changedByName: String,
    val changedByRole: String,
    val remarks: String?,
    val createdAt: String,
)

/** Cached department reference list for offline dropdown rendering. */
@Entity(tableName = "departments")
data class DepartmentEntity(
    @PrimaryKey val id: String,
    val name: String,
)

@Dao
interface OfficerComplaintDao {
    @Query("SELECT * FROM officer_complaints WHERE cachedForUserId = :userId ORDER BY createdAt DESC")
    fun observeForUser(userId: String): Flow<List<OfficerComplaintEntity>>

    @Query("SELECT * FROM officer_complaints WHERE cachedForUserId = :userId ORDER BY createdAt DESC")
    suspend fun getForUser(userId: String): List<OfficerComplaintEntity>

    @Query("SELECT * FROM officer_complaints WHERE id = :id AND cachedForUserId = :userId LIMIT 1")
    suspend fun getById(id: String, userId: String): OfficerComplaintEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<OfficerComplaintEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: OfficerComplaintEntity)

    @Query("SELECT * FROM officer_complaint_history WHERE complaintId = :complaintId ORDER BY createdAt DESC, id DESC")
    suspend fun getHistory(complaintId: String): List<OfficerHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(items: List<OfficerHistoryEntity>)

    @Query("SELECT * FROM departments ORDER BY name ASC")
    suspend fun getDepartments(): List<DepartmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDepartments(items: List<DepartmentEntity>)

    @Query("DELETE FROM officer_complaints")
    suspend fun clearComplaints()

    @Query("DELETE FROM officer_complaint_history")
    suspend fun clearHistory()

    @Query("DELETE FROM departments")
    suspend fun clearDepartments()
}
