package vn.laixeviet.nav.engine

import kotlin.math.*

data class SafetyPoint(
    val id: String,
    val title: String,
    val lat: Double,
    val lon: Double,
    val bearingDeg: Double,
    val speedLimitKmh: Int
)

data class ConeAlert(val point: SafetyPoint, val distanceMeters: Int)

object ForwardConeEngine {
    fun ttcRangeMeters(speedKmh: Int): Double = when {
        speedKmh < 40 -> 200.0
        speedKmh <= 60 -> 350.0
        speedKmh <= 80 -> 500.0
        else -> 1000.0
    }

    fun scan(
        carLat: Double,
        carLon: Double,
        carBearingDeg: Double,
        speedKmh: Int,
        points: List<SafetyPoint>
    ): List<ConeAlert> {
        val maxDist = ttcRangeMeters(speedKmh)
        return points.mapNotNull { pt ->
            val dist = haversineMeters(carLat, carLon, pt.lat, pt.lon)
            if (dist > maxDist) return@mapNotNull null
            val bearingToPt = bearingDegrees(carLat, carLon, pt.lat, pt.lon)
            val inCone = angleDiff(carBearingDeg, bearingToPt) <= 22.0
            val sameDir = angleDiff(carBearingDeg, pt.bearingDeg) <= 45.0
            if (inCone && sameDir) ConeAlert(pt, dist.roundToInt()) else null
        }.sortedBy { it.distanceMeters }.take(2)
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
