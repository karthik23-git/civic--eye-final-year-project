package com.civiceye.app.data.repository

import android.content.Context
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AreaStat
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.Hotspot
import com.civiceye.app.data.models.MapBounds
import com.civiceye.app.data.models.MapComplaint
import com.civiceye.app.data.models.MapComplaintListResponse
import com.civiceye.app.data.models.MapFilterState
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.utils.GeoUtils
import com.example.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mock implementation for Module 4 used when `BuildConfig.USE_MOCK_API == true`.
 *
 * Seeds **40 realistic complaints** around **Erode, Tamil Nadu** (`11.3410, 77.7172`)
 * with 3 distinct hotspots:
 * 1. Erode Bus Stand / Brough Road (~10 complaints)
 * 2. Perundurai Road (~9 complaints)
 * 3. Bhavani / Mettur Road (~8 complaints)
 * Plus 13 complaints spread across Surampatti, Thindal, Sathy Road, Sampath Nagar,
 * Veerappanchatram, and Karungalpalayam.
 *
 * Privacy rule: NEVER includes citizen name, phone, or email.
 *
 * Role visibility rules:
 * - Citizen : sees only own complaints (`citizenId == currentUser.id`)
 * - Officer : sees complaints belonging to own department (`"roads"` placeholder)
 * - Worker  : sees assigned complaints (placeholder until Module 7)
 * - Admin   : sees all 40 complaints
 *
 * TODO(Module 6 - Priority Engine): Populate `priority` field on MapComplaint.
 * TODO(Module 7 - Assignment): Filter worker complaints by actual assigned worker_id.
 * TODO(Module 10 - Duplicates): Connect nearby results to duplicate detection flow.
 */
