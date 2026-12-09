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
    val lon: Double,
    val subtitle: String = ""
)

data class RouteStep(
    val instruction: String,
    val roadName: String,
    val distanceMeters: Int,
    val lat: Double,
    val lon: Double,
    val speedLimitKmh: Int
)

data class NavRoute(
    val routeLabel: String,
    val summaryRoads: String,
    val destinationName: String,
    val destLat: Double,
    val destLon: Double,
    val totalDistanceMeters: Int,
    val totalDurationSec: Int,
    val coordinates: List<Pair<Double, Double>>,
    val segmentSpeedsKmh: List<Double>,
    val steps: List<RouteStep>
)

data class TollBooth(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val feeVnd: String
)

object RoutingClient {
    /**
     * Cự ly an toàn tối thiểu theo Thông tư 38/2024/TT-BGTVT:
     * <= 60 km/h: 35 m | 60-80 km/h: 55 m | 80-100 km/h: 70 m | 100-120 km/h: 100 m
     */
    fun safeFollowingDistanceMeters(speedKmh: Int): Int = when {
        speedKmh <= 60 -> 35
        speedKmh <= 80 -> 55
        speedKmh <= 100 -> 70
        else -> 100
    }

    val nationwideTolls: List<TollBooth> = listOf(
        TollBooth("bot_cam_lam", "Trạm thu phí Cao tốc Cam Lâm – Vĩnh Hảo", 11.7910, 109.0590, "~130.000đ"),
        TollBooth("bot_ca_na", "Trạm thu phí BOT Cà Ná (QL1A)", 11.3450, 108.8940, "~35.000đ"),
        TollBooth("bot_ninh_loc", "Trạm thu phí BOT Ninh Lộc (Khánh Hòa)", 12.4480, 109.1670, "~35.000đ"),
        TollBooth("bot_long_phuoc", "Trạm thu phí Cao tốc Long Thành – Dầu Giây", 10.7932, 106.8420, "~98.000đ"),
        TollBooth("bot_phap_van", "Trạm thu phí Cao tốc Pháp Vân – Cầu Giẽ", 20.8920, 105.8620, "~45.000đ"),
        TollBooth("bot_hai_van", "Trạm thu phí Hầm Hải Vân", 16.1780, 108.1310, "~110.000đ"),
        TollBooth("bot_hn_hp", "Trạm thu phí Cao tốc Hà Nội – Hải Phòng", 20.9220, 106.2480, "~210.000đ")
    )

    /**
     * Suy luận tốc độ tối đa theo Thông tư 38/2024/TT-BGTVT (ô tô con <= 28 chỗ, tải <= 3.5 tấn):
     * - Cao tốc: 90 - 120 km/h
     * - Ngoài khu đông dân cư: 90 km/h (đường đôi), 80 km/h (đường 2 chiều)
     * - Trong khu đông dân cư: 60 km/h (đường đôi / đại lộ), 50 km/h (đường 2 chiều)
     */
    fun inferSpeedLimitKmh(roadName: String, segmentSpeedKmh: Double = 50.0): Int {
        val r = roadName.lowercase()
        return when {
            r.contains("hà nội - hải phòng") || r.contains("long thành - dầu giây") -> 120
            r.contains("pháp vân") || r.contains("trung lương") || r.contains("nội bài - lào cai") -> 100
            r.contains("cao tốc") || r.contains("ct.") || r.contains("đct") -> if (segmentSpeedKmh >= 95.0) 120 else 90
            r.contains("hầm") -> 60
            r.contains("quốc lộ") || r.contains("ql") -> if (segmentSpeedKmh >= 55.0) 80 else 60
            r.contains("đại lộ") || r.contains("vành đai") || r.contains("xa lộ") -> if (segmentSpeedKmh >= 65.0) 80 else 60
            r.contains("tỉnh lộ") || r.contains("đt") -> if (segmentSpeedKmh >= 55.0) 70 else 60
            r.contains("phố") || r.contains("hẻm") || r.contains("ngõ") -> 50
            segmentSpeedKmh >= 85.0 -> 90
            segmentSpeedKmh >= 65.0 -> 80
            segmentSpeedKmh >= 48.0 -> 60
            else -> 50
        }
    }

    suspend fun searchVietnamPlaces(
        query: String,
        nearLat: Double = 16.0544,
        nearLon: Double = 108.2022
    ): List<SearchPlace> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val results = mutableListOf<SearchPlace>()

