package com.civiceye.app.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * Lightweight privacy-safe complaint summary for map markers and nearby alerts.
 * Contains NO citizen name, phone number, or email address.
 *
 * TODO(Module 6 - Priority Engine): Populate [priority] ("low", "medium", "high", "critical").
 */
@JsonClass(generateAdapter = true)
data class MapComplaint(
    val id: String,
    @Json(name = "complaint_code") val complaintCode: String,
    val category: String,
    @Json(name = "category_id") val categoryId: String = "",
    val status: String,
    val priority: String? = null,
    val latitude: Double,
    val longitude: Double,
    val area: String,
    val district: String,
    @Json(name = "created_at") val createdAt: String,
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null,
    @Json(name = "distance_m") val distanceMeters: Double? = null,
    @Json(name = "is_overdue") val isOverdue: Boolean = false,
) {
    val complaintStatus: ComplaintStatus
        get() = ComplaintStatus.fromApiValue(status)
}

/** Response envelope for GET /api/map/complaints so the UI can warn when capped at 500 markers. */
@JsonClass(generateAdapter = true)
data class MapComplaintListResponse(
    val items: List<MapComplaint>,
    val total: Int,
    val truncated: Boolean = false,
)

/** Per-area aggregate counts returned by GET /api/map/areas. */
@JsonClass(generateAdapter = true)
data class AreaStat(
    val area: String,
    val total: Int,
    val pending: Int,
    val resolved: Int,
)

/** High-frequency complaint cluster returned by GET /api/map/hotspots. */
@JsonClass(generateAdapter = true)
data class Hotspot(
    @Json(name = "center_latitude") val centerLatitude: Double,
    @Json(name = "center_longitude") val centerLongitude: Double,
    @Json(name = "radius_m") val radiusMeters: Double,
    @Json(name = "complaint_count") val complaintCount: Int,
    @Json(name = "top_category") val topCategory: String,
    val label: String = "",
)

/** Visible geographic bounding box of the osmdroid map viewport. */
data class MapBounds(
    val minLat: Double,
    val maxLat: Double,
    val minLng: Double,
    val maxLng: Double,
)

/** Active filter criteria selected in the Map Filter bottom sheet. */
data class MapFilterState(
    val categoryId: String? = null,
    val status: String? = null,
    val area: String? = null,
    val dateFrom: String? = null,
    val dateTo: String? = null,
    val priority: String? = null,
    val overdueOnly: Boolean = false,
) {
    val activeFilterCount: Int
        get() = listOf(categoryId, status, area, dateFrom, dateTo, priority).count { !it.isNullOrBlank() } +
            if (overdueOnly) 1 else 0

    val hasActiveFilters: Boolean
        get() = activeFilterCount > 0
}
