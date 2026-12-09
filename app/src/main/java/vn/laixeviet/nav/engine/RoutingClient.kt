package vn.laixeviet.nav.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.*

data class SearchPlace(
    val name: String,
    val lat: Double,
    val lon: Double
)

data class RouteStep(
    val instruction: String,
    val roadName: String,
    val distanceMeters: Int,
    val lat: Double,
    val lon: Double
)

data class NavRoute(
    val destinationName: String,
    val totalDistanceMeters: Int,
    val totalDurationSec: Int,
    val coordinates: List<Pair<Double, Double>>, // (lat, lon)
    val steps: List<RouteStep>
)

object RoutingClient {
    suspend fun searchVietnamPlaces(query: String): List<SearchPlace> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url = URL("https://nominatim.openstreetmap.org/search?format=json&countrycodes=vn&limit=5&q=$encoded")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/1.0")
                connectTimeout = 6000
                readTimeout = 6000
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                SearchPlace(
                    name = obj.optString("display_name").split(",").take(2).joinToString(",").trim(),
                    lat = obj.getString("lat").toDouble(),
                    lon = obj.getString("lon").toDouble()
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchRoadRoute(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
        destName: String
    ): NavRoute? = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(
                "https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true"
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/1.0")
                connectTimeout = 8000
                readTimeout = 8000
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            val routes = root.optJSONArray("routes") ?: return@withContext null
            if (routes.length() == 0) return@withContext null
            val route0 = routes.getJSONObject(0)
            val coordsArr = route0.getJSONObject("geometry").getJSONArray("coordinates")
            val coords = List(coordsArr.length()) { i ->
                val pt = coordsArr.getJSONArray(i)
                pt.getDouble(1) to pt.getDouble(0) // (lat, lon)
            }

            val stepsList = mutableListOf<RouteStep>()
            val legs = route0.optJSONArray("legs")
            if (legs != null && legs.length() > 0) {
                val stepsArr = legs.getJSONObject(0).optJSONArray("steps")
                if (stepsArr != null) {
                    for (i in 0 until stepsArr.length()) {
                        val st = stepsArr.getJSONObject(i)
                        val man = st.getJSONObject("maneuver")
                        val loc = man.getJSONArray("location")
                        val type = man.optString("type", "continue")
                        val mod = man.optString("modifier", "")
                        val road = st.optString("name", "").ifBlank { "Đường phía trước" }
                        val viText = translateManeuver(type, mod, road)
                        stepsList.add(
                            RouteStep(
                                instruction = viText,
                                roadName = road,
                                distanceMeters = st.optDouble("distance", 0.0).roundToInt(),
                                lat = loc.getDouble(1),
                                lon = loc.getDouble(0)
                            )
                        )
                    }
                }
            }

            NavRoute(
                destinationName = destName,
                totalDistanceMeters = route0.optDouble("distance", 0.0).roundToInt(),
                totalDurationSec = route0.optDouble("duration", 0.0).roundToInt(),
                coordinates = coords,
                steps = stepsList
            )
        }.getOrNull()
    }

    private fun translateManeuver(type: String, modifier: String, road: String): String {
        val dir = when (modifier) {
            "left" -> "Rẽ trái"
            "slight left" -> "Chếch sang trái"
            "sharp left" -> "Rẽ ngoặt trái"
            "right" -> "Rẽ phải"
            "slight right" -> "Chếch sang phải"
            "sharp right" -> "Rẽ ngoặt phải"
            "uturn" -> "Quay đầu"
            else -> "Đi thẳng"
        }
        return when (type) {
            "depart" -> "Xuất phát theo $road"
            "arrive" -> "Đã đến điểm đích"
            "roundabout" -> "Vào vòng xuyến, ra lối $road"
            else -> "$dir vào $road"
        }
    }

    fun bearingBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val y = sin(Math.toRadians(lon2 - lon1)) * cos(Math.toRadians(lat2))
        val x = cos(Math.toRadians(lat1)) * sin(Math.toRadians(lat2)) -
            sin(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * cos(Math.toRadians(lon2 - lon1))
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    fun minDistanceToRouteMeters(lat: Double, lon: Double, routeCoords: List<Pair<Double, Double>>): Double {
        if (routeCoords.isEmpty()) return 0.0
        var minD = Double.MAX_VALUE
        for ((rlat, rlon) in routeCoords) {
            val d = haversineMeters(lat, lon, rlat, rlon)
            if (d < minD) minD = d
        }
        return minD
    }
}
