package com.civiceye.app.utils

import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin geographic helpers (unit-testable on the JVM).
 * Uses Erode, Tamil Nadu as the default map center when location permission is denied.
 */
object GeoUtils {
    const val ERODE_LAT = 11.3410
    const val ERODE_LNG = 77.7172
    const val DEFAULT_ZOOM = 13.5
    const val DEFAULT_NEARBY_RADIUS_METERS = 500.0
    const val MAX_MAP_MARKERS = 500

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /**
     * Computes great-circle distance in meters between two latitude/longitude points
     * using the Haversine formula.
     */
    fun distanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2).pow(2) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2).pow(2)
        val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_METERS * c
    }

    /** Formats meters cleanly as e.g. "180 m" or "1.4 km". */
    fun formatDistance(meters: Double): String {
        return if (meters < 1000.0) {
            "${meters.toInt()} m"
        } else {
            String.format(Locale.US, "%.1f km", meters / 1000.0)
        }
    }

    /** Checks whether a coordinate falls inside the visible map bounding box. */
    fun isWithinBounds(
        lat: Double,
        lng: Double,
        minLat: Double,
        maxLat: Double,
        minLng: Double,
        maxLng: Double,
    ): Boolean {
        return lat in minLat..maxLat && lng in minLng..maxLng
    }
}
