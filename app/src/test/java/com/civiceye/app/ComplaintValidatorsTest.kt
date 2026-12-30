package com.civiceye.app

import com.civiceye.app.data.models.Complaint
import com.civiceye.app.data.models.ComplaintLocation
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.utils.ComplaintValidators
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests covering Module 2 complaint form validation and edit/withdraw status rules.
 */
class ComplaintValidatorsTest {

    @Test
    fun `category validation rejects blank and accepts valid id`() {
        assertNotNull(ComplaintValidators.validateCategory(null))
        assertNotNull(ComplaintValidators.validateCategory("  "))
        assertNull(ComplaintValidators.validateCategory("cat_pothole"))
    }

    @Test
    fun `description requires at least 10 characters`() {
        assertNotNull(ComplaintValidators.validateDescription(""))
        assertNotNull(ComplaintValidators.validateDescription("Too short"))
        assertNull(ComplaintValidators.validateDescription("Deep pothole near bus stop"))
    }

    @Test
    fun `photo count allows only 1 to 5 images`() {
        assertNotNull(ComplaintValidators.validatePhotoCount(0))
        assertNull(ComplaintValidators.validatePhotoCount(1))
        assertNull(ComplaintValidators.validatePhotoCount(5))
        assertNotNull(ComplaintValidators.validatePhotoCount(6))
    }

    @Test
    fun `image format accepts jpg jpeg png webp and rejects others`() {
        assertTrue(ComplaintValidators.isAllowedImageFormat("image/jpeg", "road.jpg"))
        assertTrue(ComplaintValidators.isAllowedImageFormat("image/png", "road.png"))
        assertTrue(ComplaintValidators.isAllowedImageFormat("image/webp", "road.webp"))
        assertTrue(ComplaintValidators.isAllowedImageFormat(null, "photo.jpeg"))
        assertFalse(ComplaintValidators.isAllowedImageFormat("image/gif", "anim.gif"))
        assertFalse(ComplaintValidators.isAllowedImageFormat("application/pdf", "doc.pdf"))
    }

    @Test
    fun `compressed size enforces 5 MB cap`() {
        assertNotNull(ComplaintValidators.validateCompressedSize(0L))
        assertNull(ComplaintValidators.validateCompressedSize(1024L * 500L))
        assertNull(ComplaintValidators.validateCompressedSize(ComplaintValidators.MAX_PHOTO_BYTES))
        assertNotNull(ComplaintValidators.validateCompressedSize(ComplaintValidators.MAX_PHOTO_BYTES + 1L))
    }

    @Test
    fun `location requires valid coordinates and district`() {
        assertNotNull(ComplaintValidators.validateLocation(null, 77.5, "Bengaluru Urban"))
        assertNotNull(ComplaintValidators.validateLocation(99.0, 77.5, "Bengaluru Urban"))
        assertNotNull(ComplaintValidators.validateLocation(12.97, 77.59, ""))
        assertNull(ComplaintValidators.validateLocation(12.9716, 77.5946, "Bengaluru Urban"))
    }

    @Test
    fun `withdraw reason requires at least 5 characters`() {
        assertNotNull(ComplaintValidators.validateWithdrawReason(""))
        assertNotNull(ComplaintValidators.validateWithdrawReason("no"))
        assertNull(ComplaintValidators.validateWithdrawReason("Already resolved"))
    }

    @Test
    fun `edit and withdraw allowed ONLY when status is submitted`() {
        assertTrue(ComplaintValidators.canEditComplaint(sampleComplaint(ComplaintStatus.SUBMITTED)))
        assertTrue(ComplaintValidators.canWithdrawComplaint(sampleComplaint(ComplaintStatus.SUBMITTED)))

        val lockedStatuses = ComplaintStatus.entries.filter { it != ComplaintStatus.SUBMITTED }
        lockedStatuses.forEach { status ->
            val complaint = sampleComplaint(status)
            assertFalse("Edit must be blocked for $status", ComplaintValidators.canEditComplaint(complaint))
            assertFalse("Withdraw must be blocked for $status", ComplaintValidators.canWithdrawComplaint(complaint))
        }
    }

    private fun sampleComplaint(status: ComplaintStatus): Complaint = Complaint(
        id = "CE-2026-TEST",
        citizenId = "u-citizen-1",
        categoryId = "cat_pothole",
        categoryName = "Pothole",
        description = "Sample description for unit test",
        status = status.apiValue,
        location = ComplaintLocation(12.9716, 77.5946, "MG Road", "Central", "Bengaluru Urban"),
        createdAt = "2026-12-23 09:00 AM",
        updatedAt = "2026-12-23 09:00 AM",
    )
}