        runCatching {
            val photonUrl = URL("https://photon.komoot.io/api/?q=$encoded&lat=$nearLat&lon=$nearLon&limit=8")
            val conn = (photonUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/1.3")
                connectTimeout = 5000
                readTimeout = 5000
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val features = JSONObject(body).optJSONArray("features") ?: JSONArray()
            for (i in 0 until features.length()) {
                val feat = features.getJSONObject(i)
                val props = feat.getJSONObject("properties")
                val countryCode = props.optString("countrycode", "")
                if (countryCode.isNotBlank() && !countryCode.equals("VN", ignoreCase = true)) continue
                val coords = feat.getJSONObject("geometry").getJSONArray("coordinates")
                val lon = coords.getDouble(0)
                val lat = coords.getDouble(1)
                val title = props.optString("name", "").ifBlank { props.optString("street", "Địa điểm") }
                val sub = listOfNotNull(
                    props.optString("district", "").takeIf { it.isNotBlank() },
                    props.optString("city", "").takeIf { it.isNotBlank() },
                    props.optString("state", "").takeIf { it.isNotBlank() }
                ).distinct().joinToString(", ")
                results.add(SearchPlace(name = title, lat = lat, lon = lon, subtitle = sub))
            }
        }

        runCatching {
            val nomUrl = URL(
                "https://nominatim.openstreetmap.org/search?format=json&countrycodes=vn&accept-language=vi&limit=6&q=$encoded"
            )
            val conn = (nomUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/1.3")
                connectTimeout = 5000
                readTimeout = 5000
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val parts = obj.optString("display_name").split(",").map { it.trim() }.filter { it.isNotBlank() }
                val title = parts.firstOrNull() ?: "Địa điểm"
                val sub = parts.drop(1).take(3).joinToString(", ")
                results.add(SearchPlace(title, obj.getString("lat").toDouble(), obj.getString("lon").toDouble(), sub))
            }
        }

        results.distinctBy { "${it.name}_${(it.lat * 100).toInt()}_${(it.lon * 100).toInt()}" }.take(10)
    }

