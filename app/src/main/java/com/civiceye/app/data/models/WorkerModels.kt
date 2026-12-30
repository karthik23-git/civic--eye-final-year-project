package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Exact task lifecycle keys for Module 7 (Field Worker Management).
 *
 * Strictly forward-only for workers:
 * `work_assigned -> in_progress -> repaired`
 * After `repaired`, the officer verifies and closes (Module 11). A worker can never set `closed`.
 * If verification fails in Module 11, the officer sets `rejected_by_officer` ("Rework needed")
 * with a reason so the worker can add new after photos and re-submit `repaired`.
 */
enum class WorkTaskStatus(val apiValue: String, val label: String) {
    WORK_ASSIGNED("work_assigned", "New"),
    IN_PROGRESS("in_progress", "In Progress"),
    REPAIRED("repaired", "Waiting for verification"),
    REJECTED_BY_OFFICER("rejected_by_officer", "Rework needed"),
    CLOSED("closed", "Closed");

    val isCompletedTab: Boolean
        get() = this == REPAIRED || this == CLOSED

    val isActive: Boolean
        get() = this == WORK_ASSIGNED || this == IN_PROGRESS || this == REJECTED_BY_OFFICER

    companion object {
        fun fromApiValue(value: String?): WorkTaskStatus {
            val normalized = value?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.apiValue == normalized } ?: WORK_ASSIGNED
        }
    }
}

/** Optional priority assigned by Module 6 (or Priority Prediction Module 5). */
enum class TaskPriority(val apiValue: String, val label: String, val sortOrder: Int) {
    HIGH("high", "High", 0),
    MEDIUM("medium", "Medium", 1),
    LOW("low", "Low", 2);

    companion object {
        fun fromApiValue(value: String?): TaskPriority? {
            val normalized = value?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.apiValue == normalized }
        }
    }
}

/** Evidence photo category for multipart uploads to POST /api/worker/tasks/{id}/photos. */
enum class RepairImageType(val apiValue: String, val label: String) {
    BEFORE("repair_before", "Before"),
    AFTER("repair_after", "After");

    companion object {
        fun fromApiValue(value: String?): RepairImageType {
            return if (value.equals(AFTER.apiValue, ignoreCase = true)) AFTER else BEFORE
        }
    }
}

/** Local upload/sync state shown via SyncStatusBadge so workers know when offline items await sync. */
enum class SyncState(val apiValue: String, val label: String) {
    SYNCED("synced", "Synced"),
    PENDING_SYNC("pending_sync", "Pending sync"),
    UPLOADING("uploading", "Uploading..."),
    FAILED("failed", "Sync failed");

    companion object {
        fun fromApiValue(value: String?): SyncState =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: SYNCED
    }
}

/** Standard field issue reasons for POST /api/worker/tasks/{id}/issue. */
enum class WorkerIssueReason(val apiValue: String, val label: String) {
    CANNOT_ACCESS_LOCATION("cannot_access_location", "Cannot access location"),
    NEEDS_MORE_MATERIALS("needs_more_materials", "Needs more materials"),
    SAFETY_HAZARD("safety_hazard", "Safety hazard on site"),
    EQUIPMENT_ISSUE("equipment_issue", "Equipment or vehicle issue"),
    WEATHER_DELAY("weather_delay", "Weather / waterlogging delay"),
    OTHER("other", "Other issue");
}

/** Sorting choices supported by GET /api/worker/tasks. */
enum class TaskSortOption(val apiValue: String, val label: String) {
    DEADLINE("deadline", "Deadline (earliest)"),
    PRIORITY("priority", "Priority (highest)");
}

/** Core assigned task model matching the Module 7 API specification. */
@JsonClass(generateAdapter = true)
data class WorkTask(
    val id: String,
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val category: String,
    val title: String,
    val description: String,
    val priority: String? = null,
    val status: String = WorkTaskStatus.WORK_ASSIGNED.apiValue,
    val deadline: String,
    val area: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    @Json(name = "assigned_by") val assignedBy: String,
    @Json(name = "assigned_at") val assignedAt: String,
    @Json(name = "problem_photos") val problemPhotos: List<String> = emptyList(),
    @Json(name = "rework_reason") val reworkReason: String? = null,
    @Json(name = "assigned_worker_id") val assignedWorkerId: String = "u-worker-1",
) {
    val taskStatus: WorkTaskStatus
        get() = WorkTaskStatus.fromApiValue(status)

    val taskPriority: TaskPriority?
        get() = TaskPriority.fromApiValue(priority)
}

