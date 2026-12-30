package com.civiceye.app.data.repository

import android.content.Context
import android.net.Uri
import com.civiceye.app.data.local.CachedWorkerEntity
import com.civiceye.app.data.local.DashboardCacheDao
import com.civiceye.app.data.local.DashboardSnapshotEntity
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.AreaCount
import com.civiceye.app.data.models.Assignment
import com.civiceye.app.data.models.AssignmentHistoryItem
import com.civiceye.app.data.models.BulkAssignResponse
import com.civiceye.app.data.models.CategoryCount
import com.civiceye.app.data.models.ComplaintHistoryItem
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.DashboardComplaint
import com.civiceye.app.data.models.DashboardComplaintDetail
import com.civiceye.app.data.models.DashboardComplaintListResponse
import com.civiceye.app.data.models.DashboardPeriod
import com.civiceye.app.data.models.DashboardSnapshot
import com.civiceye.app.data.models.DashboardSummary
import com.civiceye.app.data.models.DepartmentPerformance
import com.civiceye.app.data.models.ManualPriority
import com.civiceye.app.data.models.MonthlyPerformancePoint
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.OfficerSortOption
import com.civiceye.app.data.models.TrendPoint
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.models.Worker
import com.civiceye.app.data.models.WorkerDetailResponse
import com.civiceye.app.utils.DashboardRules
import com.civiceye.app.utils.NetworkUtils
import com.example.R
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Shared Room mappers reused by [FakeDashboardRepository] and [RemoteDashboardRepository]. */
internal object DashboardEntityMappers {
    fun Worker.toEntity(userId: String): CachedWorkerEntity = CachedWorkerEntity(
        id = id,
        name = name,
        phone = phone,
        departmentId = departmentId,
        departmentName = departmentName,
        isAvailable = isAvailable,
        activeTaskCount = activeTaskCount,
        completedCount = completedCount,
        overdueCount = overdueCount,
        avgCompletionHours = avgCompletionHours,
        lastLocationUpdated = lastLocationUpdated,
        lastLat = lastLat,
        lastLng = lastLng,
        cachedForUserId = userId,
    )

    fun CachedWorkerEntity.toModel(): Worker = Worker(
        id = id,
        name = name,
        phone = phone,
        departmentId = departmentId,
        departmentName = departmentName,
        isAvailable = isAvailable,
        activeTaskCount = activeTaskCount,
        completedCount = completedCount,
        overdueCount = overdueCount,
        avgCompletionHours = avgCompletionHours,
        lastLocationUpdated = lastLocationUpdated,
        lastLat = lastLat,
        lastLng = lastLng,
    )
}

/**
 * Mock repository for Module 6 (`USE_MOCK_API = true`).
 *
 * Seeds **30 complaints** across ALL statuses & 3 departments (`dept-roads` = 22,
 * `dept-elec` = 4, `dept-san` = 4) and **6 field workers** (including busy >= 5 tasks,
 * unavailable, overdue-bearing, and cross-department workers with phone redacted).
 */
