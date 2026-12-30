package com.civiceye.app.data.repository

import com.civiceye.app.data.models.AiHealthResponse
import com.civiceye.app.data.models.AiResult
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.PredictionPreview

/**
 * Abstraction for Module 3 (AI-Based Image Detection).
 * Hilt swaps between [FakeAiRepository] and [RemoteAiRepository] using `BuildConfig.USE_MOCK_API`.
 *
 * TODO(Module 5 - Priority Prediction): Feed detected category & confidence into priority scoring.
 * TODO(Module 6 - Duplicate Detection): Combine visual embeddings with GPS proximity.
 * TODO(Module 7 - Repair Verification): Compare before/after repair images using backend AI.
 */
interface AiRepository {
    /** Calls POST /api/ai/predict-preview with one compressed photo before submission. */
    suspend fun predictPreview(photo: LocalPhotoItem): ApiResult<PredictionPreview>

    /** Calls GET /api/complaints/{id}/ai-result for a complaint (pending / completed / failed). */
    suspend fun getAiResult(complaintId: String): ApiResult<AiResult>

    /** Calls GET /api/ai/health to check model availability, version, and demo mode flag. */
    suspend fun getHealth(): ApiResult<AiHealthResponse>
}
