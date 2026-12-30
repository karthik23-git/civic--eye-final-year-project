package com.civiceye.app.utils

import com.civiceye.app.data.models.Complaint
import com.civiceye.app.data.models.ComplaintStatus

/**
 * Pure Kotlin validation rules for Module 2 complaint forms and lifecycle rules.
 * Kept free of Android framework dependencies so it can be unit-tested cleanly on the JVM.
 */
object ComplaintValidators {

    const val MIN_DESCRIPTION_LENGTH = 10
    const val MAX_DESCRIPTION_LENGTH = 1000
    const val MIN_PHOTOS = 1
    const val MAX_PHOTOS = 5
    const val MAX_PHOTO_BYTES = 5L * 1024L * 1024L // 5 MB after compression
    const val MIN_WITHDRAW_REASON_LENGTH = 5

    val ALLOWED_MIME_TYPES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp",
    )

    val ALLOWED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    fun validateCategory(categoryId: String?): String? {
        return if (categoryId.isNullOrBlank()) "Please select an issue category." else null
    }

    fun validateDescription(description: String): String? {
        val trimmed = description.trim()
        return when {
            trimmed.isEmpty() -> "Description is required."
            trimmed.length < MIN_DESCRIPTION_LENGTH ->
                "Please describe the issue in at least $MIN_DESCRIPTION_LENGTH characters."
            trimmed.length > MAX_DESCRIPTION_LENGTH ->
                "Description must be under $MAX_DESCRIPTION_LENGTH characters."
            else -> null
        }
    }

    fun validatePhotoCount(count: Int): String? {
        return when {
            count < MIN_PHOTOS -> "Please attach at least $MIN_PHOTOS photo."
            count > MAX_PHOTOS -> "You can attach up to $MAX_PHOTOS photos only."
            else -> null
        }
    }

    fun isAllowedImageFormat(mimeType: String?, fileName: String?): Boolean {
        val normalizedMime = mimeType?.trim()?.lowercase()
        if (!normalizedMime.isNullOrBlank()) {
            return normalizedMime in ALLOWED_MIME_TYPES
        }
        val extension = fileName?.substringAfterLast('.', missingDelimiterValue = "")
            ?.trim()
            ?.lowercase()
        return extension in ALLOWED_EXTENSIONS
    }

    fun validateCompressedSize(sizeBytes: Long): String? {
        return when {
            sizeBytes <= 0L -> "Selected photo could not be read. Please choose another image."
            sizeBytes > MAX_PHOTO_BYTES -> "Image exceeds the 5 MB limit even after compression."
            else -> null
        }
    }

    fun validateLocation(latitude: Double?, longitude: Double?, district: String): String? {
        return when {
            latitude == null || longitude == null ->
                "Please select a location using GPS or by placing the pin on the map."
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0 ->
                "Selected coordinates are invalid."
            district.trim().isEmpty() ->
                "Please enter or confirm the district name."
            else -> null
        }
    }

    fun validateWithdrawReason(reason: String): String? {
        val trimmed = reason.trim()
        return when {
            trimmed.isEmpty() -> "Please enter a reason for withdrawing this complaint."
            trimmed.length < MIN_WITHDRAW_REASON_LENGTH ->
                "Reason must be at least $MIN_WITHDRAW_REASON_LENGTH characters."
            else -> null
        }
    }

    /** Citizens can edit a complaint only while its status is [ComplaintStatus.SUBMITTED]. */
    fun canEditComplaint(complaint: Complaint): Boolean {
        return complaint.complaintStatus.canEdit
    }

    /** Citizens can withdraw a complaint only while its status is [ComplaintStatus.SUBMITTED]. */
    fun canWithdrawComplaint(complaint: Complaint): Boolean {
        return complaint.complaintStatus.canWithdraw
    }
}
