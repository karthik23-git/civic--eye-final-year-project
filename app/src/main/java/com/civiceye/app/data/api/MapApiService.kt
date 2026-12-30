package com.civiceye.app.data.api

import com.civiceye.app.data.models.AreaStat
import com.civiceye.app.data.models.Hotspot
import com.civiceye.app.data.models.MapComplaint
import com.civiceye.app.data.models.MapComplaintListResponse
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Retrofit contract for Module 4 GPS Location & Map Monitoring endpoints (prefix `/api`).
 * All returned items are privacy-safe and exclude citizen personal details.
 */
interface MapApiService {

    @GET("map/complaints")
    suspend fun getMapComplaints(
        @Query("category_id") categoryId: String? = null,
        @Query("status") status: String? = null,
        @Query("area") area: String? = null,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
        @Query("min_lat") minLat: Double? = null,
        @Query("max_lat") maxLat: Double? = null,
        @Query("min_lng") minLng: Double? = null,
        @Query("max_lng") maxLng: Double? = null,
        @Query("limit") limit: Int = 500,
    ): Response<MapComplaintListResponse>

    @GET("map/nearby")
    suspend fun getNearbyComplaints(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("radius_m") radiusMeters: Double = 500.0,
    ): Response<List<MapComplaint>>

    @GET("map/areas")
    suspend fun getAreas(): Response<List<AreaStat>>

    @GET("map/hotspots")
    suspend fun getHotspots(
        @Query("min_count") minCount: Int = 5,
    ): Response<List<Hotspot>>
}
