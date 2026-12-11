package vn.laixeviet.nav.engine

import kotlin.math.abs

class KalmanFilter2D(initialLat: Double = 21.0245, initialLon: Double = 105.8412) {
    private var lat = initialLat
    private var lon = initialLon
    private var variance = 1e-6

    fun update(measLat: Double, measLon: Double, highNoise: Boolean = true): Pair<Double, Double> {
        // Nếu vị trí nhảy > ~12m (vào cua, rẽ nhanh, hoặc tín hiệu mới), tăng variance để bám ngay không bị trễ
        if (abs(measLat - lat) > 0.00011 || abs(measLon - lon) > 0.00011) {
            variance = 1e-6
        }
        val q = 1.5e-8
        val r = if (highNoise) 6.0e-9 else 1.0e-10
        variance += q
        val k = variance / (variance + r)
        lat += k * (measLat - lat)
        lon += k * (measLon - lon)
        variance *= (1.0 - k)
        return lat to lon
    }
}
