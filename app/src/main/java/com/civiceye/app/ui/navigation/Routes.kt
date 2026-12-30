package com.civiceye.app.ui.navigation

import android.net.Uri
import com.civiceye.app.data.models.UserRole

/** Central route definitions for Navigation Compose (Module 1 + Module 2). */
object Routes {
    // Module 1: Auth & Roles
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot_password"
    const val RESET_PASSWORD = "reset_password/{identifier}"

    const val CITIZEN_HOME = "home/citizen"
    const val OFFICER_HOME = "home/officer"
    const val WORKER_HOME = "home/worker"
    const val ADMIN_HOME = "home/admin"
    const val PROFILE = "profile"
    const val ACCESS_DENIED = "access_denied/{requiredRole}"

    // Module 2: Citizen Complaint Registration
    const val MY_COMPLAINTS = "citizen/complaints"
    const val REPORT_COMPLAINT = "citizen/complaints/new"
    const val EDIT_COMPLAINT = "citizen/complaints/edit/{complaintId}"
    const val COMPLAINT_DETAIL = "citizen/complaints/{complaintId}"

    // Module 4: GPS Location & Map Monitoring
    const val MAP = "map"
    const val MAP_WITH_AREA = "map?area={area}"
    const val AREA_OVERVIEW = "admin_officer/areas"

    // Module 8: Complaint Tracking & Notifications
    const val TRACK_COMPLAINT = "track"
    const val TRACK_COMPLAINT_WITH_CODE = "track?code={code}"
    const val REOPEN_COMPLAINT = "complaints/{complaintId}/reopen"
    const val NOTIFICATIONS = "notifications"

    // Module 7: Field Worker Management
    const val WORKER_TASKS = "worker/tasks"
    const val WORKER_HISTORY = "worker/history"
    const val WORKER_TASK_DETAIL = "worker/tasks/{taskId}"
    const val WORKER_TASK_LOCATION = "worker/tasks/{taskId}/location"
    const val WORKER_TASK_EVIDENCE = "worker/tasks/{taskId}/evidence"
    const val WORKER_TASK_COMPLETE = "worker/tasks/{taskId}/complete"
    const val WORKER_TASK_ISSUE = "worker/tasks/{taskId}/issue"

    // Module 5: Smart Complaint Management (Officer & Admin)
    const val OFFICER_QUEUE = "officer/queue"
    const val OFFICER_REVIEW = "officer/complaints/{complaintId}/review"
    const val OFFICER_REJECT = "officer/complaints/{complaintId}/reject"
    const val OFFICER_REROUTE = "officer/complaints/{complaintId}/reroute"
    const val OFFICER_HISTORY = "officer/complaints/{complaintId}/history"
    const val ADMIN_CATEGORIES = "admin/categories"

    // Module 6: Government Officer Dashboard
    const val OFFICER_ALL_COMPLAINTS = "officer/dashboard/complaints"
    const val OFFICER_COMPLAINT_DETAIL = "officer/dashboard/complaints/{complaintId}"
    const val OFFICER_ASSIGN_WORKER = "officer/dashboard/complaints/{complaintId}/assign"
    const val OFFICER_BULK_ASSIGN = "officer/dashboard/bulk-assign/{ids}"
    const val OFFICER_REASSIGN_WORKER = "officer/dashboard/complaints/{complaintId}/reassign"
    const val OFFICER_WORKERS = "officer/dashboard/workers"
    const val OFFICER_WORKER_DETAIL = "officer/dashboard/workers/{workerId}"
    const val OFFICER_PERFORMANCE = "officer/dashboard/performance"

    // Module 9: AI Priority Prediction
    const val OFFICER_PRIORITY_QUEUE = "officer/priority-queue"
    const val ADMIN_PRIORITY_SETTINGS = "admin/priority/settings"

    // Module 10: Duplicate Complaint Detection
    const val ADD_SUPPORT = "complaints/{mainId}/support"
    const val OFFICER_DUPLICATES = "officer/duplicates"
    const val OFFICER_DUPLICATE_COMPARE = "officer/duplicates/{candidateId}/compare"
    const val ADMIN_DUPLICATE_SETTINGS = "admin/duplicates/settings"

    // Module 11: Repair Verification System
    const val OFFICER_VERIFICATIONS = "officer/verifications"
    const val OFFICER_VERIFICATION_DETAIL = "officer/verifications/{complaintId}"
    const val OFFICER_REWORK = "officer/verifications/{complaintId}/rework"
    const val CONFIRM_REPAIR = "complaints/{complaintId}/confirm-repair"
    const val ADMIN_VERIFICATION_SETTINGS = "admin/verification/settings"

