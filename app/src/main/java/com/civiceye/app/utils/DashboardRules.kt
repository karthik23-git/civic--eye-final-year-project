package com.civiceye.app.utils

import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.ManualPriority
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.models.Worker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Kotlin business rules for Module 6 (Government Officer Dashboard & Worker Assignment).
 *
 * Centralizing validation, default deadlines, overdue checks, workload warnings, bulk limits,
 * and department-scoped worker access makes every rule unit-testable and viva-ready.
 */
object DashboardRules {
    const val MAX_BULK_ASSIGN = 20
    const val HIGH_WORKLOAD_THRESHOLD = 5
    const val MIN_REASON_LENGTH = 5
    private const val HOUR_MS = 60L * 60L * 1000L

    private val isoFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    }

    /** Only complaints approved in Module 5 (status `assigned`) may receive a first worker assignment. */
    fun canAssignFirstWorker(status: ComplaintStatus): Boolean =
        status == ComplaintStatus.ASSIGNED

    /** Reassign, change deadline, and change priority apply while a worker task is active. */
    fun canEditAssignment(status: ComplaintStatus): Boolean =
        status == ComplaintStatus.WORK_ASSIGNED || status == ComplaintStatus.IN_PROGRESS

    /** Officers cannot close or verify repairs in Module 6 (handled in Module 11). */
    fun canOfficerCloseRepair(): Boolean = false

    /**
     * Suggests a default editable deadline based on the selected manual priority:
     * - critical: 24 hours
     * - high: 3 days (72 hours)
     * - medium: 7 days (168 hours)
     */
    fun defaultDeadlineMillis(
        priority: ManualPriority,
        nowMillis: Long = System.currentTimeMillis(),
    ): Long = nowMillis + priority.defaultDeadlineHours * HOUR_MS

    /** A deadline must always be strictly in the future. */
    fun isDeadlineInFuture(
        deadlineMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean = deadlineMillis > nowMillis

    /**
     * Determines whether a complaint/task is overdue.
     * Only active assigned tasks (`work_assigned` or `in_progress`) can be overdue.
     */
    fun isOverdue(
        deadlineIso: String?,
        status: ComplaintStatus,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (status != ComplaintStatus.WORK_ASSIGNED && status != ComplaintStatus.IN_PROGRESS) {
            return false
        }
        val parsed = parseIsoMillis(deadlineIso) ?: return false
        return parsed < nowMillis
    }

    /**
     * Returns a non-blocking warning message if the chosen worker already has 5+ active tasks
     * or is currently marked unavailable.
     */
    fun workloadWarning(worker: Worker): String? = when {
        !worker.isAvailable && worker.activeTaskCount >= HIGH_WORKLOAD_THRESHOLD ->
            "${worker.name} is marked unavailable and already has ${worker.activeTaskCount} active tasks."
        !worker.isAvailable ->
            "${worker.name} is currently marked unavailable."
        worker.activeTaskCount >= HIGH_WORKLOAD_THRESHOLD ->
            "${worker.name} already has ${worker.activeTaskCount} active tasks."
        else -> null
    }

    /** Validates a first-time single assignment. */
    fun validateAssign(
        status: ComplaintStatus,
        workerId: String?,
        deadlineMillis: Long?,
        nowMillis: Long = System.currentTimeMillis(),
    ): String? {
        if (!canAssignFirstWorker(status)) {
            return "Only complaints with status 'Assigned' can be given a field worker."
        }
        if (workerId.isNullOrBlank()) return "Please select a field worker."
        if (deadlineMillis == null || !isDeadlineInFuture(deadlineMillis, nowMillis)) {
            return "Deadline must be in the future."
        }
        return null
    }

    /** Validates bulk assignment of up to 20 complaints to one worker. */
    fun validateBulkAssign(
        complaintIds: Collection<String>,
        workerId: String?,
        deadlineMillis: Long?,
        nowMillis: Long = System.currentTimeMillis(),
    ): String? {
        if (complaintIds.isEmpty()) return "Select at least one complaint to assign."
        if (complaintIds.size > MAX_BULK_ASSIGN) {
            return "You can bulk-assign at most $MAX_BULK_ASSIGN complaints at a time."
        }
        if (workerId.isNullOrBlank()) return "Please select a field worker."
        if (deadlineMillis == null || !isDeadlineInFuture(deadlineMillis, nowMillis)) {
            return "Deadline must be in the future."
        }
        return null
    }

    /** Reassigning always requires a different worker and a clear reason. */
    fun validateReassign(
        currentWorkerId: String?,
        newWorkerId: String?,
        reason: String,
    ): String? {
        if (newWorkerId.isNullOrBlank()) return "Please select a new field worker."
        if (newWorkerId == currentWorkerId) return "Choose a different worker than the current assignee."
        if (reason.trim().length < MIN_REASON_LENGTH) {
            return "Please enter a reason (at least $MIN_REASON_LENGTH characters) for reassigning."
        }
        return null
    }

    /**
     * Deadline edits must stay in the future.
     * Extending a deadline requires a mandatory reason (>= 5 characters).
     */
    fun validateDeadlineChange(
        currentDeadlineMillis: Long?,
        newDeadlineMillis: Long?,
        reason: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): String? {
        if (newDeadlineMillis == null || !isDeadlineInFuture(newDeadlineMillis, nowMillis)) {
            return "New deadline must be in the future."
        }
        val isExtending = currentDeadlineMillis != null && newDeadlineMillis > currentDeadlineMillis
        if (isExtending && reason.trim().length < MIN_REASON_LENGTH) {
            return "Please enter a reason (at least $MIN_REASON_LENGTH characters) when extending a deadline."
        }
        return null
    }

    /** Officers can see worker phone numbers and choose workers ONLY from their own department. */
    fun canAccessWorkerInDepartment(
        viewerRole: UserRole,
        viewerDepartmentId: String?,
        workerDepartmentId: String,
    ): Boolean = when (viewerRole) {
        UserRole.ADMIN -> true
        UserRole.OFFICER -> !viewerDepartmentId.isNullOrBlank() && viewerDepartmentId == workerDepartmentId
        else -> false
    }

    fun formatIso(millis: Long): String = isoFormat.get()!!.format(Date(millis))

    fun parseIsoMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        return runCatching { isoFormat.get()!!.parse(raw.trim())?.time }.getOrNull()
    }
}
