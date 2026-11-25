package com.example.data.repository

import com.example.data.model.NearbyFacility
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight geographic helpers for Tezpur & Biswanath Chariali service areas.
 * All healthcare directory data (doctors, hospitals, diagnostic labs, home care,
 * insurance partners, and procedure guides) is loaded live from Cloud Firestore.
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
     * Computes live distance from the user's selected service area when a backend
     * facility supplies GPS coordinates, and sorts facilities nearest-first.
     */
    fun sortFacilitiesForArea(
        facilities: List<NearbyFacility>,
        selectedArea: String
    ): List<NearbyFacility> {
        val origin = areaCoordinates[selectedArea]
            ?: if (isBiswanathArea(selectedArea)) (26.7279 to 93.1494) else (26.6476 to 92.7854)

        return facilities.map { fac ->
            if (fac.latitude != 0.0 && fac.longitude != 0.0) {
                val km = haversineKm(origin.first, origin.second, fac.latitude, fac.longitude)
                val rounded = ((km * 10.0).toInt() / 10.0).coerceAtLeast(0.1)
                fac.copy(distanceKm = rounded)
            } else {
                fac
            }
        }.sortedBy { if (it.distanceKm > 0.0) it.distanceKm else Double.MAX_VALUE }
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
