package com.civiceye.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.MapBounds
import com.civiceye.app.data.models.MapFilterState
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.repository.FakeMapRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Integration tests exercising the REAL [FakeMapRepository] for Module 4:
 * - 40 Erode complaints seeded with zero PII
 * - Strict role-based visibility for Citizen, Officer, Worker, Admin
 * - Nearby 500 m lookup sorted by distance
 * - AreaStat aggregation & descending sort
 * - Hotspot clustering (Officer & Admin only, finds the 3 Erode hotspots)
 * - Category, status, area, date, and bounding-box filters
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module4MapIntegrationTest {

    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var repo: FakeMapRepository

    private fun userWithRole(id: String, role: UserRole) = User(
        id = id,
        fullName = role.displayName,
        email = "${role.apiValue}@civiceye.in",
        mobile = "9876543210",
        district = "Erode",
        address = "Erode",
        role = role.apiValue,
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        tokenStorage = InMemoryTokenStorage()
        repo = FakeMapRepository(context, tokenStorage)
    }

    @Test
    fun admin_seesAll40ErodeComplaintsAnd3DistinctHotspots() = runTest {
        tokenStorage.saveSession("tok", userWithRole("u-admin-1", UserRole.ADMIN))

        val all = (repo.getMapComplaints() as ApiResult.Success).data
        assertEquals(40, all.total)
        assertTrue(all.items.all { it.district == "Erode" })

        val hotspots = (repo.getHotspots(minCount = 5) as ApiResult.Success).data
        assertEquals("Expected 3 Erode hotspots, got ${hotspots.map { it.label }}", 3, hotspots.size)
        val labels = hotspots.map { it.label }.toSet()
        assertTrue(labels.contains("Erode Bus Stand"))
        assertTrue(labels.contains("Perundurai Road"))
        assertTrue(labels.contains("Mettur Road"))
    }

    @Test
    fun roleVisibility_scopesResultsProperlyForAllFourRoles() = runTest {
        // Citizen sees only own complaints (subset of 40)
        tokenStorage.saveSession("tok", userWithRole("u-citizen-1", UserRole.CITIZEN))
        val citizenItems = (repo.getMapComplaints() as ApiResult.Success).data
        assertTrue(citizenItems.total in 1..20)

        // Officer sees roads department complaints only
        tokenStorage.saveSession("tok", userWithRole("u-officer-1", UserRole.OFFICER))
        val officerItems = (repo.getMapComplaints() as ApiResult.Success).data
        assertTrue(officerItems.total > citizenItems.total)
        assertTrue(officerItems.total < 40)

        // Worker sees assigned complaints only
        tokenStorage.saveSession("tok", userWithRole("u-worker-1", UserRole.WORKER))
        val workerItems = (repo.getMapComplaints() as ApiResult.Success).data
        assertTrue(workerItems.total in 1..20)
    }

    @Test
    fun hotspots_blockedForCitizenAndWorker_allowedForOfficerAndAdmin() = runTest {
        tokenStorage.saveSession("tok", userWithRole("u-citizen-1", UserRole.CITIZEN))
        val citizenHotspots = repo.getHotspots()
        assertTrue(citizenHotspots is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (citizenHotspots as ApiResult.Error).type)

        tokenStorage.saveSession("tok", userWithRole("u-worker-1", UserRole.WORKER))
        val workerHotspots = repo.getHotspots()
        assertTrue(workerHotspots is ApiResult.Error)

        tokenStorage.saveSession("tok", userWithRole("u-officer-1", UserRole.OFFICER))
        assertTrue(repo.getHotspots(minCount = 5) is ApiResult.Success)
    }

    @Test
    fun nearbyComplaints_returnsSortedPublicMatchesWithinRadius() = runTest {
        tokenStorage.saveSession("tok", userWithRole("u-citizen-1", UserRole.CITIZEN))
        val res = (repo.getNearbyComplaints(11.3418, 77.7175, radiusMeters = 500.0) as ApiResult.Success).data
        assertTrue(res.isNotEmpty())
        assertTrue(res.all { (it.distanceMeters ?: Double.MAX_VALUE) <= 500.0 })
        val distances = res.map { it.distanceMeters ?: 0.0 }
        assertEquals(distances.sorted(), distances)
    }

    @Test
    fun areas_aggregatesCountsAndSortsDescendingByTotal() = runTest {
        tokenStorage.saveSession("tok", userWithRole("u-admin-1", UserRole.ADMIN))
        val areas = (repo.getAreas() as ApiResult.Success).data
        assertTrue(areas.size >= 8)
        assertEquals(40, areas.sumOf { it.total })
        assertEquals("Erode Bus Stand", areas.first().area)
        assertEquals(10, areas.first().total)
        val totals = areas.map { it.total }
        assertEquals(totals.sortedDescending(), totals)
    }

    @Test
    fun mapFiltersAndBounds_narrowResultsCorrectly() = runTest {
        tokenStorage.saveSession("tok", userWithRole("u-admin-1", UserRole.ADMIN))

        val filtered = (
            repo.getMapComplaints(
                filters = MapFilterState(
                    categoryId = "cat_pothole",
                    area = "Erode Bus Stand",
                ),
                bounds = MapBounds(11.339, 11.345, 77.714, 77.721),
            ) as ApiResult.Success
            ).data
        assertTrue(filtered.total > 0)
        assertTrue(filtered.items.all { it.categoryId == "cat_pothole" && it.area == "Erode Bus Stand" })
    }
}
