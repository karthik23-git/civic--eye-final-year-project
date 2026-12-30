package com.civiceye.app.data.repository

import android.content.Context
import com.civiceye.app.data.api.AdminApiService
import com.civiceye.app.data.local.AdminCacheDao
import com.civiceye.app.data.local.AdminCacheEntity
import com.civiceye.app.data.models.AdminDepartment
import com.civiceye.app.data.models.AdminSummary
import com.civiceye.app.data.models.AdminUserListResponse
import com.civiceye.app.data.models.AiPerformanceStats
import com.civiceye.app.data.models.ApiErrorType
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
import com.civiceye.app.data.models.UpdateDepartmentStatusRequest
import com.civiceye.app.data.models.UpdateRolePermissionsRequest
import com.civiceye.app.data.models.UpdateUserRequest
import com.civiceye.app.data.models.UpdateUserStatusRequest
import com.civiceye.app.data.models.UserAccount
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.ReportFileHelper
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production implementation of [AdminRepository] backed by FastAPI (`USE_MOCK_API = false`),
 * with Room read-only offline cache for analytics/reports and safe partial-file cleanup on downloads.
 */
@Singleton
class RemoteAdminRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AdminApiService,
    private val cacheDao: AdminCacheDao,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : AdminRepository {

    private val summaryAdapter = moshi.adapter(AdminSummary::class.java)
    private val aiPerfAdapter = moshi.adapter(AiPerformanceStats::class.java)
    private val trendAdapter = moshi.adapter<List<TrendPoint>>(
        Types.newParameterizedType(List::class.java, TrendPoint::class.java),
    )
    private val areaAdapter = moshi.adapter<List<AreaBreakdownItem>>(
        Types.newParameterizedType(List::class.java, AreaBreakdownItem::class.java),
    )
    private val deptBreakdownAdapter = moshi.adapter<List<DepartmentBreakdownItem>>(
        Types.newParameterizedType(List::class.java, DepartmentBreakdownItem::class.java),
    )
    private val catBreakdownAdapter = moshi.adapter<List<CategoryBreakdownItem>>(
        Types.newParameterizedType(List::class.java, CategoryBreakdownItem::class.java),
    )
    private val resTimeAdapter = moshi.adapter<List<ResolutionTimeBucket>>(
        Types.newParameterizedType(List::class.java, ResolutionTimeBucket::class.java),
    )
    private val reportsAdapter = moshi.adapter<List<ReportRequest>>(
        Types.newParameterizedType(List::class.java, ReportRequest::class.java),
    )

    override suspend fun getUsers(
        role: String?,
        departmentId: String?,
        active: Boolean?,
        search: String?,
        page: Int,
        pageSize: Int,
    ): ApiResult<AdminUserListResponse> = safeCall("Could not load users.") {
        api.getUsers(role, departmentId, active, search, page, pageSize)
    }

    override suspend fun getUser(id: String): ApiResult<UserAccount> =
        safeCall("Could not load user.") { api.getUser(id) }

    override suspend fun createUser(request: CreateUserRequest): ApiResult<UserAccount> =
        safeCall("Could not create user.") { api.createUser(request) }

    override suspend fun updateUser(id: String, request: UpdateUserRequest): ApiResult<UserAccount> =
        safeCall("Could not update user.") { api.updateUser(id, request) }

    override suspend fun updateUserStatus(id: String, isActive: Boolean, reason: String): ApiResult<UserAccount> =
        safeCall("Could not change user status.") {
            api.updateUserStatus(id, UpdateUserStatusRequest(isActive, reason))
        }

    override suspend fun resetUserPassword(id: String): ApiResult<PasswordResetResult> =
        safeCall("Could not reset password.") { api.resetUserPassword(id) }

    override suspend fun getDepartments(): ApiResult<List<AdminDepartment>> =
        safeCall("Could not load departments.") { api.getDepartments() }

    override suspend fun createDepartment(request: CreateDepartmentRequest): ApiResult<AdminDepartment> =
        safeCall("Could not create department.") { api.createDepartment(request) }

    override suspend fun updateDepartment(id: String, request: UpdateDepartmentRequest): ApiResult<AdminDepartment> =
        safeCall("Could not update department.") { api.updateDepartment(id, request) }

    override suspend fun updateDepartmentStatus(id: String, isActive: Boolean): ApiResult<AdminDepartment> =
        safeCall("Could not update department status.") {
            api.updateDepartmentStatus(id, UpdateDepartmentStatusRequest(isActive))
        }

    override suspend fun getPermissions(): ApiResult<List<Permission>> =
        safeCall("Could not load permissions.") { api.getPermissions() }

    override suspend fun getRolePermissions(role: String): ApiResult<RolePermissions> =
        safeCall("Could not load role permissions.") { api.getRolePermissions(role) }

    override suspend fun updateRolePermissions(role: String, permissionKeys: List<String>): ApiResult<RolePermissions> =
        safeCall("Could not update permissions.") {
            api.updateRolePermissions(role, UpdateRolePermissionsRequest(permissionKeys))
        }

    override suspend fun getAuditLog(
        actor: String?,
        action: String?,
        entity: String?,
        dateFrom: String?,
        dateTo: String?,
        page: Int,
        pageSize: Int,
    ): ApiResult<AuditLogResponse> = safeCall("Could not load audit log.") {
        api.getAuditLog(actor, action, entity, dateFrom, dateTo, page, pageSize)
    }

    override suspend fun getSummary(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<AdminSummary>> =
        cachedFetch(
            key = query.cacheKey("summary"),
            encode = { summaryAdapter.toJson(it) },
            decode = { summaryAdapter.fromJson(it) },
            fetch = {
                api.getSummary(query.period.apiValue, query.dateFrom, query.dateTo, query.departmentId, query.area, query.category)
            },
        )

    override suspend fun getTrend(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<TrendPoint>>> =
        cachedFetch(
            key = query.cacheKey("trend"),
            encode = { trendAdapter.toJson(it) },
            decode = { trendAdapter.fromJson(it) },
            fetch = {
                api.getTrend(query.period.apiValue, query.dateFrom, query.dateTo, query.departmentId, query.area, query.category)
            },
        )

    override suspend fun getByArea(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<AreaBreakdownItem>>> =
        cachedFetch(
            key = query.cacheKey("by_area"),
            encode = { areaAdapter.toJson(it) },
            decode = { areaAdapter.fromJson(it) },
            fetch = { api.getByArea(query.period.apiValue, query.departmentId) },
        )

    override suspend fun getByDepartment(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<DepartmentBreakdownItem>>> =
        cachedFetch(
            key = query.cacheKey("by_dept"),
            encode = { deptBreakdownAdapter.toJson(it) },
            decode = { deptBreakdownAdapter.fromJson(it) },
            fetch = { api.getByDepartment(query.period.apiValue) },
        )

    override suspend fun getByCategory(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<CategoryBreakdownItem>>> =
        cachedFetch(
            key = query.cacheKey("by_cat"),
            encode = { catBreakdownAdapter.toJson(it) },
            decode = { catBreakdownAdapter.fromJson(it) },
            fetch = { api.getByCategory(query.period.apiValue, query.departmentId) },
        )

    override suspend fun getResolutionTime(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<ResolutionTimeBucket>>> =
        cachedFetch(
            key = query.cacheKey("res_time"),
            encode = { resTimeAdapter.toJson(it) },
            decode = { resTimeAdapter.fromJson(it) },
            fetch = { api.getResolutionTime(query.period.apiValue, query.departmentId) },
        )

    override suspend fun getAiPerformance(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<AiPerformanceStats>> =
        cachedFetch(
            key = query.cacheKey("ai_perf"),
            encode = { aiPerfAdapter.toJson(it) },
            decode = { aiPerfAdapter.fromJson(it) },
            fetch = { api.getAiPerformance(query.period.apiValue) },
        )

    override suspend fun createReport(request: CreateReportRequest): ApiResult<ReportRequest> =
        safeCall("Could not create report.") { api.createReport(request) }

    override suspend fun getReports(): ApiResult<AdminFetchResult<List<ReportRequest>>> =
        cachedFetch(
            key = "reports_list",
            encode = { reportsAdapter.toJson(it) },
            decode = { reportsAdapter.fromJson(it) },
            fetch = { api.getReports() },
        )

    override suspend fun getReport(id: String): ApiResult<ReportRequest> =
        safeCall("Could not load report status.") { api.getReport(id) }

    override suspend fun downloadReport(report: ReportRequest): ApiResult<File> {
        val target = ReportFileHelper.reportFile(context, report.id, report.reportFormat)
        if (target.exists() && target.length() > 0L && !networkUtils.isConnected()) {
            // Downloaded reports stay available offline.
            return ApiResult.Success(target)
        }
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to download report.")
        }
        val partFile = File(target.parentFile, "${target.name}.part")
        return try {
            val body = api.downloadReport(report.id)
            withContext(Dispatchers.IO) {
                body.byteStream().use { input ->
                    partFile.outputStream().use { output -> input.copyTo(output) }
                }
                if (target.exists()) target.delete()
                if (!partFile.renameTo(target)) {
                    partFile.copyTo(target, overwrite = true)
                    partFile.delete()
                }
            }
            ApiResult.Success(target)
        } catch (e: HttpException) {
            runCatching { if (partFile.exists()) partFile.delete() }
            mapHttpError(e.code(), "Download failed.")
        } catch (_: Exception) {
            // Always clean up partial files after an interrupted download.
            runCatching { if (partFile.exists()) partFile.delete() }
            ApiResult.Error(ApiErrorType.NETWORK, "Download interrupted. Tap Retry.")
        }
    }

    override suspend fun deleteReport(id: String): ApiResult<Unit> {
        val res = safeCall("Could not delete report.") { api.deleteReport(id) }
        if (res is ApiResult.Success) {
            ReportFileHelper.deleteReportFile(context, id, com.civiceye.app.data.models.ReportFormat.PDF)
            ReportFileHelper.deleteReportFile(context, id, com.civiceye.app.data.models.ReportFormat.XLSX)
        }
        return res
    }

    override suspend fun getSystemSettings(): ApiResult<SystemSettings> =
        safeCall("Could not load system settings.") { api.getSystemSettings() }

    override suspend fun updateSystemSettings(settings: SystemSettings): ApiResult<SystemSettings> =
        safeCall("Could not save system settings.") { api.updateSystemSettings(settings) }

    override suspend fun clearCacheAndDownloadedFiles() {
        cacheDao.clearAll()
        ReportFileHelper.clearAllReportFiles(context)
    }

    private suspend fun <T> safeCall(fallback: String, block: suspend () -> T): ApiResult<T> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        }
        return try {
            ApiResult.Success(block())
        } catch (e: HttpException) {
            mapHttpError(e.code(), fallback)
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error. Please retry.")
        }
    }

    private suspend fun <T> cachedFetch(
        key: String,
        encode: (T) -> String,
        decode: (String) -> T?,
        fetch: suspend () -> T,
    ): ApiResult<AdminFetchResult<T>> {
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.get(key)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline — no cached data available.")
            val decoded = runCatching { decode(cached.payloadJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached data.")
            return ApiResult.Success(
                AdminFetchResult(
                    data = decoded,
                    fromCache = true,
                    cachedAtMillis = cached.cachedAtMillis,
                    offlineMessage = "Offline mode — showing cached read-only data.",
                ),
            )
        }
        return try {
            val data = fetch()
            val now = System.currentTimeMillis()
            cacheDao.upsert(AdminCacheEntity(key, encode(data), now))
            ApiResult.Success(AdminFetchResult(data = data, cachedAtMillis = now))
        } catch (e: HttpException) {
            mapHttpError(e.code(), "Could not load analytics.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.NETWORK, "Network error loading data.")
        }
    }

    private fun mapHttpError(code: Int, fallback: String): ApiResult.Error = when (code) {
        401, 403 -> ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Admin access required or session expired.")
        404 -> ApiResult.Error(ApiErrorType.NOT_FOUND, "Record not found.")
        409 -> ApiResult.Error(ApiErrorType.CONFLICT, "Another admin changed this record. Refreshing latest state.")
        else -> ApiResult.Error(ApiErrorType.UNKNOWN, "$fallback (HTTP $code)")
    }
}
