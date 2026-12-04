// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/util/LocationHelper.kt
package com.example.landmarks.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Typed result returned by [LocationHelper.fetchCurrentLocation] so callers handle
 * missing permissions, disabled GPS, and null fixes explicitly without crashing.
 */
sealed class LocationResult {
    data class Success(val lat: Double, val lon: Double) : LocationResult()
    data object PermissionDenied : LocationResult()
    data object GpsDisabled : LocationResult()
    data class Unavailable(val message: String) : LocationResult()
}

/**
 * Coroutine-friendly wrapper around [FusedLocationProviderClient].
 * Attempts a fresh high-accuracy fix with a timeout and falls back to `lastLocation`
 * so emulators and indoor devices do not hang indefinitely.
 */
class LocationHelper(context: Context) {

    private val appContext = context.applicationContext
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)

    fun hasLocationPermission(): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fineGranted || coarseGranted
    }

    fun isLocationEnabled(): Boolean {
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(timeoutMs: Long = 10_000L): LocationResult {
        if (!hasLocationPermission()) {
            return LocationResult.PermissionDenied
        }
        if (!isLocationEnabled()) {
            return LocationResult.GpsDisabled
        }

        val cts = CancellationTokenSource()
        val freshLocation: Location? = try {
            withTimeoutOrNull(timeoutMs) {
                fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                    .awaitNullable(onCancel = { cts.cancel() })
            } ?: run {
                cts.cancel()
                null
            }
        } catch (_: SecurityException) {
            return LocationResult.PermissionDenied
        } catch (_: Exception) {
            null
        }

        if (freshLocation != null) {
            return LocationResult.Success(freshLocation.latitude, freshLocation.longitude)
        }

        // Fall back to cached lastLocation if fresh GPS fix timed out or returned null.
        val cachedLocation: Location? = try {
            fusedClient.lastLocation.awaitNullable()
        } catch (_: SecurityException) {
            return LocationResult.PermissionDenied
        } catch (_: Exception) {
            null
        }

        return if (cachedLocation != null) {
            LocationResult.Success(cachedLocation.latitude, cachedLocation.longitude)
        } else {
            LocationResult.Unavailable(
                "Unable to get current GPS location. On an emulator, set a location in Extended Controls > Location and retry."
            )
        }
    }

    private suspend fun <T> Task<T>.awaitNullable(onCancel: (() -> Unit)? = null): T? =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { onCancel?.invoke() }
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
            addOnCanceledListener {
                if (cont.isActive) cont.resume(null)
            }
        }

    companion object {
        val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}
