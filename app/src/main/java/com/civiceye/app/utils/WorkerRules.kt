package com.civiceye.app.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.civiceye.app.data.models.WorkTaskStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.pow

/** Result of checking worker GPS distance against the complaint site location. */
data class DistanceCheckResult(
    val distanceMeters: Double,
    val isFarFromSite: Boolean,
)

/**
 * Pure Kotlin business rules for Module 7 (100% unit-testable on the JVM).
 *
 * Centralizing status transitions, completion validation, 100 m distance warnings,
 * overdue calculations, and WorkManager exponential backoff keeps UI/ViewModel code clean
 * and easy to explain during project viva.
 */
object WorkerRules {
    const val SITE_DISTANCE_WARNING_METERS = 100.0
    const val MIN_REPAIR_DESCRIPTION_LENGTH = 10
    const val MAX_EVIDENCE_PHOTOS_PER_TYPE = 5
    const val MAX_UPLOAD_RETRY_ATTEMPTS = 5
    const val BASE_BACKOFF_SECONDS = 15L
    const val MAX_BACKOFF_SECONDS = 900L // 15 minutes cap

    /**
     * Checks whether a field worker is allowed to move a task from [from] to [to].
     *
     * Rules:
     * - Forward-only, one step at a time: `work_assigned -> in_progress -> repaired`.
     * - Rework flow (Module 11): `rejected_by_officer -> repaired` after uploading new after photos.
     * - Workers can NEVER set `closed` (only officers close after verification).
     */
    fun isAllowedTransition(from: WorkTaskStatus, to: WorkTaskStatus): Boolean {
        if (to == WorkTaskStatus.CLOSED) return false
        return when (from) {
            WorkTaskStatus.WORK_ASSIGNED -> to == WorkTaskStatus.IN_PROGRESS
            WorkTaskStatus.IN_PROGRESS -> to == WorkTaskStatus.REPAIRED
            WorkTaskStatus.REJECTED_BY_OFFICER -> to == WorkTaskStatus.REPAIRED
            WorkTaskStatus.REPAIRED -> false
            WorkTaskStatus.CLOSED -> false
        }
    }

    /** True if the worker can tap "Start work" on this task. */
    fun canStartWork(status: WorkTaskStatus): Boolean =
        isAllowedTransition(status, WorkTaskStatus.IN_PROGRESS)

    /** True if the worker can open "Complete repair" for this task. */
    fun canOpenCompleteRepair(status: WorkTaskStatus): Boolean =
        status == WorkTaskStatus.IN_PROGRESS || status == WorkTaskStatus.REJECTED_BY_OFFICER

    /**
     * Before photos must be taken before starting or while repairing an assigned task
     * (never after closing or while waiting for verification).
     */
    fun canAddBeforePhotos(status: WorkTaskStatus): Boolean =
        status == WorkTaskStatus.WORK_ASSIGNED || status == WorkTaskStatus.IN_PROGRESS

    /** After photos are taken during active repair or when reworking a rejected repair. */
    fun canAddAfterPhotos(status: WorkTaskStatus): Boolean =
        status == WorkTaskStatus.IN_PROGRESS || status == WorkTaskStatus.REJECTED_BY_OFFICER

    /**
     * Strict validation for enabling the "Submit Completion" button:
     * - Task must allow transitioning to `repaired`
     * - At least 1 before photo AND 1 after photo exist
     * - Description has at least 10 characters
     * - Worker checked "I confirm the repair is completed"
     */
    fun canSubmitCompletion(
        status: WorkTaskStatus,
        beforePhotoCount: Int,
        afterPhotoCount: Int,
        description: String,
        confirmed: Boolean,
    ): Boolean {
        if (!isAllowedTransition(status, WorkTaskStatus.REPAIRED)) return false
        if (beforePhotoCount < 1 || afterPhotoCount < 1) return false
        if (description.trim().length < MIN_REPAIR_DESCRIPTION_LENGTH) return false
        return confirmed
    }

    /**
     * Returns a user-facing reason if completion cannot yet be submitted, or null when valid.
     */
    fun validateRepairDescription(description: String): String? {
        val trimmed = description.trim()
        return when {
            trimmed.isEmpty() -> "Please describe the repair work completed."
            trimmed.length < MIN_REPAIR_DESCRIPTION_LENGTH ->
                "Description must be at least $MIN_REPAIR_DESCRIPTION_LENGTH characters."
            else -> null
        }
    }

    /**
     * Computes Haversine distance from the worker's GPS position to the task site.
     * Flags [DistanceCheckResult.isFarFromSite] when STRICTLY farther than 100 m.
     * This is a warning for the officer (never a silent block).
     */
    fun checkSiteDistance(
        workerLat: Double,
        workerLng: Double,
        siteLat: Double,
        siteLng: Double,
    ): DistanceCheckResult {
        val meters = GeoUtils.distanceMeters(workerLat, workerLng, siteLat, siteLng)
        return DistanceCheckResult(
            distanceMeters = meters,
            isFarFromSite = meters > SITE_DISTANCE_WARNING_METERS,
        )
    }

