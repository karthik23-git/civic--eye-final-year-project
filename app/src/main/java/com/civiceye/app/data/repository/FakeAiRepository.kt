package com.civiceye.app.data.repository

import com.civiceye.app.data.models.AiDetection
import com.civiceye.app.data.models.AiDetectionCategory
import com.civiceye.app.data.models.AiHealthResponse
import com.civiceye.app.data.models.AiResult
import com.civiceye.app.data.models.AiResultStatus
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.BoundingBox
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.PredictionPreview
import com.civiceye.app.utils.NetworkUtils
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mock implementation for Module 3 used when `BuildConfig.USE_MOCK_API == true`.
 *
 * All responses explicitly set `demoMode = true` so the UI ALWAYS shows the "Demo mode" badge
 * and never tricks users into thinking mock data came from a real ML model.
 *
 * Includes realistic sample results covering:
 * - Every detection category (`pothole`, `road_damage`, `garbage`, `broken_streetlight`,
 *   `drainage_blockage`, `waterlogging`, `unknown`)
 * - Low-confidence result (`needsManualReview = true`)
 * - "Nothing detected" (`unknown`, empty boxes)
 * - Failed result (`status = "failed"`)
 * - Pending result that transitions to completed after polling (`CE-2026-3001` and newly created IDs)
 *
 * Adds a 1.1–1.8 s simulated delay so loading indicators and shimmer states are clearly visible.
 */
