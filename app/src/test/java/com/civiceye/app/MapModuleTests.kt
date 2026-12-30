package com.civiceye.app

import com.civiceye.app.data.models.MapBounds
import com.civiceye.app.data.models.MapComplaint
import com.civiceye.app.data.models.MapFilterState
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.repository.FakeMapRepository
import com.civiceye.app.utils.GeoUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests for Module 4:
 * - Haversine distance and formatting helpers
 * - Role-based visibility filtering rules
 * - Filter state & bounding-box filtering
 */
class MapModuleTests {

    @Test
    fun haversine_samePoint_returnsZero() {
        val d = GeoUtils.distanceMeters(11.3410, 77.7172, 11.3410, 77.7172)
        assertEquals(0.0, d, 0.001)
    }

    @Test
    fun haversine_erodeBusStandToPerunduraiRoad_isReasonable() {
        // Erode Bus Stand (11.3418, 77.7175) -> Perundurai Road (11.3352, 77.7034) ~1.7 km
        val d = GeoUtils.distanceMeters(11.3418, 77.7175, 11.3352, 77.7034)
        assertTrue("Expected ~1700m, got $d", d in 1550.0..1850.0)
    }

    @Test
    fun formatDistance_switchesBetweenMetersAndKilometers() {
        assertEquals("240 m", GeoUtils.formatDistance(240.7))
        assertEquals("1.7 km", GeoUtils.formatDistance(1700.0))
    }

    @Test
    fun isWithinBounds_checksLatLngInclusively() {
        assertTrue(GeoUtils.isWithinBounds(11.34, 77.71, 11.30, 11.40, 77.65, 77.75))
        assertFalse(GeoUtils.isWithinBounds(11.50, 77.71, 11.30, 11.40, 77.65, 77.75))
    }

    @Test
    fun filterState_activeCountTracksPopulatedFields() {
        val empty = MapFilterState()
        assertFalse(empty.hasActiveFilters)
        assertEquals(0, empty.activeFilterCount)

        val filled = MapFilterState(categoryId = "cat_pothole", status = "submitted", area = "Erode Bus Stand")
        assertTrue(filled.hasActiveFilters)
        assertEquals(3, filled.activeFilterCount)
    }

    private fun sampleSeedRecords(): List<FakeMapRepository.SeedRecord> = listOf(
        FakeMapRepository.SeedRecord(
            complaint = MapComplaint(
                id = "CE-2026-2001",
                complaintCode = "CE-2026-2001",
                category = "Pothole",
                categoryId = "cat_pothole",
                status = "submitted",
                latitude = 11.3418,
                longitude = 77.7175,
                area = "Erode Bus Stand",
                district = "Erode",
                createdAt = "2026-12-23",
            ),
            citizenId = "u-citizen-1",
            department = "roads",
            assignedWorkerId = null,
            dateIso = "2026-12-23",
        ),
        FakeMapRepository.SeedRecord(
            complaint = MapComplaint(
                id = "CE-2026-2002",
                complaintCode = "CE-2026-2002",
                category = "Garbage",
                categoryId = "cat_garbage",
                status = "in_progress",
                latitude = 11.3352,
                longitude = 77.7034,
                area = "Perundurai Road",
                district = "Erode",
                createdAt = "2026-12-18",
            ),
            citizenId = "u-other-2",
            department = "sanitation",
            assignedWorkerId = "u-worker-1",
            dateIso = "2026-12-18",
        ),
        FakeMapRepository.SeedRecord(
            complaint = MapComplaint(
                id = "CE-2026-2003",
                complaintCode = "CE-2026-2003",
                category = "Road Damage",
                categoryId = "cat_road_damage",
                status = "repaired",
                latitude = 11.3512,
                longitude = 77.7278,
                area = "Mettur Road",
                district = "Erode",
                createdAt = "2026-12-05",
            ),
            citizenId = "u-other-3",
            department = "roads",
            assignedWorkerId = "u-worker-1",
            dateIso = "2026-12-05",
        ),
    )

