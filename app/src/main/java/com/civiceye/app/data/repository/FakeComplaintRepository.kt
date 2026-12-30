package com.civiceye.app.data.repository

import android.content.Context
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.Category
import com.civiceye.app.data.models.Complaint
import com.civiceye.app.data.models.ComplaintImage
import com.civiceye.app.data.models.ComplaintListResponse
import com.civiceye.app.data.models.ComplaintLocation
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.StatusHistoryItem
import com.civiceye.app.utils.ComplaintValidators
import com.example.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mock implementation used when `BuildConfig.USE_MOCK_API == true`.
 *
 * Seeds:
 * - 7 issue categories matching the Citizen Report wizard
 * - 6 sample complaints owned by the demo citizen (`u-citizen-1`) across different statuses
 * - 1 complaint owned by another citizen (`u-other-99`) to verify strict ownership filtering
 *
 * TODO(Module 3 - AI Detection): Hook submitted complaints into the AI image analysis pipeline.
 * TODO(Module 4 - Officer Review): Allow officers to review, verify, and assign complaints.
 * TODO(Module 5 - Worker Resolution): Allow workers to upload repair photos and close jobs.
 * TODO(Module 6 - Push Notifications): Trigger FCM status updates when complaint status changes.
 */
@Singleton
class FakeComplaintRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokenStorage: SecureTokenStorage,
) : ComplaintRepository {

    private val categories = listOf(
        Category("cat_pothole", "Pothole", "Deep pits or craters on asphalt roads", "pothole"),
        Category("cat_road_damage", "Road Damage", "Cracked pavement, broken curbs, or cave-ins", "road_damage"),
        Category("cat_garbage", "Garbage", "Uncollected waste or overflowing street bins", "garbage"),
        Category("cat_streetlight", "Broken Streetlight", "Unlit, flickering, or damaged lamp poles", "streetlight"),
        Category("cat_drainage", "Drainage Blockage", "Clogged storm drains or sewage overflow", "drainage"),
        Category("cat_waterlogging", "Waterlogging", "Standing water blocking pedestrian or vehicle flow", "waterlogging"),
        Category("cat_other", "Other", "Any other civic maintenance issue", "other"),
    )

    private val complaints = mutableListOf<Complaint>()
    private var nextSequenceNumber = 1047

    init {
        val potholeUri = drawableUri(R.drawable.img_pothole_sample_1798029488781)
        val garbageUri = drawableUri(R.drawable.img_garbage_sample_1798029489252)
        val streetlightUri = drawableUri(R.drawable.img_streetlight_sample_1798029489083)

        complaints += listOf(
            Complaint(
                id = "CE-2026-1046",
                citizenId = "u-citizen-1",
                categoryId = "cat_pothole",
                categoryName = "Pothole",
                description = "Large deep pothole near the Indiranagar 100 Feet Road bus stop causing two-wheelers to swerve.",
                status = ComplaintStatus.SUBMITTED.apiValue,
                location = ComplaintLocation(
                    latitude = 12.9784,
                    longitude = 77.6408,
                    address = "100 Feet Road, near CMH Bus Stop, Indiranagar",
                    area = "Indiranagar",
                    district = "Bengaluru Urban",
                ),
                images = listOf(
                    ComplaintImage("img-1046-1", potholeUri, "Front view of pothole"),
                ),
                statusHistory = listOf(
                    StatusHistoryItem(
                        status = ComplaintStatus.SUBMITTED.apiValue,
                        note = "Complaint submitted by citizen.",
                        timestamp = "2026-12-23 09:15 AM",
                        updatedBy = "Ananya Sharma",
                    ),
                ),
                createdAt = "2026-12-23 09:15 AM",
                updatedAt = "2026-12-23 09:15 AM",
            ),
            Complaint(
                id = "CE-2026-1045",
                citizenId = "u-citizen-1",
                categoryId = "cat_garbage",
                categoryName = "Garbage",
                description = "Overflowing municipal bin and scattered black waste bags blocking half of the footpath.",
                status = ComplaintStatus.IN_PROGRESS.apiValue,
                location = ComplaintLocation(
                    latitude = 12.9719,
                    longitude = 77.6195,
                    address = "12th Main Road, Ulsoor Market Junction",
                    area = "Ulsoor",
                    district = "Bengaluru Urban",
                ),
                images = listOf(
                    ComplaintImage("img-1045-1", garbageUri, "Overflowing bin"),
                    ComplaintImage("img-1045-2", potholeUri, "Sidewalk view"),
                ),
                statusHistory = listOf(
                    StatusHistoryItem(
                        status = ComplaintStatus.SUBMITTED.apiValue,
                        note = "Complaint submitted by citizen.",
                        timestamp = "2026-12-21 10:05 AM",
                        updatedBy = "Ananya Sharma",
                    ),
                    StatusHistoryItem(
                        status = ComplaintStatus.AI_DETECTION_COMPLETED.apiValue,
                        note = "Image verified as garbage overflow (high confidence).",
                        timestamp = "2026-12-21 10:07 AM",
                        updatedBy = "CivicEye System",
                    ),
                    StatusHistoryItem(
                        status = ComplaintStatus.ASSIGNED.apiValue,
                        note = "Assigned to East Zone sanitation team.",
                        timestamp = "2026-12-21 02:30 PM",
                        updatedBy = "Rohan Kulkarni",
                    ),
                    StatusHistoryItem(
                        status = ComplaintStatus.IN_PROGRESS.apiValue,
                        note = "Cleanup vehicle dispatched to site.",
                        timestamp = "2026-12-22 08:40 AM",
                        updatedBy = "Vikram Nair",
                    ),
                ),
                createdAt = "2026-12-21 10:05 AM",
                updatedAt = "2026-12-22 08:40 AM",
            ),
            Complaint(
                id = "CE-2026-1044",
                citizenId = "u-citizen-1",
                categoryId = "cat_streetlight",
                categoryName = "Broken Streetlight",
                description = "Tilted lamp post with exposed wiring and no light after sunset along the residential lane.",
                status = ComplaintStatus.UNDER_REVIEW.apiValue,
                location = ComplaintLocation(
                    latitude = 12.9661,
                    longitude = 77.6068,
                    address = "4th Cross, Shanthinagar Extension",
                    area = "Shanthinagar",
                    district = "Bengaluru Urban",
                ),
                images = listOf(
                    ComplaintImage("img-1044-1", streetlightUri, "Broken lamp pole"),
                ),
                statusHistory = listOf(
                    StatusHistoryItem(
                        status = ComplaintStatus.SUBMITTED.apiValue,
                        note = "Complaint submitted by citizen.",
                        timestamp = "2026-12-20 06:50 PM",
                        updatedBy = "Ananya Sharma",
                    ),
                    StatusHistoryItem(
                        status = ComplaintStatus.AI_DETECTION_COMPLETED.apiValue,
                        note = "Detected damaged streetlight fixture.",
                        timestamp = "2026-12-20 06:52 PM",
                        updatedBy = "CivicEye System",
                    ),
                    StatusHistoryItem(
                        status = ComplaintStatus.UNDER_REVIEW.apiValue,
                        note = "Ward electrical officer reviewing priority.",
                        timestamp = "2026-12-21 11:00 AM",
                        updatedBy = "Rohan Kulkarni",
                    ),
                ),
                createdAt = "2026-12-20 06:50 PM",
                updatedAt = "2026-12-21 11:00 AM",
            ),
            Complaint(
                id = "CE-2026-1043",
                citizenId = "u-citizen-1",
                categoryId = "cat_road_damage",
                categoryName = "Road Damage",
                description = "Cracked asphalt patch and sunken kerb near the school crossing gate.",
                status = ComplaintStatus.REPAIRED.apiValue,
                location = ComplaintLocation(
                    latitude = 12.9592,
                    longitude = 77.6481,
                    address = "Old Airport Road, Domlur Flyover Service Lane",
                    area = "Domlur",
                    district = "Bengaluru Urban",
                ),
                images = listOf(
                    ComplaintImage("img-1043-1", potholeUri, "Damaged service road"),
                ),
                statusHistory = listOf(
                    StatusHistoryItem(
                        status = ComplaintStatus.SUBMITTED.apiValue,
                        note = "Complaint submitted by citizen.",
                        timestamp = "2026-12-16 08:20 AM",
                        updatedBy = "Ananya Sharma",
                    ),
                    StatusHistoryItem(
                        status = ComplaintStatus.WORK_ASSIGNED.apiValue,
                        note = "Cold-mix patching crew scheduled.",
                        timestamp = "2026-12-17 09:30 AM",
                        updatedBy = "Rohan Kulkarni",
                    ),
                    StatusHistoryItem(
                        status = ComplaintStatus.REPAIRED.apiValue,
                        note = "Road surface levelled and compacted.",
                        timestamp = "2026-12-19 04:15 PM",
                        updatedBy = "Vikram Nair",
                    ),
                ),
                createdAt = "2026-12-16 08:20 AM",
                updatedAt = "2026-12-19 04:15 PM",
            ),
            Complaint(
                id = "CE-2026-1042",
                citizenId = "u-citizen-1",
                categoryId = "cat_drainage",
                categoryName = "Drainage Blockage",
                description = "Stormwater drain grate clogged with plastic debris causing mild water buildup after rain.",
                status = ComplaintStatus.CLOSED.apiValue,
                location = ComplaintLocation(
                    latitude = 12.9825,
                    longitude = 77.6033,
                    address = "Cunningham Road, opposite Vasanth Nagar Park",
                    area = "Vasanth Nagar",
                    district = "Bengaluru Urban",
                ),
                images = listOf(
                    ComplaintImage("img-1042-1", garbageUri, "Blocked roadside drain"),
                ),
                statusHistory = listOf(
                    StatusHistoryItem(
                        status = ComplaintStatus.SUBMITTED.apiValue,
                        note = "Complaint submitted by citizen.",
                        timestamp = "2026-12-10 07:45 AM",
                        updatedBy = "Ananya Sharma",
                    ),
                    StatusHistoryItem(
                        status = ComplaintStatus.REPAIRED.apiValue,
                        note = "Drain cleared and debris disposed.",
                        timestamp = "2026-12-12 03:20 PM",
                        updatedBy = "Vikram Nair",
                    ),
                    StatusHistoryItem(
                        status = ComplaintStatus.CLOSED.apiValue,
                        note = "Verified and closed by zonal office.",
                        timestamp = "2026-12-13 11:10 AM",
                        updatedBy = "Rohan Kulkarni",
                    ),
                ),
                createdAt = "2026-12-10 07:45 AM",
                updatedAt = "2026-12-13 11:10 AM",
            ),
            Complaint(
                id = "CE-2026-1041",
                citizenId = "u-citizen-1",
                categoryId = "cat_waterlogging",
                categoryName = "Waterlogging",
                description = "Duplicate waterlogging entry reported near the metro station exit after light drizzle.",
                status = ComplaintStatus.WITHDRAWN.apiValue,
                location = ComplaintLocation(
                    latitude = 12.9756,
                    longitude = 77.6066,
                    address = "MG Road Metro Station Exit B",
                    area = "MG Road",
                    district = "Bengaluru Urban",
                ),
                images = listOf(
                    ComplaintImage("img-1041-1", potholeUri, "Water puddle near curb"),
                ),
                statusHistory = listOf(
                    StatusHistoryItem(
                        status = ComplaintStatus.SUBMITTED.apiValue,
                        note = "Complaint submitted by citizen.",
                        timestamp = "2026-12-08 05:10 PM",
                        updatedBy = "Ananya Sharma",
                    ),
                    StatusHistoryItem(
                        status = ComplaintStatus.WITHDRAWN.apiValue,
                        note = "Withdrawn by citizen: Already reported by neighbor.",
                        timestamp = "2026-12-08 06:00 PM",
                        updatedBy = "Ananya Sharma",
                    ),
                ),
                createdAt = "2026-12-08 05:10 PM",
                updatedAt = "2026-12-08 06:00 PM",
                withdrawReason = "Already reported by neighbor.",
            ),
            // Seeded record belonging to ANOTHER citizen to verify strict per-user isolation.
            Complaint(
                id = "CE-2026-9999",
                citizenId = "u-other-99",
                categoryId = "cat_pothole",
                categoryName = "Pothole",
                description = "Private test complaint belonging to another citizen account.",
                status = ComplaintStatus.SUBMITTED.apiValue,
                location = ComplaintLocation(12.91, 77.62, "Other Street", "BTM", "Bengaluru Urban"),
                images = listOf(ComplaintImage("img-9999-1", potholeUri)),
                statusHistory = emptyList(),
                createdAt = "2026-12-22 10:00 AM",
                updatedAt = "2026-12-22 10:00 AM",
            ),
        )
    }

    private fun drawableUri(resId: Int): String =
        "android.resource://${context.packageName}/$resId"

    override suspend fun getCategories(): ApiResult<List<Category>> {
        delay(200)
        return ApiResult.Success(categories)
    }

    override suspend fun submitComplaint(
        categoryId: String,
        description: String,
        latitude: Double,
        longitude: Double,
        address: String,
        area: String,
        district: String,
        photos: List<LocalPhotoItem>,
    ): ApiResult<Complaint> {
        delay(850)
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")

        val category = categories.firstOrNull { it.id == categoryId }
            ?: return ApiResult.Error(ApiErrorType.VALIDATION, "Selected category is invalid.")

        val newId = "CE-2026-${nextSequenceNumber++}"
        val now = currentTimestamp()
        val images = photos.mapIndexed { idx, photo ->
            ComplaintImage(
                id = "img-$newId-${idx + 1}",
                url = photo.uriString,
                caption = "Attached photo ${idx + 1}",
            )
        }
        val complaint = Complaint(
            id = newId,
            citizenId = user.id,
            categoryId = category.id,
            categoryName = category.name,
            description = description.trim(),
            status = ComplaintStatus.SUBMITTED.apiValue,
            location = ComplaintLocation(
                latitude = latitude,
                longitude = longitude,
                address = address.trim().ifBlank { String.format(Locale.US, "%.5f, %.5f", latitude, longitude) },
                area = area.trim(),
                district = district.trim(),
            ),
            images = images,
            statusHistory = listOf(
                StatusHistoryItem(
                    status = ComplaintStatus.SUBMITTED.apiValue,
                    note = "Complaint submitted by citizen.",
                    timestamp = now,
                    updatedBy = user.fullName,
                ),
            ),
            createdAt = now,
            updatedAt = now,
        )
        complaints.add(0, complaint)
        // TODO(Module 3): Trigger AI detection job for complaint.id
        return ApiResult.Success(complaint)
    }

    override suspend fun getMyComplaints(
        status: String?,
        search: String?,
        page: Int,
        pageSize: Int,
    ): ApiResult<ComplaintListResponse> {
        delay(400)
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")

        // Enforce citizen ownership strictly: never return another citizen's complaints.
        val owned = complaints.filter { it.citizenId == user.id }
        val pendingCount = owned.count { it.complaintStatus.isPending }
        val resolvedCount = owned.count { it.complaintStatus.isResolved }

        val filtered = owned.filter { item ->
            val matchesStatus = status.isNullOrBlank() ||
                item.status.equals(status, ignoreCase = true)
            val query = search?.trim().orEmpty()
            val matchesSearch = query.isEmpty() ||
                item.id.contains(query, ignoreCase = true) ||
                item.categoryName.contains(query, ignoreCase = true)
            matchesStatus && matchesSearch
        }

        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceAtLeast(1)
        val fromIndex = ((safePage - 1) * safePageSize).coerceAtMost(filtered.size)
        val toIndex = (fromIndex + safePageSize).coerceAtMost(filtered.size)
        val pageItems = filtered.subList(fromIndex, toIndex)

        return ApiResult.Success(
            ComplaintListResponse(
                items = pageItems,
                page = safePage,
                pageSize = safePageSize,
                total = owned.size,
                hasMore = toIndex < filtered.size,
                pendingCount = pendingCount,
                resolvedCount = resolvedCount,
            ),
        )
    }

    override suspend fun getComplaintById(id: String): ApiResult<Complaint> {
        delay(300)
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")
        val complaint = complaints.firstOrNull { it.id == id && it.citizenId == user.id }
            ?: return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint not found.")
        return ApiResult.Success(complaint)
    }

    override suspend fun updateComplaint(
        id: String,
        categoryId: String,
        description: String,
        latitude: Double,
        longitude: Double,
        address: String,
        area: String,
        district: String,
    ): ApiResult<Complaint> {
        delay(650)
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")
        val index = complaints.indexOfFirst { it.id == id && it.citizenId == user.id }
        if (index == -1) {
            return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint not found.")
        }
        val existing = complaints[index]
        if (!ComplaintValidators.canEditComplaint(existing)) {
            return ApiResult.Error(
                ApiErrorType.CONFLICT,
                "Only complaints with status 'Submitted' can be edited.",
            )
        }
        val category = categories.firstOrNull { it.id == categoryId }
            ?: return ApiResult.Error(ApiErrorType.VALIDATION, "Selected category is invalid.")

        val now = currentTimestamp()
        val updated = existing.copy(
            categoryId = category.id,
            categoryName = category.name,
            description = description.trim(),
            location = ComplaintLocation(
                latitude = latitude,
                longitude = longitude,
                address = address.trim().ifBlank { String.format(Locale.US, "%.5f, %.5f", latitude, longitude) },
                area = area.trim(),
                district = district.trim(),
            ),
            updatedAt = now,
            statusHistory = existing.statusHistory + StatusHistoryItem(
                status = ComplaintStatus.SUBMITTED.apiValue,
                note = "Complaint details updated by citizen.",
                timestamp = now,
                updatedBy = user.fullName,
            ),
        )
        complaints[index] = updated
        return ApiResult.Success(updated)
    }

    override suspend fun withdrawComplaint(
        id: String,
        reason: String,
    ): ApiResult<Complaint> {
        delay(600)
        val user = tokenStorage.getUser()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")
        val index = complaints.indexOfFirst { it.id == id && it.citizenId == user.id }
        if (index == -1) {
            return ApiResult.Error(ApiErrorType.NOT_FOUND, "Complaint not found.")
        }
        val existing = complaints[index]
        if (!ComplaintValidators.canWithdrawComplaint(existing)) {
            return ApiResult.Error(
                ApiErrorType.CONFLICT,
                "Only complaints with status 'Submitted' can be withdrawn.",
            )
        }
        val now = currentTimestamp()
        val withdrawn = existing.copy(
            status = ComplaintStatus.WITHDRAWN.apiValue,
            updatedAt = now,
            withdrawReason = reason.trim(),
            statusHistory = existing.statusHistory + StatusHistoryItem(
                status = ComplaintStatus.WITHDRAWN.apiValue,
                note = "Withdrawn by citizen: ${reason.trim()}",
                timestamp = now,
                updatedBy = user.fullName,
            ),
        )
        complaints[index] = withdrawn
        return ApiResult.Success(withdrawn)
    }

    private fun currentTimestamp(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US)
        return formatter.format(Date())
    }
}
