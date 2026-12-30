package com.civiceye.app.data.repository

import android.content.Context
import android.net.Uri
import com.civiceye.app.data.local.DepartmentEntity
import com.civiceye.app.data.local.OfficerComplaintDao
import com.civiceye.app.data.local.OfficerComplaintEntity
import com.civiceye.app.data.local.OfficerHistoryEntity
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.AdminCategory
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AppNotification
import com.civiceye.app.data.models.ComplaintHistoryItem
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.Department
import com.civiceye.app.data.models.NotificationType
import com.civiceye.app.data.models.OfficerComplaint
import com.civiceye.app.data.models.OfficerComplaintDetail
import com.civiceye.app.data.models.OfficerComplaintListResponse
import com.civiceye.app.data.models.OfficerSortOption
import com.civiceye.app.data.models.RejectionReason
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.utils.NetworkUtils
import com.civiceye.app.utils.OfficerRules
import com.example.R
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Shared Room mappers reused by both [FakeOfficerRepository] and [RemoteOfficerRepository]. */
internal object OfficerEntityMappers {
    fun OfficerComplaint.toEntity(moshi: Moshi, cachedForUserId: String): OfficerComplaintEntity {
        val adapter: JsonAdapter<List<String>> =
            moshi.adapter(Types.newParameterizedType(List::class.java, String::class.java))
        return OfficerComplaintEntity(
            id = id,
            complaintCode = complaintCode,
            citizenName = citizenName,
            citizenCategoryId = citizenCategoryId,
            citizenCategory = citizenCategory,
            aiCategory = aiCategory,
            aiConfidence = aiConfidence,
            needsManualReview = needsManualReview,
            finalCategoryId = finalCategoryId,
            finalCategory = finalCategory,
            departmentId = departmentId,
            departmentName = departmentName,
            priority = priority,
            status = status,
            area = area,
            district = district,
            createdAt = createdAt,
            updatedAt = updatedAt,
            photoUrlsJson = adapter.toJson(photoUrls),
            annotatedPhotoUrl = annotatedPhotoUrl,
            latitude = latitude,
            longitude = longitude,
            description = description,
            rejectionReason = rejectionReason,
            cachedForUserId = cachedForUserId,
        )
    }

    fun OfficerComplaintEntity.toModel(moshi: Moshi): OfficerComplaint {
        val adapter: JsonAdapter<List<String>> =
            moshi.adapter(Types.newParameterizedType(List::class.java, String::class.java))
        val photos = runCatching { adapter.fromJson(photoUrlsJson) }.getOrNull().orEmpty()
        return OfficerComplaint(
            id = id,
            complaintCode = complaintCode,
            citizenName = citizenName,
            citizenCategoryId = citizenCategoryId,
            citizenCategory = citizenCategory,
            aiCategory = aiCategory,
            aiConfidence = aiConfidence,
            needsManualReview = needsManualReview,
            finalCategoryId = finalCategoryId,
            finalCategory = finalCategory,
            departmentId = departmentId,
            departmentName = departmentName,
            priority = priority,
            status = status,
            area = area,
            district = district,
            createdAt = createdAt,
            updatedAt = updatedAt,
            photoUrls = photos,
            annotatedPhotoUrl = annotatedPhotoUrl,
            latitude = latitude,
            longitude = longitude,
            description = description,
            rejectionReason = rejectionReason,
        )
    }

    fun ComplaintHistoryItem.toEntity(): OfficerHistoryEntity = OfficerHistoryEntity(
        id = id,
        complaintId = complaintId,
        action = action,
        fromStatus = fromStatus,
        toStatus = toStatus,
        changedByName = changedByName,
        changedByRole = changedByRole,
        remarks = remarks,
        createdAt = createdAt,
    )

    fun OfficerHistoryEntity.toModel(): ComplaintHistoryItem = ComplaintHistoryItem(
        id = id,
        complaintId = complaintId,
        action = action,
        fromStatus = fromStatus,
        toStatus = toStatus,
        changedByName = changedByName,
        changedByRole = changedByRole,
        remarks = remarks,
        createdAt = createdAt,
    )
}

/**
 * Mock repository for Module 5 (`USE_MOCK_API = true`).
 *
 * Seeds **15 complaints** across **3 departments** (`dept-roads`, `dept-elec`, `dept-san`):
 * - Demo Officer `u-officer-1` (Rohan Kulkarni) belongs to **`dept-roads` (Roads & Bridges)**
 *   and sees strictly **10** complaints across every state (`submitted`, `ai_detection_completed`,
 *   `under_review`, `assigned`, `repaired`, `closed`, `withdrawn`, `rejected`), including
 *   category mismatches, low-confidence AI predictions, and manual-review flags.
 * - `dept-elec` (Electrical & Streetlights) has **3** complaints and `dept-san` (Sanitation & Drainage)
 *   has **2** complaints — hidden from `u-officer-1`, visible to Admin `u-admin-1`.
 */