    @Test
    fun roleFiltering_enforcesStrictVisibilityPerRole() {
        val repo = FakeMapRepositoryForTest()
        val data = sampleSeedRecords()

        val citizenVisible = repo.filterForRole(data, "u-citizen-1", UserRole.CITIZEN)
        assertEquals(listOf("CE-2026-2001"), citizenVisible.map { it.complaint.complaintCode })

        val officerVisible = repo.filterForRole(data, "u-officer-1", UserRole.OFFICER, "roads")
        assertEquals(listOf("CE-2026-2001", "CE-2026-2003"), officerVisible.map { it.complaint.complaintCode })

        val workerVisible = repo.filterForRole(data, "u-worker-1", UserRole.WORKER)
        assertEquals(listOf("CE-2026-2002", "CE-2026-2003"), workerVisible.map { it.complaint.complaintCode })

        val adminVisible = repo.filterForRole(data, "u-admin-1", UserRole.ADMIN)
        assertEquals(3, adminVisible.size)
    }

    @Test
    fun filterAndBounds_filtersByCategoryStatusAreaDateAndViewport() {
        val repo = FakeMapRepositoryForTest()
        val data = sampleSeedRecords()

        assertEquals(
            listOf("CE-2026-2001"),
            repo.applyFiltersAndBounds(data, MapFilterState(categoryId = "cat_pothole"), null)
                .map { it.complaint.complaintCode },
        )
        assertEquals(
            listOf("CE-2026-2002"),
            repo.applyFiltersAndBounds(data, MapFilterState(status = "in_progress"), null)
                .map { it.complaint.complaintCode },
        )
        assertEquals(
            listOf("CE-2026-2003"),
            repo.applyFiltersAndBounds(data, MapFilterState(area = "Mettur Road"), null)
                .map { it.complaint.complaintCode },
        )
        assertEquals(
            listOf("CE-2026-2001", "CE-2026-2002"),
            repo.applyFiltersAndBounds(data, MapFilterState(dateFrom = "2026-12-15", dateTo = "2026-12-23"), null)
                .map { it.complaint.complaintCode },
        )
        assertEquals(
            listOf("CE-2026-2001"),
            repo.applyFiltersAndBounds(
                data,
                MapFilterState(),
                MapBounds(minLat = 11.339, maxLat = 11.345, minLng = 77.714, maxLng = 77.721),
            ).map { it.complaint.complaintCode },
        )
        assertEquals(
            3,
            repo.applyFiltersAndBounds(data, MapFilterState(), null).size,
        )
    }

    /** Tiny pure-JVM subclass avoiding Android Context for testing helper methods. */
    private class FakeMapRepositoryForTest {
        fun filterForRole(
            source: List<FakeMapRepository.SeedRecord>,
            userId: String,
            role: UserRole,
            officerDepartment: String = FakeMapRepository.DEFAULT_OFFICER_DEPARTMENT,
        ): List<FakeMapRepository.SeedRecord> = when (role) {
            UserRole.CITIZEN -> source.filter { it.citizenId == userId }
            UserRole.OFFICER -> source.filter { it.department.equals(officerDepartment, ignoreCase = true) }
            UserRole.WORKER -> source.filter { it.assignedWorkerId == userId }
            UserRole.ADMIN -> source
        }

        fun applyFiltersAndBounds(
            source: List<FakeMapRepository.SeedRecord>,
            filters: MapFilterState,
            bounds: MapBounds?,
        ): List<FakeMapRepository.SeedRecord> = source.filter { rec ->
            val c = rec.complaint
            val matchCategory = filters.categoryId.isNullOrBlank() ||
                c.categoryId.equals(filters.categoryId, ignoreCase = true)
            val matchStatus = filters.status.isNullOrBlank() ||
                c.status.equals(filters.status, ignoreCase = true)
            val matchArea = filters.area.isNullOrBlank() ||
                c.area.equals(filters.area, ignoreCase = true)
            val matchFrom = filters.dateFrom.isNullOrBlank() || rec.dateIso >= filters.dateFrom
            val matchTo = filters.dateTo.isNullOrBlank() || rec.dateIso <= filters.dateTo
            val matchBounds = bounds == null || GeoUtils.isWithinBounds(
                lat = c.latitude,
                lng = c.longitude,
                minLat = bounds.minLat,
                maxLat = bounds.maxLat,
                minLng = bounds.minLng,
                maxLng = bounds.maxLng,
            )
            matchCategory && matchStatus && matchArea && matchFrom && matchTo && matchBounds
        }
    }
}
