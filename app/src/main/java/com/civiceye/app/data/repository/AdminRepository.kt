package com.civiceye.app.data.repository

import com.civiceye.app.data.models.AdminAnalyticsPeriod
import com.civiceye.app.data.models.AdminDepartment
import com.civiceye.app.data.models.AdminSummary
import com.civiceye.app.data.models.AdminUserListResponse
import com.civiceye.app.data.models.AiPerformanceStats
import com.civiceye.app.data.models.ApiResult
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
import com.civiceye.app.data.models.UpdateUserRequest
import com.civiceye.app.data.models.UserAccount
import java.io.File

/** Metadata wrapper exposing Room read-only offline cache state and timestamp. */
data class AdminFetchResult<T>(
    val data: T,
    val fromCache: Boolean = false,
    val cachedAtMillis: Long = System.currentTimeMillis(),
    val offlineMessage: String? = null,
)

/** Filter parameters retained in ViewModel across rotation and backgrounding. */
data class AdminAnalyticsQuery(
    val period: AdminAnalyticsPeriod = AdminAnalyticsPeriod.DAYS_30,
    val dateFrom: String? = null,
    val dateTo: String? = null,
    val departmentId: String? = null,
    val area: String? = null,
    val category: String? = null,
) {
    fun cacheKey(prefix: String): String =
        "$prefix|${period.apiValue}|${dateFrom.orEmpty()}|${dateTo.orEmpty()}|${departmentId.orEmpty()}|${area.orEmpty()}|${category.orEmpty()}"
}

/**
 * Contract for Module 12 (Admin, Analytics & Reports).
 * Switched between [FakeAdminRepository] and [RemoteAdminRepository] by `BuildConfig.USE_MOCK_API`.
 */
interface AdminRepository {
    // Users
    suspend fun getUsers(
        role: String? = null,
        departmentId: String? = null,
        active: Boolean? = null,
        search: String? = null,
        page: Int = 1,
        pageSize: Int = 20,
    ): ApiResult<AdminUserListResponse>

    suspend fun getUser(id: String): ApiResult<UserAccount>
    suspend fun createUser(request: CreateUserRequest): ApiResult<UserAccount>
    suspend fun updateUser(id: String, request: UpdateUserRequest): ApiResult<UserAccount>
    suspend fun updateUserStatus(id: String, isActive: Boolean, reason: String): ApiResult<UserAccount>
    suspend fun resetUserPassword(id: String): ApiResult<PasswordResetResult>

    // Departments
    suspend fun getDepartments(): ApiResult<List<AdminDepartment>>
    suspend fun createDepartment(request: CreateDepartmentRequest): ApiResult<AdminDepartment>
    suspend fun updateDepartment(id: String, request: UpdateDepartmentRequest): ApiResult<AdminDepartment>
    suspend fun updateDepartmentStatus(id: String, isActive: Boolean): ApiResult<AdminDepartment>

    // Permissions
    suspend fun getPermissions(): ApiResult<List<Permission>>
    suspend fun getRolePermissions(role: String): ApiResult<RolePermissions>
    suspend fun updateRolePermissions(role: String, permissionKeys: List<String>): ApiResult<RolePermissions>

    // Audit Log
    suspend fun getAuditLog(
        actor: String? = null,
        action: String? = null,
        entity: String? = null,
        dateFrom: String? = null,
        dateTo: String? = null,
        page: Int = 1,
        pageSize: Int = 25,
    ): ApiResult<AuditLogResponse>

    // Analytics (with Room read-only offline cache)
    suspend fun getSummary(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<AdminSummary>>
    suspend fun getTrend(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<TrendPoint>>>
    suspend fun getByArea(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<AreaBreakdownItem>>>
    suspend fun getByDepartment(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<DepartmentBreakdownItem>>>
    suspend fun getByCategory(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<CategoryBreakdownItem>>>
    suspend fun getResolutionTime(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<ResolutionTimeBucket>>>
    suspend fun getAiPerformance(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<AiPerformanceStats>>

    // Reports
    suspend fun createReport(request: CreateReportRequest): ApiResult<ReportRequest>
    suspend fun getReports(): ApiResult<AdminFetchResult<List<ReportRequest>>>
    suspend fun getReport(id: String): ApiResult<ReportRequest>
    suspend fun downloadReport(report: ReportRequest): ApiResult<File>
    suspend fun deleteReport(id: String): ApiResult<Unit>

    // System Settings
    suspend fun getSystemSettings(): ApiResult<SystemSettings>
    suspend fun updateSystemSettings(settings: SystemSettings): ApiResult<SystemSettings>

    // Logout cleanup: clears Room cache + all downloaded report files inside `filesDir/reports/`
    suspend fun clearCacheAndDownloadedFiles()

    // Debug/demo hook (no-op in RemoteAdminRepository)
    suspend fun simulateConflictOnNextAction() {}
}
