package com.civiceye.app.data.repository

import android.content.Context
import com.civiceye.app.data.local.AdminCacheDao
import com.civiceye.app.data.local.AdminCacheEntity
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.AdminAnalyticsPeriod
import com.civiceye.app.data.models.AdminDepartment
import com.civiceye.app.data.models.AdminSummary
import com.civiceye.app.data.models.AdminUserListResponse
import com.civiceye.app.data.models.AiPerformanceStats
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.AreaBreakdownItem
import com.civiceye.app.data.models.AuditLogItem
import com.civiceye.app.data.models.AuditLogResponse
import com.civiceye.app.data.models.CategoryBreakdownItem
import com.civiceye.app.data.models.CreateDepartmentRequest
import com.civiceye.app.data.models.CreateReportRequest
import com.civiceye.app.data.models.CreateUserRequest
import com.civiceye.app.data.models.DepartmentBreakdownItem
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.PasswordResetResult
import com.civiceye.app.data.models.Permission
import com.civiceye.app.data.models.ReportFormat
import com.civiceye.app.data.models.ReportRequest
import com.civiceye.app.data.models.ReportStatus
import com.civiceye.app.data.models.ResolutionTimeBucket
import com.civiceye.app.data.models.RolePermissions
import com.civiceye.app.data.models.SystemSettings
import com.civiceye.app.data.models.TrendPoint
import com.civiceye.app.data.models.UpdateDepartmentRequest
import com.civiceye.app.data.models.UpdateUserRequest
import com.civiceye.app.data.models.UserAccount
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.utils.AdminRules
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.ReportFileHelper
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mock implementation of [AdminRepository] controlled by `BuildConfig.USE_MOCK_API`.
 *
 * Seeded dataset (all labelled `demo_mode = true` / "Demo data"):
 * - **25 users** across Citizen, Officer, Worker, and Admin (including inactive accounts).
 * - **5 departments** (one with 0 open complaints so deactivation can be tested safely).
 * - **12 months** of analytics numbers.
 * - **40 audit log rows** (immutable; every admin action appends a new row).
 * - **5 report requests** covering every status (`queued`, `generating`, `ready` PDF, `ready` XLSX, `failed`).
 * - Downloads copy real bundled `assets/sample_report.pdf` or `sample_report.xlsx` into private storage.
 */
