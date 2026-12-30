package com.civiceye.app.utils

import com.civiceye.app.data.models.AdminCategory
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.RejectionReason
import com.civiceye.app.data.models.UserRole
import java.util.Locale

/**
 * Pure Kotlin business rules for Module 5 (Smart Complaint Management).
 *
 * Centralizing transition validation, mandatory rejection reasons, AI mismatch/low-confidence
 * flags, default department lookup, and department-scoped visibility makes the module easy to
 * unit test and straightforward to explain during a viva.
 */
object OfficerRules {
    const val LOW_CONFIDENCE_THRESHOLD = 0.65f
    const val MIN_REASON_LENGTH = 5

    /**
     * Allowed status transitions inside Module 5 ONLY:
     * - `submitted` or `ai_detection_completed` -> `under_review` (opening/starting review)
     * - `under_review` (or `reopened`) -> `assigned` (approved & routed to department)
     * - `submitted`, `ai_detection_completed`, `under_review`, `reopened` -> `rejected`
     *
     * Officers CANNOT approve a `rejected` complaint without a citizen reopen request (Module 8).
     * Officers CANNOT move complaints to `work_assigned`, `in_progress`, `repaired`, or `closed` here
     * (those belong to Modules 6, 7, and 11).
     */
    fun isAllowedTransition(from: ComplaintStatus, to: ComplaintStatus): Boolean {
        if (from == ComplaintStatus.WITHDRAWN) return false
        return when (to) {
            ComplaintStatus.UNDER_REVIEW -> from == ComplaintStatus.SUBMITTED ||
                from == ComplaintStatus.AI_DETECTION_COMPLETED ||
                from == ComplaintStatus.REOPENED
            ComplaintStatus.ASSIGNED -> from == ComplaintStatus.UNDER_REVIEW
            ComplaintStatus.REJECTED -> from == ComplaintStatus.SUBMITTED ||
                from == ComplaintStatus.AI_DETECTION_COMPLETED ||
                from == ComplaintStatus.UNDER_REVIEW ||
                from == ComplaintStatus.REOPENED
            else -> false
        }
    }

    /** True when the officer can auto-call `start-review` upon opening a complaint. */
    fun shouldAutoStartReview(status: ComplaintStatus): Boolean =
        isAllowedTransition(status, ComplaintStatus.UNDER_REVIEW)

    /** True when Approve & Route / Reject action buttons may be enabled. */
    fun canApprove(status: ComplaintStatus): Boolean =
        isAllowedTransition(status, ComplaintStatus.ASSIGNED)

    fun canReject(status: ComplaintStatus): Boolean =
        isAllowedTransition(status, ComplaintStatus.REJECTED)

    /** Rerouting is permitted while a complaint is under review or assigned to a department. */
    fun canReroute(status: ComplaintStatus): Boolean =
        status == ComplaintStatus.UNDER_REVIEW || status == ComplaintStatus.ASSIGNED

    /**
     * Validates a rejection request.
     * - Reason is always required.
     * - Remarks are strictly mandatory when reason is `other` (and at least 5 chars).
     */
    fun validateRejection(reason: RejectionReason?, remarks: String): String? {
        if (reason == null) return "Please select a rejection reason."
        val trimmed = remarks.trim()
        if (reason == RejectionReason.OTHER && trimmed.length < MIN_REASON_LENGTH) {
            return "Please enter remarks (at least $MIN_REASON_LENGTH characters) explaining the rejection."
        }
        return null
    }

    /** Validates a department reroute request. */
    fun validateReroute(
        currentDepartmentId: String,
        targetDepartmentId: String?,
        reason: String,
    ): String? {
        if (targetDepartmentId.isNullOrBlank()) return "Please choose a target department."
        if (targetDepartmentId == currentDepartmentId) return "Choose a different department from the current one."
        if (reason.trim().length < MIN_REASON_LENGTH) {
            return "Please enter a reason (at least $MIN_REASON_LENGTH characters) for rerouting."
        }
        return null
    }

    /** Looks up the default department linked to [categoryId]. */
    fun defaultDepartmentIdForCategory(
        categoryId: String,
        categories: List<AdminCategory>,
    ): String? = categories.firstOrNull { it.id.equals(categoryId, ignoreCase = true) }?.departmentId

    /**
     * Detects when AI predicted a different category than the citizen selected.
     * Null or `"unknown"` AI labels do not count as a mismatch (they trigger manual review instead).
     */
    fun isCategoryMismatch(citizenCategory: String?, aiCategory: String?): Boolean {
        val citizenNorm = normalizeLabel(citizenCategory)
        val aiNorm = normalizeLabel(aiCategory)
        if (citizenNorm.isEmpty() || aiNorm.isEmpty() || aiNorm == "unknown") return false
        return citizenNorm != aiNorm
    }

    /**
     * Raises the amber "Needs manual review" flag when AI is missing, uncertain, returns
     * `"unknown"`, or disagrees with the citizen. AI NEVER auto-approves or auto-rejects.
     */
    fun needsManualReview(
        citizenCategory: String?,
        aiCategory: String?,
        aiConfidence: Float?,
    ): Boolean {
        val aiNorm = normalizeLabel(aiCategory)
        if (aiNorm.isEmpty() || aiNorm == "unknown") return true
        if (aiConfidence == null || aiConfidence < LOW_CONFIDENCE_THRESHOLD) return true
        return isCategoryMismatch(citizenCategory, aiCategory)
    }

    /**
     * Enforces department-level visibility:
     * - Admins see complaints across ALL departments.
     * - Officers see ONLY complaints belonging to their own department.
     */
    fun canViewComplaint(
        role: UserRole,
        officerDepartmentId: String?,
        complaintDepartmentId: String,
    ): Boolean = when (role) {
        UserRole.ADMIN -> true
        UserRole.OFFICER -> !officerDepartmentId.isNullOrBlank() &&
            officerDepartmentId == complaintDepartmentId
        else -> false
    }

    /** Admin can deactivate any category, but must never delete one used by existing complaints. */
    fun canDeleteCategory(category: AdminCategory): Boolean = category.complaintCount == 0

    private fun normalizeLabel(raw: String?): String =
        raw?.trim()?.lowercase(Locale.US)?.replace('_', ' ')?.replace(Regex("\\s+"), " ").orEmpty()
}
