package vn.laixeviet.nav.engine

import kotlin.math.*

enum class SafetyCategory {
    CAMERA_PHAT_NGUOI,
    CAMERA_TOC_DO,
    CAMERA_DEN_DO,
    CAMERA_GIAO_THONG,
    BIEN_BAO
}

data class SafetyPoint(
    val id: String,
    val title: String,
    val lat: Double,
    val lon: Double,
    val bearingDeg: Double,
    val speedLimitKmh: Int,
    val category: SafetyCategory = SafetyCategory.CAMERA_PHAT_NGUOI,
    val confidence: Int = 1,
    val expiresAtMs: Long = 0L
)

data class ConeAlert(val point: SafetyPoint, val distanceMeters: Int)

object ForwardConeEngine {
    fun ttcRangeMeters(speedKmh: Int): Double = when {
        speedKmh < 50 -> 850.0
        speedKmh <= 80 -> 1300.0
        else -> 1800.0
    }

    fun scan(
        carLat: Double,
        carLon: Double,
        carBearingDeg: Double,
        speedKmh: Int,
        points: List<SafetyPoint>,
        routeCoords: List<Pair<Double, Double>> = emptyList()
    ): List<ConeAlert> {
        val maxDist = ttcRangeMeters(speedKmh)
        val nowMs = System.currentTimeMillis()
        return points.mapNotNull { pt ->
            if (pt.confidence <= 0) return@mapNotNull null
            if (pt.expiresAtMs in 1..nowMs) return@mapNotNull null
            val dist = haversineMeters(carLat, carLon, pt.lat, pt.lon)
            if (dist > maxDist) return@mapNotNull null
            val bearingToPt = bearingDegrees(carLat, carLon, pt.lat, pt.lon)
            val diffToPt = angleDiff(carBearingDeg, bearingToPt)
            val onActiveRoute = routeCoords.isNotEmpty() && isNearRoute(pt.lat, pt.lon, routeCoords, 80.0)
            if (routeCoords.isNotEmpty() && pt.category == SafetyCategory.BIEN_BAO && !onActiveRoute) {
                return@mapNotNull null
            }

            val sameDir = pt.bearingDeg == 0.0 ||
                angleDiff(carBearingDeg, pt.bearingDeg) <= if (onActiveRoute) 95.0 else 75.0
            if (!sameDir) return@mapNotNull null

            val inCone = if (onActiveRoute) {
                diffToPt <= 95.0 || dist <= 90.0
            } else {
                diffToPt <= 65.0 || dist <= 60.0
            }
            if (inCone) ConeAlert(pt, dist.roundToInt()) else null
        }.sortedBy { it.distanceMeters }.take(6)
    }

    private fun isNearRoute(
        lat: Double,
        lon: Double,
        coords: List<Pair<Double, Double>>,
        maxMeters: Double
    ): Boolean {
        for (pt in coords) {
            if (abs(pt.first - lat) > 0.015 || abs(pt.second - lon) > 0.015) continue
            if (haversineMeters(lat, lon, pt.first, pt.second) <= maxMeters) return true
        }
        return false
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    private fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val y = sin(Math.toRadians(lon2 - lon1)) * cos(Math.toRadians(lat2))
        val x = cos(Math.toRadians(lat1)) * sin(Math.toRadians(lat2)) -
            sin(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * cos(Math.toRadians(lon2 - lon1))
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    private fun angleDiff(a: Double, b: Double): Double {
        val d = abs(a - b) % 360.0
        return if (d > 180.0) 360.0 - d else d
    }
}
