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
    val expiresAtMs: Long = 0L,
    val learnSource: String = "MANUAL",
    val address: String = "",
    val learnedAtMs: Long = 0L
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
        val maxRangeMeters = ttcRangeMeters(speedKmh)
        return points.mapNotNull { pt ->
            val dist = RoutingClient.haversineMeters(carLat, carLon, pt.lat, pt.lon)
            if (dist > maxRangeMeters) return@mapNotNull null

            if (routeCoords.size >= 2) {
                val distToRoute = minDistanceToPolylineMeters(pt.lat, pt.lon, routeCoords)
                if (distToRoute > 85.0 && dist > 220.0) return@mapNotNull null
            }

            val bearingToPt = RoutingClient.bearingBetween(carLat, carLon, pt.lat, pt.lon)
            val relAngle = abs(normalizeAngleDiff(carBearingDeg, bearingToPt))
            if (relAngle > 45.0 && dist > 80.0) return@mapNotNull null

            if (pt.bearingDeg != 0.0) {
                val dirDiff = abs(normalizeAngleDiff(carBearingDeg, pt.bearingDeg))
                if (dirDiff > 70.0) return@mapNotNull null
            }
            ConeAlert(pt, dist.roundToInt())
        }.sortedBy { it.distanceMeters }
    }

    fun speedCategoryLabel(cat: SafetyCategory): String = when (cat) {
        SafetyCategory.CAMERA_PHAT_NGUOI -> "Camera phạt nguội"
        SafetyCategory.CAMERA_TOC_DO -> "Camera bắn tốc độ"
        SafetyCategory.CAMERA_DEN_DO -> "Camera vượt đèn đỏ"
        SafetyCategory.CAMERA_GIAO_THONG -> "Camera giao thông"
        SafetyCategory.BIEN_BAO -> "Biển báo tốc độ"
    }

    fun normalizeAngleDiff(a: Double, b: Double): Double {
        var diff = (b - a + 540.0) % 360.0 - 180.0
        if (diff < -180.0) diff += 360.0
        return diff
    }

    fun minDistanceToPolylineMeters(lat: Double, lon: Double, poly: List<Pair<Double, Double>>): Double {
        if (poly.isEmpty()) return Double.MAX_VALUE
        if (poly.size == 1) return RoutingClient.haversineMeters(lat, lon, poly[0].first, poly[0].second)
        var best = Double.MAX_VALUE
        for (i in 0 until poly.size - 1) {
            val a = poly[i]
            val b = poly[i + 1]
            val d = pointToSegmentMeters(lat, lon, a.first, a.second, b.first, b.second)
            if (d < best) best = d
        }
        return best
    }

    private fun pointToSegmentMeters(
        pLat: Double, pLon: Double,
        aLat: Double, aLon: Double,
        bLat: Double, bLon: Double
    ): Double {
        val latScale = 111320.0
        val lonScale = 111320.0 * cos(Math.toRadians((aLat + bLat) * 0.5))
        val ax = 0.0; val ay = 0.0
        val bx = (bLon - aLon) * lonScale; val by = (bLat - aLat) * latScale
        val px = (pLon - aLon) * lonScale; val py = (pLat - aLat) * latScale
        val abx = bx - ax; val aby = by - ay
        val len2 = abx * abx + aby * aby
        if (len2 < 1e-6) return hypot(px, py)
        val t = ((px * abx + py * aby) / len2).coerceIn(0.0, 1.0)
        val cx = ax + t * abx; val cy = ay + t * aby
        return hypot(px - cx, py - cy)
    }
}
