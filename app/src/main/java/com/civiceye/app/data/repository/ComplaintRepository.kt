package com.civiceye.app.data.repository

import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.Category
import com.civiceye.app.data.models.Complaint
import com.civiceye.app.data.models.ComplaintListResponse
import com.civiceye.app.data.models.LocalPhotoItem

/**
 * Contract for Module 2 citizen complaint operations.
 * Hilt binds either [FakeComplaintRepository] or [RemoteComplaintRepository]
 * using `BuildConfig.USE_MOCK_API`.
 */
interface ComplaintRepository {
    suspend fun getCategories(): ApiResult<List<Category>>

    suspend fun submitComplaint(
        categoryId: String,
        description: String,
        latitude: Double,
        longitude: Double,
        address: String,
        area: String,
        district: String,
        photos: List<LocalPhotoItem>,
    ): ApiResult<Complaint>

    suspend fun getMyComplaints(
        status: String? = null,
        search: String? = null,
        page: Int = 1,
        pageSize: Int = 10,
    ): ApiResult<ComplaintListResponse>

    suspend fun getComplaintById(id: String): ApiResult<Complaint>

    suspend fun updateComplaint(
        id: String,
        categoryId: String,
        description: String,
        latitude: Double,
        longitude: Double,
        address: String,
        area: String,
        district: String,
    ): ApiResult<Complaint>

    suspend fun withdrawComplaint(
        id: String,
        reason: String,
    ): ApiResult<Complaint>
}
