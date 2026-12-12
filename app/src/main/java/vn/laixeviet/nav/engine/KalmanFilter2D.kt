package vn.laixeviet.nav.engine

import kotlin.math.abs

class KalmanFilter2D(initialLat: Double = 21.0245, initialLon: Double = 105.8412) {
    private var lat = initialLat
    private var lon = initialLon
    private var variance = 1e-6

    fun reset(newLat: Double, newLon: Double) {
        lat = newLat
        lon = newLon
        variance = 1e-6
    }

    fun update(
        measLat: Double,
        measLon: Double,
        highNoise: Boolean = true,
        accuracyMeters: Float = 12f
    ): Pair<Double, Double> {
        // Nếu nhảy > ~110m (lấy fix vệ tinh mới hoặc chuyển nguồn định vị), chốt thẳng vào vị trí mới
        if (abs(measLat - lat) > 0.001 || abs(measLon - lon) > 0.001) {
            lat = measLat
            lon = measLon
            variance = 1e-6
            return lat to lon
        }
        // Nếu vị trí nhảy > ~12m (vào cua, rẽ nhanh), tăng variance để bám ngay không bị trễ
        if (abs(measLat - lat) > 0.00011 || abs(measLon - lon) > 0.00011) {
            variance = 1e-6
        }
        val accFactor = (accuracyMeters.coerceIn(3f, 80f) / 15f).toDouble()
        val q = 1.5e-8
        val baseR = if (highNoise) 5.0e-9 else 1.0e-10
        val r = baseR * accFactor * accFactor
        variance += q
        val k = variance / (variance + r)
        lat += k * (measLat - lat)
        lon += k * (measLon - lon)
        variance *= (1.0 - k)
        return lat to lon
    }
}