    // Module 12: Admin, Analytics & Reports
    const val ADMIN_USERS = "admin/users"
    const val ADMIN_DEPARTMENTS = "admin/departments"
    const val ADMIN_PERMISSIONS = "admin/permissions"
    const val ADMIN_ANALYTICS = "admin/analytics"
    const val ADMIN_REPORTS = "admin/reports"
    const val ADMIN_AUDIT_LOG = "admin/audit-log"
    const val ADMIN_SYSTEM_SETTINGS = "admin/settings"

    fun resetPassword(identifier: String): String =
        "reset_password/${Uri.encode(identifier)}"

    fun accessDenied(requiredRole: UserRole): String =
        "access_denied/${requiredRole.apiValue}"

    fun editComplaint(complaintId: String): String =
        "citizen/complaints/edit/${Uri.encode(complaintId)}"

    fun complaintDetail(complaintId: String): String =
        "citizen/complaints/${Uri.encode(complaintId)}"

    fun mapWithArea(area: String? = null): String =
        if (area.isNullOrBlank()) MAP else "map?area=${Uri.encode(area)}"

    fun trackComplaint(code: String? = null): String =
        if (code.isNullOrBlank()) TRACK_COMPLAINT else "track?code=${Uri.encode(code)}"

    fun reopenComplaint(complaintId: String): String =
        "complaints/${Uri.encode(complaintId)}/reopen"

    fun workerTaskDetail(taskId: String): String =
        "worker/tasks/${Uri.encode(taskId)}"

    fun workerTaskLocation(taskId: String): String =
        "worker/tasks/${Uri.encode(taskId)}/location"

    fun workerTaskEvidence(taskId: String): String =
        "worker/tasks/${Uri.encode(taskId)}/evidence"

    fun workerTaskComplete(taskId: String): String =
        "worker/tasks/${Uri.encode(taskId)}/complete"

    fun workerTaskIssue(taskId: String): String =
        "worker/tasks/${Uri.encode(taskId)}/issue"

    fun officerReview(complaintId: String): String =
        "officer/complaints/${Uri.encode(complaintId)}/review"

    fun officerReject(complaintId: String): String =
        "officer/complaints/${Uri.encode(complaintId)}/reject"

    fun officerReroute(complaintId: String): String =
        "officer/complaints/${Uri.encode(complaintId)}/reroute"

    fun officerHistory(complaintId: String): String =
        "officer/complaints/${Uri.encode(complaintId)}/history"

    fun officerComplaintDetail(complaintId: String): String =
        "officer/dashboard/complaints/${Uri.encode(complaintId)}"

    fun officerAssignWorker(complaintId: String): String =
        "officer/dashboard/complaints/${Uri.encode(complaintId)}/assign"

    fun officerBulkAssign(ids: List<String>): String =
        "officer/dashboard/bulk-assign/${Uri.encode(ids.joinToString(","))}"

    fun officerReassignWorker(complaintId: String): String =
        "officer/dashboard/complaints/${Uri.encode(complaintId)}/reassign"

    fun officerWorkerDetail(workerId: String): String =
        "officer/dashboard/workers/${Uri.encode(workerId)}"

    fun addSupport(mainId: String): String =
        "complaints/${Uri.encode(mainId)}/support"

    fun officerDuplicateCompare(candidateId: String): String =
        "officer/duplicates/${Uri.encode(candidateId)}/compare"

    fun homeForRole(role: UserRole): String = when (role) {
        UserRole.CITIZEN -> CITIZEN_HOME
        UserRole.OFFICER -> OFFICER_HOME
        UserRole.WORKER -> WORKER_HOME
        UserRole.ADMIN -> ADMIN_HOME
    }

    val preHomeRoutes = setOf(
        SPLASH,
        WELCOME,
        LOGIN,
        REGISTER,
        FORGOT_PASSWORD,
        RESET_PASSWORD,
    )

    val authenticatedRoutes = setOf(
        CITIZEN_HOME,
        OFFICER_HOME,
        WORKER_HOME,
        ADMIN_HOME,
        MY_COMPLAINTS,
        OFFICER_QUEUE,
        WORKER_TASKS,
        WORKER_HISTORY,
        MAP,
        MAP_WITH_AREA,
        PROFILE,
    )
    fun verificationDetail(complaintId: String): String =
        "officer/verifications/${Uri.encode(complaintId)}"

    fun officerRework(complaintId: String): String =
        "officer/verifications/${Uri.encode(complaintId)}/rework"

    fun confirmRepair(complaintId: String): String =
        "complaints/${Uri.encode(complaintId)}/confirm-repair"
}