    suspend fun fetchRoadRoutes(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
        destName: String,
        avoidTolls: Boolean = false,
        avoidMotorways: Boolean = false
    ): List<NavRoute> = withContext(Dispatchers.IO) {
        runCatching {
            val excludes = buildList {
                if (avoidTolls) add("toll")
                if (avoidMotorways) add("motorway")
            }
            val excludeParam = if (excludes.isNotEmpty()) "&exclude=${excludes.joinToString(",")}" else ""
            val url = URL(
                "https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true&annotations=speed&alternatives=true$excludeParam"
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/1.3")
                connectTimeout = 8000
                readTimeout = 8000
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            val routesArr = root.optJSONArray("routes") ?: return@withContext emptyList()
            val out = mutableListOf<NavRoute>()

            for (rIdx in 0 until routesArr.length().coerceAtMost(3)) {
                val routeObj = routesArr.getJSONObject(rIdx)
                val coordsArr = routeObj.getJSONObject("geometry").getJSONArray("coordinates")
                val coords = List(coordsArr.length()) { i ->
                    val pt = coordsArr.getJSONArray(i)
                    pt.getDouble(1) to pt.getDouble(0)
                }

                val speedsList = mutableListOf<Double>()
                val stepsList = mutableListOf<RouteStep>()
                val majorRoads = mutableListOf<String>()
                val legs = routeObj.optJSONArray("legs")
                if (legs != null && legs.length() > 0) {
                    val leg0 = legs.getJSONObject(0)
                    val speedArr = leg0.optJSONObject("annotation")?.optJSONArray("speed")
                    if (speedArr != null) {
                        for (i in 0 until speedArr.length()) {
                            speedsList.add(speedArr.optDouble(i, 13.8) * 3.6)
                        }
                    }
                    val stepsArr = leg0.optJSONArray("steps")
                    if (stepsArr != null) {
                        for (i in 0 until stepsArr.length()) {
                            val st = stepsArr.getJSONObject(i)
                            val man = st.getJSONObject("maneuver")
                            val loc = man.getJSONArray("location")
                            val type = man.optString("type", "continue")
                            val mod = man.optString("modifier", "")
                            val rawRoad = st.optString("name", "")
                            val road = rawRoad.ifBlank { "Đường phía trước" }
                            if (rawRoad.isNotBlank() && !majorRoads.contains(rawRoad) && majorRoads.size < 3) {
                                majorRoads.add(rawRoad)
                            }
                            val dist = st.optDouble("distance", 0.0).roundToInt()
                            val dur = st.optDouble("duration", 1.0).coerceAtLeast(1.0)
                            val avgSpd = (dist / dur) * 3.6
                            stepsList.add(
                                RouteStep(
                                    instruction = translateManeuver(type, mod, road),
                                    roadName = road,
                                    distanceMeters = dist,
                                    lat = loc.getDouble(1),
                                    lon = loc.getDouble(0),
                                    speedLimitKmh = inferSpeedLimitKmh(road, avgSpd)
                                )
                            )
                        }
                    }
                }

                val label = if (rIdx == 0) "Tuyến chính (Nhanh nhất)" else "Tuyến thay thế $rIdx"
                val summary = majorRoads.joinToString(" → ").ifBlank { "Đường bộ Việt Nam" }
                out.add(
                    NavRoute(
                        routeLabel = label,
                        summaryRoads = summary,
                        destinationName = destName,
                        destLat = toLat,
                        destLon = toLon,
                        totalDistanceMeters = routeObj.optDouble("distance", 0.0).roundToInt(),
                        totalDurationSec = routeObj.optDouble("duration", 0.0).roundToInt(),
                        coordinates = coords,
                        segmentSpeedsKmh = speedsList,
                        steps = stepsList
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    suspend fun fetchOverpassSafetyPoints(lat: Double, lon: Double): List<SafetyPoint> = withContext(Dispatchers.IO) {
        runCatching {
            val query = "[out:json][timeout:10];(node[\"highway\"=\"speed_camera\"](around:25000,$lat,$lon);node[\"highway\"=\"traffic_signals\"](around:12000,$lat,$lon););out body 50;"
            val url = URL("https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(query, "UTF-8"))
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/1.3")
                connectTimeout = 8000
                readTimeout = 8000
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val elements = JSONObject(body).optJSONArray("elements") ?: return@withContext emptyList()
            val list = mutableListOf<SafetyPoint>()
            for (i in 0 until elements.length()) {
                val el = elements.getJSONObject(i)
                val elLat = el.optDouble("lat", Double.NaN)
                val elLon = el.optDouble("lon", Double.NaN)
                if (elLat.isNaN() || elLon.isNaN()) continue
                val tags = el.optJSONObject("tags")
                val hw = tags?.optString("highway", "") ?: ""
                val maxSpd = tags?.optString("maxspeed", "")?.filter { it.isDigit() }?.toIntOrNull() ?: 60
                val (title, cat) = if (hw == "speed_camera") {
                    "🎯 Camera tốc độ ($maxSpd km/h)" to SafetyCategory.CAMERA_TOC_DO
                } else {
                    "🚦 Camera vượt đèn đỏ" to SafetyCategory.CAMERA_DEN_DO
                }
                list.add(SafetyPoint("osm_${el.optLong("id")}", title, elLat, elLon, 0.0, maxSpd, cat))
            }
            list
        }.getOrDefault(emptyList())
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

    fun minDistanceToRouteSegmentsMeters(lat: Double, lon: Double, routeCoords: List<Pair<Double, Double>>): Double {
        if (routeCoords.isEmpty()) return 0.0
        if (routeCoords.size == 1) return haversineMeters(lat, lon, routeCoords[0].first, routeCoords[0].second)
        var minD = Double.MAX_VALUE
        for (i in 0 until routeCoords.lastIndex) {
            val (aLat, aLon) = routeCoords[i]
            val (bLat, bLon) = routeCoords[i + 1]
            val d = pointToSegmentMeters(lat, lon, aLat, aLon, bLat, bLon)
            if (d < minD) minD = d
        }
        return minD
    }

    private fun pointToSegmentMeters(pLat: Double, pLon: Double, aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val cosLat = cos(Math.toRadians(pLat))
        val ax = (aLon - pLon) * 111320.0 * cosLat
        val ay = (aLat - pLat) * 110540.0
        val bx = (bLon - pLon) * 111320.0 * cosLat
        val by = (bLat - pLat) * 110540.0
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6) return hypot(ax, ay)
        val t = (-(ax * dx + ay * dy) / lenSq).coerceIn(0.0, 1.0)
        return hypot(ax + t * dx, ay + t * dy)
    }
}
