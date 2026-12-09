package vn.laixeviet.nav.engine

class KalmanFilter2D(initialLat: Double = 21.0245, initialLon: Double = 105.8412) {
    private var lat = initialLat
    private var lon = initialLon
    private var variance = 1e-6

    fun update(measLat: Double, measLon: Double, highNoise: Boolean = true): Pair<Double, Double> {
        val q = 2e-9
        val r = if (highNoise) 1.8e-8 else 1e-10
        variance += q
        val k = variance / (variance + r)
        lat += k * (measLat - lat)
        lon += k * (measLon - lon)
        variance *= (1.0 - k)
        return lat to lon
    }
}
