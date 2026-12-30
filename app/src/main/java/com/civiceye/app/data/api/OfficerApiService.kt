package com.civiceye.app.data.api

import com.civiceye.app.data.models.AdminCategory
import com.civiceye.app.data.models.ApproveComplaintRequest
import com.civiceye.app.data.models.ComplaintHistoryItem
import com.civiceye.app.data.models.Department
import com.civiceye.app.data.models.OfficerComplaintDetail
import com.civiceye.app.data.models.OfficerComplaintListResponse
import com.civiceye.app.data.models.RejectComplaintRequest
import com.civiceye.app.data.models.RerouteComplaintRequest
import com.civiceye.app.data.models.StartReviewRequest
import com.civiceye.app.data.models.UpsertCategoryRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit endpoints for Module 5 (Smart Complaint Management + Admin Categories).
 * Base URL already ends with `/api/`.
 *
 * TODO(Module 6 - Officer Dashboard & Assignment): Add /officer/dashboard and /officer/assign endpoints.
 * TODO(Module 9 - AI Priority): Return ML severity scores on complaint items.
 * TODO(Module 10 - Duplicate Detection): Attach suspected duplicate groups to complaint details.
 * TODO(Module 11 - Repair Verification): Add approve/rework endpoints for repaired complaints.
 */
interface OfficerApiService {

    @GET("officer/complaints")
    suspend fun getComplaints(
        @Query("status") status: String? = null,
        @Query("category") category: String? = null,
        @Query("area") area: String? = null,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
        @Query("needs_manual_review") needsManualReview: Boolean? = null,
        @Query("search") search: String? = null,
        @Query("sort") sort: String = "newest",
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 10,
    ): Response<OfficerComplaintListResponse>

    @GET("officer/complaints/{id}")
    suspend fun getComplaintDetail(
        @Path("id") id: String,
    ): Response<OfficerComplaintDetail>

    @PATCH("officer/complaints/{id}/start-review")
    suspend fun startReview(
        @Path("id") id: String,
        @Body request: StartReviewRequest = StartReviewRequest(),
    ): Response<OfficerComplaintDetail>

    @POST("officer/complaints/{id}/approve")
    suspend fun approveComplaint(
        @Path("id") id: String,
        @Body request: ApproveComplaintRequest,
    ): Response<OfficerComplaintDetail>

    @POST("officer/complaints/{id}/reject")
    suspend fun rejectComplaint(
        @Path("id") id: String,
        @Body request: RejectComplaintRequest,
    ): Response<OfficerComplaintDetail>

    @POST("officer/complaints/{id}/reroute")
    suspend fun rerouteComplaint(
        @Path("id") id: String,
        @Body request: RerouteComplaintRequest,
    ): Response<OfficerComplaintDetail>

    @GET("officer/complaints/{id}/history")
    suspend fun getComplaintHistory(
        @Path("id") id: String,
    ): Response<List<ComplaintHistoryItem>>

    @GET("departments")
    suspend fun getDepartments(): Response<List<Department>>

    // ---- Admin-only Category <-> Department Management ----
    @GET("admin/categories")
    suspend fun getAdminCategories(): Response<List<AdminCategory>>

    @POST("admin/categories")
    suspend fun createCategory(
        @Body request: UpsertCategoryRequest,
    ): Response<AdminCategory>

    @PUT("admin/categories/{id}")
    suspend fun updateCategory(
        @Path("id") id: String,
        @Body request: UpsertCategoryRequest,
    ): Response<AdminCategory>
}