@Singleton
class FakeMapRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokenStorage: SecureTokenStorage,
) : MapRepository {

    internal data class SeedRecord(
        val complaint: MapComplaint,
        val citizenId: String,
        val department: String,
        val assignedWorkerId: String?,
        val dateIso: String, // YYYY-MM-DD for simple range filtering
    )

    private val records: List<SeedRecord> by lazy { buildErodeSeedData() }

    override suspend fun getMapComplaints(
        filters: MapFilterState,
        bounds: MapBounds?,
        limit: Int,
    ): ApiResult<MapComplaintListResponse> {
        delay(280)
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")

        val visible = filterForRole(records, user.id, user.userRole)
        val filtered = applyFiltersAndBounds(visible, filters, bounds)
        val safeLimit = limit.coerceIn(1, GeoUtils.MAX_MAP_MARKERS)
        val truncated = filtered.size > safeLimit
        val items = filtered.take(safeLimit).map { it.complaint }

        return ApiResult.Success(
            MapComplaintListResponse(
                items = items,
                total = filtered.size,
                truncated = truncated,
            ),
        )
    }

    override suspend fun getNearbyComplaints(
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
    ): ApiResult<List<MapComplaint>> {
        delay(220)
        // Nearby endpoint returns public non-PII summaries within radius_m (default 500 m).
        val nearby = records
            .mapNotNull { record ->
                val dist = GeoUtils.distanceMeters(
                    latitude,
                    longitude,
                    record.complaint.latitude,
                    record.complaint.longitude,
                )
                if (dist <= radiusMeters && record.complaint.complaintStatus != ComplaintStatus.WITHDRAWN) {
                    record.complaint.copy(distanceMeters = dist)
                } else {
                    null
                }
            }
            .sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
            .take(10)

        return ApiResult.Success(nearby)
    }

    override suspend fun getAreas(): ApiResult<List<AreaStat>> {
        delay(220)
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")

        val visible = filterForRole(records, user.id, user.userRole)
        val stats = visible
            .groupBy { it.complaint.area }
            .map { (area, group) ->
                AreaStat(
                    area = area,
                    total = group.size,
                    pending = group.count { it.complaint.complaintStatus.isPending },
                    resolved = group.count { it.complaint.complaintStatus.isResolved },
                )
            }
            .sortedByDescending { it.total }

        return ApiResult.Success(stats)
    }

    override suspend fun getHotspots(minCount: Int): ApiResult<List<Hotspot>> {
        delay(240)
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")

        if (user.userRole != UserRole.OFFICER && user.userRole != UserRole.ADMIN) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Hotspots are available to officers and admins only.")
        }

        val visible = filterForRole(records, user.id, user.userRole)
            .filter { it.complaint.complaintStatus != ComplaintStatus.WITHDRAWN }

        // Simple distance-based clustering (450m radius) to locate complaint hotspots.
        val clusterRadius = 450.0
        val visited = mutableSetOf<String>()
        val hotspots = mutableListOf<Hotspot>()

        for (seed in visible) {
            if (seed.complaint.id in visited) continue
            val cluster = visible.filter { candidate ->
                candidate.complaint.id !in visited &&
                    GeoUtils.distanceMeters(
                        seed.complaint.latitude,
                        seed.complaint.longitude,
                        candidate.complaint.latitude,
                        candidate.complaint.longitude,
                    ) <= clusterRadius
            }
            if (cluster.size >= minCount) {
                cluster.forEach { visited += it.complaint.id }
                val avgLat = cluster.map { it.complaint.latitude }.average()
                val avgLng = cluster.map { it.complaint.longitude }.average()
                val topCat = cluster
                    .groupingBy { it.complaint.category }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key ?: "Mixed"
                val topArea = cluster
                    .groupingBy { it.complaint.area }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key ?: "Erode"
                hotspots += Hotspot(
                    centerLatitude = avgLat,
                    centerLongitude = avgLng,
                    radiusMeters = clusterRadius,
                    complaintCount = cluster.size,
                    topCategory = topCat,
                    label = topArea,
                )
            }
        }

        return ApiResult.Success(hotspots.sortedByDescending { it.complaintCount })
    }

    /** Pure helper exposed internally so unit tests can verify role-based filtering directly. */
    internal fun filterForRole(
        source: List<SeedRecord>,
        userId: String,
        role: UserRole,
        officerDepartment: String = DEFAULT_OFFICER_DEPARTMENT,
    ): List<SeedRecord> = when (role) {
        UserRole.CITIZEN -> source.filter { it.citizenId == userId }
        UserRole.OFFICER -> source.filter { it.department.equals(officerDepartment, ignoreCase = true) }
        // TODO(Module 7): Replace placeholder filter with real worker task assignment lookup.
        UserRole.WORKER -> source.filter { it.assignedWorkerId == userId }
        UserRole.ADMIN -> source
    }

    /** Pure helper exposed internally so unit tests can verify filter & bounds logic cleanly. */
    internal fun applyFiltersAndBounds(
        source: List<SeedRecord>,
        filters: MapFilterState,
        bounds: MapBounds?,
    ): List<SeedRecord> = source.filter { rec ->
        val c = rec.complaint
        val matchCategory = filters.categoryId.isNullOrBlank() ||
            c.categoryId.equals(filters.categoryId, ignoreCase = true)
        val matchStatus = filters.status.isNullOrBlank() ||
            c.status.equals(filters.status, ignoreCase = true)
        val matchArea = filters.area.isNullOrBlank() ||
            c.area.equals(filters.area, ignoreCase = true)
        val matchFrom = filters.dateFrom.isNullOrBlank() || rec.dateIso >= filters.dateFrom
        val matchTo = filters.dateTo.isNullOrBlank() || rec.dateIso <= filters.dateTo
        val matchPriority = filters.priority.isNullOrBlank() ||
            c.priority.equals(filters.priority, ignoreCase = true)
        val matchOverdue = !filters.overdueOnly || c.isOverdue
        val matchBounds = bounds == null || GeoUtils.isWithinBounds(
            lat = c.latitude,
            lng = c.longitude,
            minLat = bounds.minLat,
            maxLat = bounds.maxLat,
            minLng = bounds.minLng,
            maxLng = bounds.maxLng,
        )
        matchCategory && matchStatus && matchArea && matchFrom && matchTo && matchPriority && matchOverdue && matchBounds
    }

    private fun drawableUri(resId: Int): String =
        "android.resource://${context.packageName}/$resId"

    private fun buildErodeSeedData(): List<SeedRecord> {
        val potholeImg = drawableUri(R.drawable.img_pothole_sample_1798029488781)
        val garbageImg = drawableUri(R.drawable.img_garbage_sample_1798029489252)
        val lightImg = drawableUri(R.drawable.img_streetlight_sample_1798029489083)

        val rawPoints = listOf(
            // ---- Hotspot 1: Erode Bus Stand / Brough Road (10 complaints) ----
            SeedSpec("CE-2026-2001", "cat_pothole", "Pothole", "submitted", 11.3418, 77.7175, "Erode Bus Stand", "u-citizen-1", "roads", null, "2026-12-23", potholeImg),
            SeedSpec("CE-2026-2002", "cat_pothole", "Pothole", "in_progress", 11.3422, 77.7181, "Erode Bus Stand", "u-citizen-1", "roads", "u-worker-1", "2026-12-22", potholeImg),
            SeedSpec("CE-2026-2003", "cat_garbage", "Garbage", "submitted", 11.3411, 77.7169, "Erode Bus Stand", "u-other-2", "sanitation", null, "2026-12-21", garbageImg),
            SeedSpec("CE-2026-2004", "cat_road_damage", "Road Damage", "under_review", 11.3407, 77.7178, "Erode Bus Stand", "u-other-3", "roads", null, "2026-12-20", potholeImg),
            SeedSpec("CE-2026-2005", "cat_drainage", "Drainage Blockage", "in_progress", 11.3426, 77.7166, "Erode Bus Stand", "u-other-4", "roads", "u-worker-1", "2026-12-19", garbageImg),
            SeedSpec("CE-2026-2006", "cat_pothole", "Pothole", "repaired", 11.3415, 77.7186, "Erode Bus Stand", "u-citizen-1", "roads", "u-worker-1", "2026-12-18", potholeImg),
            SeedSpec("CE-2026-2007", "cat_streetlight", "Broken Streetlight", "submitted", 11.3402, 77.7171, "Erode Bus Stand", "u-other-2", "electrical", null, "2026-12-17", lightImg),
            SeedSpec("CE-2026-2008", "cat_waterlogging", "Waterlogging", "in_progress", 11.3429, 77.7173, "Erode Bus Stand", "u-other-5", "roads", "u-worker-1", "2026-12-16", potholeImg),
            SeedSpec("CE-2026-2009", "cat_garbage", "Garbage", "closed", 11.3409, 77.7183, "Erode Bus Stand", "u-other-3", "sanitation", null, "2026-12-14", garbageImg),
            SeedSpec("CE-2026-2010", "cat_pothole", "Pothole", "submitted", 11.3420, 77.7162, "Erode Bus Stand", "u-other-4", "roads", null, "2026-12-12", potholeImg),

            // ---- Hotspot 2: Perundurai Road (9 complaints) ----
            SeedSpec("CE-2026-2011", "cat_road_damage", "Road Damage", "submitted", 11.3352, 77.7034, "Perundurai Road", "u-citizen-1", "roads", null, "2026-12-23", potholeImg),
            SeedSpec("CE-2026-2012", "cat_pothole", "Pothole", "in_progress", 11.3348, 77.7026, "Perundurai Road", "u-other-2", "roads", "u-worker-1", "2026-12-21", potholeImg),
            SeedSpec("CE-2026-2013", "cat_pothole", "Pothole", "under_review", 11.3359, 77.7041, "Perundurai Road", "u-other-3", "roads", null, "2026-12-20", potholeImg),
            SeedSpec("CE-2026-2014", "cat_streetlight", "Broken Streetlight", "repaired", 11.3344, 77.7038, "Perundurai Road", "u-citizen-1", "electrical", null, "2026-12-18", lightImg),
            SeedSpec("CE-2026-2015", "cat_waterlogging", "Waterlogging", "submitted", 11.3355, 77.7022, "Perundurai Road", "u-other-4", "roads", null, "2026-12-17", potholeImg),
            SeedSpec("CE-2026-2016", "cat_garbage", "Garbage", "in_progress", 11.3361, 77.7030, "Perundurai Road", "u-other-5", "sanitation", "u-worker-1", "2026-12-15", garbageImg),
            SeedSpec("CE-2026-2017", "cat_pothole", "Pothole", "closed", 11.3341, 77.7029, "Perundurai Road", "u-other-2", "roads", null, "2026-12-13", potholeImg),
            SeedSpec("CE-2026-2018", "cat_drainage", "Drainage Blockage", "submitted", 11.3350, 77.7045, "Perundurai Road", "u-other-3", "roads", null, "2026-12-11", garbageImg),
            SeedSpec("CE-2026-2019", "cat_road_damage", "Road Damage", "repaired", 11.3357, 77.7019, "Perundurai Road", "u-other-4", "roads", "u-worker-1", "2026-12-09", potholeImg),

            // ---- Hotspot 3: Bhavani / Mettur Road (8 complaints) ----
            SeedSpec("CE-2026-2020", "cat_garbage", "Garbage", "submitted", 11.3512, 77.7278, "Mettur Road", "u-citizen-1", "sanitation", null, "2026-12-22", garbageImg),
            SeedSpec("CE-2026-2021", "cat_drainage", "Drainage Blockage", "in_progress", 11.3519, 77.7284, "Mettur Road", "u-other-2", "roads", "u-worker-1", "2026-12-21", garbageImg),
            SeedSpec("CE-2026-2022", "cat_pothole", "Pothole", "submitted", 11.3506, 77.7272, "Mettur Road", "u-other-3", "roads", null, "2026-12-19", potholeImg),
            SeedSpec("CE-2026-2023", "cat_streetlight", "Broken Streetlight", "under_review", 11.3523, 77.7274, "Mettur Road", "u-other-4", "electrical", null, "2026-12-18", lightImg),
            SeedSpec("CE-2026-2024", "cat_garbage", "Garbage", "repaired", 11.3509, 77.7289, "Mettur Road", "u-other-5", "sanitation", null, "2026-12-16", garbageImg),
            SeedSpec("CE-2026-2025", "cat_road_damage", "Road Damage", "closed", 11.3515, 77.7267, "Mettur Road", "u-citizen-1", "roads", null, "2026-12-14", potholeImg),
            SeedSpec("CE-2026-2026", "cat_waterlogging", "Waterlogging", "in_progress", 11.3521, 77.7280, "Mettur Road", "u-other-2", "roads", "u-worker-1", "2026-12-12", potholeImg),
            SeedSpec("CE-2026-2027", "cat_garbage", "Garbage", "submitted", 11.3504, 77.7281, "Mettur Road", "u-other-3", "sanitation", null, "2026-12-10", garbageImg),

            // ---- Dispersed neighborhoods across Erode (13 complaints) ----
            SeedSpec("CE-2026-2028", "cat_pothole", "Pothole", "submitted", 11.3275, 77.7160, "Surampatti", "u-citizen-1", "roads", null, "2026-12-22", potholeImg),
            SeedSpec("CE-2026-2029", "cat_streetlight", "Broken Streetlight", "repaired", 11.3258, 77.7192, "Surampatti", "u-other-2", "electrical", null, "2026-12-17", lightImg),
            SeedSpec("CE-2026-2030", "cat_garbage", "Garbage", "closed", 11.3292, 77.7125, "Surampatti", "u-other-4", "sanitation", null, "2026-12-08", garbageImg),
            SeedSpec("CE-2026-2031", "cat_road_damage", "Road Damage", "in_progress", 11.3185, 77.6745, "Thindal", "u-citizen-1", "roads", "u-worker-1", "2026-12-20", potholeImg),
            SeedSpec("CE-2026-2032", "cat_pothole", "Pothole", "submitted", 11.3210, 77.6790, "Thindal", "u-other-3", "roads", null, "2026-12-15", potholeImg),
            SeedSpec("CE-2026-2033", "cat_drainage", "Drainage Blockage", "repaired", 11.3485, 77.7010, "Sathy Road", "u-other-5", "roads", null, "2026-12-19", garbageImg),
            SeedSpec("CE-2026-2034", "cat_streetlight", "Broken Streetlight", "submitted", 11.3528, 77.7052, "Sathy Road", "u-other-2", "electrical", null, "2026-12-11", lightImg),
            SeedSpec("CE-2026-2035", "cat_waterlogging", "Waterlogging", "in_progress", 11.3372, 77.7310, "Sampath Nagar", "u-citizen-1", "roads", "u-worker-1", "2026-12-21", potholeImg),
            SeedSpec("CE-2026-2036", "cat_other", "Other", "closed", 11.3340, 77.7285, "Sampath Nagar", "u-other-4", "roads", null, "2026-12-07", lightImg),
            SeedSpec("CE-2026-2037", "cat_garbage", "Garbage", "under_review", 11.3585, 77.7115, "Veerappanchatram", "u-other-3", "sanitation", null, "2026-12-18", garbageImg),
            SeedSpec("CE-2026-2038", "cat_pothole", "Pothole", "repaired", 11.3612, 77.7155, "Veerappanchatram", "u-other-2", "roads", null, "2026-12-13", potholeImg),
            SeedSpec("CE-2026-2039", "cat_drainage", "Drainage Blockage", "submitted", 11.3445, 77.7412, "Karungalpalayam", "u-other-5", "roads", null, "2026-12-16", garbageImg),
            SeedSpec("CE-2026-2040", "cat_road_damage", "Road Damage", "closed", 11.3472, 77.7450, "Karungalpalayam", "u-citizen-1", "roads", null, "2026-12-05", potholeImg),
        )

        return rawPoints.mapIndexed { idx, s ->
            val mockPriority = when {
                s.status == "in_progress" && idx % 3 == 0 -> "critical"
                s.status == "in_progress" -> "high"
                s.status == "submitted" && idx % 4 == 0 -> "critical"
                s.status == "under_review" -> "medium"
                else -> null
            }
            val mockStatus = if (s.code in setOf("CE-2026-2004", "CE-2026-2013", "CE-2026-2023")) "assigned" else s.status
            val mockOverdue = s.code in setOf("CE-2026-2002", "CE-2026-2012", "CE-2026-2021")
            SeedRecord(
                complaint = MapComplaint(
                    id = s.code,
                    complaintCode = s.code,
                    category = s.categoryName,
                    categoryId = s.categoryId,
                    status = mockStatus,
                    priority = mockPriority,
                    latitude = s.lat,
                    longitude = s.lng,
                    area = s.area,
                    district = "Erode",
                    createdAt = s.dateIso,
                    thumbnailUrl = s.thumbnail,
                    isOverdue = mockOverdue,
                ),
                citizenId = s.citizenId,
                department = s.department,
                assignedWorkerId = s.assignedWorkerId,
                dateIso = s.dateIso,
            )
        }
    }

    private data class SeedSpec(
        val code: String,
        val categoryId: String,
        val categoryName: String,
        val status: String,
        val lat: Double,
        val lng: Double,
        val area: String,
        val citizenId: String,
        val department: String,
        val assignedWorkerId: String?,
        val dateIso: String,
        val thumbnail: String?,
    )

    companion object {
        const val DEFAULT_OFFICER_DEPARTMENT = "roads"
    }
}
