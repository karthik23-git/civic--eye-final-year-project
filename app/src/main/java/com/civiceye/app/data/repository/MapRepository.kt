package com.civiceye.app.data.repository

import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AreaStat
import com.civiceye.app.data.models.Hotspot
import com.civiceye.app.data.models.MapBounds
import com.civiceye.app.data.models.MapComplaint
import com.civiceye.app.data.models.MapComplaintListResponse
import com.civiceye.app.data.models.MapFilterState
import com.civiceye.app.utils.GeoUtils

/**
 * Abstraction for Module 4 map monitoring, nearby alerts, area stats, and hotspot detection.
 * Hilt binds either [FakeMapRepository] or [RemoteMapRepository] via `BuildConfig.USE_MOCK_API`.
 */
interface MapRepository {
    suspend fun getMapComplaints(
        filters: MapFilterState = MapFilterState(),
        bounds: MapBounds? = null,
        limit: Int = GeoUtils.MAX_MAP_MARKERS,
    ): ApiResult<MapComplaintListResponse>

    suspend fun getNearbyComplaints(
        latitude: Double,
        longitude: Double,
        radiusMeters: Double = GeoUtils.DEFAULT_NEARBY_RADIUS_METERS,
    ): ApiResult<List<MapComplaint>>

    suspend fun getAreas(): ApiResult<List<AreaStat>>

    suspend fun getHotspots(minCount: Int = 5): ApiResult<List<Hotspot>>
}
