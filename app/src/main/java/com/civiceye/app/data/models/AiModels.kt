package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Exact AI detection category keys returned by the FastAPI backend (Module 3).
 * Maps cleanly to Module 2's local complaint category IDs and Material icon keys.
 */
enum class AiDetectionCategory(
    val apiKey: String,
    val label: String,
    val categoryId: String,
    val iconKey: String,
) {
    POTHOLE("pothole", "Pothole", "cat_pothole", "pothole"),
    ROAD_DAMAGE("road_damage", "Road Damage", "cat_road_damage", "road_damage"),
    GARBAGE("garbage", "Garbage", "cat_garbage", "garbage"),
    BROKEN_STREETLIGHT("broken_streetlight", "Broken Streetlight", "cat_streetlight", "streetlight"),
    DRAINAGE_BLOCKAGE("drainage_blockage", "Drainage Blockage", "cat_drainage", "drainage"),
    WATERLOGGING("waterlogging", "Waterlogging", "cat_waterlogging", "waterlogging"),
    UNKNOWN("unknown", "Nothing Detected", "cat_other", "other");

    companion object {
        fun fromApiKey(raw: String?): AiDetectionCategory {
            val cleaned = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.apiKey == cleaned } ?: UNKNOWN
        }
    }
}

/** Processing lifecycle status for GET /api/complaints/{id}/ai-result. */
enum class AiResultStatus(val apiValue: String) {
    PENDING("pending"),
    COMPLETED("completed"),
    FAILED("failed");

    companion object {
        fun fromApiValue(raw: String?): AiResultStatus {
            return entries.firstOrNull { it.apiValue.equals(raw?.trim(), ignoreCase = true) }
                ?: PENDING
        }
    }
}

/**
 * Bounding box coordinates expressed as fractions (0.0 to 1.0) of the image's width & height.
 * Fractional coordinates let the app draw accurate boxes on any screen size or aspect ratio.
 */
@JsonClass(generateAdapter = true)
data class BoundingBox(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

/** A single detected civic issue region returned by the AI model. */
@JsonClass(generateAdapter = true)
data class AiDetection(
    val label: String,
    val confidence: Float,
    @Json(name = "bounding_box") val boundingBox: BoundingBox,
)

/**
 * Full AI detection record stored for a submitted complaint.
 * Returned by GET /api/complaints/{id}/ai-result.
 */
@JsonClass(generateAdapter = true)
data class AiResult(
    @Json(name = "complaint_id") val complaintId: String,
    @Json(name = "image_id") val imageId: String = "",
    @Json(name = "detected_category") val detectedCategory: String = AiDetectionCategory.UNKNOWN.apiKey,
    val confidence: Float = 0f,
    val detections: List<AiDetection> = emptyList(),
    @Json(name = "annotated_image_url") val annotatedImageUrl: String? = null,
    @Json(name = "needs_manual_review") val needsManualReview: Boolean = false,
    @Json(name = "demo_mode") val demoMode: Boolean = false,
    @Json(name = "model_version") val modelVersion: String = "unknown",
    val status: String = AiResultStatus.PENDING.apiValue,
    @Json(name = "created_at") val createdAt: String = "",
) {
    val aiStatus: AiResultStatus
        get() = AiResultStatus.fromApiValue(status)

    val detectionCategory: AiDetectionCategory
        get() = AiDetectionCategory.fromApiKey(detectedCategory)
}

/**
 * Lightweight preview returned by POST /api/ai/predict-preview BEFORE creating a complaint.
 * Supports either a hosted URL or an inline base64 annotated image.
 */
@JsonClass(generateAdapter = true)
data class PredictionPreview(
    @Json(name = "detected_category") val detectedCategory: String,
    val confidence: Float,
    val detections: List<AiDetection> = emptyList(),
    @Json(name = "annotated_image_url") val annotatedImageUrl: String? = null,
    @Json(name = "annotated_image_base64") val annotatedImageBase64: String? = null,
    @Json(name = "demo_mode") val demoMode: Boolean = false,
    @Json(name = "needs_manual_review") val needsManualReview: Boolean = false,
    @Json(name = "model_version") val modelVersion: String = "civic-ai-preview",
) {
    val detectionCategory: AiDetectionCategory
        get() = AiDetectionCategory.fromApiKey(detectedCategory)
}

/** Response from GET /api/ai/health reporting whether the real model is loaded or demo mode is active. */
@JsonClass(generateAdapter = true)
data class AiHealthResponse(
    val status: String = "ok",
    @Json(name = "model_loaded") val modelLoaded: Boolean = false,
    @Json(name = "demo_mode") val demoMode: Boolean = true,
    @Json(name = "model_version") val modelVersion: String = "unknown",
)

/** Per-photo preview UI state tracked inside [com.civiceye.app.viewmodel.ReportComplaintViewModel]. */
sealed class PhotoPreviewState {
    data object Loading : PhotoPreviewState()
    data class Success(val preview: PredictionPreview) : PhotoPreviewState()
    data class Error(
        val message: String,
        val isOffline: Boolean = false,
    ) : PhotoPreviewState()
}

/** Tracks whether the citizen accepted or declined the AI's suggested category. */
enum class AiSuggestionDecision {
    NONE,
    ACCEPTED,
    KEPT_OWN,
}
