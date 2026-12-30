package com.civiceye.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import com.civiceye.app.data.models.AiDetectionCategory
import com.civiceye.app.data.models.AiResultStatus
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.BoundingBox
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.PredictionPreview
import com.civiceye.app.data.repository.FakeAiRepository
import com.civiceye.app.utils.AiUtils
import com.civiceye.app.utils.ConfidenceLevel
import com.civiceye.app.utils.NetworkUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

/**
 * Unit and integration tests for Module 3 (AI-Based Image Detection):
 * - Category-to-label and category-ID mapping
 * - Confidence tier rules and percentage formatting
 * - Fractional bounding-box scaling and clamping
 * - Citizen vs. AI category mismatch detection
 * - Best-preview selection across multiple photos
 * - FakeAiRepository demo mode, offline behavior, filename hints, seeded states, and polling
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module3AiTests {

    private lateinit var context: Context
    private lateinit var networkUtils: NetworkUtils
    private lateinit var aiRepository: FakeAiRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        networkUtils = NetworkUtils(context)
        setOnline(true)
        aiRepository = FakeAiRepository(networkUtils)
    }

    private fun setOnline(online: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        val activeNetwork = cm.activeNetwork
        if (activeNetwork != null) {
            if (online) {
                val caps = ShadowNetworkCapabilities.newInstance()
                Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                shadowCm.setNetworkCapabilities(activeNetwork, caps)
            } else {
                shadowCm.setNetworkCapabilities(activeNetwork, ShadowNetworkCapabilities.newInstance())
            }
        }
    }

    private fun fakePhoto(id: String, name: String): LocalPhotoItem = LocalPhotoItem(
        id = id,
        uriString = "content://civiceye/photos/$name",
        filePath = "/cache/$name",
    )

    // -------------------------------------------------------------------------
    // Category-to-label & ID mapping
    // -------------------------------------------------------------------------

    @Test
    fun categoryLabel_mapsAllExactBackendKeysAndFallbacks() {
        assertEquals("Pothole", AiUtils.categoryLabel("pothole"))
        assertEquals("Road Damage", AiUtils.categoryLabel("road_damage"))
        assertEquals("Garbage", AiUtils.categoryLabel("garbage"))
        assertEquals("Broken Streetlight", AiUtils.categoryLabel("broken_streetlight"))
        assertEquals("Drainage Blockage", AiUtils.categoryLabel("drainage_blockage"))
        assertEquals("Waterlogging", AiUtils.categoryLabel("waterlogging"))
        assertEquals("Nothing Detected", AiUtils.categoryLabel("unknown"))

        // Case-insensitive + trimming + invalid/null fallback
        assertEquals("Pothole", AiUtils.categoryLabel("  POTHOLE "))
        assertEquals("Nothing Detected", AiUtils.categoryLabel("unrecognized_label"))
        assertEquals("Nothing Detected", AiUtils.categoryLabel(null))
        assertEquals("Nothing Detected", AiUtils.categoryLabel(""))
    }

    @Test
    fun categoryIdForDetection_returnsNullForUnknownAndValidIdsForKnown() {
        assertEquals("cat_pothole", AiUtils.categoryIdForDetection("pothole"))
        assertEquals("cat_road_damage", AiUtils.categoryIdForDetection("road_damage"))
        assertEquals("cat_garbage", AiUtils.categoryIdForDetection("garbage"))
        assertEquals("cat_streetlight", AiUtils.categoryIdForDetection("broken_streetlight"))
        assertEquals("cat_drainage", AiUtils.categoryIdForDetection("drainage_blockage"))
        assertEquals("cat_waterlogging", AiUtils.categoryIdForDetection("waterlogging"))
        assertNull(AiUtils.categoryIdForDetection("unknown"))
        assertNull(AiUtils.categoryIdForDetection("something_else"))
        assertNull(AiUtils.categoryIdForDetection(null))
    }

    // -------------------------------------------------------------------------
    // Confidence level rules
    // -------------------------------------------------------------------------

    @Test
    fun confidenceLevel_enforcesExactThresholdsAndClamping() {
        assertEquals(ConfidenceLevel.LOW, AiUtils.confidenceLevel(-0.5f))
        assertEquals(ConfidenceLevel.LOW, AiUtils.confidenceLevel(0.0f))
        assertEquals(ConfidenceLevel.LOW, AiUtils.confidenceLevel(0.499f))
        assertEquals(ConfidenceLevel.MEDIUM, AiUtils.confidenceLevel(0.50f))
        assertEquals(ConfidenceLevel.MEDIUM, AiUtils.confidenceLevel(0.699f))
        assertEquals(ConfidenceLevel.HIGH, AiUtils.confidenceLevel(0.70f))
        assertEquals(ConfidenceLevel.HIGH, AiUtils.confidenceLevel(1.0f))
        assertEquals(ConfidenceLevel.HIGH, AiUtils.confidenceLevel(1.8f))
    }

    @Test
    fun formatConfidencePercent_roundsAndClampsProperly() {
        assertEquals("0%", AiUtils.formatConfidencePercent(-0.2f))
        assertEquals("42%", AiUtils.formatConfidencePercent(0.42f))
        assertEquals("70%", AiUtils.formatConfidencePercent(0.70f))
        assertEquals("91%", AiUtils.formatConfidencePercent(0.91f))
        assertEquals("100%", AiUtils.formatConfidencePercent(1.25f))
    }

    // -------------------------------------------------------------------------
    // Bounding box coordinate scaling
    // -------------------------------------------------------------------------

    @Test
    fun scaleBoundingBox_scalesFractionsToContainerSize() {
        val box = BoundingBox(x = 0.2f, y = 0.25f, width = 0.5f, height = 0.4f)
        val scaled = AiUtils.scaleBoundingBox(box, containerWidth = 1000f, containerHeight = 800f)

        assertEquals(200f, scaled.left, 0.01f)
        assertEquals(200f, scaled.top, 0.01f)
        assertEquals(700f, scaled.right, 0.01f)
        assertEquals(520f, scaled.bottom, 0.01f)
        assertEquals(500f, scaled.width, 0.01f)
        assertEquals(320f, scaled.height, 0.01f)
    }

    @Test
    fun scaleBoundingBox_clampsOutOfBoundsAndHandlesInvalidDimensions() {
        val oversized = BoundingBox(x = -0.1f, y = 0.8f, width = 1.5f, height = 0.6f)
        val clamped = AiUtils.scaleBoundingBox(oversized, containerWidth = 500f, containerHeight = 400f)

        assertEquals(0f, clamped.left, 0.01f)
        assertEquals(320f, clamped.top, 0.01f)
        assertEquals(500f, clamped.right, 0.01f)
        assertEquals(400f, clamped.bottom, 0.01f)

        val negativeSize = BoundingBox(x = 0.3f, y = 0.3f, width = -0.2f, height = -0.1f)
        val safe = AiUtils.scaleBoundingBox(negativeSize, containerWidth = 400f, containerHeight = 400f)
        assertEquals(0f, safe.width, 0.01f)
        assertEquals(0f, safe.height, 0.01f)

        val zeroContainer = AiUtils.scaleBoundingBox(
            BoundingBox(0.1f, 0.1f, 0.5f, 0.5f),
            containerWidth = 0f,
            containerHeight = 400f,
        )
        assertEquals(0f, zeroContainer.width, 0.01f)
        assertEquals(0f, zeroContainer.height, 0.01f)
    }

    // -------------------------------------------------------------------------
    // Mismatch detection & best preview selection
    // -------------------------------------------------------------------------

    @Test
    fun doesAiDifferFromCitizen_handlesMatchMismatchUnknownAndBlank() {
        // Same category (case-insensitive) -> false
        assertFalse(AiUtils.doesAiDifferFromCitizen("pothole", "cat_pothole"))
        assertFalse(AiUtils.doesAiDifferFromCitizen("ROAD_DAMAGE", "CAT_ROAD_DAMAGE"))

        // Different category -> true
        assertTrue(AiUtils.doesAiDifferFromCitizen("road_damage", "cat_garbage"))
        assertTrue(AiUtils.doesAiDifferFromCitizen("pothole", "cat_streetlight"))

        // AI returned unknown -> never flag a mismatch
        assertFalse(AiUtils.doesAiDifferFromCitizen("unknown", "cat_pothole"))
        assertFalse(AiUtils.doesAiDifferFromCitizen("invalid_key", "cat_garbage"))

        // Citizen hasn't selected a category -> false
        assertFalse(AiUtils.doesAiDifferFromCitizen("pothole", null))
        assertFalse(AiUtils.doesAiDifferFromCitizen("pothole", "  "))
    }

    @Test
    fun isNothingDetected_detectsUnknownCorrectly() {
        assertTrue(AiUtils.isNothingDetected("unknown", 0))
        assertTrue(AiUtils.isNothingDetected("unknown", 1))
        assertFalse(AiUtils.isNothingDetected("pothole", 1))
    }

    @Test
    fun pickBestPreview_prefersHighestNonUnknownOrFallsBack() {
        assertNull(AiUtils.pickBestPreview(emptyMap()))

        val mixed = mapOf(
            "p1" to PredictionPreview("unknown", 0.95f, demoMode = true),
            "p2" to PredictionPreview("pothole", 0.62f, demoMode = true),
            "p3" to PredictionPreview("garbage", 0.84f, demoMode = true),
        )
        val bestMixed = AiUtils.pickBestPreview(mixed)
        assertNotNull(bestMixed)
        assertEquals("p3", bestMixed?.first)
        assertEquals("garbage", bestMixed?.second?.detectedCategory)

        val onlyUnknown = mapOf(
            "u1" to PredictionPreview("unknown", 0.15f, demoMode = true),
            "u2" to PredictionPreview("unknown", 0.30f, demoMode = true),
        )
        val bestUnknown = AiUtils.pickBestPreview(onlyUnknown)
        assertEquals("u2", bestUnknown?.first)
    }

    // -------------------------------------------------------------------------
    // FakeAiRepository behavior
    // -------------------------------------------------------------------------

    @Test
    fun fakeAiRepository_previewHintsAndRotationCoverAllCategoriesInDemoMode() = runTest {
        val hints = listOf(
            "garbage_pile.jpg" to AiDetectionCategory.GARBAGE,
            "broken_light.jpg" to AiDetectionCategory.BROKEN_STREETLIGHT,
            "drain_issue.jpg" to AiDetectionCategory.DRAINAGE_BLOCKAGE,
            "water_flood.jpg" to AiDetectionCategory.WATERLOGGING,
            "road_crack.jpg" to AiDetectionCategory.ROAD_DAMAGE,
            "selfie_face.jpg" to AiDetectionCategory.UNKNOWN,
        )
        for ((filename, expected) in hints) {
            val res = aiRepository.predictPreview(fakePhoto(filename, filename))
            assertTrue("Expected Success for $filename", res is ApiResult.Success)
            val preview = (res as ApiResult.Success).data
            assertEquals(expected, preview.detectionCategory)
            assertTrue("Mock preview must always set demoMode = true", preview.demoMode)
        }

        // Failure hint returns SERVER error
        val failRes = aiRepository.predictPreview(fakePhoto("fail", "fail_upload.jpg"))
        assertTrue(failRes is ApiResult.Error)
        assertEquals("AI check unavailable", (failRes as ApiResult.Error).message)

        // Default rotation cycles through all 7 categories + low-confidence sample
        val seenCategories = mutableSetOf<AiDetectionCategory>()
        var sawLowConfidenceReview = false
        for (i in 0 until 8) {
            val res = aiRepository.predictPreview(fakePhoto("rot-$i", "issue_$i.jpg"))
            val preview = (res as ApiResult.Success).data
            assertTrue(preview.demoMode)
            seenCategories.add(preview.detectionCategory)
            if (preview.confidence < 0.50f && preview.needsManualReview) {
                sawLowConfidenceReview = true
            }
        }
        assertEquals(AiDetectionCategory.entries.toSet(), seenCategories)
        assertTrue("Expected low-confidence needsManualReview sample in rotation", sawLowConfidenceReview)
    }

    @Test
    fun fakeAiRepository_offlineReturnsNetworkErrorWithClearMessage() = runTest {
        setOnline(false)

        val previewRes = aiRepository.predictPreview(fakePhoto("off-1", "road.jpg"))
        assertTrue(previewRes is ApiResult.Error)
        assertEquals(ApiErrorType.NETWORK, (previewRes as ApiResult.Error).type)
        assertEquals("AI preview needs internet", previewRes.message)

        val resultRes = aiRepository.getAiResult("CE-2026-1046")
        assertTrue(resultRes is ApiResult.Error)
        assertEquals(ApiErrorType.NETWORK, (resultRes as ApiResult.Error).type)
        assertEquals("AI preview needs internet", resultRes.message)
    }

    @Test
    fun fakeAiRepository_seededStatesAndPendingToCompletedPolling() = runTest {
        val completed = (aiRepository.getAiResult("CE-2026-1046") as ApiResult.Success).data
        assertEquals(AiResultStatus.COMPLETED, completed.aiStatus)
        assertEquals(AiDetectionCategory.POTHOLE, completed.detectionCategory)
        assertTrue(completed.demoMode)
        assertFalse(completed.needsManualReview)
        assertTrue(completed.detections.isNotEmpty())

        val mismatch = (aiRepository.getAiResult("CE-2026-1045") as ApiResult.Success).data
        assertEquals(AiDetectionCategory.ROAD_DAMAGE, mismatch.detectionCategory)
        assertTrue(mismatch.needsManualReview)

        val lowConfidence = (aiRepository.getAiResult("CE-2026-1044") as ApiResult.Success).data
        assertEquals(ConfidenceLevel.LOW, AiUtils.confidenceLevel(lowConfidence.confidence))
        assertTrue(lowConfidence.needsManualReview)

        val nothingDetected = (aiRepository.getAiResult("CE-2026-1043") as ApiResult.Success).data
        assertEquals(AiDetectionCategory.UNKNOWN, nothingDetected.detectionCategory)
        assertTrue(nothingDetected.detections.isEmpty())
        assertTrue(nothingDetected.needsManualReview)

        val failed = (aiRepository.getAiResult("CE-2026-1042") as ApiResult.Success).data
        assertEquals(AiResultStatus.FAILED, failed.aiStatus)
        assertTrue(failed.demoMode)

        // Pending -> Pending -> Completed polling simulation on CE-2026-3001
        val poll1 = (aiRepository.getAiResult("CE-2026-3001") as ApiResult.Success).data
        val poll2 = (aiRepository.getAiResult("CE-2026-3001") as ApiResult.Success).data
        val poll3 = (aiRepository.getAiResult("CE-2026-3001") as ApiResult.Success).data
        assertEquals(AiResultStatus.PENDING, poll1.aiStatus)
        assertEquals(AiResultStatus.PENDING, poll2.aiStatus)
        assertEquals(AiResultStatus.COMPLETED, poll3.aiStatus)
        assertEquals(AiDetectionCategory.POTHOLE, poll3.detectionCategory)
        assertTrue(poll3.demoMode)

        val health = (aiRepository.getHealth() as ApiResult.Success).data
        assertTrue(health.demoMode)
        assertFalse(health.modelLoaded)
    }
}