/** Timeline entry tracking each forward work transition for a task. */
@JsonClass(generateAdapter = true)
data class WorkUpdate(
    val id: String,
    @Json(name = "task_id") val taskId: String,
    val status: String,
    val remarks: String? = null,
    @Json(name = "created_at") val createdAt: String,
)

/** Evidence photo captured or picked for a repair (before or after). */
@JsonClass(generateAdapter = true)
data class RepairPhoto(
    val id: String,
    @Json(name = "task_id") val taskId: String,
    @Json(name = "image_type") val imageType: String,
    @Json(name = "url") val url: String,
    @Json(name = "local_path") val localPath: String? = null,
    @Json(name = "captured_at") val capturedAt: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @Json(name = "is_from_gallery") val isFromGallery: Boolean = false,
    @Json(name = "sync_state") val syncState: String = SyncState.SYNCED.apiValue,
) {
    val repairImageType: RepairImageType
        get() = RepairImageType.fromApiValue(imageType)

    val syncStatus: SyncState
        get() = SyncState.fromApiValue(syncState)
}

/** Completed repair report submitted on POST /api/worker/tasks/{id}/complete. */
@JsonClass(generateAdapter = true)
data class RepairReport(
    @Json(name = "task_id") val taskId: String,
    @Json(name = "repair_description") val repairDescription: String,
    @Json(name = "materials_used") val materialsUsed: String? = null,
    @Json(name = "work_started_at") val workStartedAt: String? = null,
    @Json(name = "work_completed_at") val workCompletedAt: String? = null,
    @Json(name = "before_photos") val beforePhotos: List<RepairPhoto> = emptyList(),
    @Json(name = "after_photos") val afterPhotos: List<RepairPhoto> = emptyList(),
    @Json(name = "completion_latitude") val completionLatitude: Double? = null,
    @Json(name = "completion_longitude") val completionLongitude: Double? = null,
    @Json(name = "distance_from_site_m") val distanceFromSiteMeters: Double? = null,
)

/** Worker dashboard summary returned by GET /api/worker/summary. */
@JsonClass(generateAdapter = true)
data class WorkerSummary(
    @Json(name = "new_count") val newCount: Int = 0,
    @Json(name = "in_progress_count") val inProgressCount: Int = 0,
    @Json(name = "completed_today_count") val completedTodayCount: Int = 0,
    @Json(name = "overdue_count") val overdueCount: Int = 0,
)

/** Paginated list response for GET /api/worker/tasks. */
@JsonClass(generateAdapter = true)
data class WorkerTaskListResponse(
    val items: List<WorkTask>,
    val page: Int = 1,
    @Json(name = "page_size") val pageSize: Int = 20,
    val total: Int = items.size,
    @Json(name = "has_more") val hasMore: Boolean = false,
)

/** Request body for PATCH /api/worker/tasks/{id}/start. */
@JsonClass(generateAdapter = true)
data class StartWorkRequest(
    val remarks: String? = null,
)

/** Request body for POST /api/worker/tasks/{id}/complete. */
@JsonClass(generateAdapter = true)
data class CompleteRepairRequest(
    @Json(name = "repair_description") val repairDescription: String,
    @Json(name = "materials_used") val materialsUsed: String? = null,
    @Json(name = "completion_latitude") val completionLatitude: Double?,
    @Json(name = "completion_longitude") val completionLongitude: Double?,
    @Json(name = "distance_from_site_m") val distanceFromSiteMeters: Double?,
)

/** Detail payload bundling task, timeline updates, repair photos, and optional completion report. */
@JsonClass(generateAdapter = true)
data class WorkTaskDetail(
    val task: WorkTask,
    val updates: List<WorkUpdate> = emptyList(),
    @Json(name = "before_photos") val beforePhotos: List<RepairPhoto> = emptyList(),
    @Json(name = "after_photos") val afterPhotos: List<RepairPhoto> = emptyList(),
    val report: RepairReport? = null,
)

/** Result returned by POST /api/worker/tasks/{id}/issue (task status remains unchanged). */
@JsonClass(generateAdapter = true)
data class WorkerIssueReport(
    val id: String,
    @Json(name = "task_id") val taskId: String,
    val reason: String,
    val remarks: String,
    @Json(name = "photo_url") val photoUrl: String? = null,
    @Json(name = "created_at") val createdAt: String,
)