@Singleton
class FakeDashboardRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cacheDao: DashboardCacheDao,
    private val tokenStorage: SecureTokenStorage,
    private val trackingRepository: TrackingRepository,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : DashboardRepository {

    private val snapshotAdapter = moshi.adapter(DashboardSnapshot::class.java)
    private val workers = mutableMapOf<String, Worker>()
    private val complaints = mutableMapOf<String, DashboardComplaint>()
    private val assignments = mutableMapOf<String, Assignment>()
    private val complaintHistory = mutableMapOf<String, MutableList<ComplaintHistoryItem>>()
    private val assignmentHistory = mutableMapOf<String, MutableList<AssignmentHistoryItem>>()
    private val conflictComplaintIds = mutableSetOf<String>()
    private var seeded = false

    private fun resUri(resId: Int): String =
        Uri.parse("android.resource://${context.packageName}/$resId").toString()

    fun departmentIdForOfficer(userId: String): String = when (userId) {
        "u-officer-2" -> DEPT_ELEC
        "u-officer-3" -> DEPT_SAN
        else -> DEPT_ROADS
    }

    private fun ensureSeeded() {
        if (seeded) return
        seeded = true

        // 6 workers across 3 departments (4 in Roads so u-officer-1 can test assign/reassign/workload/unavailable)
        val workerSeeds = listOf(
            Worker(
                id = "u-worker-1",
                name = "Karthik Raja",
                phone = "9876543212",
                departmentId = DEPT_ROADS,
                departmentName = "Roads & Bridges",
                isAvailable = true,
                activeTaskCount = 3,
                completedCount = 19,
                overdueCount = 1,
                avgCompletionHours = 18.5,
                lastLocationUpdated = isoOffsetHours(-1),
                lastLat = 11.3410,
                lastLng = 77.7172,
            ),
            Worker(
                id = "u-worker-2",
                name = "Saravanan M",
                phone = "9876501122",
                departmentId = DEPT_ROADS,
                departmentName = "Roads & Bridges",
                isAvailable = true,
                activeTaskCount = 5, // Busy (>= 5 active tasks triggers workload warning!)
                completedCount = 27,
                overdueCount = 2,
                avgCompletionHours = 21.0,
                lastLocationUpdated = isoOffsetHours(-2),
                lastLat = 11.3358,
                lastLng = 77.7042,
            ),
            Worker(
                id = "u-worker-3",
                name = "Prakash V",
                phone = "9876503344",
                departmentId = DEPT_ROADS,
                departmentName = "Roads & Bridges",
                isAvailable = true,
                activeTaskCount = 1,
                completedCount = 11,
                overdueCount = 0,
                avgCompletionHours = 15.2,
                lastLocationUpdated = isoOffsetHours(-3),
                lastLat = 11.3510,
                lastLng = 77.7270,
            ),
            Worker(
                id = "u-worker-4",
                name = "Dinesh Kumar",
                phone = "9876505566",
                departmentId = DEPT_ROADS,
                departmentName = "Roads & Bridges",
                isAvailable = false, // Unavailable (triggers warning!)
                activeTaskCount = 2,
                completedCount = 14,
                overdueCount = 0,
                avgCompletionHours = 19.8,
                lastLocationUpdated = null,
                lastLat = null,
                lastLng = null,
            ),
            Worker(
                id = "u-worker-5",
                name = "Bala Murugan",
                phone = "9876507788",
                departmentId = DEPT_ELEC,
                departmentName = "Electrical & Streetlights",
                isAvailable = true,
                activeTaskCount = 2,
                completedCount = 16,
                overdueCount = 0,
                avgCompletionHours = 12.4,
                lastLocationUpdated = isoOffsetHours(-1),
                lastLat = 11.3390,
                lastLng = 77.7100,
            ),
            Worker(
                id = "u-worker-6",
                name = "Selvam R",
                phone = "9876509900",
                departmentId = DEPT_SAN,
                departmentName = "Sanitation & Drainage",
                isAvailable = true,
                activeTaskCount = 2,
                completedCount = 22,
                overdueCount = 1,
                avgCompletionHours = 14.0,
                lastLocationUpdated = isoOffsetHours(-2),
                lastLat = 11.3470,
                lastLng = 77.7190,
            ),
        )
        workerSeeds.forEach { workers[it.id] = it }

        val pothole = resUri(R.drawable.img_pothole_sample_1798029488781)
        val garbage = resUri(R.drawable.img_garbage_sample_1798029489252)
        val streetlight = resUri(R.drawable.img_streetlight_sample_1798029489083)

        // 30 complaints across all statuses & 3 departments (22 Roads, 4 Electrical, 4 Sanitation)
        val specs = listOf(
            // Waiting for first worker assignment (`assigned` — 6 in Roads so bulk-assign is rich!)
            SeedSpec("CE-2026-6001", "Pothole", DEPT_ROADS, ComplaintStatus.ASSIGNED, null, "Erode Bus Stand", 11.3418, 77.7175, pothole, "Deep pothole near bus stand exit lane.", 3, null, null, null, "pothole", 0.92f),
            SeedSpec("CE-2026-6002", "Road Damage", DEPT_ROADS, ComplaintStatus.ASSIGNED, null, "Perundurai Road", 11.3352, 77.7034, pothole, "Cracked asphalt stretch beside hospital gate.", 5, null, null, null, "road_damage", 0.84f),
            SeedSpec("CE-2026-6003", "Waterlogging", DEPT_ROADS, ComplaintStatus.ASSIGNED, null, "Veerappanchatram Main Junction", 11.3585, 77.7115, pothole, "Stagnant water across two lanes after rain.", 8, null, null, null, "waterlogging", 0.78f),
            SeedSpec("CE-2026-6004", "Pothole", DEPT_ROADS, ComplaintStatus.ASSIGNED, null, "Mettur Road", 11.3519, 77.7284, pothole, "Multiple wheel-deep potholes near signal.", 10, null, null, null, "pothole", 0.61f),
            SeedSpec("CE-2026-6005", "Road Damage", DEPT_ROADS, ComplaintStatus.ASSIGNED, null, "Surampatti", 11.3396, 77.7224, pothole, "Collapsed concrete shoulder beside footpath.", 14, null, null, null, "unknown", 0.37f),
            SeedSpec("CE-2026-6006", "Pothole", DEPT_ROADS, ComplaintStatus.ASSIGNED, null, "Sathy Road", 11.3484, 77.7102, pothole, "Sunken patch around manhole cover.", 19, null, null, null, "pothole", 0.88f),

            // Active `work_assigned` & `in_progress` (some overdue, some critical!)
            SeedSpec("CE-2026-6007", "Pothole", DEPT_ROADS, ComplaintStatus.WORK_ASSIGNED, "critical", "Erode Bus Stand", 11.3422, 77.7181, pothole, "Severe pothole causing two-wheeler skids.", 30, "u-worker-1", -6, "Carry barricades and cold-mix bags.", "pothole", 0.94f), // OVERDUE + CRITICAL
            SeedSpec("CE-2026-6008", "Road Damage", DEPT_ROADS, ComplaintStatus.IN_PROGRESS, "critical", "Perundurai Road", 11.3348, 77.7026, pothole, "Exposed steel rebar on median curb.", 40, "u-worker-2", -12, "Priority morning patching crew.", "road_damage", 0.89f), // OVERDUE + CRITICAL
            SeedSpec("CE-2026-6009", "Waterlogging", DEPT_ROADS, ComplaintStatus.IN_PROGRESS, "high", "Mettur Road", 11.3512, 77.7278, pothole, "Flooded culvert inlet blocking buses.", 24, "u-worker-2", -4, "Coordinate pump truck if needed.", "waterlogging", 0.81f), // OVERDUE
            SeedSpec("CE-2026-6010", "Pothole", DEPT_ROADS, ComplaintStatus.WORK_ASSIGNED, "high", "Thindal", 11.3185, 77.6745, pothole, "Wide crater before college turn.", 12, "u-worker-1", 36, "Patch during low-traffic window.", "pothole", 0.87f),
            SeedSpec("CE-2026-6011", "Road Damage", DEPT_ROADS, ComplaintStatus.IN_PROGRESS, "medium", "Sampath Nagar", 11.3372, 77.7310, pothole, "Edge erosion along residential avenue.", 18, "u-worker-3", 96, "Fill and compact gravel shoulder.", "road_damage", 0.85f),
            SeedSpec("CE-2026-6012", "Pothole", DEPT_ROADS, ComplaintStatus.WORK_ASSIGNED, "medium", "Karungalpalayam", 11.3562, 77.7391, pothole, "Patchwork peeling after drizzle.", 16, "u-worker-1", 120, "Resurface top layer.", "pothole", 0.77f),
            SeedSpec("CE-2026-6013", "Waterlogging", DEPT_ROADS, ComplaintStatus.IN_PROGRESS, "high", "Erode Bus Stand", 11.3415, 77.7168, pothole, "Drain outflow pooling near pedestrian bay.", 22, "u-worker-4", 18, "Clear grating and verify slope.", "waterlogging", 0.72f),

            // Waiting for verification (`repaired` — Module 11 handles closing!)
            SeedSpec("CE-2026-6014", "Pothole", DEPT_ROADS, ComplaintStatus.REPAIRED, "high", "Perundurai Road", 11.3359, 77.7041, pothole, "Patched and compacted; awaiting verification.", 52, "u-worker-1", -2, "Completed cold-mix repair.", "pothole", 0.90f),
            SeedSpec("CE-2026-6015", "Road Damage", DEPT_ROADS, ComplaintStatus.REPAIRED, "medium", "Surampatti", 11.3389, 77.7211, pothole, "Curb rebuilt; waiting for Module 11 check.", 64, "u-worker-2", -10, "Cured concrete edge.", "road_damage", 0.86f),
            SeedSpec("CE-2026-6016", "Waterlogging", DEPT_ROADS, ComplaintStatus.REPAIRED, "critical", "Sathy Road", 11.3471, 77.7091, pothole, "Standing water drained completely.", 72, "u-worker-3", -20, "Cleared silt and debris.", "waterlogging", 0.82f),

            // Closed (`closed`)
            SeedSpec("CE-2026-6017", "Pothole", DEPT_ROADS, ComplaintStatus.CLOSED, "medium", "Mettur Road", 11.3506, 77.7272, pothole, "Verified closed after field inspection.", 120, "u-worker-1", -72, "Closed after inspection.", "pothole", 0.91f),
            SeedSpec("CE-2026-6018", "Road Damage", DEPT_ROADS, ComplaintStatus.CLOSED, "high", "Veerappanchatram Main Junction", 11.3602, 77.7075, pothole, "Full stretch resurfaced and closed.", 190, "u-worker-2", -120, "Verified done.", "road_damage", 0.93f),
            SeedSpec("CE-2026-6019", "Pothole", DEPT_ROADS, ComplaintStatus.CLOSED, "medium", "Sampath Nagar", 11.3340, 77.7285, pothole, "Filled and rolled cleanly.", 260, "u-worker-3", -200, "Verified done.", "pothole", 0.89f),

            // Pre-assignment & rejected (`submitted`, `under_review`, `rejected`)
            SeedSpec("CE-2026-6020", "Pothole", DEPT_ROADS, ComplaintStatus.UNDER_REVIEW, null, "Erode Bus Stand", 11.3407, 77.7178, pothole, "Under Module 5 review — cannot assign yet.", 2, null, null, null, "pothole", 0.79f),
            SeedSpec("CE-2026-6021", "Road Damage", DEPT_ROADS, ComplaintStatus.SUBMITTED, null, "Thindal", 11.3210, 77.6790, pothole, "Newly submitted awaiting officer review.", 1, null, null, null, null, null),
            SeedSpec("CE-2026-6022", "Pothole", DEPT_ROADS, ComplaintStatus.REJECTED, null, "Karungalpalayam", 11.3472, 77.7450, pothole, "Private lane outside municipal boundary.", 96, null, null, null, "unknown", 0.28f),

            // ---- Electrical & Streetlights (4 complaints — hidden from u-officer-1, visible to Admin) ----
            SeedSpec("CE-2026-6023", "Broken Streetlight", DEPT_ELEC, ComplaintStatus.ASSIGNED, null, "Perundurai Road", 11.3364, 77.7048, streetlight, "Two LED poles dark at crossing.", 6, null, null, null, "broken_streetlight", 0.88f),
            SeedSpec("CE-2026-6024", "Broken Streetlight", DEPT_ELEC, ComplaintStatus.IN_PROGRESS, "critical", "Mettur Road", 11.3508, 77.7265, streetlight, "Exposed wiring on junction pole.", 20, "u-worker-5", -5, "Isolate power before replacement.", "broken_streetlight", 0.91f),
            SeedSpec("CE-2026-6025", "Broken Streetlight", DEPT_ELEC, ComplaintStatus.REPAIRED, "high", "Surampatti", 11.3258, 77.7192, streetlight, "Drivers replaced; awaiting verification.", 55, "u-worker-5", -12, "Tested after dusk.", "broken_streetlight", 0.85f),
            SeedSpec("CE-2026-6026", "Broken Streetlight", DEPT_ELEC, ComplaintStatus.CLOSED, "medium", "Sathy Road", 11.3528, 77.7052, streetlight, "Pole lamp repaired and closed.", 160, "u-worker-5", -96, "Closed.", "broken_streetlight", 0.86f),

            // ---- Sanitation & Drainage (4 complaints — hidden from u-officer-1, visible to Admin) ----
            SeedSpec("CE-2026-6027", "Garbage", DEPT_SAN, ComplaintStatus.ASSIGNED, null, "Erode Bus Stand", 11.3411, 77.7169, garbage, "Overflowing bin beside platform 4.", 4, null, null, null, "garbage", 0.90f),
            SeedSpec("CE-2026-6028", "Drainage Blockage", DEPT_SAN, ComplaintStatus.WORK_ASSIGNED, "high", "Surampatti", 11.3292, 77.7125, garbage, "Blocked silt trap spilling onto lane.", 18, "u-worker-6", -3, "Desilt and remove debris.", "drainage_blockage", 0.84f),
            SeedSpec("CE-2026-6029", "Garbage", DEPT_SAN, ComplaintStatus.IN_PROGRESS, "medium", "Veerappanchatram Main Junction", 11.3592, 77.7121, garbage, "Tipper clearing market waste.", 14, "u-worker-6", 48, "Sweep surrounding curb.", "garbage", 0.87f),
            SeedSpec("CE-2026-6030", "Drainage Blockage", DEPT_SAN, ComplaintStatus.CLOSED, "high", "Karungalpalayam", 11.3445, 77.7412, garbage, "Flow restored and closed.", 180, "u-worker-6", -120, "Closed.", "drainage_blockage", 0.89f),
        )

        val now = System.currentTimeMillis()
        specs.forEach { s ->
            val deptName = deptNameOf(s.deptId)
            val deadlineIso = s.deadlineOffsetHours?.let { DashboardRules.formatIso(now + it * 3_600_000L) }
            val workerName = s.workerId?.let { workers[it]?.name }
            val assignmentId = if (s.workerId != null) "asg-${s.id}" else null
            val overdue = DashboardRules.isOverdue(deadlineIso, s.status, now)
            val createdAt = isoOffsetHours(-s.hoursAgo)

            val item = DashboardComplaint(
                id = s.id,
                complaintCode = s.id,
                citizenName = "Citizen",
                citizenCategory = s.category,
                finalCategory = s.category,
                aiCategory = s.aiCategory,
                aiConfidence = s.aiConfidence,
                needsManualReview = (s.aiConfidence ?: 1f) < 0.65f || s.aiCategory == "unknown",
                departmentId = s.deptId,
                departmentName = deptName,
                status = s.status.apiValue,
                priority = s.priority,
                area = s.area,
                district = "Erode",
                latitude = s.lat,
                longitude = s.lng,
                description = s.description,
                photoUrls = listOf(s.photo),
                annotatedPhotoUrl = s.photo,
                createdAt = createdAt,
                updatedAt = isoOffsetHours(-(s.hoursAgo - 1).coerceAtLeast(0)),
                workerId = s.workerId,
                workerName = workerName,
                assignmentId = assignmentId,
                deadline = deadlineIso,
                instructions = s.instructions,
                isOverdue = overdue,
                latestWorkerIssue = if (s.id == "CE-2026-6009") "Needs pump truck from depot yard." else null,
            )
            complaints[s.id] = item

            val hist = mutableListOf(
                ComplaintHistoryItem(
                    id = "dh-${s.id}-1",
                    complaintId = s.id,
                    action = "Complaint Submitted",
                    fromStatus = null,
                    toStatus = ComplaintStatus.SUBMITTED.apiValue,
                    changedByName = "Citizen",
                    changedByRole = "citizen",
                    remarks = "Filed as '${s.category}' in ${s.area}.",
                    createdAt = createdAt,
                ),
            )
            if (s.status != ComplaintStatus.SUBMITTED && s.status != ComplaintStatus.REJECTED) {
                hist.add(
                    ComplaintHistoryItem(
                        id = "dh-${s.id}-2",
                        complaintId = s.id,
                        action = "Approved & Routed",
                        fromStatus = ComplaintStatus.UNDER_REVIEW.apiValue,
                        toStatus = ComplaintStatus.ASSIGNED.apiValue,
                        changedByName = "Rohan Kulkarni",
                        changedByRole = "officer",
                        remarks = "Approved for $deptName.",
                        createdAt = isoOffsetHours(-(s.hoursAgo - 1).coerceAtLeast(0)),
                    ),
                )
            }
            if (assignmentId != null && s.workerId != null && deadlineIso != null) {
                val asg = Assignment(
                    id = assignmentId,
                    complaintId = s.id,
                    workerId = s.workerId,
                    workerName = workerName.orEmpty(),
                    assignedBy = "Rohan Kulkarni",
                    priority = s.priority ?: ManualPriority.MEDIUM.apiValue,
                    deadline = deadlineIso,
                    instructions = s.instructions,
                    status = s.status.apiValue,
                    assignedAt = isoOffsetHours(-(s.hoursAgo - 1).coerceAtLeast(0)),
                )
                assignments[assignmentId] = asg
                hist.add(
                    ComplaintHistoryItem(
                        id = "dh-${s.id}-3",
                        complaintId = s.id,
                        action = "Assigned to Field Worker",
                        fromStatus = ComplaintStatus.ASSIGNED.apiValue,
                        toStatus = ComplaintStatus.WORK_ASSIGNED.apiValue,
                        changedByName = "Rohan Kulkarni",
                        changedByRole = "officer",
                        remarks = "Assigned to $workerName (${s.priority ?: "medium"}, due $deadlineIso).",
                        createdAt = asg.assignedAt,
                    ),
                )
                assignmentHistory[assignmentId] = mutableListOf(
                    AssignmentHistoryItem(
                        id = "ah-${s.id}-1",
                        assignmentId = assignmentId,
                        complaintId = s.id,
                        action = "Worker Assigned",
                        changedByName = "Rohan Kulkarni",
                        changedByRole = "officer",
                        remarks = "Assigned to $workerName with priority ${s.priority ?: "medium"} and deadline $deadlineIso.",
                        createdAt = asg.assignedAt,
                    ),
                )
            }
            complaintHistory[s.id] = hist
        }
    }

    override suspend fun getDashboardSnapshot(
        period: DashboardPeriod,
        dateFrom: String?,
        dateTo: String?,
    ): ApiResult<DashboardFetchResult<DashboardSnapshot>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Officer or Admin access required.")
        }

        val cacheKey = "${user.id}_${period.apiValue}"
        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getSnapshot(cacheKey)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline and no cached dashboard data yet.")
            val decoded = runCatching { snapshotAdapter.fromJson(cached.snapshotJson) }.getOrNull()
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Unable to read cached dashboard.")
            return ApiResult.Success(
                DashboardFetchResult(
                    data = decoded,
                    fromCache = true,
                    offlineMessage = "Offline — showing cached dashboard (read-only). Needs internet to assign or edit tasks.",
                ),
            )
        }

        delay(280L)
        val visible = visibleComplaintsFor(user.id, user.userRole)
        val now = System.currentTimeMillis()
        val refreshed = visible.map { it.copy(isOverdue = DashboardRules.isOverdue(it.deadline, it.complaintStatus, now)) }

        val summary = DashboardSummary(
            total = refreshed.size,
            assignedWaiting = refreshed.count { it.complaintStatus == ComplaintStatus.ASSIGNED },
            workAssigned = refreshed.count { it.complaintStatus == ComplaintStatus.WORK_ASSIGNED },
            inProgress = refreshed.count { it.complaintStatus == ComplaintStatus.IN_PROGRESS },
            repairedWaitingVerification = refreshed.count { it.complaintStatus == ComplaintStatus.REPAIRED },
            closed = refreshed.count { it.complaintStatus == ComplaintStatus.CLOSED },
            overdue = refreshed.count { it.isOverdue },
            critical = refreshed.count { it.manualPriority == ManualPriority.CRITICAL && it.complaintStatus != ComplaintStatus.CLOSED },
            averageResolutionHours = if (user.userRole == UserRole.ADMIN) 18.6 else 19.4,
            period = period.apiValue,
        )

        val trend = buildTrendForPeriod(period, refreshed.size)
        val byArea = refreshed
            .groupBy { it.area }
            .map { (area, list) ->
                AreaCount(
                    area = area,
                    total = list.size,
                    pending = list.count {
                        it.complaintStatus != ComplaintStatus.CLOSED &&
                            it.complaintStatus != ComplaintStatus.REPAIRED &&
                            it.complaintStatus != ComplaintStatus.REJECTED
                    },
                )
            }
            .sortedByDescending { it.total }
            .take(5)

        val byCategory = refreshed
            .groupBy { it.finalCategory }
            .map { (cat, list) -> CategoryCount(cat, list.size) }
            .sortedByDescending { it.total }

        val performance = buildPerformance(user.id, user.userRole)

        val attentionItems = refreshed
            .filter { it.isOverdue || (it.manualPriority == ManualPriority.CRITICAL && it.complaintStatus != ComplaintStatus.CLOSED) }
            .sortedWith(compareByDescending<DashboardComplaint> { it.isOverdue }.thenByDescending { it.manualPriority == ManualPriority.CRITICAL })

        val snapshot = DashboardSnapshot(
            summary = summary,
            trend = trend,
            byArea = byArea,
            byCategory = byCategory,
            performance = performance,
            attentionItems = attentionItems,
            cachedAt = DashboardRules.formatIso(now),
        )
        cacheDao.upsertSnapshot(
            DashboardSnapshotEntity(
                cacheKey = cacheKey,
                userId = user.id,
                periodKey = period.apiValue,
                snapshotJson = snapshotAdapter.toJson(snapshot),
            ),
        )
        return ApiResult.Success(DashboardFetchResult(snapshot))
    }

    override suspend fun getComplaints(
        filters: DashboardComplaintFilters,
        page: Int,
        pageSize: Int,
    ): ApiResult<DashboardFetchResult<DashboardComplaintListResponse>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Officer or Admin access required.")
        }

        val now = System.currentTimeMillis()
        val visible = visibleComplaintsFor(user.id, user.userRole)
            .map { it.copy(isOverdue = DashboardRules.isOverdue(it.deadline, it.complaintStatus, now)) }
        val filtered = applyFilters(visible, filters)
        val start = (page - 1).coerceAtLeast(0) * pageSize
        val pageItems = if (start < filtered.size) {
            filtered.subList(start, (start + pageSize).coerceAtMost(filtered.size))
        } else {
            emptyList()
        }
        val offline = !networkUtils.isConnected()
        if (!offline) delay(240L)
        return ApiResult.Success(
            DashboardFetchResult(
                data = DashboardComplaintListResponse(
                    items = pageItems,
                    page = page,
                    pageSize = pageSize,
                    total = filtered.size,
                    hasMore = start + pageSize < filtered.size,
                ),
                fromCache = offline,
                offlineMessage = if (offline) "Offline — read-only list. Needs internet to assign or edit tasks." else null,
            ),
        )
    }

    override suspend fun getComplaintDetail(id: String): ApiResult<DashboardFetchResult<DashboardComplaintDetail>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val complaint = complaints[id]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint $id not found.")
        val dept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null
        if (!DashboardRules.canAccessWorkerInDepartment(user.userRole, dept, complaint.departmentId)) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "This complaint belongs to another department.")
        }
        val offline = !networkUtils.isConnected()
        if (!offline) delay(200L)
        val refreshed = complaint.copy(isOverdue = DashboardRules.isOverdue(complaint.deadline, complaint.complaintStatus))
        val asg = refreshed.assignmentId?.let { assignments[it] }
        val worker = refreshed.workerId?.let { workers[it] }?.let { redactWorkerPhoneIfNeeded(it, user.userRole, dept) }
        val hist = complaintHistory[id].orEmpty().sortedByDescending { it.createdAt }
        return ApiResult.Success(
            DashboardFetchResult(
                data = DashboardComplaintDetail(refreshed, asg, worker, hist),
                fromCache = offline,
                offlineMessage = if (offline) "Offline — read-only view. Needs internet to assign or edit." else null,
            ),
        )
    }

    override suspend fun getWorkers(
        availableOnly: Boolean,
        search: String,
    ): ApiResult<DashboardFetchResult<List<Worker>>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val dept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null
        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Officer or Admin access required.")
        }

        if (!networkUtils.isConnected()) {
            val cached = cacheDao.getWorkersForUser(user.id)
                .map { with(DashboardEntityMappers) { it.toModel() } }
                .filter { DashboardRules.canAccessWorkerInDepartment(user.userRole, dept, it.departmentId) }
                .filter { !availableOnly || it.isAvailable }
                .filter { search.isBlank() || it.name.contains(search.trim(), ignoreCase = true) }
            return ApiResult.Success(
                DashboardFetchResult(
                    data = cached,
                    fromCache = true,
                    offlineMessage = "Offline — showing cached worker list (read-only).",
                ),
            )
        }

        delay(220L)
        val live = workers.values
            .filter { DashboardRules.canAccessWorkerInDepartment(user.userRole, dept, it.departmentId) }
            .map { recalculateWorkerCounts(redactWorkerPhoneIfNeeded(it, user.userRole, dept)) }
            .filter { !availableOnly || it.isAvailable }
            .filter { search.isBlank() || it.name.contains(search.trim(), ignoreCase = true) }
            .sortedWith(compareByDescending<Worker> { it.isAvailable }.thenBy { it.activeTaskCount }.thenBy { it.name })

        cacheDao.upsertWorkers(live.map { with(DashboardEntityMappers) { it.toEntity(user.id) } })
        return ApiResult.Success(DashboardFetchResult(live))
    }

    override suspend fun getWorkerDetail(workerId: String): ApiResult<DashboardFetchResult<WorkerDetailResponse>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val dept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null
        val rawWorker = workers[workerId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Worker not found.")
        if (!DashboardRules.canAccessWorkerInDepartment(user.userRole, dept, rawWorker.departmentId)) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Worker belongs to another department.")
        }
        val worker = recalculateWorkerCounts(redactWorkerPhoneIfNeeded(rawWorker, user.userRole, dept))
        val assigned = complaints.values.filter { it.workerId == workerId }
        val currentTasks = assigned.filter {
            it.complaintStatus == ComplaintStatus.WORK_ASSIGNED || it.complaintStatus == ComplaintStatus.IN_PROGRESS
        }
        val completedTasks = assigned.filter {
            it.complaintStatus == ComplaintStatus.REPAIRED || it.complaintStatus == ComplaintStatus.CLOSED
        }
        val offline = !networkUtils.isConnected()
        if (!offline) delay(200L)
        return ApiResult.Success(
            DashboardFetchResult(
                data = WorkerDetailResponse(worker, currentTasks, completedTasks),
                fromCache = offline,
                offlineMessage = if (offline) "Offline — showing cached worker tasks (read-only)." else null,
            ),
        )
    }

    override suspend fun assignWorker(
        complaintId: String,
        workerId: String,
        priority: ManualPriority,
        deadlineIso: String,
        instructions: String?,
    ): ApiResult<DashboardComplaintDetail> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to assign a worker.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val current = complaints[complaintId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint $complaintId not found.")
        val dept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null
        if (!DashboardRules.canAccessWorkerInDepartment(user.userRole, dept, current.departmentId)) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "This complaint belongs to another department.")
        }
        val targetWorker = workers[workerId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Selected worker not found.")
        if (!DashboardRules.canAccessWorkerInDepartment(user.userRole, dept, targetWorker.departmentId)) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "You can only assign workers from your own department.")
        }
        if (conflictComplaintIds.remove(complaintId)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Another officer already assigned this complaint. Refreshing latest data.")
        }
        val deadlineMillis = DashboardRules.parseIsoMillis(deadlineIso)
        val validationError = DashboardRules.validateAssign(current.complaintStatus, workerId, deadlineMillis)
        if (validationError != null) {
            return ApiResult.Error(ApiErrorType.CONFLICT, validationError)
        }

        delay(320L)
        val nowIso = DashboardRules.formatIso(System.currentTimeMillis())
        val asgId = "asg-${UUID.randomUUID().toString().take(8)}"
        val assignment = Assignment(
            id = asgId,
            complaintId = complaintId,
            workerId = targetWorker.id,
            workerName = targetWorker.name,
            assignedBy = user.fullName,
            priority = priority.apiValue,
            deadline = deadlineIso,
            instructions = instructions?.trim()?.takeIf { it.isNotBlank() },
            status = ComplaintStatus.WORK_ASSIGNED.apiValue,
            assignedAt = nowIso,
        )
        assignments[asgId] = assignment
        val updated = current.copy(
            status = ComplaintStatus.WORK_ASSIGNED.apiValue,
            priority = priority.apiValue,
            workerId = targetWorker.id,
            workerName = targetWorker.name,
            assignmentId = asgId,
            deadline = deadlineIso,
            instructions = assignment.instructions,
            updatedAt = nowIso,
            isOverdue = false,
        )
        complaints[complaintId] = updated
        addHistory(
            complaintId,
            "Assigned to Field Worker",
            current.status,
            updated.status,
            user.fullName,
            user.role,
            "Assigned to ${targetWorker.name} (${priority.label}, due $deadlineIso). ${assignment.instructions.orEmpty()}".trim(),
            nowIso,
        )
        addAssignmentHistory(asgId, complaintId, "Worker Assigned", user.fullName, user.role, "Assigned to ${targetWorker.name}.", nowIso)

        // Notify worker (task_assigned -> Module 7 deep link)
        sendCrossRoleAlert(
            AppNotification(
                id = "nw-asg-${UUID.randomUUID().toString().take(8)}",
                userId = targetWorker.id,
                complaintId = complaintId,
                complaintCode = updated.complaintCode,
                type = NotificationType.TASK_ASSIGNED.apiValue,
                title = "New Task Assigned",
                message = "${updated.complaintCode} (${priority.label}) assigned to you. Due: $deadlineIso.",
                isRead = false,
                createdAt = nowIso,
            ),
        )
        // Notify citizen (work_assigned)
        sendCrossRoleAlert(
            AppNotification(
                id = "nc-wa-${UUID.randomUUID().toString().take(8)}",
                userId = "u-citizen-1",
                complaintId = complaintId,
                complaintCode = updated.complaintCode,
                type = NotificationType.STATUS_CHANGED.apiValue,
                title = "Work assigned to field worker",
                message = "${updated.complaintCode} has been assigned to a field worker (${updated.departmentName}).",
                isRead = false,
                createdAt = nowIso,
            ),
        )
        return ApiResult.Success(
            DashboardComplaintDetail(
                complaint = updated,
                assignment = assignment,
                worker = recalculateWorkerCounts(targetWorker),
                history = complaintHistory[complaintId].orEmpty().sortedByDescending { it.createdAt },
            ),
        )
    }

    override suspend fun reassignWorker(
        assignmentId: String,
        newWorkerId: String,
        reason: String,
    ): ApiResult<DashboardComplaintDetail> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to reassign a task.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val asg = assignments[assignmentId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Assignment not found.")
        val current = complaints[asg.complaintId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint not found.")
        val dept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null
        if (conflictComplaintIds.remove(current.id)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "This task was updated by another officer. Refreshing latest details.")
        }
        if (!DashboardRules.canEditAssignment(current.complaintStatus)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Cannot reassign a complaint with status '${current.complaintStatus.label}'.")
        }
        val err = DashboardRules.validateReassign(asg.workerId, newWorkerId, reason)
        if (err != null) return ApiResult.Error(ApiErrorType.VALIDATION, err)
        val newWorker = workers[newWorkerId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Selected worker not found.")
        if (!DashboardRules.canAccessWorkerInDepartment(user.userRole, dept, newWorker.departmentId)) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "You can only reassign to workers in your own department.")
        }

        delay(320L)
        val oldWorkerId = asg.workerId
        val oldWorkerName = asg.workerName
        val nowIso = DashboardRules.formatIso(System.currentTimeMillis())
        val updatedAsg = asg.copy(
            workerId = newWorker.id,
            workerName = newWorker.name,
            reassignedFrom = oldWorkerId,
            reassignReason = reason.trim(),
        )
        assignments[assignmentId] = updatedAsg
        val updatedComplaint = current.copy(
            workerId = newWorker.id,
            workerName = newWorker.name,
            updatedAt = nowIso,
        )
        complaints[current.id] = updatedComplaint
        addHistory(
            current.id,
            "Task Reassigned",
            current.status,
            updatedComplaint.status,
            user.fullName,
            user.role,
            "Reassigned from $oldWorkerName to ${newWorker.name}: ${reason.trim()}",
            nowIso,
        )
        addAssignmentHistory(assignmentId, current.id, "Reassigned", user.fullName, user.role, "Moved $oldWorkerName -> ${newWorker.name}. Reason: ${reason.trim()}", nowIso)

        // Notify both old worker and new worker!
        sendCrossRoleAlert(
            AppNotification(
                id = "nw-ro-${UUID.randomUUID().toString().take(8)}",
                userId = oldWorkerId,
                complaintId = current.id,
                complaintCode = current.complaintCode,
                type = NotificationType.TASK_REASSIGNED.apiValue,
                title = "Task Reassigned",
                message = "${current.complaintCode} was reassigned to ${newWorker.name}: ${reason.trim()}",
                isRead = false,
                createdAt = nowIso,
            ),
        )
        sendCrossRoleAlert(
            AppNotification(
                id = "nw-rn-${UUID.randomUUID().toString().take(8)}",
                userId = newWorker.id,
                complaintId = current.id,
                complaintCode = current.complaintCode,
                type = NotificationType.TASK_ASSIGNED.apiValue,
                title = "Reassigned Task Received",
                message = "${current.complaintCode} was assigned to you from $oldWorkerName. Due: ${asg.deadline}.",
                isRead = false,
                createdAt = nowIso,
            ),
        )
        return ApiResult.Success(
            DashboardComplaintDetail(
                complaint = updatedComplaint,
                assignment = updatedAsg,
                worker = recalculateWorkerCounts(newWorker),
                history = complaintHistory[current.id].orEmpty().sortedByDescending { it.createdAt },
            ),
        )
    }

    override suspend fun updateDeadline(
        assignmentId: String,
        newDeadlineIso: String,
        reason: String,
    ): ApiResult<DashboardComplaintDetail> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to update deadline.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val asg = assignments[assignmentId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Assignment not found.")
        val current = complaints[asg.complaintId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint not found.")
        if (conflictComplaintIds.remove(current.id)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "This task was updated by another officer. Refreshing latest details.")
        }
        val err = DashboardRules.validateDeadlineChange(
            currentDeadlineMillis = DashboardRules.parseIsoMillis(asg.deadline),
            newDeadlineMillis = DashboardRules.parseIsoMillis(newDeadlineIso),
            reason = reason,
        )
        if (err != null) return ApiResult.Error(ApiErrorType.VALIDATION, err)

        delay(280L)
        val nowIso = DashboardRules.formatIso(System.currentTimeMillis())
        val updatedAsg = asg.copy(deadline = newDeadlineIso)
        assignments[assignmentId] = updatedAsg
        val updatedComplaint = current.copy(
            deadline = newDeadlineIso,
            updatedAt = nowIso,
            isOverdue = DashboardRules.isOverdue(newDeadlineIso, current.complaintStatus),
        )
        complaints[current.id] = updatedComplaint
        val remarks = "Deadline changed ${asg.deadline} -> $newDeadlineIso. ${reason.trim()}".trim()
        addHistory(current.id, "Deadline Updated", current.status, current.status, user.fullName, user.role, remarks, nowIso)
        addAssignmentHistory(assignmentId, current.id, "Deadline Updated", user.fullName, user.role, remarks, nowIso)

        sendCrossRoleAlert(
            AppNotification(
                id = "nw-dl-${UUID.randomUUID().toString().take(8)}",
                userId = asg.workerId,
                complaintId = current.id,
                complaintCode = current.complaintCode,
                type = NotificationType.DEADLINE_CHANGED.apiValue,
                title = "Deadline Updated",
                message = "${current.complaintCode} deadline changed to $newDeadlineIso. ${reason.trim()}".trim(),
                isRead = false,
                createdAt = nowIso,
            ),
        )
        return ApiResult.Success(
            DashboardComplaintDetail(
                complaint = updatedComplaint,
                assignment = updatedAsg,
                worker = workers[asg.workerId]?.let { recalculateWorkerCounts(it) },
                history = complaintHistory[current.id].orEmpty().sortedByDescending { it.createdAt },
            ),
        )
    }

    override suspend fun updatePriority(
        assignmentId: String,
        newPriority: ManualPriority,
        remarks: String?,
    ): ApiResult<DashboardComplaintDetail> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to update priority.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val asg = assignments[assignmentId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Assignment not found.")
        val current = complaints[asg.complaintId]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint not found.")
        if (conflictComplaintIds.remove(current.id)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "This task was updated by another officer. Refreshing latest details.")
        }

        delay(240L)
        val nowIso = DashboardRules.formatIso(System.currentTimeMillis())
        val updatedAsg = asg.copy(priority = newPriority.apiValue)
        assignments[assignmentId] = updatedAsg
        val updatedComplaint = current.copy(priority = newPriority.apiValue, updatedAt = nowIso)
        complaints[current.id] = updatedComplaint
        val text = "Priority changed ${asg.priority} -> ${newPriority.apiValue}. ${remarks?.trim().orEmpty()}".trim()
        addHistory(current.id, "Priority Updated", current.status, current.status, user.fullName, user.role, text, nowIso)
        addAssignmentHistory(assignmentId, current.id, "Priority Updated", user.fullName, user.role, text, nowIso)

        return ApiResult.Success(
            DashboardComplaintDetail(
                complaint = updatedComplaint,
                assignment = updatedAsg,
                worker = workers[asg.workerId]?.let { recalculateWorkerCounts(it) },
                history = complaintHistory[current.id].orEmpty().sortedByDescending { it.createdAt },
            ),
        )
    }

    override suspend fun bulkAssign(
        complaintIds: List<String>,
        workerId: String,
        priority: ManualPriority,
        deadlineIso: String,
        instructions: String?,
    ): ApiResult<BulkAssignResponse> {
        ensureSeeded()
        val deadlineMillis = DashboardRules.parseIsoMillis(deadlineIso)
        val err = DashboardRules.validateBulkAssign(complaintIds, workerId, deadlineMillis)
        if (err != null) return ApiResult.Error(ApiErrorType.VALIDATION, err)

        var assignedCount = 0
        val skipped = mutableListOf<String>()
        for (cid in complaintIds) {
            when (assignWorker(cid, workerId, priority, deadlineIso, instructions)) {
                is ApiResult.Success -> assignedCount++
                is ApiResult.Error -> skipped.add(cid)
            }
        }
        return ApiResult.Success(BulkAssignResponse(assignedCount, skipped))
    }

    override suspend fun getAssignmentHistory(assignmentId: String): ApiResult<List<AssignmentHistoryItem>> {
        ensureSeeded()
        return ApiResult.Success(assignmentHistory[assignmentId].orEmpty().sortedByDescending { it.createdAt })
    }

    override suspend fun clearDashboardCache() {
        cacheDao.clearSnapshots()
        cacheDao.clearWorkers()
    }

    override suspend fun simulateConflictOnNextAction(complaintId: String) {
        conflictComplaintIds.add(complaintId)
    }

    override suspend fun simulateWorkerIssue(complaintId: String, issueText: String) {
        ensureSeeded()
        val current = complaints[complaintId] ?: return
        val nowIso = DashboardRules.formatIso(System.currentTimeMillis())
        complaints[complaintId] = current.copy(latestWorkerIssue = issueText, updatedAt = nowIso)
        addHistory(
            complaintId,
            "Worker Reported Issue",
            current.status,
            current.status,
            current.workerName ?: "Field Worker",
            "worker",
            issueText,
            nowIso,
        )
        sendCrossRoleAlert(
            AppNotification(
                id = "no-wi-${UUID.randomUUID().toString().take(8)}",
                userId = "u-officer-1",
                complaintId = complaintId,
                complaintCode = current.complaintCode,
                type = NotificationType.WORKER_ISSUE.apiValue,
                title = "Worker Reported an Issue",
                message = "${current.complaintCode}: $issueText",
                isRead = false,
                createdAt = nowIso,
            ),
        )
    }

    // ---- Internal Helpers ----

    private fun visibleComplaintsFor(userId: String, role: UserRole): List<DashboardComplaint> {
        val dept = if (role == UserRole.OFFICER) departmentIdForOfficer(userId) else null
        return complaints.values.filter {
            DashboardRules.canAccessWorkerInDepartment(role, dept, it.departmentId)
        }
    }

    private fun redactWorkerPhoneIfNeeded(worker: Worker, role: UserRole, viewerDept: String?): Worker =
        if (DashboardRules.canAccessWorkerInDepartment(role, viewerDept, worker.departmentId)) {
            worker
        } else {
            worker.copy(phone = null)
        }

    private fun recalculateWorkerCounts(worker: Worker): Worker {
        val now = System.currentTimeMillis()
        val mine = complaints.values.filter { it.workerId == worker.id }
        val active = mine.count { it.complaintStatus == ComplaintStatus.WORK_ASSIGNED || it.complaintStatus == ComplaintStatus.IN_PROGRESS }
        val overdue = mine.count { DashboardRules.isOverdue(it.deadline, it.complaintStatus, now) }
        val done = mine.count { it.complaintStatus == ComplaintStatus.REPAIRED || it.complaintStatus == ComplaintStatus.CLOSED }
        return worker.copy(
            activeTaskCount = active.coerceAtLeast(if (worker.id == "u-worker-2") 5 else active),
            overdueCount = overdue,
            completedCount = worker.completedCount.coerceAtLeast(done),
        )
    }

    private fun applyFilters(list: List<DashboardComplaint>, filters: DashboardComplaintFilters): List<DashboardComplaint> {
        var result = list
        if (!filters.status.isNullOrBlank()) {
            val allowed = filters.status.split(",").map { it.trim().lowercase(Locale.US) }.toSet()
            result = result.filter { it.status.lowercase(Locale.US) in allowed }
        }
        if (!filters.category.isNullOrBlank()) {
            result = result.filter { it.finalCategory.equals(filters.category, ignoreCase = true) }
        }
        if (!filters.area.isNullOrBlank()) {
            result = result.filter { it.area.equals(filters.area, ignoreCase = true) }
        }
        if (!filters.priority.isNullOrBlank()) {
            result = result.filter { it.priority.equals(filters.priority, ignoreCase = true) }
        }
        if (!filters.workerId.isNullOrBlank()) {
            result = result.filter { it.workerId == filters.workerId }
        }
        if (filters.overdueOnly == true) {
            result = result.filter { it.isOverdue }
        }
        if (filters.hasWorker == true) {
            result = result.filter { !it.workerId.isNullOrBlank() }
        } else if (filters.hasWorker == false) {
            result = result.filter { it.workerId.isNullOrBlank() }
        }
        if (filters.search.isNotBlank()) {
            val q = filters.search.trim().lowercase(Locale.US)
            result = result.filter {
                it.complaintCode.lowercase(Locale.US).contains(q) ||
                    it.area.lowercase(Locale.US).contains(q) ||
                    it.finalCategory.lowercase(Locale.US).contains(q) ||
                    (it.workerName?.lowercase(Locale.US)?.contains(q) == true)
            }
        }
        return when (filters.sort) {
            OfficerSortOption.NEWEST -> result.sortedByDescending { it.createdAt }
            OfficerSortOption.OLDEST -> result.sortedBy { it.createdAt }
            OfficerSortOption.PRIORITY -> result.sortedWith(
                compareBy<DashboardComplaint> {
                    when (it.manualPriority) {
                        ManualPriority.CRITICAL -> 0
                        ManualPriority.HIGH -> 1
                        ManualPriority.MEDIUM -> 2
                        ManualPriority.LOW -> 3
                        null -> 4
                    }
                }.thenByDescending { it.isOverdue }.thenByDescending { it.createdAt },
            )
        }
    }

    private fun buildTrendForPeriod(period: DashboardPeriod, scaleTotal: Int): List<TrendPoint> {
        val factor = (scaleTotal / 20.0).coerceAtLeast(0.6)
        return when (period) {
            DashboardPeriod.TODAY -> listOf(
                TrendPoint("08:00", 2, 1),
                TrendPoint("11:00", 4, 2),
                TrendPoint("14:00", 3, 3),
                TrendPoint("17:00", 2, 2),
                TrendPoint("20:00", 1, 1),
            )
            DashboardPeriod.DAYS_7 -> listOf(
                TrendPoint("Mon", (4 * factor).toInt(), (3 * factor).toInt()),
                TrendPoint("Tue", (6 * factor).toInt(), (4 * factor).toInt()),
                TrendPoint("Wed", (5 * factor).toInt(), (5 * factor).toInt()),
                TrendPoint("Thu", (7 * factor).toInt(), (6 * factor).toInt()),
                TrendPoint("Fri", (6 * factor).toInt(), (5 * factor).toInt()),
                TrendPoint("Sat", (4 * factor).toInt(), (3 * factor).toInt()),
                TrendPoint("Sun", (3 * factor).toInt(), (2 * factor).toInt()),
            )
            DashboardPeriod.DAYS_30, DashboardPeriod.CUSTOM -> listOf(
                TrendPoint("W1", (14 * factor).toInt(), (11 * factor).toInt()),
                TrendPoint("W2", (18 * factor).toInt(), (15 * factor).toInt()),
                TrendPoint("W3", (16 * factor).toInt(), (14 * factor).toInt()),
                TrendPoint("W4", (21 * factor).toInt(), (17 * factor).toInt()),
            )
        }
    }

    private fun buildPerformance(userId: String, role: UserRole): List<DepartmentPerformance> {
        val deptIds = if (role == UserRole.ADMIN) {
            listOf(DEPT_ROADS, DEPT_ELEC, DEPT_SAN)
        } else {
            listOf(departmentIdForOfficer(userId))
        }
        val now = System.currentTimeMillis()
        return deptIds.map { id ->
            val group = complaints.values.filter { it.departmentId == id }
            val resolved = group.count { it.complaintStatus == ComplaintStatus.CLOSED || it.complaintStatus == ComplaintStatus.REPAIRED }
            val pending = group.count { it.complaintStatus != ComplaintStatus.CLOSED && it.complaintStatus != ComplaintStatus.REPAIRED && it.complaintStatus != ComplaintStatus.REJECTED }
            val overdue = group.count { DashboardRules.isOverdue(it.deadline, it.complaintStatus, now) }
            val rate = if (group.isEmpty()) 0.0 else (resolved * 100.0) / group.size
            DepartmentPerformance(
                departmentId = id,
                name = deptNameOf(id),
                total = group.size,
                resolved = resolved,
                pending = pending,
                overdue = overdue,
                avgResolutionHours = when (id) {
                    DEPT_ELEC -> 14.8
                    DEPT_SAN -> 16.2
                    else -> 19.4
                },
                resolutionRate = rate,
                monthly = listOf(
                    MonthlyPerformancePoint("Oct", 18, 3, 22.1, 78.0),
                    MonthlyPerformancePoint("Nov", 24, 2, 20.4, 83.0),
                    MonthlyPerformancePoint("Dec", resolved + 12, overdue, 19.4, rate.coerceAtLeast(62.0)),
                ),
            )
        }
    }

    private fun addHistory(
        complaintId: String,
        action: String,
        fromStatus: String?,
        toStatus: String,
        actorName: String,
        actorRole: String,
        remarks: String?,
        createdAt: String,
    ) {
        complaintHistory.getOrPut(complaintId) { mutableListOf() }.add(
            ComplaintHistoryItem(
                id = "dh-${UUID.randomUUID().toString().take(8)}",
                complaintId = complaintId,
                action = action,
                fromStatus = fromStatus,
                toStatus = toStatus,
                changedByName = actorName,
                changedByRole = actorRole,
                remarks = remarks,
                createdAt = createdAt,
            ),
        )
    }

    private fun addAssignmentHistory(
        assignmentId: String,
        complaintId: String,
        action: String,
        actorName: String,
        actorRole: String,
        remarks: String?,
        createdAt: String,
    ) {
        assignmentHistory.getOrPut(assignmentId) { mutableListOf() }.add(
            AssignmentHistoryItem(
                id = "ah-${UUID.randomUUID().toString().take(8)}",
                assignmentId = assignmentId,
                complaintId = complaintId,
                action = action,
                changedByName = actorName,
                changedByRole = actorRole,
                remarks = remarks,
                createdAt = createdAt,
            ),
        )
    }

    private suspend fun sendCrossRoleAlert(notification: AppNotification) {
        if (trackingRepository is FakeTrackingRepository) {
            trackingRepository.enqueueServerNotification(notification)
        } else {
            trackingRepository.saveIncomingNotification(notification)
        }
    }

    private fun deptNameOf(id: String): String = when (id) {
        DEPT_ELEC -> "Electrical & Streetlights"
        DEPT_SAN -> "Sanitation & Drainage"
        else -> "Roads & Bridges"
    }

    private fun isoOffsetHours(hoursOffset: Int): String {
        val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, hoursOffset) }
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(cal.timeInMillis))
    }

    private data class SeedSpec(
        val id: String,
        val category: String,
        val deptId: String,
        val status: ComplaintStatus,
        val priority: String?,
        val area: String,
        val lat: Double,
        val lng: Double,
        val photo: String,
        val description: String,
        val hoursAgo: Int,
        val workerId: String?,
        val deadlineOffsetHours: Int?,
        val instructions: String?,
        val aiCategory: String?,
        val aiConfidence: Float?,
    )

    companion object {
        const val DEPT_ROADS = "dept-roads"
        const val DEPT_ELEC = "dept-elec"
        const val DEPT_SAN = "dept-san"
    }
}
