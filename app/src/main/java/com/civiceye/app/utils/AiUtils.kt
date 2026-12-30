package com.civiceye.app.utils

import android.util.Base64
import com.civiceye.app.data.models.AiDetectionCategory
import com.civiceye.app.data.models.BoundingBox
import com.civiceye.app.data.models.PredictionPreview
import kotlin.math.roundToInt

/** Confidence tier driving both the color coding and readable text label. */
enum class ConfidenceLevel(val label: String) {
    HIGH("High"),     // >= 70% (Green)
    MEDIUM("Medium"), // 50% to < 70% (Orange)
    LOW("Low"),       // < 50% (Red / Grey)
}

/** Pixel-space rectangle produced by scaling a fractional [BoundingBox]. */
data class ScaledBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

/**
 * Pure Kotlin helper functions for Module 3 (100% JVM unit-testable).
 * Keeps confidence rules, category mapping, mismatch checks, and bounding-box math
 * cleanly separated from Compose UI code so they are easy to explain and test.
 */
object AiUtils {
    /** Preview request timeout (15 s) so a slow server never stalls reporting. */
    const val PREVIEW_TIMEOUT_MS = 15_000L

    /** Poll GET /complaints/{id}/ai-result every 10 s while pending, up to 2 min. */
    const val PENDING_POLL_INTERVAL_MS = 10_000L
    const val PENDING_POLL_MAX_DURATION_MS = 120_000L

    /** Thresholds required by spec: >= 70% green, 50..70% orange, < 50% red/grey. */
    const val HIGH_CONFIDENCE_THRESHOLD = 0.70f
    const val MEDIUM_CONFIDENCE_THRESHOLD = 0.50f

    /** Maps a raw confidence value (0.0..1.0) to its [ConfidenceLevel]. */
    fun confidenceLevel(confidence: Float): ConfidenceLevel {
        val clamped = confidence.coerceIn(0f, 1f)
        return when {
            clamped >= HIGH_CONFIDENCE_THRESHOLD -> ConfidenceLevel.HIGH
            clamped >= MEDIUM_CONFIDENCE_THRESHOLD -> ConfidenceLevel.MEDIUM
            else -> ConfidenceLevel.LOW
        }
    }

    /** Formats a fractional confidence (0.0..1.0) as an integer percentage string like "87%". */
    fun formatConfidencePercent(confidence: Float): String {
        val pct = (confidence.coerceIn(0f, 1f) * 100f).roundToInt()
        return "$pct%"
    }

    /** Converts a backend detection category key into a user-friendly display label. */
    fun categoryLabel(apiKey: String?): String =
        AiDetectionCategory.fromApiKey(apiKey).label

    /**
     * Returns the corresponding Module 2 category ID for a detection key,
     * or null when the result is `unknown` so we never auto-suggest "Other" for blank photos.
     */
    fun categoryIdForDetection(apiKey: String?): String? {
        val cat = AiDetectionCategory.fromApiKey(apiKey)
        return if (cat == AiDetectionCategory.UNKNOWN) null else cat.categoryId
    }

    /** True when the AI did not recognize any civic issue in the photo. */
    fun isNothingDetected(apiKey: String?, detectionsCount: Int): Boolean {
        val cat = AiDetectionCategory.fromApiKey(apiKey)
        return cat == AiDetectionCategory.UNKNOWN || (detectionsCount == 0 && cat == AiDetectionCategory.UNKNOWN)
    }

    /**
     * True when the AI detected a real civic category that disagrees with the category
     * the citizen selected in Step 1 of the report wizard.
     * Returns false if AI returned `unknown` or the citizen hasn't selected a category yet.
     */
    fun doesAiDifferFromCitizen(
        detectedCategoryKey: String?,
        citizenCategoryId: String?,
    ): Boolean {
        if (citizenCategoryId.isNullOrBlank()) return false
        val aiCategoryId = categoryIdForDetection(detectedCategoryKey) ?: return false
        return !aiCategoryId.equals(citizenCategoryId.trim(), ignoreCase = true)
    }

    /**
     * Scales a fractional [BoundingBox] (0.0..1.0) into pixel coordinates inside a
     * container of size [containerWidth] x [containerHeight].
     *
     * Clamps out-of-bounds values so malformed backend coordinates never draw off-screen.
     */
    fun scaleBoundingBox(
        box: BoundingBox,
        containerWidth: Float,
        containerHeight: Float,
    ): ScaledBox {
        if (containerWidth <= 0f || containerHeight <= 0f) {
            return ScaledBox(0f, 0f, 0f, 0f)
        }
        val clampedLeft = box.x.coerceIn(0f, 1f)
        val clampedTop = box.y.coerceIn(0f, 1f)
        val clampedRight = (clampedLeft + box.width.coerceAtLeast(0f)).coerceIn(clampedLeft, 1f)
        val clampedBottom = (clampedTop + box.height.coerceAtLeast(0f)).coerceIn(clampedTop, 1f)
        return ScaledBox(
            left = clampedLeft * containerWidth,
            top = clampedTop * containerHeight,
            right = clampedRight * containerWidth,
            bottom = clampedBottom * containerHeight,
        )
    }

    /**
     * Picks the best suggestion when multiple photos are attached:
     * prefers the highest-confidence non-`unknown` result, falling back to the
     * highest-confidence result overall if every photo came back as `unknown`.
     */
    fun pickBestPreview(
        previews: Map<String, PredictionPreview>,
    ): Pair<String, PredictionPreview>? {
        if (previews.isEmpty()) return null
        val usable = previews.entries.filter {
            AiDetectionCategory.fromApiKey(it.value.detectedCategory) != AiDetectionCategory.UNKNOWN
        }
        val winner = (if (usable.isNotEmpty()) usable else previews.entries)
            .maxByOrNull { it.value.confidence }
        return winner?.let { it.key to it.value }
    }

    /** Safely decodes an optional base64 annotated image (with or without data-URI header). */
    fun decodeBase64Image(raw: String?): ByteArray? {
        if (raw.isNullOrBlank()) return null
        return try {
            val payload = raw.substringAfter("base64,", missingDelimiterValue = raw).trim()
            Base64.decode(payload, Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