    /** True if the task's deadline has already passed and the task is still active. */
    fun isTaskOverdue(
        deadline: String?,
        status: WorkTaskStatus,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!status.isActive) return false
        val deadlineMillis = parseDeadlineMillis(deadline) ?: return false
        return deadlineMillis < nowMillis
    }

    /** True if the deadline falls on the same calendar day as [nowMillis]. */
    fun isDueToday(
        deadline: String?,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val deadlineMillis = parseDeadlineMillis(deadline) ?: return false
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val calTarget = Calendar.getInstance().apply { timeInMillis = deadlineMillis }
        return calNow.get(Calendar.YEAR) == calTarget.get(Calendar.YEAR) &&
            calNow.get(Calendar.DAY_OF_YEAR) == calTarget.get(Calendar.DAY_OF_YEAR)
    }

    /** Formats a deadline string into a crisp outdoor-readable label like "Today, 5:00 PM" or "Overdue · 2d ago". */
    fun formatDeadlineLabel(
        deadline: String?,
        status: WorkTaskStatus,
        nowMillis: Long = System.currentTimeMillis(),
    ): String {
        val millis = parseDeadlineMillis(deadline) ?: return deadline.orEmpty().ifBlank { "No deadline" }
        val diffMillis = millis - nowMillis
        val timeText = SimpleDateFormat("hh:mm a", Locale.US).format(Date(millis))
        val dayText = SimpleDateFormat("dd MMM", Locale.US).format(Date(millis))

        if (status.isActive && diffMillis < 0) {
            val overdueHours = (-diffMillis) / (1000L * 60 * 60)
            return if (overdueHours < 24) {
                "Overdue · ${overdueHours.coerceAtLeast(1)}h"
            } else {
                val days = overdueHours / 24
                "Overdue · ${days}d"
            }
        }
        return if (isDueToday(deadline, nowMillis)) {
            "Today, $timeText"
        } else {
            "$dayText, $timeText"
        }
    }

    /** Parses backend ISO date/datetime strings reliably without requiring API 26 java.time. */
    fun parseDeadlineMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace("Z", "")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd hh:mm a",
            "yyyy-MM-dd",
        )
        for (pattern in patterns) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val date = parser.parse(cleaned)
                if (date != null) {
                    if (pattern == "yyyy-MM-dd") {
                        // Treat date-only deadlines as end-of-day (6:00 PM local work shift end).
                        val cal = Calendar.getInstance().apply {
                            time = date
                            set(Calendar.HOUR_OF_DAY, 18)
                            set(Calendar.MINUTE, 0)
                        }
                        return cal.timeInMillis
                    }
                    return date.time
                }
            } catch (_: Exception) {
                // Try next format.
            }
        }
        return null
    }

    /**
     * Decides whether a failed background sync/upload should be retried by WorkManager.
     * Permanent client errors (400/403/404/409 conflict) stop retrying immediately.
     */
    fun shouldRetryUpload(
        attemptCount: Int,
        isPermanentError: Boolean,
        maxAttempts: Int = MAX_UPLOAD_RETRY_ATTEMPTS,
    ): Boolean {
        if (isPermanentError) return false
        return attemptCount < maxAttempts
    }

    /** Exponential backoff delay in milliseconds (15s, 30s, 60s, 120s, ..., capped at 15 min). */
    fun computeBackoffMillis(attemptCount: Int): Long {
        val safeAttempt = attemptCount.coerceAtLeast(1)
        val seconds = BASE_BACKOFF_SECONDS * 2.0.pow((safeAttempt - 1).toDouble()).toLong()
        return min(seconds, MAX_BACKOFF_SECONDS) * 1000L
    }

    /** Shows the road-work safety reminder banner for traffic-exposed civic categories. */
    fun isRoadWorkCategory(category: String?): Boolean {
        val c = category?.lowercase(Locale.US).orEmpty()
        return "pothole" in c || "road" in c || "drain" in c || "water" in c || "street" in c
    }

    /** Formats a current timestamp consistently across local evidence stamps and mock records. */
    fun nowIsoTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    /** Opens turn-by-turn Google Maps navigation with safe fallback to `geo:` or browser OpenStreetMap. */
    fun openGoogleMapsNavigation(context: Context, latitude: Double, longitude: Double) {
        val navIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("google.navigation:q=$latitude,$longitude"),
        ).apply { setPackage("com.google.android.apps.maps") }
        val geoIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude"),
        )
        val browserIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.openstreetmap.org/?mlat=$latitude&mlon=$longitude#map=17/$latitude/$longitude"),
        )
        try {
            context.startActivity(navIntent)
        } catch (_: Exception) {
            try {
                context.startActivity(geoIntent)
            } catch (_: Exception) {
                context.startActivity(browserIntent)
            }
        }
    }
}
