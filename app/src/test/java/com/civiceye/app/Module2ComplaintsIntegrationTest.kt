package com.civiceye.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.ComplaintStatus
import com.civiceye.app.data.models.LocalPhotoItem
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.repository.FakeComplaintRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Integration tests for Module 2 (Citizen Complaint Registration, Ownership Isolation,
 * Pagination, Search/Filter, Edit & Withdraw Status Enforcement).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module2ComplaintsIntegrationTest {

    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var repo: FakeComplaintRepository

    private val citizen = User(
        id = "u-citizen-1",
        fullName = "Ananya Sharma",
        email = "citizen@civiceye.in",
        mobile = "9876543210",
        district = "Bengaluru Urban",
        address = "14 MG Road",
        role = UserRole.CITIZEN.apiValue,
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        tokenStorage = InMemoryTokenStorage().apply {
            token = "mock_jwt_u-citizen-1_test"
            user = citizen
        }
        repo = FakeComplaintRepository(context, tokenStorage)
    }

    @Test
    fun getCategories_returnsAllSevenRequiredCategories() = runTest {
        val res = repo.getCategories() as ApiResult.Success
        assertEquals(7, res.data.size)
        val names = res.data.map { it.name }.toSet()
        assertTrue(names.contains("Pothole"))
        assertTrue(names.contains("Road Damage"))
        assertTrue(names.contains("Garbage"))
        assertTrue(names.contains("Broken Streetlight"))
        assertTrue(names.contains("Drainage Blockage"))
        assertTrue(names.contains("Waterlogging"))
        assertTrue(names.contains("Other"))
    }

    @Test
    fun ownershipIsolation_hidesOtherCitizensComplaintFromListAndDetail() = runTest {
        val list = repo.getMyComplaints(page = 1, pageSize = 20) as ApiResult.Success
        assertEquals(6, list.data.total)
        assertFalse(list.data.items.any { it.id == "CE-2026-9999" })

        val detail = repo.getComplaintById("CE-2026-9999")
        assertTrue(detail is ApiResult.Error)
        assertEquals(ApiErrorType.NOT_FOUND, (detail as ApiResult.Error).type)
    }

    @Test
    fun paginationAndFilters_workAccurately() = runTest {
        val page1 = repo.getMyComplaints(page = 1, pageSize = 4) as ApiResult.Success
        assertEquals(4, page1.data.items.size)
        assertTrue(page1.data.hasMore)

        val page2 = repo.getMyComplaints(page = 2, pageSize = 4) as ApiResult.Success
        assertEquals(2, page2.data.items.size)
        assertFalse(page2.data.hasMore)

        val byStatus = repo.getMyComplaints(status = ComplaintStatus.IN_PROGRESS.apiValue) as ApiResult.Success
        assertEquals(listOf("CE-2026-1045"), byStatus.data.items.map { it.id })

        val bySearch = repo.getMyComplaints(search = "Streetlight") as ApiResult.Success
        assertEquals(listOf("CE-2026-1044"), bySearch.data.items.map { it.id })
    }

    @Test
    fun submitComplaint_addsNewSubmittedRecordAndUpdatesCounts() = runTest {
        val before = (repo.getMyComplaints(page = 1, pageSize = 20) as ApiResult.Success).data
        val submitted = repo.submitComplaint(
            categoryId = "cat_pothole",
            description = "Deep pothole near Perundurai Road signal junction.",
            latitude = 11.3352,
            longitude = 77.7034,
            address = "Perundurai Road",
            area = "Perundurai Road",
            district = "Erode",
            photos = listOf(LocalPhotoItem("p1", "file:///tmp/photo1.jpg")),
        )
        assertTrue(submitted is ApiResult.Success)
        val created = (submitted as ApiResult.Success).data
        assertEquals(ComplaintStatus.SUBMITTED, created.complaintStatus)
        assertEquals("u-citizen-1", created.citizenId)
        assertEquals(1, created.images.size)

        val after = (repo.getMyComplaints(page = 1, pageSize = 20) as ApiResult.Success).data
        assertEquals(before.total + 1, after.total)
        assertEquals(before.pendingCount + 1, after.pendingCount)
        assertEquals(created.id, after.items.first().id)
    }

    @Test
    fun editAndWithdraw_allowedOnlyOnSubmittedStatus() = runTest {
        // CE-2026-1045 is IN_PROGRESS -> must reject edit and withdraw.
        val editBlocked = repo.updateComplaint(
            id = "CE-2026-1045",
            categoryId = "cat_garbage",
            description = "Trying to edit in-progress complaint.",
            latitude = 12.97,
            longitude = 77.61,
            address = "Ulsoor",
            area = "Ulsoor",
            district = "Bengaluru Urban",
        )
        assertTrue(editBlocked is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (editBlocked as ApiResult.Error).type)

        val withdrawBlocked = repo.withdrawComplaint("CE-2026-1045", "Duplicate report")
        assertTrue(withdrawBlocked is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (withdrawBlocked as ApiResult.Error).type)

        // CE-2026-1046 is SUBMITTED -> edit succeeds, then withdraw succeeds, then second edit blocked.
        val edited = repo.updateComplaint(
            id = "CE-2026-1046",
            categoryId = "cat_road_damage",
            description = "Updated description for submitted road damage issue.",
            latitude = 12.979,
            longitude = 77.641,
            address = "Indiranagar 100ft Rd",
            area = "Indiranagar",
            district = "Bengaluru Urban",
        )
        assertTrue(edited is ApiResult.Success)
        assertEquals("Road Damage", (edited as ApiResult.Success).data.categoryName)

        val withdrawn = repo.withdrawComplaint("CE-2026-1046", "Already repaired by ward team")
        assertTrue(withdrawn is ApiResult.Success)
        assertEquals(ComplaintStatus.WITHDRAWN, (withdrawn as ApiResult.Success).data.complaintStatus)

        val editAfterWithdraw = repo.updateComplaint(
            id = "CE-2026-1046",
            categoryId = "cat_pothole",
            description = "Should fail after withdrawal.",
            latitude = 12.979,
            longitude = 77.641,
            address = "Indiranagar",
            area = "Indiranagar",
            district = "Bengaluru Urban",
        )
        assertTrue(editAfterWithdraw is ApiResult.Error)
    }

    @Test
    fun unauthenticatedRequests_returnUnauthorized() = runTest {
        tokenStorage.clear()
        val res = repo.getMyComplaints()
        assertTrue(res is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (res as ApiResult.Error).type)
    }
}
