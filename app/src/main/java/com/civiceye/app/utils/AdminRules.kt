package com.civiceye.app.utils

import com.civiceye.app.data.models.AdminAnalyticsPeriod
import com.civiceye.app.data.models.SystemSettings
import com.civiceye.app.data.models.UserAccount
import com.civiceye.app.data.models.UserRole
import java.time.LocalDate

/**
 * Pure Kotlin validation & safety rules for Module 12 (Admin, Analytics & Reports).
 * Every rule is unit-tested in `Module12AdminTests`.
 */
object AdminRules {
    const val MIN_DEACTIVATE_REASON = 5
    const val REPORT_POLL_INTERVAL_MS = 5_000L
    const val REPORT_POLL_MAX_DURATION_MS = 5 * 60_000L // 5 minutes
    const val REPORT_POLL_MAX_ATTEMPTS = 60

    /** Admin role must ALWAYS keep these permissions locked ON so admins can never lock themselves out. */
    val LOCKED_ADMIN_PERMISSIONS: Set<String> = setOf(
        "manage_users",
        "edit_system_settings",
    )

    fun defaultSettings(): SystemSettings = SystemSettings(
        reopenWindowDays = 15,
        confirmWindowDays = 15,
        overdueHoursCritical = 24,
        overdueHoursHigh = 72,
        overdueHoursMedium = 168,
        reportExpiryDays = 7,
        updatedByName = "System Default",
    )

    fun isPermissionLocked(role: UserRole, permissionKey: String): Boolean =
        role == UserRole.ADMIN && permissionKey in LOCKED_ADMIN_PERMISSIONS

    /** Enforces locked admin permissions whenever updating role permissions. */
    fun sanitizeRolePermissions(role: UserRole, keys: List<String>): List<String> {
        val clean = keys.toMutableSet()
        if (role == UserRole.ADMIN) {
            clean.addAll(LOCKED_ADMIN_PERMISSIONS)
        }
        return clean.toList().sorted()
    }

    /** Blocks deactivating self or the last remaining active admin account. */
    fun validateUserStatusChange(
        currentAdminId: String,
        target: UserAccount,
        newActive: Boolean,
        reason: String,
        activeAdminCount: Int,
    ): String? {
        if (reason.trim().length < MIN_DEACTIVATE_REASON) {
            return "Please provide a reason (at least $MIN_DEACTIVATE_REASON characters)."
        }
        if (!newActive) {
            if (target.id == currentAdminId) {
                return "You cannot deactivate your own admin account."
            }
            if (target.userRole == UserRole.ADMIN && target.isActive && activeAdminCount <= 1) {
                return "Cannot deactivate the last active admin account."
            }
        }
        return null
    }

    fun validateCreateUser(
        fullName: String,
        email: String,
        phone: String,
        role: UserRole,
        departmentId: String?,
        tempPassword: String,
    ): String? = when {
        fullName.trim().length < 2 -> "Enter a valid full name."
        !email.contains("@") || !email.contains(".") -> "Enter a valid email address."
        phone.filter { it.isDigit() }.length < 10 -> "Enter a valid 10-digit phone number."
        (role == UserRole.OFFICER || role == UserRole.WORKER) && departmentId.isNullOrBlank() ->
            "Select a department for ${role.displayName}."
        tempPassword.length < 8 -> "Temporary password must be at least 8 characters."
        else -> null
    }

    fun validateDepartmentDeactivation(openComplaints: Int): String? =
        if (openComplaints > 0) {
            "Cannot deactivate department while $openComplaints open complaint(s) remain. Reassign them first."
        } else {
            null
        }

    /** Validates custom report date range (both dates required, end >= start). */
    fun validateReportRequest(
        period: AdminAnalyticsPeriod,
        customFrom: String?,
        customTo: String?,
    ): String? {
        if (period != AdminAnalyticsPeriod.CUSTOM) return null
        val from = customFrom?.trim().orEmpty()
        val to = customTo?.trim().orEmpty()
        if (from.isBlank() || to.isBlank()) {
            return "Custom period requires both start and end dates (yyyy-MM-dd)."
        }
        val startDate = runCatching { LocalDate.parse(from) }.getOrNull()
            ?: return "Invalid start date format. Use yyyy-MM-dd."
        val endDate = runCatching { LocalDate.parse(to) }.getOrNull()
            ?: return "Invalid end date format. Use yyyy-MM-dd."
        if (endDate.isBefore(startDate)) {
            return "End date must be on or after the start date."
        }
        return null
    }

    /** Stops polling once elapsed time exceeds 5 minutes or max attempts reached. */
    fun shouldContinuePolling(elapsedMs: Long, attempts: Int): Boolean =
        elapsedMs < REPORT_POLL_MAX_DURATION_MS && attempts < REPORT_POLL_MAX_ATTEMPTS

    fun validateSystemSettings(settings: SystemSettings): String? = when {
        settings.reopenWindowDays !in 1..60 -> "Reopen window must be 1 to 60 days."
        settings.confirmWindowDays !in 1..60 -> "Confirmation window must be 1 to 60 days."
        settings.overdueHoursCritical !in 4..72 -> "Critical overdue limit must be 4 to 72 hours."
        settings.overdueHoursHigh !in settings.overdueHoursCritical..168 ->
            "High overdue limit must be between critical limit and 168 hours."
        settings.overdueHoursMedium !in settings.overdueHoursHigh..720 ->
            "Medium overdue limit must be between high limit and 720 hours."
        settings.reportExpiryDays !in 1..30 -> "Report file expiry must be 1 to 30 days."
        else -> null
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes <= 0L -> "—"
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
