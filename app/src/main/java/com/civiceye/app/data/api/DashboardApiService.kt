package com.civiceye.app.data.api

import com.civiceye.app.data.models.AreaCount
import com.civiceye.app.data.models.AssignWorkerRequest
import com.civiceye.app.data.models.AssignmentHistoryItem
import com.civiceye.app.data.models.BulkAssignRequest
import com.civiceye.app.data.models.BulkAssignResponse
import com.civiceye.app.data.models.CategoryCount
import com.civiceye.app.data.models.DashboardComplaintDetail
import com.civiceye.app.data.models.DashboardComplaintListResponse
import com.civiceye.app.data.models.DashboardSummary
import com.civiceye.app.data.models.DepartmentPerformance
import com.civiceye.app.data.models.ReassignWorkerRequest
import com.civiceye.app.data.models.TrendPoint
import com.civiceye.app.data.models.UpdateDeadlineRequest
import com.civiceye.app.data.models.UpdatePriorityRequest
import com.civiceye.app.data.models.Worker
import com.civiceye.app.data.models.WorkerDetailResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit endpoints for Module 6 (Government Officer Dashboard & Worker Assignment).
 * Base URL already ends with `/api/`.
 * Server strictly checks department for officers; admins see all departments.
 *
 * TODO(Module 9 - AI Priority): Return ML-predicted priority suggestions on complaint detail.
 * TODO(Module 10 - Duplicate Detection): Attach duplicate complaint cluster links.
 * TODO(Module 11 - Repair Verification): Add verify/rework endpoints (no closing in Module 6).
 * TODO(Module 12 - Admin Analytics & Reports): Add PDF/Excel export endpoints.
 */
interface DashboardApiService {

    @GET("officer/dashboard/summary")
    suspend fun getSummary(
        @Query("period") period: String,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
    ): Response<DashboardSummary>

    @GET("officer/dashboard/trend")
    suspend fun getTrend(
        @Query("period") period: String,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
    ): Response<List<TrendPoint>>

    @GET("officer/dashboard/by-area")
    suspend fun getByArea(
        @Query("period") period: String,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
    ): Response<List<AreaCount>>

    @GET("officer/dashboard/by-category")
    suspend fun getByCategory(
        @Query("period") period: String,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
    ): Response<List<CategoryCount>>

    @GET("officer/dashboard/performance")
    suspend fun getPerformance(
        @Query("period") period: String,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
    ): Response<List<DepartmentPerformance>>

    @GET("officer/complaints")
    suspend fun getDashboardComplaints(
        @Query("status") status: String? = null,
        @Query("category") category: String? = null,
        @Query("area") area: String? = null,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
        @Query("priority") priority: String? = null,
        @Query("worker_id") workerId: String? = null,
        @Query("overdue") overdue: Boolean? = null,
        @Query("has_worker") hasWorker: Boolean? = null,
        @Query("search") search: String? = null,
        @Query("sort") sort: String = "newest",
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 8,
    ): Response<DashboardComplaintListResponse>

    @GET("officer/complaints/{id}")
    suspend fun getDashboardComplaintDetail(
        @Path("id") id: String,
    ): Response<DashboardComplaintDetail>

    @GET("officer/workers")
    suspend fun getWorkers(
        @Query("available") availableOnly: Boolean? = null,
        @Query("search") search: String? = null,
    ): Response<List<Worker>>

    @GET("officer/workers/{id}")
    suspend fun getWorkerDetail(
        @Path("id") id: String,
    ): Response<WorkerDetailResponse>

    @POST("officer/complaints/{id}/assign")
    suspend fun assignWorker(
        @Path("id") id: String,
        @Body request: AssignWorkerRequest,
    ): Response<DashboardComplaintDetail>

    @POST("officer/assignments/{id}/reassign")
    suspend fun reassignWorker(
        @Path("id") assignmentId: String,
        @Body request: ReassignWorkerRequest,
    ): Response<DashboardComplaintDetail>

    @PATCH("officer/assignments/{id}/deadline")
    suspend fun updateDeadline(
        @Path("id") assignmentId: String,
        @Body request: UpdateDeadlineRequest,
    ): Response<DashboardComplaintDetail>

    @PATCH("officer/assignments/{id}/priority")
    suspend fun updatePriority(
        @Path("id") assignmentId: String,
        @Body request: UpdatePriorityRequest,
    ): Response<DashboardComplaintDetail>

    @POST("officer/complaints/bulk-assign")
    suspend fun bulkAssign(
        @Body request: BulkAssignRequest,
    ): Response<BulkAssignResponse>

    @GET("officer/assignments/{id}/history")
    suspend fun getAssignmentHistory(
        @Path("id") assignmentId: String,
    ): Response<List<AssignmentHistoryItem>>
}
