package com.civiceye.app.utils

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class ResolvedAddress(
    val address: String,
    val area: String,
    val district: String,
)

sealed class GpsResult {
    data class Success(val latitude: Double, val longitude: Double) : GpsResult()
    data object GpsDisabled : GpsResult()
    data class Error(val message: String) : GpsResult()
}

/**
 * Helper wrapping Google Play Services FusedLocationProviderClient and Android Geocoder.
 * Always falls back cleanly to formatted coordinates when Geocoder is unavailable or offline.
 */
@Singleton
class LocationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    fun isGpsEnabled(): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    /** Caller must verify ACCESS_FINE_LOCATION or ACCESS_COARSE_LOCATION is granted first. */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): GpsResult {
        if (!isGpsEnabled()) {
            return GpsResult.GpsDisabled
        }

        val current = tryGetCurrentLocation()
        if (current != null) {
            return GpsResult.Success(current.latitude, current.longitude)
        }

        val lastKnown = tryGetLastLocation()
        return if (lastKnown != null) {
            GpsResult.Success(lastKnown.latitude, lastKnown.longitude)
        } else {
            GpsResult.Error("Unable to detect GPS location. You can drag the pin on the map manually.")
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun tryGetCurrentLocation(): Location? =
        suspendCancellableCoroutine { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .addOnSuccessListener { location ->
                    if (cont.isActive) cont.resume(location)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
        }

    @SuppressLint("MissingPermission")
    private suspend fun tryGetLastLocation(): Location? =
        suspendCancellableCoroutine { cont ->
            fusedClient.lastLocation
                .addOnSuccessListener { location ->
                    if (cont.isActive) cont.resume(location)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
        }

    /** Converts coordinates to a readable address, falling back to coordinate text on failure. */
    suspend fun reverseGeocode(
        latitude: Double,
        longitude: Double,
        fallbackDistrict: String,
    ): ResolvedAddress = withContext(Dispatchers.IO) {
        val coordFallback = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
        if (!Geocoder.isPresent()) {
            return@withContext ResolvedAddress(
                address = coordFallback,
                area = "",
                district = fallbackDistrict,
            )
        }

        val geocoder = Geocoder(context, Locale.getDefault())
        val firstAddress = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(
                        latitude,
                        longitude,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        },
                    )
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
        } catch (_: Exception) {
            null
        }

        if (firstAddress == null) {
            return@withContext ResolvedAddress(
                address = coordFallback,
                area = "",
                district = fallbackDistrict,
            )
        }

        val line = firstAddress.getAddressLine(0)?.takeIf { it.isNotBlank() } ?: coordFallback
        val area = firstAddress.subLocality ?: firstAddress.featureName.orEmpty()
        val district = firstAddress.subAdminArea
            ?: firstAddress.locality
            ?: fallbackDistrict

        ResolvedAddress(
            address = line,
            area = area,
            district = district,
        )
    }
}