@Singleton
class FakeAiRepository @Inject constructor(
    private val networkUtils: NetworkUtils,
) : AiRepository {

    private var previewCounter = 0
    private val pendingPollCounts = mutableMapOf<String, Int>()

    /** Seeded complaint AI results exercising every UI state on Complaint Details. */
    private val seededResults = mapOf(
        // Module 2 complaints (CE-2026-1041..1046)
        "CE-2026-1046" to AiResult(
            complaintId = "CE-2026-1046",
            imageId = "img-1046-1",
            detectedCategory = AiDetectionCategory.POTHOLE.apiKey,
            confidence = 0.91f,
            detections = listOf(
                AiDetection("pothole", 0.91f, BoundingBox(0.18f, 0.36f, 0.56f, 0.42f)),
                AiDetection("road_damage", 0.64f, BoundingBox(0.08f, 0.58f, 0.34f, 0.24f)),
            ),
            needsManualReview = false,
            demoMode = true,
            modelVersion = DEMO_MODEL_VERSION,
            status = AiResultStatus.COMPLETED.apiValue,
            createdAt = "2026-12-23 09:16 AM",
        ),
        // Intentionally differs from citizen's choice (Garbage) to showcase mismatch banner!
        "CE-2026-1045" to AiResult(
            complaintId = "CE-2026-1045",
            imageId = "img-1045-1",
            detectedCategory = AiDetectionCategory.ROAD_DAMAGE.apiKey,
            confidence = 0.76f,
            detections = listOf(
                AiDetection("road_damage", 0.76f, BoundingBox(0.22f, 0.40f, 0.52f, 0.38f)),
            ),
            needsManualReview = true,
            demoMode = true,
            modelVersion = DEMO_MODEL_VERSION,
            status = AiResultStatus.COMPLETED.apiValue,
            createdAt = "2026-12-21 10:07 AM",
        ),
        // Low-confidence detection -> triggers "Needs manual review" badge & red/low confidence bar
        "CE-2026-1044" to AiResult(
            complaintId = "CE-2026-1044",
            imageId = "img-1044-1",
            detectedCategory = AiDetectionCategory.BROKEN_STREETLIGHT.apiKey,
            confidence = 0.42f,
            detections = listOf(
                AiDetection("broken_streetlight", 0.42f, BoundingBox(0.35f, 0.10f, 0.28f, 0.58f)),
            ),
            needsManualReview = true,
            demoMode = true,
            modelVersion = DEMO_MODEL_VERSION,
            status = AiResultStatus.COMPLETED.apiValue,
            createdAt = "2026-12-20 06:52 PM",
        ),
        // "Nothing detected" -> friendly fallback with officer review note
        "CE-2026-1043" to AiResult(
            complaintId = "CE-2026-1043",
            imageId = "img-1043-1",
            detectedCategory = AiDetectionCategory.UNKNOWN.apiKey,
            confidence = 0.18f,
            detections = emptyList(),
            needsManualReview = true,
            demoMode = true,
            modelVersion = DEMO_MODEL_VERSION,
            status = AiResultStatus.COMPLETED.apiValue,
            createdAt = "2026-12-16 08:22 AM",
        ),
        // Failed AI check -> shows "AI check failed, an officer will review it"
        "CE-2026-1042" to AiResult(
            complaintId = "CE-2026-1042",
            imageId = "img-1042-1",
            detectedCategory = AiDetectionCategory.UNKNOWN.apiKey,
            confidence = 0f,
            detections = emptyList(),
            needsManualReview = true,
            demoMode = true,
            modelVersion = DEMO_MODEL_VERSION,
            status = AiResultStatus.FAILED.apiValue,
            createdAt = "2026-12-10 07:48 AM",
        ),
        "CE-2026-1041" to AiResult(
            complaintId = "CE-2026-1041",
            imageId = "img-1041-1",
            detectedCategory = AiDetectionCategory.WATERLOGGING.apiKey,
            confidence = 0.84f,
            detections = listOf(
                AiDetection("waterlogging", 0.84f, BoundingBox(0.10f, 0.48f, 0.78f, 0.38f)),
            ),
            needsManualReview = false,
            demoMode = true,
            modelVersion = DEMO_MODEL_VERSION,
            status = AiResultStatus.COMPLETED.apiValue,
            createdAt = "2026-12-08 05:12 PM",
        ),
        // Module 8 tracked complaints showcasing every detection category
        "CE-2026-3002" to buildSeedCompleted("CE-2026-3002", AiDetectionCategory.ROAD_DAMAGE, 0.82f),
        "CE-2026-3003" to buildSeedCompleted("CE-2026-3003", AiDetectionCategory.GARBAGE, 0.78f),
        "CE-2026-3004" to buildSeedCompleted("CE-2026-3004", AiDetectionCategory.BROKEN_STREETLIGHT, 0.74f),
        "CE-2026-3005" to buildSeedCompleted("CE-2026-3005", AiDetectionCategory.DRAINAGE_BLOCKAGE, 0.86f),
        "CE-2026-3006" to buildSeedCompleted("CE-2026-3006", AiDetectionCategory.WATERLOGGING, 0.79f),
        "CE-2026-3007" to buildSeedCompleted("CE-2026-3007", AiDetectionCategory.POTHOLE, 0.93f),
        "CE-2026-3008" to buildSeedCompleted("CE-2026-3008", AiDetectionCategory.GARBAGE, 0.62f),
        "CE-2026-3010" to AiResult(
            complaintId = "CE-2026-3010",
            imageId = "img-3010",
            detectedCategory = AiDetectionCategory.UNKNOWN.apiKey,
            confidence = 0.21f,
            detections = emptyList(),
            needsManualReview = true,
            demoMode = true,
            modelVersion = DEMO_MODEL_VERSION,
            status = AiResultStatus.COMPLETED.apiValue,
            createdAt = "2026-12-20 11:00 AM",
        ),
    )

    override suspend fun predictPreview(photo: LocalPhotoItem): ApiResult<PredictionPreview> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "AI preview needs internet")
        }

        // Simulate realistic server upload + inference latency (1.2 to 1.8 s).
        val simulatedDelay = 1200L + ((previewCounter * 190L) % 600L)
        delay(simulatedDelay)

        val hint = "${photo.uriString} ${photo.filePath.orEmpty()}".lowercase(Locale.US)
        if ("fail" in hint || "error" in hint) {
            return ApiResult.Error(ApiErrorType.SERVER, "AI check unavailable")
        }

        val index = previewCounter++
        val preview = when {
            "unknown" in hint || "room" in hint || "selfie" in hint || "face" in hint ->
                nothingDetectedPreview()
            "garbage" in hint || "trash" in hint || "waste" in hint ->
                samplePreview(AiDetectionCategory.GARBAGE, 0.88f, BoundingBox(0.14f, 0.30f, 0.68f, 0.50f))
            "light" in hint || "lamp" in hint ->
                samplePreview(AiDetectionCategory.BROKEN_STREETLIGHT, 0.72f, BoundingBox(0.36f, 0.08f, 0.26f, 0.62f))
            "drain" in hint ->
                samplePreview(AiDetectionCategory.DRAINAGE_BLOCKAGE, 0.81f, BoundingBox(0.18f, 0.42f, 0.64f, 0.40f))
            "water" in hint || "flood" in hint ->
                samplePreview(AiDetectionCategory.WATERLOGGING, 0.77f, BoundingBox(0.08f, 0.46f, 0.84f, 0.42f))
            "road" in hint || "crack" in hint ->
                samplePreview(AiDetectionCategory.ROAD_DAMAGE, 0.83f, BoundingBox(0.16f, 0.38f, 0.66f, 0.40f))
            else -> sampleRotation(index)
        }
        return ApiResult.Success(preview)
    }

    override suspend fun getAiResult(complaintId: String): ApiResult<AiResult> {
        if (!networkUtils.isConnected()) {
            return ApiResult.Error(ApiErrorType.NETWORK, "AI preview needs internet")
        }
        delay(1050L)

        val key = complaintId.trim().uppercase(Locale.US)
        seededResults[key]?.let { return ApiResult.Success(it) }

        // Pending -> Completed simulation (first 2 calls stay pending so shimmer + 10s poll can be tested).
        val count = (pendingPollCounts[key] ?: 0) + 1
        pendingPollCounts[key] = count

        return if (count <= 2) {
            ApiResult.Success(
                AiResult(
                    complaintId = key,
                    imageId = "img-$key",
                    detectedCategory = AiDetectionCategory.UNKNOWN.apiKey,
                    confidence = 0f,
                    detections = emptyList(),
                    needsManualReview = false,
                    demoMode = true,
                    modelVersion = DEMO_MODEL_VERSION,
                    status = AiResultStatus.PENDING.apiValue,
                    createdAt = currentTimestamp(),
                ),
            )
        } else {
            ApiResult.Success(
                buildSeedCompleted(
                    complaintId = key,
                    category = AiDetectionCategory.POTHOLE,
                    confidence = 0.88f,
                ),
            )
        }
    }

    override suspend fun getHealth(): ApiResult<AiHealthResponse> {
        delay(250L)
        return ApiResult.Success(
            AiHealthResponse(
                status = "ok",
                modelLoaded = false,
                demoMode = true,
                modelVersion = DEMO_MODEL_VERSION,
            ),
        )
    }

    private fun sampleRotation(index: Int): PredictionPreview = when (index % 8) {
        0 -> samplePreview(
            AiDetectionCategory.POTHOLE,
            0.89f,
            BoundingBox(0.18f, 0.35f, 0.56f, 0.40f),
            secondBox = AiDetection("road_damage", 0.58f, BoundingBox(0.08f, 0.62f, 0.32f, 0.22f)),
        )
        1 -> samplePreview(AiDetectionCategory.GARBAGE, 0.84f, BoundingBox(0.15f, 0.28f, 0.68f, 0.52f))
        2 -> samplePreview(AiDetectionCategory.ROAD_DAMAGE, 0.63f, BoundingBox(0.20f, 0.40f, 0.58f, 0.34f))
        3 -> samplePreview(AiDetectionCategory.BROKEN_STREETLIGHT, 0.76f, BoundingBox(0.38f, 0.08f, 0.24f, 0.60f))
        4 -> samplePreview(AiDetectionCategory.DRAINAGE_BLOCKAGE, 0.81f, BoundingBox(0.16f, 0.44f, 0.66f, 0.38f))
        5 -> samplePreview(AiDetectionCategory.WATERLOGGING, 0.73f, BoundingBox(0.08f, 0.48f, 0.82f, 0.38f))
        6 -> PredictionPreview(
            // Low-confidence sample requiring manual review
            detectedCategory = AiDetectionCategory.POTHOLE.apiKey,
            confidence = 0.41f,
            detections = listOf(
                AiDetection("pothole", 0.41f, BoundingBox(0.26f, 0.42f, 0.42f, 0.32f)),
            ),
            demoMode = true,
            needsManualReview = true,
            modelVersion = DEMO_MODEL_VERSION,
        )
        else -> nothingDetectedPreview()
    }

    private fun samplePreview(
        category: AiDetectionCategory,
        confidence: Float,
        box: BoundingBox,
        secondBox: AiDetection? = null,
    ): PredictionPreview = PredictionPreview(
        detectedCategory = category.apiKey,
        confidence = confidence,
        detections = buildList {
            add(AiDetection(category.apiKey, confidence, box))
            if (secondBox != null) add(secondBox)
        },
        demoMode = true,
        needsManualReview = confidence < 0.50f,
        modelVersion = DEMO_MODEL_VERSION,
    )

    private fun nothingDetectedPreview(): PredictionPreview = PredictionPreview(
        detectedCategory = AiDetectionCategory.UNKNOWN.apiKey,
        confidence = 0.16f,
        detections = emptyList(),
        demoMode = true,
        needsManualReview = true,
        modelVersion = DEMO_MODEL_VERSION,
    )

    private fun buildSeedCompleted(
        complaintId: String,
        category: AiDetectionCategory,
        confidence: Float,
    ): AiResult = AiResult(
        complaintId = complaintId,
        imageId = "img-$complaintId",
        detectedCategory = category.apiKey,
        confidence = confidence,
        detections = listOf(
            AiDetection(
                label = category.apiKey,
                confidence = confidence,
                boundingBox = BoundingBox(0.18f, 0.34f, 0.58f, 0.42f),
            ),
        ),
        needsManualReview = confidence < 0.50f,
        demoMode = true,
        modelVersion = DEMO_MODEL_VERSION,
        status = AiResultStatus.COMPLETED.apiValue,
        createdAt = currentTimestamp(),
    )

    private fun currentTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US).format(Date())

    companion object {
        const val DEMO_MODEL_VERSION = "civic-yolo-demo-v0.1"
    }
}
