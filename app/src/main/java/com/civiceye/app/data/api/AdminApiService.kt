package com.civiceye.app.data.api

import com.civiceye.app.data.models.AdminDepartment
import com.civiceye.app.data.models.AdminSummary
import com.civiceye.app.data.models.AdminUserListResponse
import com.civiceye.app.data.models.AiPerformanceStats
import com.civiceye.app.data.models.AreaBreakdownItem
import com.civiceye.app.data.models.AuditLogResponse
import com.civiceye.app.data.models.CategoryBreakdownItem
import com.civiceye.app.data.models.CreateDepartmentRequest
import com.civiceye.app.data.models.CreateReportRequest
import com.civiceye.app.data.models.CreateUserRequest
import com.civiceye.app.data.models.DepartmentBreakdownItem
import com.civiceye.app.data.models.PasswordResetResult
import com.civiceye.app.data.models.Permission
import com.civiceye.app.data.models.ReportRequest
import com.civiceye.app.data.models.ResolutionTimeBucket
import com.civiceye.app.data.models.RolePermissions
import com.civiceye.app.data.models.SystemSettings
import com.civiceye.app.data.models.TrendPoint
import com.civiceye.app.data.models.UpdateDepartmentRequest
import com.civiceye.app.data.models.UpdateDepartmentStatusRequest
import com.civiceye.app.data.models.UpdateRolePermissionsRequest
import com.civiceye.app.data.models.UpdateUserRequest
import com.civiceye.app.data.models.UpdateUserStatusRequest
import com.civiceye.app.data.models.UserAccount
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

/**
 * Retrofit endpoints for Module 12: Admin, Analytics & Reports (prefix `/api`).
 * All endpoints enforce Admin role on the FastAPI backend.
 */
interface AdminApiService {

    // ---- Users ----
    @GET("admin/users")
    suspend fun getUsers(
        @Query("role") role: String? = null,
        @Query("department") departmentId: String? = null,
        @Query("active") active: Boolean? = null,
        @Query("search") search: String? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 20,
    ): AdminUserListResponse

    @GET("admin/users/{id}")
    suspend fun getUser(@Path("id") id: String): UserAccount

    @POST("admin/users")
    suspend fun createUser(@Body request: CreateUserRequest): UserAccount

    @PUT("admin/users/{id}")
    suspend fun updateUser(
        @Path("id") id: String,
        @Body request: UpdateUserRequest,
    ): UserAccount

    @PATCH("admin/users/{id}/status")
    suspend fun updateUserStatus(
        @Path("id") id: String,
        @Body request: UpdateUserStatusRequest,
    ): UserAccount

    @POST("admin/users/{id}/reset-password")
    suspend fun resetUserPassword(@Path("id") id: String): PasswordResetResult

    // ---- Departments ----
    @GET("admin/departments")
    suspend fun getDepartments(): List<AdminDepartment>

    @POST("admin/departments")
    suspend fun createDepartment(@Body request: CreateDepartmentRequest): AdminDepartment

    @PUT("admin/departments/{id}")
    suspend fun updateDepartment(
        @Path("id") id: String,
        @Body request: UpdateDepartmentRequest,
    ): AdminDepartment

    @PATCH("admin/departments/{id}/status")
    suspend fun updateDepartmentStatus(
        @Path("id") id: String,
        @Body request: UpdateDepartmentStatusRequest,
    ): AdminDepartment

    // ---- Permissions ----
    @GET("admin/permissions")
    suspend fun getPermissions(): List<Permission>

    @GET("admin/roles/{role}/permissions")
    suspend fun getRolePermissions(@Path("role") role: String): RolePermissions

    @PUT("admin/roles/{role}/permissions")
    suspend fun updateRolePermissions(
        @Path("role") role: String,
        @Body request: UpdateRolePermissionsRequest,
    ): RolePermissions

    // ---- Audit Log ----
    @GET("admin/audit-log")
    suspend fun getAuditLog(
        @Query("actor") actor: String? = null,
        @Query("action") action: String? = null,
        @Query("entity") entity: String? = null,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 25,
    ): AuditLogResponse

    // ---- Analytics ----
    @GET("admin/analytics/summary")
    suspend fun getSummary(
        @Query("period") period: String,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
        @Query("department") department: String? = null,
        @Query("area") area: String? = null,
        @Query("category") category: String? = null,
    ): AdminSummary

    @GET("admin/analytics/trend")
    suspend fun getTrend(
        @Query("period") period: String,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
        @Query("department") department: String? = null,
        @Query("area") area: String? = null,
        @Query("category") category: String? = null,
    ): List<TrendPoint>

    @GET("admin/analytics/by-area")
    suspend fun getByArea(
        @Query("period") period: String,
        @Query("department") department: String? = null,
    ): List<AreaBreakdownItem>

    @GET("admin/analytics/by-department")
    suspend fun getByDepartment(
        @Query("period") period: String,
    ): List<DepartmentBreakdownItem>

    @GET("admin/analytics/by-category")
    suspend fun getByCategory(
        @Query("period") period: String,
        @Query("department") department: String? = null,
    ): List<CategoryBreakdownItem>

    @GET("admin/analytics/resolution-time")
    suspend fun getResolutionTime(
        @Query("period") period: String,
        @Query("department") department: String? = null,
    ): List<ResolutionTimeBucket>

    @GET("admin/analytics/ai-performance")
    suspend fun getAiPerformance(
        @Query("period") period: String,
    ): AiPerformanceStats

    // ---- Reports ----
    @POST("admin/reports")
    suspend fun createReport(@Body request: CreateReportRequest): ReportRequest

    @GET("admin/reports")
    suspend fun getReports(): List<ReportRequest>

    @GET("admin/reports/{id}")
    suspend fun getReport(@Path("id") id: String): ReportRequest

    @Streaming
    @GET("admin/reports/{id}/download")
    suspend fun downloadReport(@Path("id") id: String): ResponseBody

    @DELETE("admin/reports/{id}")
    suspend fun deleteReport(@Path("id") id: String)

    // ---- System Settings ----
    @GET("admin/settings")
    suspend fun getSystemSettings(): SystemSettings

    @PUT("admin/settings")
    suspend fun updateSystemSettings(@Body settings: SystemSettings): SystemSettings
}