@Singleton
class FakeOfficerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val officerDao: OfficerComplaintDao,
    private val tokenStorage: SecureTokenStorage,
    private val trackingRepository: TrackingRepository,
    private val networkUtils: NetworkUtils,
    private val moshi: Moshi,
) : OfficerRepository {

    private val departments = mutableListOf<Department>()
    private val categories = mutableListOf<AdminCategory>()
    private val complaints = mutableMapOf<String, OfficerComplaint>()
    private val historyMap = mutableMapOf<String, MutableList<ComplaintHistoryItem>>()
    private val conflictIds = mutableSetOf<String>()
    private var seeded = false

    private fun resUri(resId: Int): String =
        Uri.parse("android.resource://${context.packageName}/$resId").toString()

    /**
     * Maps logged-in officer accounts to their assigned department.
     * In production the backend enforces this from the JWT token.
     */
    fun departmentIdForOfficer(userId: String): String = when (userId) {
        "u-officer-2" -> DEPT_ELEC
        "u-officer-3" -> DEPT_SAN
        else -> DEPT_ROADS
    }

    private fun ensureSeeded() {
        if (seeded) return
        seeded = true

        departments.addAll(
            listOf(
                Department(DEPT_ROADS, "Roads & Bridges"),
                Department(DEPT_ELEC, "Electrical & Streetlights"),
                Department(DEPT_SAN, "Sanitation & Drainage"),
            ),
        )

        categories.addAll(
            listOf(
                AdminCategory("cat-pothole", "Pothole", DEPT_ROADS, "Roads & Bridges", true, 5),
                AdminCategory("cat-road", "Road Damage", DEPT_ROADS, "Roads & Bridges", true, 3),
                AdminCategory("cat-light", "Broken Streetlight", DEPT_ELEC, "Electrical & Streetlights", true, 3),
                AdminCategory("cat-garbage", "Garbage", DEPT_SAN, "Sanitation & Drainage", true, 1),
                AdminCategory("cat-drain", "Drainage Blockage", DEPT_SAN, "Sanitation & Drainage", true, 2),
                AdminCategory("cat-water", "Waterlogging", DEPT_ROADS, "Roads & Bridges", true, 1),
                AdminCategory("cat-signage", "Damaged Road Signage", DEPT_ROADS, "Roads & Bridges", true, 0), // deletable unused
            ),
        )

        val pothole = resUri(R.drawable.img_pothole_sample_1798029488781)
        val garbage = resUri(R.drawable.img_garbage_sample_1798029489252)
        val streetlight = resUri(R.drawable.img_streetlight_sample_1798029489083)

        val seeds = listOf(
            // ---- Roads & Bridges (u-officer-1's department: 10 complaints) ----
            makeSeed("CE-2026-5001", "Ananya Sharma", "cat-pothole", "Pothole", "pothole", 0.92f, DEPT_ROADS, "high", ComplaintStatus.AI_DETECTION_COMPLETED, "Erode Bus Stand", 11.3418, 77.7175, listOf(pothole), "Large pothole across the bus stand exit bay causing harsh braking.", 2),
            makeSeed("CE-2026-5002", "Priya Menon", "cat-pothole", "Pothole", "road_damage", 0.74f, DEPT_ROADS, "high", ComplaintStatus.AI_DETECTION_COMPLETED, "Perundurai Road", 11.3352, 77.7034, listOf(pothole), "Cracked asphalt stretch with loose gravel near hospital gate.", 4), // Mismatch!
            makeSeed("CE-2026-5003", "Suresh Babu", "cat-road", "Road Damage", "unknown", 0.38f, DEPT_ROADS, "medium", ComplaintStatus.SUBMITTED, "Mettur Road", 11.3519, 77.7284, listOf(pothole), "Nighttime photo is blurry; surface edge collapsed beside median.", 6), // Low confidence + unknown!
            makeSeed("CE-2026-5004", "Divya Nair", "cat-water", "Waterlogging", "waterlogging", 0.86f, DEPT_ROADS, "high", ComplaintStatus.UNDER_REVIEW, "Surampatti", 11.3396, 77.7224, listOf(pothole), "Rainwater pools across half the carriageway after moderate showers.", 9),
            makeSeed("CE-2026-5005", "Manoj Kumar", "cat-pothole", "Pothole", "pothole", 0.52f, DEPT_ROADS, "medium", ComplaintStatus.UNDER_REVIEW, "Thindal", 11.3185, 77.6745, listOf(pothole), "Rerouted from Electrical dept after site check confirmed road dip.", 12), // Low confidence + rerouted!
            makeSeed("CE-2026-5006", "Kavitha Raj", "cat-road", "Road Damage", "road_damage", 0.89f, DEPT_ROADS, "high", ComplaintStatus.ASSIGNED, "Sathy Road", 11.3484, 77.7102, listOf(pothole), "Damaged concrete apron beside the market entrance.", 26),
            makeSeed("CE-2026-5007", "Arun Prakash", "cat-pothole", "Pothole", "pothole", 0.91f, DEPT_ROADS, "low", ComplaintStatus.REPAIRED, "Sampath Nagar", 11.3372, 77.7310, listOf(pothole), "Cold-mix patch completed by depot crew; awaiting Module 11 verification.", 48),
            makeSeed("CE-2026-5008", "Lakshmi Devi", "cat-road", "Road Damage", "road_damage", 0.88f, DEPT_ROADS, "medium", ComplaintStatus.CLOSED, "Karungalpalayam", 11.3562, 77.7391, listOf(pothole), "Pavement edge rebuilt and closed after field inspection.", 96),
            makeSeed("CE-2026-5009", "Deepak S", "cat-pothole", "Pothole", "pothole", 0.79f, DEPT_ROADS, null, ComplaintStatus.WITHDRAWN, "Veerappanchatram", 11.3602, 77.7075, listOf(pothole), "Citizen reported a duplicate entry and withdrew this complaint.", 18),
            makeSeed("CE-2026-5010", "Ravi Shankar", "cat-pothole", "Pothole", "unknown", 0.29f, DEPT_ROADS, null, ComplaintStatus.REJECTED, "Erode Bus Stand", 11.3401, 77.7160, listOf(pothole), "Photo showed a private driveway rather than a public road.", 72, rejectionReason = "Not an infrastructure issue: Private property driveway, not a municipal road."),

            // ---- Electrical & Streetlights (3 complaints — hidden from u-officer-1, visible to Admin) ----
            makeSeed("CE-2026-5011", "Harini V", "cat-light", "Broken Streetlight", "broken_streetlight", 0.84f, DEPT_ELEC, "medium", ComplaintStatus.AI_DETECTION_COMPLETED, "Perundurai Road", 11.3364, 77.7048, listOf(streetlight), "Two lamp poles dark opposite the pharmacy junction.", 5),
            makeSeed("CE-2026-5012", "Nitin Rao", "cat-light", "Broken Streetlight", "broken_streetlight", 0.90f, DEPT_ELEC, "high", ComplaintStatus.ASSIGNED, "Mettur Road", 11.3508, 77.7265, listOf(streetlight), "LED fixture flickering continuously near signal post.", 20),
            makeSeed("CE-2026-5013", "Geetha M", "cat-light", "Broken Streetlight", "unknown", 0.31f, DEPT_ELEC, null, ComplaintStatus.REJECTED, "Thindal", 11.3194, 77.6752, listOf(streetlight), "Complaint submitted with an indoor lamp photo.", 80, rejectionReason = "Unclear or unusable photo: Uploaded photo does not show the street lamp pole."),

            // ---- Sanitation & Drainage (2 complaints — hidden from u-officer-1, visible to Admin) ----
            makeSeed("CE-2026-5014", "Vimal K", "cat-garbage", "Garbage", "drainage_blockage", 0.69f, DEPT_SAN, "medium", ComplaintStatus.AI_DETECTION_COMPLETED, "Surampatti", 11.3389, 77.7211, listOf(garbage), "Plastic waste piling beside storm-drain inlet grate.", 3), // Mismatch!
            makeSeed("CE-2026-5015", "Meena P", "cat-drain", "Drainage Blockage", "drainage_blockage", 0.87f, DEPT_SAN, "high", ComplaintStatus.UNDER_REVIEW, "Sathy Road", 11.3471, 77.7091, listOf(garbage), "Silt-choked open culvert overflowing onto footpath.", 15),
        )

        seeds.forEach { complaint ->
            complaints[complaint.id] = complaint
            val baseHistory = mutableListOf(
                ComplaintHistoryItem(
                    id = "hist-${complaint.id}-1",
                    complaintId = complaint.id,
                    action = "Complaint Submitted",
                    fromStatus = null,
                    toStatus = ComplaintStatus.SUBMITTED.apiValue,
                    changedByName = complaint.citizenName,
                    changedByRole = "citizen",
                    remarks = "Filed with category '${complaint.citizenCategory}'.",
                    createdAt = complaint.createdAt,
                ),
            )
            if (complaint.aiCategory != null && complaint.complaintStatus != ComplaintStatus.SUBMITTED) {
                baseHistory.add(
                    ComplaintHistoryItem(
                        id = "hist-${complaint.id}-2",
                        complaintId = complaint.id,
                        action = "AI Detection Completed",
                        fromStatus = ComplaintStatus.SUBMITTED.apiValue,
                        toStatus = ComplaintStatus.AI_DETECTION_COMPLETED.apiValue,
                        changedByName = "CivicEye AI Service",
                        changedByRole = "system",
                        remarks = "Detected '${prettyCategory(complaint.aiCategory)}' (${((complaint.aiConfidence ?: 0f) * 100).toInt()}%). Human review required.",
                        createdAt = complaint.updatedAt,
                    ),
                )
            }
            if (complaint.complaintStatus == ComplaintStatus.UNDER_REVIEW ||
                complaint.complaintStatus == ComplaintStatus.ASSIGNED ||
                complaint.complaintStatus == ComplaintStatus.REPAIRED ||
                complaint.complaintStatus == ComplaintStatus.CLOSED
            ) {
                baseHistory.add(
                    ComplaintHistoryItem(
                        id = "hist-${complaint.id}-3",
                        complaintId = complaint.id,
                        action = "Started Review",
                        fromStatus = ComplaintStatus.AI_DETECTION_COMPLETED.apiValue,
                        toStatus = ComplaintStatus.UNDER_REVIEW.apiValue,
                        changedByName = "Rohan Kulkarni",
                        changedByRole = "officer",
                        remarks = "Opened complaint for manual verification.",
                        createdAt = complaint.updatedAt,
                    ),
                )
            }
            if (complaint.id == "CE-2026-5005") {
                baseHistory.add(
                    ComplaintHistoryItem(
                        id = "hist-${complaint.id}-rr",
                        complaintId = complaint.id,
                        action = "Rerouted Department",
                        fromStatus = ComplaintStatus.UNDER_REVIEW.apiValue,
                        toStatus = ComplaintStatus.UNDER_REVIEW.apiValue,
                        changedByName = "Electrical Officer",
                        changedByRole = "officer",
                        remarks = "Actually a road surface depression — rerouted to Roads & Bridges.",
                        createdAt = complaint.updatedAt,
                    ),
                )
            }
            if (complaint.complaintStatus == ComplaintStatus.ASSIGNED ||
                complaint.complaintStatus == ComplaintStatus.REPAIRED ||
                complaint.complaintStatus == ComplaintStatus.CLOSED
            ) {
                baseHistory.add(
                    ComplaintHistoryItem(
                        id = "hist-${complaint.id}-4",
                        complaintId = complaint.id,
                        action = "Approved & Routed",
                        fromStatus = ComplaintStatus.UNDER_REVIEW.apiValue,
                        toStatus = ComplaintStatus.ASSIGNED.apiValue,
                        changedByName = "Rohan Kulkarni",
                        changedByRole = "officer",
                        remarks = "Assigned to ${complaint.departmentName}.",
                        createdAt = complaint.updatedAt,
                    ),
                )
            }
            if (complaint.complaintStatus == ComplaintStatus.REJECTED) {
                baseHistory.add(
                    ComplaintHistoryItem(
                        id = "hist-${complaint.id}-rej",
                        complaintId = complaint.id,
                        action = "Complaint Rejected",
                        fromStatus = ComplaintStatus.UNDER_REVIEW.apiValue,
                        toStatus = ComplaintStatus.REJECTED.apiValue,
                        changedByName = "Rohan Kulkarni",
                        changedByRole = "officer",
                        remarks = complaint.rejectionReason,
                        createdAt = complaint.updatedAt,
                    ),
                )
            }
            if (complaint.complaintStatus == ComplaintStatus.WITHDRAWN) {
                baseHistory.add(
                    ComplaintHistoryItem(
                        id = "hist-${complaint.id}-wd",
                        complaintId = complaint.id,
                        action = "Withdrawn by Citizen",
                        fromStatus = ComplaintStatus.SUBMITTED.apiValue,
                        toStatus = ComplaintStatus.WITHDRAWN.apiValue,
                        changedByName = complaint.citizenName,
                        changedByRole = "citizen",
                        remarks = "Withdrawn as duplicate.",
                        createdAt = complaint.updatedAt,
                    ),
                )
            }
            historyMap[complaint.id] = baseHistory
        }
    }

    private fun makeSeed(
        id: String,
        citizenName: String,
        categoryId: String,
        citizenCategory: String,
        aiCategoryKey: String?,
        aiConfidence: Float?,
        deptId: String,
        priority: String?,
        status: ComplaintStatus,
        area: String,
        lat: Double,
        lng: Double,
        photos: List<String>,
        description: String,
        hoursAgo: Int,
        rejectionReason: String? = null,
    ): OfficerComplaint {
        val deptName = departments.firstOrNull { it.id == deptId }?.name ?: deptId
        val flag = OfficerRules.needsManualReview(citizenCategory, aiCategoryKey, aiConfidence)
        return OfficerComplaint(
            id = id,
            complaintCode = id,
            citizenName = citizenName,
            citizenCategoryId = categoryId,
            citizenCategory = citizenCategory,
            aiCategory = aiCategoryKey,
            aiConfidence = aiConfidence,
            needsManualReview = flag,
            finalCategoryId = categoryId,
            finalCategory = citizenCategory,
            departmentId = deptId,
            departmentName = deptName,
            priority = priority,
            status = status.apiValue,
            area = area,
            district = "Erode",
            createdAt = isoOffsetHours(-hoursAgo),
            updatedAt = isoOffsetHours(-(hoursAgo - 1).coerceAtLeast(0)),
            photoUrls = photos,
            annotatedPhotoUrl = photos.firstOrNull(),
            latitude = lat,
            longitude = lng,
            description = description,
            rejectionReason = rejectionReason,
        )
    }

    override suspend fun getComplaints(
        filters: OfficerFilterState,
        page: Int,
        pageSize: Int,
    ): ApiResult<OfficerFetchResult<OfficerComplaintListResponse>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only officers and admins can view the complaint queue.")
        }
        val officerDept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null

        if (!networkUtils.isConnected()) {
            val cached = officerDao.getForUser(user.id)
                .map { with(OfficerEntityMappers) { it.toModel(moshi) } }
                .filter { OfficerRules.canViewComplaint(user.userRole, officerDept, it.departmentId) }
            val filtered = applyFilters(cached, filters)
            return ApiResult.Success(
                OfficerFetchResult(
                    data = OfficerComplaintListResponse(filtered, 1, filtered.size, filtered.size, false),
                    fromCache = true,
                    offlineMessage = "Offline — showing cached queue (read-only). Needs internet to take actions.",
                ),
            )
        }

        delay(280L)
        val visible = complaints.values.filter {
            OfficerRules.canViewComplaint(user.userRole, officerDept, it.departmentId)
        }
        // Cache visible complaints read-only into Room.
        officerDao.upsertAll(visible.map { with(OfficerEntityMappers) { it.toEntity(moshi, user.id) } })
        officerDao.upsertDepartments(departments.map { DepartmentEntity(it.id, it.name) })

        val filtered = applyFilters(visible, filters)
        val start = ((page - 1).coerceAtLeast(0)) * pageSize
        val pageItems = if (start < filtered.size) {
            filtered.subList(start, (start + pageSize).coerceAtMost(filtered.size))
        } else {
            emptyList()
        }
        return ApiResult.Success(
            OfficerFetchResult(
                data = OfficerComplaintListResponse(
                    items = pageItems,
                    page = page,
                    pageSize = pageSize,
                    total = filtered.size,
                    hasMore = start + pageSize < filtered.size,
                ),
            ),
        )
    }

    override suspend fun getComplaintDetail(id: String): ApiResult<OfficerFetchResult<OfficerComplaintDetail>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val officerDept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null

        if (!networkUtils.isConnected()) {
            val entity = officerDao.getById(id, user.id)
                ?: return ApiResult.Error(ApiErrorType.NETWORK, "Offline and this complaint is not cached yet.")
            val model = with(OfficerEntityMappers) { entity.toModel(moshi) }
            if (!OfficerRules.canViewComplaint(user.userRole, officerDept, model.departmentId)) {
                return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "This complaint belongs to another department.")
            }
            val cachedHistory = officerDao.getHistory(id).map { with(OfficerEntityMappers) { it.toModel() } }
            return ApiResult.Success(
                OfficerFetchResult(
                    data = OfficerComplaintDetail(model, cachedHistory),
                    fromCache = true,
                    offlineMessage = "Offline — read-only view. Needs internet to approve, reject, or reroute.",
                ),
            )
        }

        delay(220L)
        val complaint = complaints[id]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint $id not found.")
        if (!OfficerRules.canViewComplaint(user.userRole, officerDept, complaint.departmentId)) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "This complaint belongs to another department.")
        }
        val history = historyMap[id].orEmpty().sortedByDescending { it.createdAt }
        officerDao.upsert(with(OfficerEntityMappers) { complaint.toEntity(moshi, user.id) })
        officerDao.upsertHistory(history.map { with(OfficerEntityMappers) { it.toEntity() } })
        return ApiResult.Success(OfficerFetchResult(OfficerComplaintDetail(complaint, history)))
    }

    override suspend fun startReview(id: String): ApiResult<OfficerComplaintDetail> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to start review.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val current = complaints[id]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint $id not found.")
        val officerDept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null
        if (!OfficerRules.canViewComplaint(user.userRole, officerDept, current.departmentId)) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "This complaint belongs to another department.")
        }
        if (current.complaintStatus == ComplaintStatus.WITHDRAWN) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Withdrawn by citizen.")
        }
        if (!OfficerRules.shouldAutoStartReview(current.complaintStatus)) {
            // Already under review or finalized — return current state safely.
            return ApiResult.Success(OfficerComplaintDetail(current, historyMap[id].orEmpty().sortedByDescending { it.createdAt }))
        }
        if (conflictIds.remove(id)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Another officer already updated this complaint. Refreshing latest data.")
        }

        delay(220L)
        val now = nowIso()
        val updated = current.copy(status = ComplaintStatus.UNDER_REVIEW.apiValue, updatedAt = now)
        complaints[id] = updated
        addHistory(id, "Started Review", current.status, updated.status, user.fullName, user.role, "Opened for officer review.", now)
        notifyCitizen(updated, NotificationType.STATUS_CHANGED, "Under Officer Review", "${updated.complaintCode} is now under review by ${updated.departmentName}.")
        return persistAndReturnDetail(updated, user.id)
    }

    override suspend fun approveComplaint(
        id: String,
        finalCategoryId: String,
        departmentId: String,
        remarks: String?,
    ): ApiResult<OfficerComplaintDetail> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to approve complaints.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val current = complaints[id]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint $id not found.")
        val officerDept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null
        if (!OfficerRules.canViewComplaint(user.userRole, officerDept, current.departmentId)) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "This complaint belongs to another department.")
        }
        if (conflictIds.remove(id)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "This complaint was updated by another officer. Refreshing latest details.")
        }
        if (current.complaintStatus == ComplaintStatus.WITHDRAWN) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Withdrawn by citizen — cannot approve.")
        }
        if (!OfficerRules.canApprove(current.complaintStatus)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Cannot approve a complaint with status '${current.complaintStatus.label}'.")
        }

        delay(350L)
        val finalCat = categories.firstOrNull { it.id == finalCategoryId }
        val targetDept = departments.firstOrNull { it.id == departmentId }
            ?: return ApiResult.Error(ApiErrorType.VALIDATION, "Selected department does not exist.")
        val now = nowIso()

        // IMPORTANT: NEVER overwrite citizenCategoryId or citizenCategory!
        val updated = current.copy(
            finalCategoryId = finalCat?.id ?: current.finalCategoryId,
            finalCategory = finalCat?.name ?: current.finalCategory,
            departmentId = targetDept.id,
            departmentName = targetDept.name,
            status = ComplaintStatus.ASSIGNED.apiValue,
            updatedAt = now,
        )
        complaints[id] = updated
        addHistory(
            id,
            "Approved & Routed",
            current.status,
            updated.status,
            user.fullName,
            user.role,
            remarks?.trim()?.takeIf { it.isNotBlank() } ?: "Approved as '${updated.finalCategory}' and routed to ${targetDept.name}.",
            now,
        )
        notifyCitizen(
            updated,
            NotificationType.STATUS_CHANGED,
            "Assigned to ${targetDept.name}",
            "${updated.complaintCode} was verified and routed to ${targetDept.name}.",
        )
        return persistAndReturnDetail(updated, user.id)
    }

    override suspend fun rejectComplaint(
        id: String,
        reason: RejectionReason,
        remarks: String,
    ): ApiResult<OfficerComplaintDetail> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to reject complaints.")
        }
        val err = OfficerRules.validateRejection(reason, remarks)
        if (err != null) return ApiResult.Error(ApiErrorType.VALIDATION, err)

        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val current = complaints[id]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint $id not found.")
        val officerDept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null
        if (!OfficerRules.canViewComplaint(user.userRole, officerDept, current.departmentId)) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "This complaint belongs to another department.")
        }
        if (conflictIds.remove(id)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "This complaint was updated by another officer. Refreshing latest details.")
        }
        if (current.complaintStatus == ComplaintStatus.WITHDRAWN) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Withdrawn by citizen — cannot reject.")
        }
        if (!OfficerRules.canReject(current.complaintStatus)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Cannot reject a complaint with status '${current.complaintStatus.label}'.")
        }

        delay(350L)
        val combinedReason = if (remarks.isNotBlank()) "${reason.label}: ${remarks.trim()}" else reason.label
        val now = nowIso()
        val updated = current.copy(
            status = ComplaintStatus.REJECTED.apiValue,
            rejectionReason = combinedReason,
            updatedAt = now,
        )
        complaints[id] = updated
        addHistory(id, "Complaint Rejected", current.status, updated.status, user.fullName, user.role, combinedReason, now)
        // Notify citizen with mandatory rejection reason (Module 8)
        notifyCitizen(
            updated,
            NotificationType.COMPLAINT_REJECTED,
            "Complaint Rejected",
            "${updated.complaintCode} was rejected: $combinedReason",
        )
        return persistAndReturnDetail(updated, user.id)
    }

    override suspend fun rerouteComplaint(
        id: String,
        targetDepartmentId: String,
        reason: String,
    ): ApiResult<OfficerComplaintDetail> {
        ensureSeeded()
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "Needs internet to reroute complaints.")
        }
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Please sign in again.")
        val current = complaints[id]
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint $id not found.")
        val officerDept = if (user.userRole == UserRole.OFFICER) departmentIdForOfficer(user.id) else null
        if (!OfficerRules.canViewComplaint(user.userRole, officerDept, current.departmentId)) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "This complaint belongs to another department.")
        }
        val err = OfficerRules.validateReroute(current.departmentId, targetDepartmentId, reason)
        if (err != null) return ApiResult.Error(ApiErrorType.VALIDATION, err)
        if (conflictIds.remove(id)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "This complaint was updated by another officer. Refreshing latest details.")
        }
        if (current.complaintStatus == ComplaintStatus.WITHDRAWN) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Withdrawn by citizen — cannot reroute.")
        }
        if (!OfficerRules.canReroute(current.complaintStatus)) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "Cannot reroute a complaint with status '${current.complaintStatus.label}'.")
        }

        delay(350L)
        val targetDept = departments.firstOrNull { it.id == targetDepartmentId }
            ?: return ApiResult.Error(ApiErrorType.VALIDATION, "Target department not found.")
        val now = nowIso()
        val updated = current.copy(
            departmentId = targetDept.id,
            departmentName = targetDept.name,
            updatedAt = now,
        )
        complaints[id] = updated
        addHistory(
            id,
            "Rerouted to ${targetDept.name}",
            current.status,
            updated.status,
            user.fullName,
            user.role,
            reason.trim(),
            now,
        )
        // Notify receiving department officer
        val rerouteAlert = AppNotification(
            id = "no-rr-${UUID.randomUUID().toString().take(8)}",
            userId = "u-officer-1",
            complaintId = updated.id,
            complaintCode = updated.complaintCode,
            type = NotificationType.REROUTED_COMPLAINT.apiValue,
            title = "Complaint Rerouted",
            message = "${updated.complaintCode} was rerouted to ${targetDept.name}: ${reason.trim()}",
            isRead = false,
            createdAt = now,
        )
        if (trackingRepository is FakeTrackingRepository) {
            trackingRepository.enqueueServerNotification(rerouteAlert)
        } else {
            trackingRepository.saveIncomingNotification(rerouteAlert)
        }
        return persistAndReturnDetail(updated, user.id)
    }

    override suspend fun getComplaintHistory(id: String): ApiResult<List<ComplaintHistoryItem>> {
        ensureSeeded()
        val items = historyMap[id] ?: officerDao.getHistory(id).map { with(OfficerEntityMappers) { it.toModel() } }
        return ApiResult.Success(items.sortedByDescending { it.createdAt })
    }

    override suspend fun getDepartments(): ApiResult<List<Department>> {
        ensureSeeded()
        return ApiResult.Success(departments.toList())
    }

    override suspend fun getAdminCategories(): ApiResult<List<AdminCategory>> {
        ensureSeeded()
        val user = tokenStorage.getUser()
        if (user?.userRole == UserRole.ADMIN || user?.userRole == UserRole.OFFICER) {
            return ApiResult.Success(categories.toList())
        }
        return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Access denied.")
    }

    override suspend fun createCategory(
        name: String,
        departmentId: String,
        isActive: Boolean,
    ): ApiResult<AdminCategory> {
        ensureSeeded()
        val user = tokenStorage.getUser()
        if (user?.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only administrators can add categories.")
        }
        val cleanName = name.trim()
        if (cleanName.length < 3) return ApiResult.Error(ApiErrorType.VALIDATION, "Category name must be at least 3 characters.")
        if (categories.any { it.name.equals(cleanName, ignoreCase = true) }) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "A category named '$cleanName' already exists.")
        }
        val dept = departments.firstOrNull { it.id == departmentId }
            ?: return ApiResult.Error(ApiErrorType.VALIDATION, "Please pick a valid department.")
        val created = AdminCategory(
            id = "cat-${cleanName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "-")}-${UUID.randomUUID().toString().take(4)}",
            name = cleanName,
            departmentId = dept.id,
            departmentName = dept.name,
            isActive = isActive,
            complaintCount = 0,
        )
        categories.add(created)
        return ApiResult.Success(created)
    }

    override suspend fun updateCategory(
        id: String,
        name: String,
        departmentId: String,
        isActive: Boolean,
    ): ApiResult<AdminCategory> {
        ensureSeeded()
        val user = tokenStorage.getUser()
        if (user?.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Only administrators can update categories.")
        }
        val idx = categories.indexOfFirst { it.id == id }
        if (idx == -1) return ApiResult.Error(ApiErrorType.NOT_FOUND, "Category not found.")
        val dept = departments.firstOrNull { it.id == departmentId }
            ?: return ApiResult.Error(ApiErrorType.VALIDATION, "Please pick a valid department.")
        val updated = categories[idx].copy(
            name = name.trim().ifEmpty { categories[idx].name },
            departmentId = dept.id,
            departmentName = dept.name,
            isActive = isActive,
        )
        categories[idx] = updated
        return ApiResult.Success(updated)
    }

    override suspend fun clearOfficerCache() {
        officerDao.clearComplaints()
        officerDao.clearHistory()
        officerDao.clearDepartments()
    }

    override suspend fun simulateConflictOnNextAction(id: String) {
        conflictIds.add(id)
    }

    override suspend fun simulateWithdrawnByCitizen(id: String) {
        ensureSeeded()
        val current = complaints[id] ?: return
        val now = nowIso()
        val updated = current.copy(status = ComplaintStatus.WITHDRAWN.apiValue, updatedAt = now)
        complaints[id] = updated
        addHistory(id, "Withdrawn by Citizen", current.status, updated.status, current.citizenName, "citizen", "Withdrawn while officer was reviewing.", now)
    }

    private suspend fun persistAndReturnDetail(
        updated: OfficerComplaint,
        userId: String,
    ): ApiResult<OfficerComplaintDetail> {
        val history = historyMap[updated.id].orEmpty().sortedByDescending { it.createdAt }
        officerDao.upsert(with(OfficerEntityMappers) { updated.toEntity(moshi, userId) })
        officerDao.upsertHistory(history.map { with(OfficerEntityMappers) { it.toEntity() } })
        return ApiResult.Success(OfficerComplaintDetail(updated, history))
    }

    private fun addHistory(
        complaintId: String,
        action: String,
        fromStatus: String?,
        toStatus: String,
        actorName: String,
        actorRole: String,
        remarks: String?,
        timestamp: String,
    ) {
        historyMap.getOrPut(complaintId) { mutableListOf() }.add(
            ComplaintHistoryItem(
                id = "hist-${UUID.randomUUID().toString().take(8)}",
                complaintId = complaintId,
                action = action,
                fromStatus = fromStatus,
                toStatus = toStatus,
                changedByName = actorName,
                changedByRole = actorRole,
                remarks = remarks,
                createdAt = timestamp,
            ),
        )
    }

    private suspend fun notifyCitizen(
        complaint: OfficerComplaint,
        type: NotificationType,
        title: String,
        message: String,
    ) {
        val alert = AppNotification(
            id = "nc-${UUID.randomUUID().toString().take(8)}",
            userId = "u-citizen-1",
            complaintId = complaint.id,
            complaintCode = complaint.complaintCode,
            type = type.apiValue,
            title = title,
            message = message,
            isRead = false,
            createdAt = nowIso(),
        )
        if (trackingRepository is FakeTrackingRepository) {
            trackingRepository.enqueueServerNotification(alert)
        } else {
            trackingRepository.saveIncomingNotification(alert)
        }
    }

    private fun applyFilters(list: List<OfficerComplaint>, filters: OfficerFilterState): List<OfficerComplaint> {
        var result = list
        if (!filters.status.isNullOrBlank()) {
            val allowed = filters.status.split(",").map { it.trim().lowercase(Locale.US) }.toSet()
            result = result.filter { it.status.lowercase(Locale.US) in allowed }
        }
        if (!filters.categoryId.isNullOrBlank()) {
            result = result.filter {
                it.citizenCategoryId == filters.categoryId || it.finalCategoryId == filters.categoryId
            }
        }
        if (!filters.area.isNullOrBlank()) {
            result = result.filter { it.area.equals(filters.area, ignoreCase = true) }
        }
        if (filters.needsManualReviewOnly) {
            result = result.filter { it.needsManualReview }
        }
        if (filters.search.isNotBlank()) {
            val q = filters.search.trim().lowercase(Locale.US)
            result = result.filter {
                it.complaintCode.lowercase(Locale.US).contains(q) ||
                    it.area.lowercase(Locale.US).contains(q) ||
                    it.citizenCategory.lowercase(Locale.US).contains(q)
            }
        }
        return when (filters.sort) {
            OfficerSortOption.NEWEST -> result.sortedByDescending { it.createdAt }
            OfficerSortOption.OLDEST -> result.sortedBy { it.createdAt }
            OfficerSortOption.PRIORITY -> result.sortedWith(
                compareBy<OfficerComplaint> {
                    when (it.priority?.lowercase(Locale.US)) {
                        "high" -> 0
                        "medium" -> 1
                        "low" -> 2
                        else -> 3
                    }
                }.thenByDescending { it.createdAt },
            )
        }
    }

    private fun prettyCategory(raw: String): String =
        raw.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }

    private fun nowIso(): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    private fun isoOffsetHours(hoursOffset: Int): String {
        val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, hoursOffset) }
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(cal.timeInMillis))
    }

    companion object {
        const val DEPT_ROADS = "dept-roads"
        const val DEPT_ELEC = "dept-elec"
        const val DEPT_SAN = "dept-san"
    }
}
