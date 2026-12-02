package com.example.data.repository

import com.example.data.model.AmbulanceService
import com.example.data.model.DiagnosticCenter
import com.example.data.model.NearbyFacility
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight geographic helpers for Tezpur & Biswanath Chariali service areas.
 * All healthcare directory data (doctors, hospitals, diagnostic labs, ambulances,
 * home care, insurance partners, and procedure guides) is loaded live from Cloud Firestore.
 */
object HealthcareCatalog {

    val metroAreas: List<String> = listOf(
        "Mission Chariali, Tezpur",
        "Ketekibari, Tezpur",
        "Mahabhairab, Tezpur",
        "Bihaguri, Tezpur",
        "Dekargaon, Tezpur",
        "Biswanath Chariali Town",
        "Chariali Bypass, Biswanath",
        "Sootea, Biswanath",
        "Gohpur Road, Biswanath"
    )

    private val areaCoordinates: Map<String, Pair<Double, Double>> = mapOf(
        "Mission Chariali, Tezpur" to (26.6476 to 92.7854),
        "Ketekibari, Tezpur" to (26.6458 to 92.7885),
        "Mahabhairab, Tezpur" to (26.6334 to 92.7924),
        "Bihaguri, Tezpur" to (26.6878 to 92.7166),
        "Dekargaon, Tezpur" to (26.6625 to 92.7520),
        "Biswanath Chariali Town" to (26.7279 to 93.1494),
        "Chariali Bypass, Biswanath" to (26.7318 to 93.1440),
        "Sootea, Biswanath" to (26.7240 to 93.0810),
        "Gohpur Road, Biswanath" to (26.7380 to 93.1750)
    )

    fun isBiswanathArea(area: String): Boolean {
        return area.contains("Biswanath", ignoreCase = true) ||
            area.contains("Chariali Bypass", ignoreCase = true) ||
            area.contains("Sootea", ignoreCase = true) ||
            area.contains("Gohpur", ignoreCase = true)
    }

    /**
     * Returns the closest Tezpur / Biswanath service area if within [maxKm] of the
     * user's detected GPS coordinates, or null if the user is outside the region.
     */
    fun nearestMetroArea(lat: Double, lon: Double, maxKm: Double = 35.0): String? {
        var bestArea: String? = null
        var bestDist = Double.MAX_VALUE
        for ((area, coords) in areaCoordinates) {
            val dist = haversineKm(lat, lon, coords.first, coords.second)
            if (dist < bestDist) {
                bestDist = dist
                bestArea = area
            }
        }
        return if (bestDist <= maxKm) bestArea else null
    }

    private fun resolveOrigin(
        selectedArea: String,
        userLatitude: Double?,
        userLongitude: Double?
    ): Pair<Double, Double> {
        return if (userLatitude != null && userLongitude != null && (userLatitude != 0.0 || userLongitude != 0.0)) {
            userLatitude to userLongitude
        } else {
            areaCoordinates[selectedArea]
                ?: if (isBiswanathArea(selectedArea)) (26.7279 to 93.1494) else (26.6476 to 92.7854)
        }
    }

    private fun computeRoundedKm(origin: Pair<Double, Double>, lat: Double, lon: Double): Double {
        val km = haversineKm(origin.first, origin.second, lat, lon)
        return ((km * 10.0).toInt() / 10.0).coerceAtLeast(0.1)
    }

    /**
     * Computes live distance from the user's detected GPS coordinates (or selected
     * service area fallback) when a backend facility supplies GPS coordinates, and
     * sorts facilities nearest-first.
     */
    fun sortFacilitiesForArea(
        facilities: List<NearbyFacility>,
        selectedArea: String,
        userLatitude: Double? = null,
        userLongitude: Double? = null
    ): List<NearbyFacility> {
        val origin = resolveOrigin(selectedArea, userLatitude, userLongitude)
        return facilities.map { fac ->
            if (fac.latitude != 0.0 && fac.longitude != 0.0) {
                fac.copy(distanceKm = computeRoundedKm(origin, fac.latitude, fac.longitude))
            } else {
                fac
            }
        }.sortedBy { if (it.distanceKm > 0.0) it.distanceKm else Double.MAX_VALUE }
    }

    fun sortDiagnosticCentersForArea(
        centers: List<DiagnosticCenter>,
        selectedArea: String,
        userLatitude: Double? = null,
        userLongitude: Double? = null
    ): List<DiagnosticCenter> {
        val origin = resolveOrigin(selectedArea, userLatitude, userLongitude)
        return centers.map { center ->
            if (center.latitude != 0.0 && center.longitude != 0.0) {
                center.copy(distanceKm = computeRoundedKm(origin, center.latitude, center.longitude))
            } else {
                center
            }
        }.sortedBy { if (it.distanceKm > 0.0) it.distanceKm else Double.MAX_VALUE }
    }

    fun sortAmbulancesForArea(
        ambulances: List<AmbulanceService>,
        selectedArea: String,
        userLatitude: Double? = null,
        userLongitude: Double? = null
    ): List<AmbulanceService> {
        val origin = resolveOrigin(selectedArea, userLatitude, userLongitude)
        return ambulances.map { amb ->
            if (amb.latitude != 0.0 && amb.longitude != 0.0) {
                amb.copy(distanceKm = computeRoundedKm(origin, amb.latitude, amb.longitude))
            } else {
                amb
            }
        }.sortedWith(
            compareByDescending<AmbulanceService> { it.available }
                .thenBy { if (it.distanceKm > 0.0) it.distanceKm else Double.MAX_VALUE }
                .thenBy { it.estimatedResponseMinutes }
        )
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return r * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    }
}