@Singleton
class FakeAdminRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cacheDao: AdminCacheDao,
    private val tokenStorage: SecureTokenStorage,
    private val trackingRepository: TrackingRepository,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : AdminRepository {

    private val lock = Any()
    private val users = mutableListOf<UserAccount>()
    private val departments = mutableListOf<AdminDepartment>()
    private val permissions = mutableListOf<Permission>()
    private val rolePermissions = mutableMapOf<String, MutableList<String>>()
    private val auditLogs = mutableListOf<AuditLogItem>()
    private val reports = mutableListOf<ReportRequest>()
    private val reportFetchCounts = mutableMapOf<String, Int>()
    private var settings = AdminRules.defaultSettings().copy(updatedAt = isoDaysAgo(5))
    private var conflictArmed = false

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

    init {
        seedDepartments()
        seedUsers()
        seedPermissions()
        seedAuditLogs()
        seedReports()
    }

    private suspend fun requireAdmin() = run {
        val user = tokenStorage.getUser()
        when {
            user == null -> null to ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in first.")
            user.userRole != UserRole.ADMIN -> null to ApiResult.Error(
                ApiErrorType.UNAUTHORIZED,
                "Admin access required.",
            )
            else -> user to null
        }
    }

    private fun checkConflict(): ApiResult.Error? = synchronized(lock) {
        if (conflictArmed) {
            conflictArmed = false
            ApiResult.Error(
                ApiErrorType.CONFLICT,
                "Another admin changed this record. Refreshing latest state.",
            )
        } else {
            null
        }
    }

    private fun appendAuditLocked(
        actorName: String,
        actorRole: String,
        action: String,
        entityType: String,
        entityId: String,
        oldValue: String? = null,
        newValue: String? = null,
    ) {
        auditLogs.add(
            0,
            AuditLogItem(
                id = "aud-${UUID.randomUUID().toString().take(8)}",
                actorName = actorName,
                actorRole = actorRole,
                action = action,
                entityType = entityType,
                entityId = entityId,
                oldValue = oldValue,
                newValue = newValue,
                ipAddress = "10.0.2.15",
                createdAt = Instant.now().toString(),
            ),
        )
    }

    // ---- Users ----

    override suspend fun getUsers(
        role: String?,
        departmentId: String?,
        active: Boolean?,
        search: String?,
        page: Int,
        pageSize: Int,
    ): ApiResult<AdminUserListResponse> {
        val (_, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        return synchronized(lock) {
            val filtered = users.filter { u ->
                val roleOk = role.isNullOrBlank() || u.role.equals(role, ignoreCase = true)
                val deptOk = departmentId.isNullOrBlank() || u.departmentId == departmentId
                val activeOk = active == null || u.isActive == active
                val q = search?.trim().orEmpty()
                val searchOk = q.isEmpty() ||
                    u.fullName.contains(q, ignoreCase = true) ||
                    u.email.contains(q, ignoreCase = true) ||
                    u.phone.contains(q, ignoreCase = true)
                roleOk && deptOk && activeOk && searchOk
            }
            val safePage = page.coerceAtLeast(1)
            val safeSize = pageSize.coerceAtLeast(1)
            val from = ((safePage - 1) * safeSize).coerceAtMost(filtered.size)
            val to = (from + safeSize).coerceAtMost(filtered.size)
            ApiResult.Success(
                AdminUserListResponse(
                    items = filtered.subList(from, to),
                    page = safePage,
                    pageSize = safeSize,
                    total = filtered.size,
                    hasMore = to < filtered.size,
                ),
            )
        }
    }

    override suspend fun getUser(id: String): ApiResult<UserAccount> {
        val (_, err) = requireAdmin()
        if (err != null) return err
        val found = synchronized(lock) { users.firstOrNull { it.id == id } }
        return if (found != null) ApiResult.Success(found)
        else ApiResult.Error(ApiErrorType.NOT_FOUND, "User not found.")
    }

    override suspend fun createUser(request: CreateUserRequest): ApiResult<UserAccount> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        checkConflict()?.let { return it }
        val role = UserRole.fromApiValue(request.role)
        AdminRules.validateCreateUser(
            request.fullName,
            request.email,
            request.phone,
            role,
            request.departmentId,
            request.temporaryPassword,
        )?.let { return ApiResult.Error(ApiErrorType.VALIDATION, it) }

        return synchronized(lock) {
            if (users.any { it.email.equals(request.email.trim(), ignoreCase = true) }) {
                return@synchronized ApiResult.Error(ApiErrorType.CONFLICT, "Email address already exists.")
            }
            val deptName = departments.firstOrNull { it.id == request.departmentId }?.name
            val created = UserAccount(
                id = "usr-${UUID.randomUUID().toString().take(8)}",
                fullName = request.fullName.trim(),
                email = request.email.trim().lowercase(),
                phone = request.phone.trim(),
                role = role.apiValue,
                departmentId = request.departmentId,
                departmentName = deptName,
                isActive = true,
                mustChangePassword = true,
                createdAt = Instant.now().toString(),
            )
            users.add(0, created)
            appendAuditLocked(
                actorName = admin!!.fullName,
                actorRole = admin.userRole.displayName,
                action = "user_created",
                entityType = "user",
                entityId = created.id,
                oldValue = null,
                newValue = "${created.fullName} (${created.role})",
            )
            ApiResult.Success(created)
        }
    }

    override suspend fun updateUser(id: String, request: UpdateUserRequest): ApiResult<UserAccount> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        checkConflict()?.let { return it }
        return synchronized(lock) {
            val idx = users.indexOfFirst { it.id == id }
            if (idx == -1) return@synchronized ApiResult.Error(ApiErrorType.NOT_FOUND, "User not found.")
            val old = users[idx]
            val deptName = departments.firstOrNull { it.id == request.departmentId }?.name
            val updated = old.copy(
                fullName = request.fullName.trim(),
                phone = request.phone.trim(),
                role = request.role,
                departmentId = request.departmentId,
                departmentName = deptName,
            )
            users[idx] = updated
            appendAuditLocked(
                actorName = admin!!.fullName,
                actorRole = admin.userRole.displayName,
                action = "user_updated",
                entityType = "user",
                entityId = id,
                oldValue = "${old.fullName} (${old.role})",
                newValue = "${updated.fullName} (${updated.role})",
            )
            ApiResult.Success(updated)
        }
    }

    override suspend fun updateUserStatus(id: String, isActive: Boolean, reason: String): ApiResult<UserAccount> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        checkConflict()?.let { return it }
        return synchronized(lock) {
            val idx = users.indexOfFirst { it.id == id }
            if (idx == -1) return@synchronized ApiResult.Error(ApiErrorType.NOT_FOUND, "User not found.")
            val target = users[idx]
            val activeAdmins = users.count { it.userRole == UserRole.ADMIN && it.isActive }
            AdminRules.validateUserStatusChange(
                currentAdminId = admin!!.id,
                target = target,
                newActive = isActive,
                reason = reason,
                activeAdminCount = activeAdmins,
            )?.let { return@synchronized ApiResult.Error(ApiErrorType.VALIDATION, it) }

            val updated = target.copy(isActive = isActive)
            users[idx] = updated
            appendAuditLocked(
                actorName = admin.fullName,
                actorRole = admin.userRole.displayName,
                action = if (isActive) "user_activated" else "user_deactivated",
                entityType = "user",
                entityId = id,
                oldValue = "is_active=${target.isActive}",
                newValue = "is_active=$isActive; reason=${reason.trim()}",
            )
            ApiResult.Success(updated)
        }
    }

    override suspend fun resetUserPassword(id: String): ApiResult<PasswordResetResult> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        val tempPass = "CE-${UUID.randomUUID().toString().take(8).uppercase()}"
        return synchronized(lock) {
            val idx = users.indexOfFirst { it.id == id }
            if (idx == -1) return@synchronized ApiResult.Error(ApiErrorType.NOT_FOUND, "User not found.")
            users[idx] = users[idx].copy(mustChangePassword = true)
            // Audit log records that a reset happened, NEVER the password itself.
            appendAuditLocked(
                actorName = admin!!.fullName,
                actorRole = admin.userRole.displayName,
                action = "password_reset",
                entityType = "user",
                entityId = id,
                oldValue = "password_set",
                newValue = "temporary_password_issued (must_change=true)",
            )
            ApiResult.Success(PasswordResetResult(userId = id, temporaryPassword = tempPass))
        }
    }

    // ---- Departments ----

    override suspend fun getDepartments(): ApiResult<List<AdminDepartment>> {
        val (_, err) = requireAdmin()
        if (err != null) return err
        return ApiResult.Success(synchronized(lock) { departments.toList() })
    }

    override suspend fun createDepartment(request: CreateDepartmentRequest): ApiResult<AdminDepartment> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        if (request.name.trim().length < 2) {
            return ApiResult.Error(ApiErrorType.VALIDATION, "Enter a valid department name.")
        }
        return synchronized(lock) {
            val created = AdminDepartment(
                id = "dept-${UUID.randomUUID().toString().take(6)}",
                name = request.name.trim(),
                description = request.description.trim(),
                isActive = true,
            )
            departments.add(created)
            appendAuditLocked(
                actorName = admin!!.fullName,
                actorRole = admin.userRole.displayName,
                action = "department_created",
                entityType = "department",
                entityId = created.id,
                newValue = created.name,
            )
            ApiResult.Success(created)
        }
    }

    override suspend fun updateDepartment(id: String, request: UpdateDepartmentRequest): ApiResult<AdminDepartment> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        return synchronized(lock) {
            val idx = departments.indexOfFirst { it.id == id }
            if (idx == -1) return@synchronized ApiResult.Error(ApiErrorType.NOT_FOUND, "Department not found.")
            val old = departments[idx]
            val updated = old.copy(name = request.name.trim(), description = request.description.trim())
            departments[idx] = updated
            appendAuditLocked(
                actorName = admin!!.fullName,
                actorRole = admin.userRole.displayName,
                action = "department_updated",
                entityType = "department",
                entityId = id,
                oldValue = old.name,
                newValue = updated.name,
            )
            ApiResult.Success(updated)
        }
    }

    override suspend fun updateDepartmentStatus(id: String, isActive: Boolean): ApiResult<AdminDepartment> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        return synchronized(lock) {
            val idx = departments.indexOfFirst { it.id == id }
            if (idx == -1) return@synchronized ApiResult.Error(ApiErrorType.NOT_FOUND, "Department not found.")
            val dept = departments[idx]
            if (!isActive) {
                AdminRules.validateDepartmentDeactivation(dept.openComplaintCount)?.let {
                    return@synchronized ApiResult.Error(ApiErrorType.VALIDATION, it)
                }
            }
            val updated = dept.copy(isActive = isActive)
            departments[idx] = updated
            appendAuditLocked(
                actorName = admin!!.fullName,
                actorRole = admin.userRole.displayName,
                action = if (isActive) "department_activated" else "department_deactivated",
                entityType = "department",
                entityId = id,
                oldValue = "is_active=${dept.isActive}",
                newValue = "is_active=$isActive",
            )
            ApiResult.Success(updated)
        }
    }

    // ---- Permissions ----

    override suspend fun getPermissions(): ApiResult<List<Permission>> {
        val (_, err) = requireAdmin()
        if (err != null) return err
        return ApiResult.Success(synchronized(lock) { permissions.toList() })
    }

    override suspend fun getRolePermissions(role: String): ApiResult<RolePermissions> {
        val (_, err) = requireAdmin()
        if (err != null) return err
        val r = UserRole.fromApiValue(role)
        val keys = synchronized(lock) { rolePermissions[r.apiValue]?.toList().orEmpty() }
        return ApiResult.Success(RolePermissions(role = r.apiValue, permissionKeys = keys))
    }

    override suspend fun updateRolePermissions(role: String, permissionKeys: List<String>): ApiResult<RolePermissions> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        val r = UserRole.fromApiValue(role)
        val sanitized = AdminRules.sanitizeRolePermissions(r, permissionKeys)
        return synchronized(lock) {
            val oldKeys = rolePermissions[r.apiValue]?.sorted().orEmpty()
            rolePermissions[r.apiValue] = sanitized.toMutableList()
            appendAuditLocked(
                actorName = admin!!.fullName,
                actorRole = admin.userRole.displayName,
                action = "permissions_updated",
                entityType = "role",
                entityId = r.apiValue,
                oldValue = oldKeys.joinToString(", "),
                newValue = sanitized.joinToString(", "),
            )
            ApiResult.Success(RolePermissions(role = r.apiValue, permissionKeys = sanitized))
        }
    }

    // ---- Audit Log (immutable, read-only) ----

    override suspend fun getAuditLog(
        actor: String?,
        action: String?,
        entity: String?,
        dateFrom: String?,
        dateTo: String?,
        page: Int,
        pageSize: Int,
    ): ApiResult<AuditLogResponse> {
        val (_, err) = requireAdmin()
        if (err != null) return err
        return synchronized(lock) {
            val filtered = auditLogs.filter { row ->
                val actorOk = actor.isNullOrBlank() || row.actorName.contains(actor, ignoreCase = true)
                val actionOk = action.isNullOrBlank() || row.action.contains(action, ignoreCase = true)
                val entityOk = entity.isNullOrBlank() || row.entityType.equals(entity, ignoreCase = true)
                actorOk && actionOk && entityOk
            }
            val safePage = page.coerceAtLeast(1)
            val safeSize = pageSize.coerceAtLeast(1)
            val from = ((safePage - 1) * safeSize).coerceAtMost(filtered.size)
            val to = (from + safeSize).coerceAtMost(filtered.size)
            ApiResult.Success(
                AuditLogResponse(
                    items = filtered.subList(from, to),
                    page = safePage,
                    pageSize = safeSize,
                    total = filtered.size,
                    hasMore = to < filtered.size,
                ),
            )
        }
    }

    // ---- Analytics (cached read-only in Room, labelled demo_mode = true) ----

    override suspend fun getSummary(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<AdminSummary>> =
        cachedMock(
            key = query.cacheKey("summary"),
            encode = { summaryAdapter.toJson(it) },
            decode = { summaryAdapter.fromJson(it) },
        ) {
            val mult = periodMultiplier(query.period)
            synchronized(lock) {
                AdminSummary(
                    totalUsers = users.size,
                    citizens = users.count { it.userRole == UserRole.CITIZEN },
                    officers = users.count { it.userRole == UserRole.OFFICER },
                    workers = users.count { it.userRole == UserRole.WORKER },
                    admins = users.count { it.userRole == UserRole.ADMIN },
                    activeUsers = users.count { it.isActive },
                    totalComplaints = (180 * mult).toInt(),
                    resolved = (138 * mult).toInt(),
                    pending = (42 * mult).toInt(),
                    critical = (9 * mult).toInt().coerceAtLeast(1),
                    overdue = (12 * mult).toInt().coerceAtLeast(1),
                    reopened = (5 * mult).toInt().coerceAtLeast(1),
                    averageResolutionHours = 28.4,
                    period = query.period.apiValue,
                    updatedAt = Instant.now().toString(),
                    demoMode = true,
                )
            }
        }

    override suspend fun getTrend(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<TrendPoint>>> =
        cachedMock(
            key = query.cacheKey("trend"),
            encode = { trendAdapter.toJson(it) },
            decode = { trendAdapter.fromJson(it) },
        ) {
            val all12 = listOf(
                TrendPoint("Jan", 112, 98), TrendPoint("Feb", 124, 110), TrendPoint("Mar", 138, 129),
                TrendPoint("Apr", 145, 132), TrendPoint("May", 160, 149), TrendPoint("Jun", 152, 141),
                TrendPoint("Jul", 174, 162), TrendPoint("Aug", 168, 159), TrendPoint("Sep", 158, 148),
                TrendPoint("Oct", 181, 167), TrendPoint("Nov", 176, 160), TrendPoint("Dec", 180, 138),
            )
            when (query.period) {
                AdminAnalyticsPeriod.TODAY -> listOf(TrendPoint("Today", 8, 5))
                AdminAnalyticsPeriod.DAYS_7 -> listOf(
                    TrendPoint("Mon", 12, 10), TrendPoint("Tue", 14, 11), TrendPoint("Wed", 9, 12),
                    TrendPoint("Thu", 15, 10), TrendPoint("Fri", 11, 9), TrendPoint("Sat", 7, 6), TrendPoint("Sun", 6, 4),
                )
                AdminAnalyticsPeriod.DAYS_30 -> all12.takeLast(4)
                else -> all12
            }
        }

    override suspend fun getByArea(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<AreaBreakdownItem>>> =
        cachedMock(
            key = query.cacheKey("by_area"),
            encode = { areaAdapter.toJson(it) },
            decode = { areaAdapter.fromJson(it) },
        ) {
            val m = periodMultiplier(query.period)
            listOf(
                AreaBreakdownItem("Indiranagar", (42 * m).toInt(), (33 * m).toInt(), (9 * m).toInt()),
                AreaBreakdownItem("Koramangala", (38 * m).toInt(), (29 * m).toInt(), (9 * m).toInt()),
                AreaBreakdownItem("Whitefield", (31 * m).toInt(), (24 * m).toInt(), (7 * m).toInt()),
                AreaBreakdownItem("HSR Layout", (26 * m).toInt(), (21 * m).toInt(), (5 * m).toInt()),
                AreaBreakdownItem("Jayanagar", (22 * m).toInt(), (18 * m).toInt(), (4 * m).toInt()),
                AreaBreakdownItem("Veerappanchatram Main Junction", (14 * m).toInt(), (9 * m).toInt(), (5 * m).toInt()),
            )
        }

    override suspend fun getByDepartment(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<DepartmentBreakdownItem>>> =
        cachedMock(
            key = query.cacheKey("by_dept"),
            encode = { deptBreakdownAdapter.toJson(it) },
            decode = { deptBreakdownAdapter.fromJson(it) },
        ) {
            synchronized(lock) {
                departments.map { d ->
                    DepartmentBreakdownItem(
                        departmentId = d.id,
                        name = d.name,
                        total = d.complaintCount,
                        resolved = (d.complaintCount - d.openComplaintCount).coerceAtLeast(0),
                        overdue = if (d.openComplaintCount > 0) (d.openComplaintCount / 3).coerceAtLeast(1) else 0,
                        avgResolutionHours = when (d.id) {
                            "dept-roads" -> 31.2
                            "dept-waste" -> 18.5
                            "dept-elec" -> 22.0
                            "dept-drain" -> 36.4
                            else -> 0.0
                        },
                        workerCount = d.workerCount,
                    )
                }
            }
        }

    override suspend fun getByCategory(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<CategoryBreakdownItem>>> =
        cachedMock(
            key = query.cacheKey("by_cat"),
            encode = { catBreakdownAdapter.toJson(it) },
            decode = { catBreakdownAdapter.fromJson(it) },
        ) {
            val m = periodMultiplier(query.period)
            listOf(
                CategoryBreakdownItem("Pothole", (54 * m).toInt(), (41 * m).toInt()),
                CategoryBreakdownItem("Garbage", (42 * m).toInt(), (36 * m).toInt()),
                CategoryBreakdownItem("Drainage Blockage", (31 * m).toInt(), (22 * m).toInt()),
                CategoryBreakdownItem("Broken Streetlight", (28 * m).toInt(), (23 * m).toInt()),
                CategoryBreakdownItem("Road Damage", (16 * m).toInt(), (10 * m).toInt()),
                CategoryBreakdownItem("Waterlogging", (9 * m).toInt(), (6 * m).toInt()),
            )
        }

    override suspend fun getResolutionTime(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<List<ResolutionTimeBucket>>> =
        cachedMock(
            key = query.cacheKey("res_time"),
            encode = { resTimeAdapter.toJson(it) },
            decode = { resTimeAdapter.fromJson(it) },
        ) {
            listOf(
                ResolutionTimeBucket("< 12h", 8.2, 42),
                ResolutionTimeBucket("12–24h", 18.6, 51),
                ResolutionTimeBucket("24–72h", 44.1, 33),
                ResolutionTimeBucket("> 72h", 96.4, 12),
            )
        }

    override suspend fun getAiPerformance(query: AdminAnalyticsQuery): ApiResult<AdminFetchResult<AiPerformanceStats>> =
        cachedMock(
            key = query.cacheKey("ai_perf"),
            encode = { aiPerfAdapter.toJson(it) },
            decode = { aiPerfAdapter.fromJson(it) },
        ) {
            AiPerformanceStats(
                detectionManualReviewCount = 24,
                detectionTotalCount = 162,
                categoryOverrideCount = 19,
                categoryConfirmedCount = 143,
                priorityOverrideCount = 14,
                priorityConfirmedCount = 128,
                duplicateConfirmedCount = 27,
                duplicateRejectedCount = 11,
                verificationAgreedCount = 86,
                verificationDisagreedCount = 15,
                updatedAt = Instant.now().toString(),
                demoMode = true,
            )
        }

    // ---- Reports ----

    override suspend fun createReport(request: CreateReportRequest): ApiResult<ReportRequest> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        val period = AdminAnalyticsPeriod.fromApiValue(request.period)
        AdminRules.validateReportRequest(period, request.dateFrom, request.dateTo)?.let {
            return ApiResult.Error(ApiErrorType.VALIDATION, it)
        }
        val created = synchronized(lock) {
            val id = "rep-${UUID.randomUUID().toString().take(8)}"
            val r = ReportRequest(
                id = id,
                type = request.type,
                format = request.format,
                period = request.period,
                filters = request.filters,
                status = ReportStatus.QUEUED.apiValue,
                fileUrl = null,
                fileSize = 0L,
                createdBy = admin!!.fullName,
                createdAt = Instant.now().toString(),
                expiresAt = Instant.now().plus(settings.reportExpiryDays.toLong(), ChronoUnit.DAYS).toString(),
                demoMode = true,
            )
            reports.add(0, r)
            reportFetchCounts[id] = 0
            appendAuditLocked(
                actorName = admin.fullName,
                actorRole = admin.userRole.displayName,
                action = "report_requested",
                entityType = "report",
                entityId = id,
                newValue = "${r.type} (${r.format}) period=${r.period}",
            )
            r
        }
        return ApiResult.Success(created)
    }

    override suspend fun getReports(): ApiResult<AdminFetchResult<List<ReportRequest>>> =
        cachedMock(
            key = "reports_list",
            encode = { reportsAdapter.toJson(it) },
            decode = { reportsAdapter.fromJson(it) },
        ) {
            synchronized(lock) {
                reports.map { advanceMockReportIfNeeded(it) }
            }
        }

    override suspend fun getReport(id: String): ApiResult<ReportRequest> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        var readyNotif: AppNotification? = null
        val updated = synchronized(lock) {
            val idx = reports.indexOfFirst { it.id == id }
            if (idx == -1) return@synchronized null
            val before = reports[idx]
            val after = advanceMockReportIfNeeded(before)
            reports[idx] = after
            if (before.reportStatus != ReportStatus.READY && after.reportStatus == ReportStatus.READY) {
                readyNotif = AppNotification(
                    id = "notif-${UUID.randomUUID().toString().take(8)}",
                    userId = admin!!.id,
                    complaintId = after.id,
                    complaintCode = after.id,
                    type = NotificationType.REPORT_READY.apiValue,
                    title = "Report ready: ${after.reportType.label}",
                    message = "Your ${after.reportFormat.label} report is ready to download.",
                    isRead = false,
                    createdAt = Instant.now().toString(),
                )
            }
            after
        } ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Report not found.")
        readyNotif?.let { emitNotification(it) }
        return ApiResult.Success(updated)
    }

    override suspend fun downloadReport(report: ReportRequest): ApiResult<File> {
        val target = ReportFileHelper.reportFile(context, report.id, report.reportFormat)
        if (target.exists() && target.length() > 0L) {
            return ApiResult.Success(target)
        }
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to download report.")
        }
        val assetName = if (report.reportFormat == ReportFormat.PDF) {
            "sample_report.pdf"
        } else {
            "sample_report.xlsx"
        }
        return try {
            withContext(Dispatchers.IO) {
                context.assets.open(assetName).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
            synchronized(lock) {
                val idx = reports.indexOfFirst { it.id == report.id }
                if (idx != -1) {
                    reports[idx] = reports[idx].copy(
                        localFilePath = target.absolutePath,
                        fileSize = target.length(),
                    )
                }
            }
            ApiResult.Success(target)
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorType.UNKNOWN, "Could not copy bundled sample report.")
        }
    }

    override suspend fun deleteReport(id: String): ApiResult<Unit> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        synchronized(lock) {
            val idx = reports.indexOfFirst { it.id == id }
            if (idx != -1) {
                val removed = reports.removeAt(idx)
                ReportFileHelper.deleteReportFile(context, id, removed.reportFormat)
                appendAuditLocked(
                    actorName = admin!!.fullName,
                    actorRole = admin.userRole.displayName,
                    action = "report_deleted",
                    entityType = "report",
                    entityId = id,
                    oldValue = removed.type,
                )
            }
        }
        return ApiResult.Success(Unit)
    }

    // ---- System Settings ----

    override suspend fun getSystemSettings(): ApiResult<SystemSettings> {
        val (_, err) = requireAdmin()
        if (err != null) return err
        return ApiResult.Success(synchronized(lock) { settings })
    }

    override suspend fun updateSystemSettings(settings: SystemSettings): ApiResult<SystemSettings> {
        val (admin, err) = requireAdmin()
        if (err != null) return err
        if (!networkUtils.isConnected()) return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet.")
        checkConflict()?.let { return it }
        AdminRules.validateSystemSettings(settings)?.let {
            return ApiResult.Error(ApiErrorType.VALIDATION, it)
        }
        return synchronized(lock) {
            val old = this.settings
            val updated = settings.copy(
                updatedByName = admin!!.fullName,
                updatedAt = Instant.now().toString(),
            )
            this.settings = updated
            appendAuditLocked(
                actorName = admin.fullName,
                actorRole = admin.userRole.displayName,
                action = "system_settings_updated",
                entityType = "settings",
                entityId = "system",
                oldValue = "reopen=${old.reopenWindowDays}d, confirm=${old.confirmWindowDays}d, expiry=${old.reportExpiryDays}d",
                newValue = "reopen=${updated.reopenWindowDays}d, confirm=${updated.confirmWindowDays}d, expiry=${updated.reportExpiryDays}d",
            )
            ApiResult.Success(updated)
        }
    }

    override suspend fun clearCacheAndDownloadedFiles() {
        cacheDao.clearAll()
        ReportFileHelper.clearAllReportFiles(context)
    }

    override suspend fun simulateConflictOnNextAction() {
        synchronized(lock) { conflictArmed = true }
    }

    private fun advanceMockReportIfNeeded(report: ReportRequest): ReportRequest {
        val current = report.reportStatus
        if (current != ReportStatus.QUEUED && current != ReportStatus.GENERATING) return report
        val count = (reportFetchCounts[report.id] ?: 0) + 1
        reportFetchCounts[report.id] = count
        return when {
            current == ReportStatus.QUEUED && count >= 2 ->
                report.copy(status = ReportStatus.GENERATING.apiValue)
            current == ReportStatus.GENERATING && count >= 3 ->
                report.copy(
                    status = ReportStatus.READY.apiValue,
                    fileUrl = "mock://reports/${report.id}.${report.reportFormat.extension}",
                    fileSize = if (report.reportFormat == ReportFormat.PDF) 18_420L else 12_850L,
                )
            else -> report
        }
    }

    private suspend fun <T> cachedMock(
        key: String,
        encode: (T) -> String,
        decode: (String) -> T?,
        build: () -> T,
    ): ApiResult<AdminFetchResult<T>> {
        val (_, err) = requireAdmin()
        if (err != null) return err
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
        val value = build()
        val now = System.currentTimeMillis()
        cacheDao.upsert(AdminCacheEntity(key, encode(value), now))
        return ApiResult.Success(AdminFetchResult(data = value, cachedAtMillis = now))
    }

    private suspend fun emitNotification(notification: AppNotification) {
        if (trackingRepository is FakeTrackingRepository) {
            trackingRepository.enqueueServerNotification(notification)
        } else {
            trackingRepository.saveIncomingNotification(notification)
        }
    }

    private fun periodMultiplier(period: AdminAnalyticsPeriod): Double = when (period) {
        AdminAnalyticsPeriod.TODAY -> 0.08
        AdminAnalyticsPeriod.DAYS_7 -> 0.25
        AdminAnalyticsPeriod.DAYS_30 -> 1.0
        AdminAnalyticsPeriod.MONTHS_12 -> 10.5
        AdminAnalyticsPeriod.CUSTOM -> 1.2
    }

    private fun isoDaysAgo(days: Long): String = Instant.now().minus(days, ChronoUnit.DAYS).toString()

    // ---- Seeding: 5 departments, 25 users, permissions, 40 audit rows, 5 reports ----

    private fun seedDepartments() {
        departments += listOf(
            AdminDepartment("dept-roads", "Roads & Bridges", "Potholes, cracks, and resurfacing.", true, 2, 4, 68, 16),
            AdminDepartment("dept-waste", "Solid Waste", "Garbage collection and open dumps.", true, 1, 3, 44, 8),
            AdminDepartment("dept-elec", "Streetlights & Power", "LED fixtures, cables, and poles.", true, 1, 2, 32, 6),
            AdminDepartment("dept-drain", "Stormwater Drains", "Blockages, silt, and waterlogging.", true, 1, 2, 36, 12),
            AdminDepartment("dept-parks", "Parks & Gardens", "Public park maintenance (no open complaints).", true, 0, 1, 0, 0),
        )
    }

    private fun seedUsers() {
        // 2 Admins (1 active matches seeded admin login, 1 inactive)
        users += UserAccount("u-admin-1", "Meera Iyer", "admin@civiceye.in", "9876543213", UserRole.ADMIN.apiValue, null, null, true, false, isoDaysAgo(180), isoDaysAgo(0))
        users += UserAccount("u-admin-2", "Vikram Menon", "vikram.admin@civiceye.in", "9876543299", UserRole.ADMIN.apiValue, null, null, true, false, isoDaysAgo(120), isoDaysAgo(2))
        // 5 Officers (1 inactive)
        val officerNames = listOf("Rohan Kulkarni", "Priya Nair", "Siddharth Rao", "Kavitha S", "Ajay Verma")
        officerNames.forEachIndexed { i, name ->
            val d = departments[i % 4]
            users += UserAccount(
                id = "u-officer-${i + 1}",
                fullName = name,
                email = if (i == 0) "officer@civiceye.in" else "officer${i + 1}@civiceye.in",
                phone = "987650010$i",
                role = UserRole.OFFICER.apiValue,
                departmentId = d.id,
                departmentName = d.name,
                isActive = i != 4,
                createdAt = isoDaysAgo(150L - i * 10),
                lastLoginAt = isoDaysAgo(i.toLong()),
            )
        }
        // 8 Workers (1 inactive)
        val workerNames = listOf("Karthik Raja", "Saravanan M", "Prakash V", "Dinesh Kumar", "Anil Verma", "Mahesh Gowda", "Deepak Joshi", "Santosh B")
        workerNames.forEachIndexed { i, name ->
            val d = departments[i % 5]
            users += UserAccount(
                id = "u-worker-${i + 1}",
                fullName = name,
                email = if (i == 0) "worker@civiceye.in" else "worker${i + 1}@civiceye.in",
                phone = "987650020$i",
                role = UserRole.WORKER.apiValue,
                departmentId = d.id,
                departmentName = d.name,
                isActive = i != 7,
                createdAt = isoDaysAgo(130L - i * 8),
                lastLoginAt = isoDaysAgo((i % 5).toLong()),
            )
        }
        // 10 Citizens (1 inactive) -> total = 25 users
        val citizenNames = listOf("Ananya Sharma", "Arjun Reddy", "Divya Krishnan", "Nikhil Jain", "Pooja Patel", "Rahul Das", "Sneha Pillai", "Varun Gupta", "Lakshmi N", "Harish B")
        citizenNames.forEachIndexed { i, name ->
            users += UserAccount(
                id = "u-citizen-${i + 1}",
                fullName = name,
                email = if (i == 0) "citizen@civiceye.in" else "citizen${i + 1}@civiceye.in",
                phone = "987650030$i",
                role = UserRole.CITIZEN.apiValue,
                departmentId = null,
                departmentName = null,
                isActive = i != 9,
                createdAt = isoDaysAgo(90L - i * 6),
                lastLoginAt = isoDaysAgo((i % 7).toLong()),
            )
        }
    }

    private fun seedPermissions() {
        permissions += listOf(
            Permission("view_all_complaints", "View all complaints", "Browse complaints across all departments."),
            Permission("manage_users", "Manage users", "Create, edit, deactivate accounts and reset passwords."),
            Permission("manage_departments", "Manage departments", "Add, edit, or deactivate municipal departments."),
            Permission("manage_categories", "Manage categories", "Configure complaint categories and routing."),
            Permission("view_analytics", "View analytics", "Open city-wide charts and AI metrics."),
            Permission("export_reports", "Export reports", "Generate, download, and share PDF/Excel reports."),
            Permission("view_audit_log", "View audit log", "Inspect immutable admin & system audit entries."),
            Permission("edit_system_settings", "Edit system settings", "Update global windows, overdue rules, and expiry."),
        )
        rolePermissions[UserRole.ADMIN.apiValue] = permissions.map { it.key }.toMutableList()
        rolePermissions[UserRole.OFFICER.apiValue] = mutableListOf("view_all_complaints", "view_analytics")
        rolePermissions[UserRole.WORKER.apiValue] = mutableListOf()
        rolePermissions[UserRole.CITIZEN.apiValue] = mutableListOf()
    }

    private fun seedAuditLogs() {
        val actions = listOf(
            Triple("user_created", "user", "Created field worker account"),
            Triple("department_updated", "department", "Updated description"),
            Triple("report_requested", "report", "Requested monthly_summary (pdf)"),
            Triple("permissions_updated", "role", "Updated officer permissions"),
            Triple("system_settings_updated", "settings", "Changed report expiry from 5d to 7d"),
        )
        repeat(40) { idx ->
            val (act, entity, detail) = actions[idx % actions.size]
            auditLogs += AuditLogItem(
                id = "aud-seed-${idx + 1}",
                actorName = if (idx % 2 == 0) "Meera Iyer" else "Vikram Menon",
                actorRole = "Admin",
                action = act,
                entityType = entity,
                entityId = "${entity.take(3)}-${idx + 100}",
                oldValue = if (idx % 3 == 0) "prev_state_${idx}" else null,
                newValue = "$detail (#${idx + 1})",
                ipAddress = "10.0.2.${10 + (idx % 40)}",
                createdAt = isoDaysAgo((idx / 2).toLong()),
            )
        }
    }

    private fun seedReports() {
        reports += listOf(
            ReportRequest(
                id = "rep-ready-pdf",
                type = "monthly_summary",
                format = "pdf",
                period = "30d",
                filters = mapOf("department" to "All"),
                status = ReportStatus.READY.apiValue,
                fileUrl = "mock://reports/rep-ready-pdf.pdf",
                fileSize = 18_420L,
                createdBy = "Meera Iyer",
                createdAt = isoDaysAgo(1),
                expiresAt = Instant.now().plus(6, ChronoUnit.DAYS).toString(),
                demoMode = true,
            ),
            ReportRequest(
                id = "rep-ready-xlsx",
                type = "infrastructure_problem_report",
                format = "xlsx",
                period = "12m",
                filters = mapOf("area" to "All areas"),
                status = ReportStatus.READY.apiValue,
                fileUrl = "mock://reports/rep-ready-xlsx.xlsx",
                fileSize = 12_850L,
                createdBy = "Meera Iyer",
                createdAt = isoDaysAgo(2),
                expiresAt = Instant.now().plus(5, ChronoUnit.DAYS).toString(),
                demoMode = true,
            ),
            ReportRequest(
                id = "rep-generating",
                type = "department_performance",
                format = "pdf",
                period = "30d",
                status = ReportStatus.GENERATING.apiValue,
                createdBy = "Meera Iyer",
                createdAt = Instant.now().minus(1, ChronoUnit.MINUTES).toString(),
                expiresAt = Instant.now().plus(7, ChronoUnit.DAYS).toString(),
                demoMode = true,
            ),
            ReportRequest(
                id = "rep-queued",
                type = "area_wise_complaints",
                format = "xlsx",
                period = "7d",
                status = ReportStatus.QUEUED.apiValue,
                createdBy = "Vikram Menon",
                createdAt = Instant.now().minus(30, ChronoUnit.SECONDS).toString(),
                expiresAt = Instant.now().plus(7, ChronoUnit.DAYS).toString(),
                demoMode = true,
            ),
            ReportRequest(
                id = "rep-failed",
                type = "yearly_summary",
                format = "pdf",
                period = "12m",
                status = ReportStatus.FAILED.apiValue,
                errorMessage = "Report generator timed out while rendering large chart data. Tap Retry.",
                createdBy = "Meera Iyer",
                createdAt = isoDaysAgo(3),
                expiresAt = isoDaysAgo(0),
                demoMode = true,
            ),
        )
    }
}
