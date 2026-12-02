package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.repository.HealthcareCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class DetectedLocation(
    val displayArea: String,
    val fullAddress: String,
    val latitude: Double,
    val longitude: Double
)

object DeviceLocationHelper {

    private const val TAG = "DeviceLocationHelper"
    private const val FRESH_FIX_MAX_AGE_MS = 2 * 60 * 1000L

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /**
     * Detects the user's current foreground location using Android's LocationManager
     * and reverse-geocodes it off the main thread. Returns null if permission is missing
     * or no location fix can be obtained.
     */
    suspend fun detectCurrentLocation(context: Context): DetectedLocation? {
        if (!hasLocationPermission(context)) return null
        val appContext = context.applicationContext
        val location = fetchBestLocation(appContext) ?: return null
        return reverseGeocode(appContext, location)
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchBestLocation(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

        // 1. Check all enabled providers for a recent cached fix
        val enabledProviders = try {
            lm.getProviders(true)
        } catch (_: Exception) {
            emptyList()
        }

        val candidateProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && enabledProviders.contains(LocationManager.FUSED_PROVIDER)) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (enabledProviders.contains(LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (enabledProviders.contains(LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
            enabledProviders.forEach { p -> if (p !in this) add(p) }
        }

        var bestLastKnown: Location? = null
        for (provider in candidateProviders) {
            val loc = try {
                lm.getLastKnownLocation(provider)
            } catch (_: Exception) {
                null
            }
            if (loc != null && (bestLastKnown == null || loc.time > bestLastKnown.time)) {
                bestLastKnown = loc
            }
        }

        val now = System.currentTimeMillis()
        if (bestLastKnown != null && (now - bestLastKnown.time) <= FRESH_FIX_MAX_AGE_MS) {
            return bestLastKnown
        }

        // 2. Request a fresh single location fix with a bounded timeout
        val primaryProvider = candidateProviders.firstOrNull()
        if (primaryProvider != null) {
            val fresh = withTimeoutOrNull(6000L) {
                requestSingleLocation(context, lm, primaryProvider)
            }
            if (fresh != null) return fresh
        }

        return bestLastKnown
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleLocation(
        context: Context,
        lm: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { cont ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cancellationSignal = CancellationSignal()
            cont.invokeOnCancellation { cancellationSignal.cancel() }
            try {
                lm.getCurrentLocation(
                    provider,
                    cancellationSignal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (cont.isActive) cont.resume(location)
                }
            } catch (e: Exception) {
                Log.w(TAG, "getCurrentLocation failed for $provider: ${e.message}")
                if (cont.isActive) cont.resume(null)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    try {
                        lm.removeUpdates(this)
                    } catch (_: Exception) {
                    }
                    if (cont.isActive) cont.resume(location)
                }
            }
            cont.invokeOnCancellation {
                try {
                    lm.removeUpdates(listener)
                } catch (_: Exception) {
                }
            }
            try {
                lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            } catch (e: Exception) {
                Log.w(TAG, "requestLocationUpdates failed for $provider: ${e.message}")
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    private suspend fun reverseGeocode(context: Context, location: Location): DetectedLocation {
        val address: Address? = withContext(Dispatchers.IO) {
            try {
                if (!Geocoder.isPresent()) return@withContext null
                val geocoder = Geocoder(context, Locale.getDefault())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    withTimeoutOrNull(4000L) {
                        suspendCancellableCoroutine { cont ->
                            geocoder.getFromLocation(location.latitude, location.longitude, 1) { list ->
                                if (cont.isActive) cont.resume(list.firstOrNull())
                            }
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Reverse geocoding failed: ${e.message}")
                null
            }
        }

        val fullLine = address?.getAddressLine(0)?.trim().orEmpty()
        val matchedMetro = fullLine.takeIf { it.isNotBlank() }?.let { line ->
            HealthcareCatalog.metroAreas.firstOrNull { area ->
                line.contains(area.substringBefore(","), ignoreCase = true)
            }
        } ?: HealthcareCatalog.nearestMetroArea(location.latitude, location.longitude, maxKm = 35.0)

        val geocodedArea = buildString {
            val sub = address?.subLocality?.trim().orEmpty()
            val city = address?.locality?.trim().orEmpty()
            val admin = address?.adminArea?.trim().orEmpty()
            when {
                sub.isNotBlank() && city.isNotBlank() && !sub.equals(city, ignoreCase = true) -> {
                    append("$sub, $city")
                }
                city.isNotBlank() && admin.isNotBlank() -> {
                    append("$city, $admin")
                }
                city.isNotBlank() -> append(city)
                admin.isNotBlank() -> append(admin)
            }
        }

        val displayArea = when {
            matchedMetro != null -> matchedMetro
            geocodedArea.isNotBlank() -> geocodedArea
            else -> String.format(Locale.US, "%.3f, %.3f", location.latitude, location.longitude)
        }

        return DetectedLocation(
            displayArea = displayArea,
            fullAddress = fullLine.ifBlank { displayArea },
            latitude = location.latitude,
            longitude = location.longitude
        )
    }
}
