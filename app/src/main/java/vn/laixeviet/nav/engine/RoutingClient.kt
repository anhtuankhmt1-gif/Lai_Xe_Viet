package vn.laixeviet.nav.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import kotlin.math.*

data class SearchPlace(
    val name: String,
    val lat: Double,
    val lon: Double,
    val subtitle: String = ""
)

data class LaneInfo(
    val indications: List<String>,
    val valid: Boolean
)

data class RouteStep(
    val instruction: String,
    val roadName: String,
    val distanceMeters: Int,
    val lat: Double,
    val lon: Double,
    val speedLimitKmh: Int,
    val lanes: List<LaneInfo> = emptyList(),
    val maneuverType: String = "",
    val maneuverModifier: String = "",
    val roundaboutExit: Int = 0,
    val relativeBranchesDeg: List<Float> = emptyList(),
    val chosenExitDeg: Float? = null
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

data class RoadSpeedInfo(
    val roadName: String,
    val speedLimitKmh: Int,
    val isUrban: Boolean,
    val highwayType: String
)

data class TollBooth(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val feeVnd: String,
    val baseFeeGroup1Vnd: Int = 35000
)

object RoutingClient {
    private val searchCache = java.util.concurrent.ConcurrentHashMap<String, List<SearchPlace>>()
    private val routeCache = java.util.concurrent.ConcurrentHashMap<String, List<NavRoute>>()
    fun snapToRoute(
        lat: Double,
        lon: Double,
        coords: List<Pair<Double, Double>>,
        maxSnapMeters: Double = 28.0,
        headingDeg: Float = -1f
    ): Pair<Double, Double> {
        if (coords.size < 2) return lat to lon
        var bestDist = Double.MAX_VALUE
        var bestLat = lat
        var bestLon = lon
        var bestAlignedDist = Double.MAX_VALUE
        var bestAlignedLat = lat
        var bestAlignedLon = lon
        for (i in 0 until coords.lastIndex) {
            val (ax, ay) = coords[i]
            val (bx, by) = coords[i + 1]
            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq > 0.0) (((lat - ax) * dx + (lon - ay) * dy) / lenSq).coerceIn(0.0, 1.0) else 0.0
            val px = ax + t * dx
            val py = ay + t * dy
            val d = haversineMeters(lat, lon, px, py)
            if (d < bestDist) {
                bestDist = d
                bestLat = px
                bestLon = py
            }
            if (headingDeg >= 0f && d <= maxSnapMeters) {
                val segBrg = bearingBetween(ax, ay, bx, by)
                val diff = kotlin.math.abs((segBrg - headingDeg + 540.0) % 360.0 - 180.0)
                if (diff <= 65.0 && d < bestAlignedDist) {
                    bestAlignedDist = d
                    bestAlignedLat = px
                    bestAlignedLon = py
                }
            }
        }
        if (headingDeg >= 0f && bestAlignedDist <= maxSnapMeters) {
            return bestAlignedLat to bestAlignedLon
        }
        return if (bestDist <= maxSnapMeters) bestLat to bestLon else lat to lon
    }

    fun upcomingCurveDegrees(
        coords: List<Pair<Double, Double>>,
        lat: Double,
        lon: Double,
        lookAheadMeters: Double = 85.0
    ): Double {
        if (coords.size < 3) return 0.0
        var nearestIdx = 0
        var bestD = Double.MAX_VALUE
        for (i in coords.indices) {
            val d = haversineMeters(lat, lon, coords[i].first, coords[i].second)
            if (d < bestD) {
                bestD = d
                nearestIdx = i
            }
        }
        if (nearestIdx >= coords.lastIndex - 1) return 0.0
        val baseBrg = bearingBetween(
            coords[nearestIdx].first, coords[nearestIdx].second,
            coords[nearestIdx + 1].first, coords[nearestIdx + 1].second
        )
        var maxTurn = 0.0
        var accDist = 0.0
        for (i in nearestIdx until coords.lastIndex) {
            accDist += haversineMeters(coords[i].first, coords[i].second, coords[i + 1].first, coords[i + 1].second)
            val segBrg = bearingBetween(coords[i].first, coords[i].second, coords[i + 1].first, coords[i + 1].second)
            val diff = kotlin.math.abs((segBrg - baseBrg + 540.0) % 360.0 - 180.0)
            if (diff > maxTurn) maxTurn = diff
            if (accDist >= lookAheadMeters) break
        }
        return maxTurn
    }

    fun smartZoomForSpeed(speedKmh: Int, baseZoom: Double = 16.5, curveDegrees: Double = 0.0): Double {
        val clampedBase = baseZoom.coerceIn(15.2, 17.5)
        val speedZoom = when {
            speedKmh <= 25 -> clampedBase
            speedKmh <= 55 -> (clampedBase - 0.35).coerceAtLeast(14.8)
            speedKmh <= 85 -> (clampedBase - 0.75).coerceAtLeast(14.3)
            else -> (clampedBase - 1.15).coerceAtLeast(13.8)
        }
        val curveBoost = if (curveDegrees >= 15.0) {
            ((curveDegrees - 15.0) / 45.0).coerceIn(0.0, 1.0) * 1.2
        } else 0.0
        return (speedZoom + curveBoost).coerceAtMost(18.2)
    }

    fun smartTiltForSpeed(speedKmh: Int): Double = when {
        speedKmh <= 20 -> 48.0
        speedKmh <= 60 -> 60.0
        else -> 68.0
    }

    fun safeFollowingDistanceMeters(speedKmh: Int): Int = when {
        speedKmh <= 60 -> 35
        speedKmh <= 80 -> 55
        speedKmh <= 100 -> 70
        else -> 100
    }

    val nationwideTolls: List<TollBooth> = listOf(
        TollBooth("bot_cam_lam", "Trạm thu phí Cao tốc Cam Lâm – Vĩnh Hảo", 11.7910, 109.0590, "~130.000đ", 130000),
        TollBooth("bot_nt_cl", "Trạm thu phí Cao tốc Nha Trang – Cam Lâm", 12.0650, 109.1150, "~75.000đ", 75000),
        TollBooth("bot_ca_na", "Trạm thu phí BOT Cà Ná (QL1A)", 11.3450, 108.8940, "~35.000đ", 35000),
        TollBooth("bot_cam_thinh", "Trạm thu phí BOT Cam Thịnh (QL1A)", 11.8620, 109.1180, "~35.000đ", 35000),
        TollBooth("bot_ninh_loc", "Trạm thu phí BOT Ninh Lộc (Khánh Hòa)", 12.4480, 109.1670, "~35.000đ", 35000),
        TollBooth("bot_long_phuoc", "Trạm thu phí Cao tốc Long Thành – Dầu Giây", 10.7932, 106.8420, "~98.000đ", 98000),
        TollBooth("bot_trung_luong", "Trạm thu phí Cao tốc TP.HCM – Trung Lương", 10.6350, 106.4520, "~40.000đ", 40000),
        TollBooth("bot_phap_van", "Trạm thu phí Cao tốc Pháp Vân – Cầu Giẽ", 20.8920, 105.8620, "~45.000đ", 45000),
        TollBooth("bot_hai_van", "Trạm thu phí Hầm Hải Vân", 16.1780, 108.1310, "~110.000đ", 110000),
        TollBooth("bot_dn_qn", "Trạm thu phí Cao tốc Đà Nẵng – Quảng Ngãi", 15.6520, 108.3950, "~120.000đ", 120000),
        TollBooth("bot_nb_lc", "Trạm thu phí Cao tốc Nội Bài – Lào Cai", 21.3100, 105.5800, "~150.000đ", 150000),
        TollBooth("bot_hn_hp", "Trạm thu phí Cao tốc Hà Nội – Hải Phòng", 20.9220, 106.2480, "~210.000đ", 210000)
    )

    fun estimateRouteTolls(coords: List<Pair<Double, Double>>, vehicleGroup: Int = 1): Pair<Int, Int> {
        if (coords.size < 2) return 0 to 0
        val mult = when (vehicleGroup.coerceIn(1, 5)) {
            1 -> 1.0
            2 -> 1.4
            3 -> 2.0
            4 -> 2.8
            else -> 3.8
        }
        var count = 0
        var total = 0
        for (toll in nationwideTolls) {
            val d = minDistanceToRouteSegmentsMeters(toll.lat, toll.lon, coords)
            if (d <= 450.0) {
                count++
                val fee = ((toll.baseFeeGroup1Vnd * mult) / 1000.0).toInt() * 1000
                total += fee
            }
        }
        return count to total
    }

    private val localVietnamCatalog: List<SearchPlace> = listOf(
        SearchPlace("Phường Bảo An, Khánh Hòa", 11.5964, 108.9736, "Phan Rang – Tháp Chàm, Khánh Hòa"),
        SearchPlace("Đường 21 Tháng 8, Bảo An", 11.5958, 108.9730, "Phường Bảo An, Phan Rang – Tháp Chàm"),
        SearchPlace("Tháp Chàm (Ga Tháp Chàm)", 11.5996, 108.9585, "Phường Bảo An, Khánh Hòa"),
        SearchPlace("Tháp Po Klong Garai", 11.5988, 108.9476, "Phường Đô Vinh, Phan Rang – Tháp Chàm"),
        SearchPlace("Quảng trường 16 Tháng 4", 11.5648, 108.9912, "Phan Rang – Tháp Chàm, Khánh Hòa"),
        SearchPlace("Bệnh viện Đa khoa Ninh Thuận", 11.5738, 108.9838, "Phan Rang – Tháp Chàm, Khánh Hòa"),
        SearchPlace("Tòa nhà Bitexco Financial Tower", 10.7716, 106.7044, "Quận 1, TP. Hồ Chí Minh"),
        SearchPlace("Chợ Bến Thành", 10.7725, 106.6980, "Quận 1, TP. Hồ Chí Minh"),
        SearchPlace("Landmark 81", 10.7950, 106.7218, "Bình Thạnh, TP. Hồ Chí Minh"),
        SearchPlace("Trung tâm Phan Rang – Tháp Chàm", 11.5643, 108.9886, "Khánh Hòa"),
        SearchPlace("Biển Ninh Chữ", 11.5855, 109.0358, "Khánh Hòa"),
        SearchPlace("Vịnh Vĩnh Hy", 11.7195, 109.1965, "Khánh Hòa"),
        SearchPlace("Sân bay Quốc tế Cam Ranh", 11.9982, 109.2194, "Cam Ranh, Khánh Hòa"),
        SearchPlace("TP. Cam Ranh", 11.9214, 109.1591, "Khánh Hòa"),
        SearchPlace("TP. Nha Trang", 12.2388, 109.1967, "Khánh Hòa"),
        SearchPlace("TP. Đà Lạt", 11.9404, 108.4583, "Lâm Đồng"),
        SearchPlace("TP. Phan Thiết", 10.9289, 108.1021, "Bình Thuận"),
        SearchPlace("Mũi Né", 10.9333, 108.2833, "Bình Thuận"),
        SearchPlace("TP. Vũng Tàu", 10.3460, 107.0843, "Bà Rịa – Vũng Tàu"),
        SearchPlace("TP. Hồ Chí Minh (Quận 1)", 10.7756, 106.7019, "TP.HCM"),
        SearchPlace("Sân bay Tân Sơn Nhất", 10.8185, 106.6588, "TP.HCM"),
        SearchPlace("TP. Biên Hòa", 10.9574, 106.8427, "Đồng Nai"),
        SearchPlace("TP. Cần Thơ", 10.0452, 105.7469, "Miền Tây"),
        SearchPlace("Đảo Phú Quốc", 10.2899, 103.9840, "Kiên Giang"),
        SearchPlace("TP. Quy Nhơn", 13.7830, 109.2197, "Bình Định"),
        SearchPlace("TP. Tuy Hòa", 13.0955, 109.3209, "Phú Yên"),
        SearchPlace("TP. Đà Nẵng", 16.0544, 108.2022, "Miền Trung"),
        SearchPlace("Phố cổ Hội An", 15.8801, 108.3380, "Quảng Nam"),
        SearchPlace("TP. Huế", 16.4637, 107.5909, "Thừa Thiên Huế"),
        SearchPlace("TP. Vinh", 18.6796, 105.6813, "Nghệ An"),
        SearchPlace("Thủ đô Hà Nội (Hồ Gươm)", 21.0285, 105.8542, "Hà Nội"),
        SearchPlace("Sân bay Nội Bài", 21.2187, 105.8042, "Hà Nội"),
        SearchPlace("TP. Hải Phòng", 20.8449, 106.6881, "Hải Phòng"),
        SearchPlace("Vịnh Hạ Long", 20.9599, 107.0425, "Quảng Ninh"),
        SearchPlace("Sa Pa", 22.3364, 103.8438, "Lào Cai"),
        SearchPlace("TP. Buôn Ma Thuột", 12.6667, 108.0500, "Đắk Lắk"),
        SearchPlace("Quần đảo Hoàng Sa", 16.5333, 111.6167, "Huyện Hoàng Sa, TP. Đà Nẵng"),
        SearchPlace("Quần đảo Trường Sa", 8.6442, 111.9197, "Huyện Trường Sa, Khánh Hòa"),
        SearchPlace("TP. Hạ Long", 20.9599, 107.0425, "Quảng Ninh"),
        SearchPlace("TP. Ninh Bình", 20.2506, 105.9745, "Ninh Bình"),
        SearchPlace("TP. Thanh Hóa", 19.8067, 105.7852, "Thanh Hóa"),
        SearchPlace("TP. Đồng Hới", 17.4689, 106.6223, "Quảng Bình"),
        SearchPlace("TP. Pleiku", 13.9833, 108.0000, "Gia Lai"),
        SearchPlace("TP. Mỹ Tho", 10.3600, 106.3600, "Tiền Giang"),
        SearchPlace("TP. Rạch Giá", 10.0125, 105.0809, "Kiên Giang"),
        SearchPlace("TP. Cà Mau", 9.1769, 105.1524, "Cà Mau"),
        SearchPlace("TP. Thủ Dầu Một", 10.9804, 106.6519, "Bình Dương"),
        SearchPlace("TP. Tây Ninh", 11.3100, 106.0983, "Tây Ninh"),
        SearchPlace("TP. Thái Nguyên", 21.5672, 105.8252, "Thái Nguyên"),
        SearchPlace("TP. Lào Cai", 22.4856, 103.9707, "Lào Cai"),
        SearchPlace("TP. Điện Biên Phủ", 21.3860, 103.0230, "Điện Biên"),
        SearchPlace("TP. Hà Giang", 22.8233, 104.9836, "Hà Giang"),
        SearchPlace("TP. Lạng Sơn", 21.8537, 106.7615, "Lạng Sơn")
    )

    private fun stripAccents(input: String): String {
        val norm = Normalizer.normalize(input, Normalizer.Form.NFD)
        return norm.replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
            .lowercase()
    }

    fun inferSpeedLimitKmh(roadName: String, segmentSpeedKmh: Double = 50.0): Int {
        val r = roadName.lowercase()
        return when {
            r.contains("hà nội - hải phòng") || r.contains("hà nội – hải phòng") ||
                r.contains("long thành - dầu giây") || r.contains("long thành – dầu giây") ||
                r.contains("phan thiết - dầu giây") || r.contains("phan thiết – dầu giây") ||
                r.contains("đà nẵng - quảng ngãi") || r.contains("đà nẵng – quảng ngãi") ||
                r.contains("hạ long - vân đồn") || r.contains("vân đồn - móng cái") -> 120
            r.contains("pháp vân") || r.contains("cầu giẽ - ninh bình") ||
                r.contains("trung lương") || r.contains("nội bài - lào cai") ||
                r.contains("bến lức") || r.contains("đại lộ thăng long") -> 100
            r.contains("cam lâm") || r.contains("vĩnh hảo") || r.contains("mai sơn") ||
                r.contains("diễn châu") || r.contains("mỹ thuận") || r.contains("nha trang - cam lâm") -> 90
            r.contains("cam lộ - la sơn") || r.contains("la sơn - túy loan") -> 80
            r.contains("cao tốc") || r.contains("ct.") || r.contains("đct") -> when {
                segmentSpeedKmh >= 95.0 -> 120
                segmentSpeedKmh >= 80.0 -> 100
                else -> 90
            }
            r.contains("hầm") -> 60
            r.contains("quốc lộ") || r.contains("ql") -> when {
                segmentSpeedKmh >= 65.0 -> 90
                segmentSpeedKmh >= 45.0 -> 80
                else -> 60
            }
            r.contains("đại lộ") || r.contains("vành đai") || r.contains("xa lộ") -> when {
                segmentSpeedKmh >= 65.0 -> 80
                segmentSpeedKmh >= 45.0 -> 60
                else -> 50
            }
            r.contains("tỉnh lộ") || r.contains("đt") || r.contains("tl.") -> if (segmentSpeedKmh >= 42.0) 80 else 60
            r.contains("đường huyện") || r.contains("đh") || r.contains("hương lộ") || r.contains("hl") -> if (segmentSpeedKmh >= 38.0) 60 else 50
            r.contains("hẻm") || r.contains("ngõ") || r.contains("khu dân cư") -> 40
            r.contains("phố") || r.contains("đường") -> if (segmentSpeedKmh >= 48.0) 60 else 50
            segmentSpeedKmh >= 95.0 -> 100
            segmentSpeedKmh >= 75.0 -> 90
            segmentSpeedKmh >= 58.0 -> 80
            segmentSpeedKmh >= 45.0 -> 60
            else -> 50
        }
    }

    suspend fun searchAlongRoute(
        amenityTag: String,
        label: String,
        coords: List<Pair<Double, Double>>,
        curLat: Double,
        curLon: Double
    ): List<SearchPlace> = withContext(Dispatchers.IO) {
        if (coords.size < 2) return@withContext searchNearbyCategory(amenityTag, label, curLat, curLon)
        var nearestIdx = 0
        var bestD = Double.MAX_VALUE
        for (i in coords.indices) {
            val d = haversineMeters(curLat, curLon, coords[i].first, coords[i].second)
            if (d < bestD) {
                bestD = d
                nearestIdx = i
            }
        }
        val forwardCoords = coords.subList(nearestIdx, coords.size)
        if (forwardCoords.size < 2) return@withContext searchNearbyCategory(amenityTag, label, curLat, curLon)
        val targets = mutableListOf<Pair<Double, Double>>()
        val sampleDistances = listOf(2500.0, 7000.0, 15000.0)
        var acc = 0.0
        var sIdx = 0
        for (i in 0 until forwardCoords.lastIndex) {
            acc += haversineMeters(forwardCoords[i].first, forwardCoords[i].second, forwardCoords[i + 1].first, forwardCoords[i + 1].second)
            while (sIdx < sampleDistances.size && acc >= sampleDistances[sIdx]) {
                targets.add(forwardCoords[i + 1])
                sIdx++
            }
            if (sIdx >= sampleDistances.size) break
        }
        if (targets.isEmpty()) targets.add(forwardCoords[forwardCoords.size / 2])

        val seen = HashSet<String>()
        val collected = mutableListOf<Pair<SearchPlace, Double>>()
        for ((tLat, tLon) in targets) {
            val batch = searchNearbyCategory(amenityTag, label, tLat, tLon)
            for (p in batch) {
                val key = "${p.name}|${(p.lat * 1000).toInt()}|${(p.lon * 1000).toInt()}"
                if (!seen.add(key)) continue
                val distToForward = minDistanceToRouteSegmentsMeters(p.lat, p.lon, forwardCoords)
                if (distToForward <= 850.0) {
                    val fwdDistKm = haversineMeters(curLat, curLon, p.lat, p.lon) / 1000.0
                    val updated = p.copy(subtitle = String.format("Dọc tuyến · %.1f km phía trước", fwdDistKm))
                    collected.add(updated to fwdDistKm)
                }
            }
            if (collected.size >= 5) break
        }
        if (collected.isEmpty()) return@withContext searchNearbyCategory(amenityTag, label, curLat, curLon)
        collected.sortedBy { it.second }.map { it.first }
    }

    suspend fun searchNearbyCategory(
        amenityTag: String,
        label: String,
        lat: Double,
        lon: Double
    ): List<SearchPlace> = withContext(Dispatchers.IO) {
        runCatching {
            val query = "[out:json][timeout:8];node[\"amenity\"=\"$amenityTag\"](around:15000,$lat,$lon);out body 12;"
            val url = URL("https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(query, "UTF-8"))
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/1.3")
                connectTimeout = 5000
                readTimeout = 5000
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val elements = JSONObject(body).optJSONArray("elements") ?: return@withContext emptyList()
            val list = mutableListOf<SearchPlace>()
            for (i in 0 until elements.length()) {
                val el = elements.getJSONObject(i)
                val pLat = el.optDouble("lat", Double.NaN)
                val pLon = el.optDouble("lon", Double.NaN)
                if (pLat.isNaN() || pLon.isNaN()) continue
                val tags = el.optJSONObject("tags")
                val name = tags?.optString("name", "")?.takeIf { it.isNotBlank() } ?: label
                val distKm = haversineMeters(lat, lon, pLat, pLon) / 1000.0
                list.add(SearchPlace(name, pLat, pLon, String.format("Cách %.1f km", distKm)))
            }
            list.sortedBy { haversineMeters(lat, lon, it.lat, it.lon) }
        }.getOrDefault(emptyList())
    }

    private fun searchGoongPlaces(query: String, nearLat: Double, nearLon: Double, apiKey: String): List<SearchPlace> {
        val key = apiKey.trim()
        if (key.isBlank()) return emptyList()
        return runCatching {
            val enc = URLEncoder.encode(query, "UTF-8")
            val acUrl = URL("https://rsapi.goong.io/Place/AutoComplete?api_key=$key&input=$enc&location=$nearLat,$nearLon&radius=50&limit=8")
            val conn = (acUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1800
                readTimeout = 2000
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val preds = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optJSONArray("predictions") ?: return emptyList()
            val out = mutableListOf<SearchPlace>()
            val limit = minOf(preds.length(), 5)
            for (i in 0 until limit) {
                val p = preds.getJSONObject(i)
                val pid = p.optString("place_id")
                val desc = p.optString("description")
                if (pid.isBlank()) continue
                val dUrl = URL("https://rsapi.goong.io/Place/Detail?place_id=$pid&api_key=$key")
                val dConn = (dUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 1500
                    readTimeout = 1800
                }
                if (dConn.responseCode in 200..299) {
                    val res = JSONObject(dConn.inputStream.bufferedReader().use { it.readText() }).optJSONObject("result")
                    val loc = res?.optJSONObject("geometry")?.optJSONObject("location")
                    val lat = loc?.optDouble("lat", Double.NaN) ?: Double.NaN
                    val lon = loc?.optDouble("lng", Double.NaN) ?: Double.NaN
                    if (!lat.isNaN() && !lon.isNaN()) {
                        val name = res?.optString("name")?.ifBlank { desc } ?: desc
                        out.add(SearchPlace(name, lat, lon, desc))
                    }
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    private suspend fun queryOnlineOnce(rawTerm: String, nearLat: Double, nearLon: Double): List<SearchPlace> = coroutineScope {
        val enc = URLEncoder.encode(rawTerm, "UTF-8")
        val photonJob = async {
            val list = mutableListOf<SearchPlace>()
            for (useBbox in listOf(true, false)) {
                if (list.isNotEmpty()) break
                runCatching {
                    val bboxPart = if (useBbox) "&bbox=102.14,8.18,114.50,23.39" else ""
                    val photonUrl = URL("https://photon.komoot.io/api/?q=$enc&lat=$nearLat&lon=$nearLon$bboxPart&limit=12")
                    val conn = (photonUrl.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "LaiXeVietNav/2.25 (Android)")
                        setRequestProperty("Accept", "application/json")
                        connectTimeout = 3500
                        readTimeout = 4500
                    }
                    if (conn.responseCode !in 200..299) return@runCatching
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
                        val house = props.optString("housenumber", "").trim()
                        val street = props.optString("street", "").trim()
                        val rawName = props.optString("name", "").trim()
                        val title = when {
                            rawName.isNotBlank() -> rawName
                            house.isNotBlank() && street.isNotBlank() -> "$house $street"
                            street.isNotBlank() -> street
                            else -> "Địa điểm"
                        }
                        val distKm = haversineMeters(nearLat, nearLon, lat, lon) / 1000.0
                        val sub = listOfNotNull(
                            street.takeIf { it.isNotBlank() && it != title },
                            props.optString("district", "").takeIf { it.isNotBlank() },
                            props.optString("city", "").takeIf { it.isNotBlank() },
                            props.optString("state", "").takeIf { it.isNotBlank() },
                            String.format("Cách %.1f km", distKm)
                        ).distinct().joinToString(" · ")
                        list.add(SearchPlace(name = title, lat = lat, lon = lon, subtitle = sub))
                    }
                }
            }
            list
        }

        val lonMin = nearLon - 0.45
        val lonMax = nearLon + 0.45
        val latMin = nearLat - 0.45
        val latMax = nearLat + 0.45
        val localNomJob = async {
            val list = mutableListOf<SearchPlace>()
            runCatching {
                val nomUrl = URL(
                    "https://nominatim.openstreetmap.org/search?format=json&countrycodes=vn&accept-language=vi&addressdetails=1&dedupe=1&bounded=1&viewbox=$lonMin,$latMax,$lonMax,$latMin&limit=10&q=$enc"
                )
                val conn = (nomUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "LaiXeVietNav/2.59 (contact@laixeviet.vn)")
                    setRequestProperty("Accept", "application/json")
                    connectTimeout = 3000
                    readTimeout = 4000
                }
                if (conn.responseCode !in 200..299) return@runCatching
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val parts = obj.optString("display_name").split(",").map { it.trim() }.filter { it.isNotBlank() }
                    val title = parts.firstOrNull() ?: "Địa điểm"
                    val pLat = obj.getString("lat").toDouble()
                    val pLon = obj.getString("lon").toDouble()
                    val distKm = haversineMeters(nearLat, nearLon, pLat, pLon) / 1000.0
                    val sub = (parts.drop(1).take(2) + String.format("Cách %.1f km", distKm)).joinToString(" · ")
                    list.add(SearchPlace(title, pLat, pLon, sub))
                }
            }
            list
        }

        val nomJob = async {
            val list = mutableListOf<SearchPlace>()
            runCatching {
                val nomUrl = URL(
                    "https://nominatim.openstreetmap.org/search?format=json&countrycodes=vn&accept-language=vi&addressdetails=1&dedupe=1&bounded=0&viewbox=$lonMin,$latMax,$lonMax,$latMin&limit=15&q=$enc"
                )
                val conn = (nomUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "LaiXeVietNav/2.59 (contact@laixeviet.vn)")
                    setRequestProperty("Accept", "application/json")
                    connectTimeout = 3500
                    readTimeout = 4500
                }
                if (conn.responseCode !in 200..299) return@runCatching
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val parts = obj.optString("display_name").split(",").map { it.trim() }.filter { it.isNotBlank() }
                    val title = parts.firstOrNull() ?: "Địa điểm"
                    val pLat = obj.getString("lat").toDouble()
                    val pLon = obj.getString("lon").toDouble()
                    val distKm = haversineMeters(nearLat, nearLon, pLat, pLon) / 1000.0
                    val sub = (parts.drop(1).take(2) + String.format("Cách %.1f km", distKm)).joinToString(" · ")
                    list.add(SearchPlace(title, pLat, pLon, sub))
                }
            }
            list
        }

        localNomJob.await() + photonJob.await() + nomJob.await()
    }

    suspend fun searchVietnamPlaces(
        query: String,
        nearLat: Double = 16.0544,
        nearLon: Double = 108.2022,
        goongApiKey: String = ""
    ): List<SearchPlace> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()

        // Hỗ trợ dán trực tiếp tọa độ lat, lon (như bản đồ số)
        val coordRegex = "^\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)\\s*$".toRegex()
        coordRegex.matchEntire(q)?.let { m ->
            val pLat = m.groupValues[1].toDoubleOrNull()
            val pLon = m.groupValues[2].toDoubleOrNull()
            if (pLat != null && pLon != null && pLat in -90.0..90.0 && pLon in -180.0..180.0) {
                return@withContext listOf(SearchPlace("Tọa độ: $pLat, $pLon", pLat, pLon, "Điểm tọa độ GPS"))
            }
        }

        val qNorm = stripAccents(q)
        val localMatches = localVietnamCatalog.filter {
            stripAccents(it.name).contains(qNorm) || stripAccents(it.subtitle).contains(qNorm)
        }
        val cacheKey = "${qNorm}_${(nearLat * 100).toInt()}_${(nearLon * 100).toInt()}"
        searchCache[cacheKey]?.let { return@withContext it }

        if (goongApiKey.isNotBlank()) {
            val goongResults = searchGoongPlaces(q, nearLat, nearLon, goongApiKey)
            if (goongResults.isNotEmpty()) {
                val merged = (goongResults + localMatches)
                    .distinctBy { "${it.name}|${(it.lat * 1000).toInt()}" }
                    .sortedBy { haversineMeters(nearLat, nearLon, it.lat, it.lon) }
                searchCache[cacheKey] = merged
                return@withContext merged
            }
        }

        var onlineResults = queryOnlineOnce(q, nearLat, nearLon)
        if (onlineResults.isEmpty()) {
            val commaParts = q.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val simplified = q
                .replace(Regex("^(số|so|nhà|nha)\\s+\\d+[a-zA-Z0-9/-]*\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("^(đường|duong|phố|pho|hẻm|hem|ngõ|ngo)\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
            val retryQueries = buildList {
                if (simplified.isNotBlank() && simplified != q) add(simplified)
                if (commaParts.size >= 2) {
                    add("${commaParts.first()}, ${commaParts.last()}")
                    add(commaParts.drop(1).joinToString(", "))
                }
                if (q.contains(" ") && commaParts.size == 1) {
                    val words = q.split(Regex("\\s+")).filter { it.isNotBlank() }
                    if (words.size >= 3) add(words.drop(1).joinToString(" "))
                }
            }.distinct()
            for (rq in retryQueries) {
                onlineResults = queryOnlineOnce(rq, nearLat, nearLon)
                if (onlineResults.isNotEmpty()) break
            }
        }

        fun stripAdminPrefix(s: String): String {
            var out = s.trim()
            val prefs = listOf("tp. ", "tp ", "thanh pho ", "tinh ", "quan ", "huyen ", "phuong ", "xa ", "thi xa ", "thi tran ", "thu do ")
            for (pr in prefs) {
                if (out.startsWith(pr)) {
                    out = out.substring(pr.length).trim()
                }
            }
            return out
        }
        val qCore = stripAdminPrefix(qNorm)
        val ranked = (onlineResults + localMatches)
            .distinctBy { "${stripAccents(it.name)}_${(it.lat * 200).toInt()}_${(it.lon * 200).toInt()}" }
            .sortedBy { place ->
                val pNorm = stripAccents(place.name)
                val pCore = stripAdminPrefix(pNorm).substringBefore(" (").trim()
                val exactTieBreakMeters = if (pCore == qCore || pNorm == qNorm) -50.0 else 0.0
                haversineMeters(nearLat, nearLon, place.lat, place.lon) + exactTieBreakMeters
            }
            .take(12)
        if (ranked.isNotEmpty()) {
            if (searchCache.size > 40) searchCache.clear()
            searchCache[cacheKey] = ranked
        }
        ranked
    }

    private fun parseOsrmResponse(body: String, destName: String, toLat: Double, toLon: Double): List<NavRoute> {
        val root = JSONObject(body)
        if (root.optString("code", "Ok") != "Ok") return emptyList()
        val routesArr = root.optJSONArray("routes") ?: return emptyList()
        val out = mutableListOf<NavRoute>()

        for (rIdx in 0 until routesArr.length().coerceAtMost(3)) {
            val routeObj = routesArr.getJSONObject(rIdx)
            val coordsArr = routeObj.getJSONObject("geometry").getJSONArray("coordinates")
            val coords = List(coordsArr.length()) { i ->
                val pt = coordsArr.getJSONArray(i)
                pt.getDouble(1) to pt.getDouble(0)
            }
            if (coords.size < 2) continue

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
                        val exitNum = man.optInt("exit", 0)
                        val bearingBefore = man.optDouble("bearing_before", 0.0)
                        val bearingAfter = man.optDouble("bearing_after", 0.0)
                        val rawRoad = st.optString("name", "")
                        val road = rawRoad.ifBlank { "Đường phía trước" }
                        if (rawRoad.isNotBlank() && !majorRoads.contains(rawRoad) && majorRoads.size < 4) {
                            majorRoads.add(rawRoad)
                        }
                        val dist = st.optDouble("distance", 0.0).roundToInt()
                        val dur = st.optDouble("duration", 1.0).coerceAtLeast(1.0)
                        val avgSpd = (dist / dur) * 3.6
                        val parsedLanes = mutableListOf<LaneInfo>()
                        val interArr = st.optJSONArray("intersections")
                        val branchesDeg = mutableListOf<Float>()
                        var chosenDeg: Float? = null
                        val isRoundaboutStep = type in listOf("roundabout", "rotary", "roundabout turn", "exit roundabout", "exit rotary")
                        if (interArr != null && interArr.length() > 0) {
                            val inter0 = interArr.getJSONObject(0)
                            val lanesArr = inter0.optJSONArray("lanes")
                            if (lanesArr != null) {
                                for (li in 0 until lanesArr.length()) {
                                    val laneObj = lanesArr.getJSONObject(li)
                                    val indsArr = laneObj.optJSONArray("indications")
                                    val inds = if (indsArr != null) List(indsArr.length()) { k -> indsArr.getString(k) } else emptyList()
                                    parsedLanes.add(LaneInfo(inds, laneObj.optBoolean("valid", false)))
                                }
                            }
                            if (isRoundaboutStep) {
                                val chosenRel = ((bearingAfter - bearingBefore + 540.0) % 360.0 - 180.0).toFloat()
                                chosenDeg = chosenRel
                                for (ii in 0 until interArr.length()) {
                                    val interObj = interArr.getJSONObject(ii)
                                    val bArr = interObj.optJSONArray("bearings") ?: continue
                                    val inI = interObj.optInt("in", -1)
                                    for (bi in 0 until bArr.length()) {
                                        if (bi == inI) continue
                                        val rel = ((bArr.getDouble(bi) - bearingBefore + 540.0) % 360.0 - 180.0).toFloat()
                                        if (branchesDeg.none { kotlin.math.abs((it - rel + 540f) % 360f - 180f) < 22f }) {
                                            branchesDeg.add(rel)
                                        }
                                    }
                                }
                                if (branchesDeg.none { kotlin.math.abs((it - chosenRel + 540f) % 360f - 180f) < 22f }) {
                                    branchesDeg.add(chosenRel)
                                }
                            } else {
                                val bArr = inter0.optJSONArray("bearings")
                                val inI = inter0.optInt("in", -1)
                                val outI = inter0.optInt("out", -1)
                                val fwdRef = if (inI >= 0 && bArr != null && inI < bArr.length()) {
                                    (bArr.getDouble(inI) + 180.0) % 360.0
                                } else {
                                    bearingBefore
                                }
                                if (bArr != null) {
                                    for (bi in 0 until bArr.length()) {
                                        if (bi == inI) continue
                                        val rel = ((bArr.getDouble(bi) - fwdRef + 540.0) % 360.0 - 180.0).toFloat()
                                        branchesDeg.add(rel)
                                    }
                                }
                                chosenDeg = if (outI >= 0 && bArr != null && outI < bArr.length()) {
                                    ((bArr.getDouble(outI) - fwdRef + 540.0) % 360.0 - 180.0).toFloat()
                                } else {
                                    ((bearingAfter - bearingBefore + 540.0) % 360.0 - 180.0).toFloat()
                                }
                            }
                        } else if (isRoundaboutStep) {
                            chosenDeg = ((bearingAfter - bearingBefore + 540.0) % 360.0 - 180.0).toFloat()
                        }
                        stepsList.add(
                            RouteStep(
                                instruction = translateManeuver(type, mod, road, exitNum),
                                roadName = road,
                                distanceMeters = dist,
                                lat = loc.getDouble(1),
                                lon = loc.getDouble(0),
                                speedLimitKmh = inferSpeedLimitKmh(road, avgSpd),
                                lanes = parsedLanes,
                                maneuverType = type,
                                maneuverModifier = mod,
                                roundaboutExit = exitNum,
                                relativeBranchesDeg = branchesDeg,
                                chosenExitDeg = chosenDeg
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
        return out
    }

    private fun rankAndLabelRoutes(
        routes: List<NavRoute>,
        avoidTolls: Boolean,
        avoidMotorways: Boolean,
        isMotorbike: Boolean = false,
        isHeavyTruck: Boolean = false
    ): List<NavRoute> {
        if (routes.isEmpty()) return routes
        val deduped = mutableListOf<NavRoute>()
        for (r in routes) {
            val isDup = deduped.any { ex ->
                kotlin.math.abs(ex.totalDistanceMeters - r.totalDistanceMeters) < 200 &&
                    kotlin.math.abs(ex.totalDurationSec - r.totalDurationSec) < 25
            }
            if (!isDup) deduped.add(r)
        }
        val cal = java.util.Calendar.getInstance()
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val min = cal.get(java.util.Calendar.MINUTE)
        val totalMin = hour * 60 + min
        val isPeak = totalMin in (7 * 60)..(9 * 60) || totalMin in (16 * 60 + 30)..(19 * 60)

        val scored = deduped.map { r ->
            val summaryLow = r.summaryRoads.lowercase()
            val hasHighway = "cao tốc" in summaryLow || "ct." in summaryLow || "đct" in summaryLow
            val hasNational = "quốc lộ" in summaryLow || "ql" in summaryLow || "đại lộ" in summaryLow || "vành đai" in summaryLow
            val tollHits = nationwideTolls.count { toll ->
                minDistanceToRouteSegmentsMeters(toll.lat, toll.lon, r.coordinates) <= 120.0
            }
            val camHits = VietnamSafetyCatalog.nationwidePoints.count { pt ->
                pt.category != SafetyCategory.BIEN_BAO &&
                    minDistanceToRouteSegmentsMeters(pt.lat, pt.lon, r.coordinates) <= 90.0
            }
            val avgSpeedKmh = if (r.totalDurationSec > 0) (r.totalDistanceMeters / 1000.0) / (r.totalDurationSec / 3600.0) else 35.0
            val turnWeight = when {
                isHeavyTruck -> if (isPeak) 28.0 else 18.0
                isPeak -> 18.0
                else -> 10.0
            }
            val turnPenalty = r.steps.size * turnWeight
            val tollPenalty = if (avoidTolls) tollHits * 900.0 else tollHits * 50.0
            val highwayBonus = when {
                isMotorbike && hasHighway -> 1800.0
                avoidMotorways && hasHighway -> 1400.0
                isHeavyTruck && hasHighway -> -240.0
                isHeavyTruck && hasNational -> -140.0
                hasHighway -> -120.0
                hasNational -> -70.0
                else -> 0.0
            }
            val flowBonus = -(avgSpeedKmh.coerceIn(15.0, 90.0) - 35.0) * 2.5
            val score = r.totalDurationSec + turnPenalty + tollPenalty + highwayBonus + flowBonus
            Triple(r, score, Triple(tollHits, camHits, hasHighway || hasNational))
        }.sortedBy { it.second }

        val minDist = scored.minOf { it.first.totalDistanceMeters }
        return scored.mapIndexed { idx, (route, _, meta) ->
            val (tolls, cams, isMajorRoad) = meta
            val smartLabel = when {
                idx == 0 && isMotorbike -> "🏍️ Tối ưu xe máy (Tránh cao tốc)"
                idx == 0 && isHeavyTruck && isMajorRoad -> "🚛 Tối ưu xe tải (Đường lớn · Ít rẽ)"
                idx == 0 && isMajorRoad && tolls == 0 -> "⚡ Tối ưu thực tế (Đường lớn · Không phí)"
                idx == 0 && isPeak -> "⚡ Nhanh & Thông minh nhất"
                idx == 0 -> "⚡ Tuyến thông minh nhất (${route.steps.size} ngã rẽ)"
                tolls == 0 && scored.first().third.first > 0 -> "🆓 Tránh trạm thu phí BOT"
                route.totalDistanceMeters == minDist -> "📏 Tuyến ngắn nhất"
                cams <= scored.first().third.second && isMajorRoad -> "🛣️ Đường lớn · Ít camera/rẽ"
                else -> "🔀 Tuyến thay thế $idx (${route.steps.size} ngã rẽ)"
            }
            route.copy(routeLabel = smartLabel)
        }
    }

    private fun queryOsrmUrl(urlStr: String, destName: String, toLat: Double, toLon: Double): List<NavRoute> {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/1.5")
                connectTimeout = 2200
                readTimeout = 3200
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            parseOsrmResponse(body, destName, toLat, toLon)
        }.getOrDefault(emptyList())
    }

    suspend fun fetchRoadRoutes(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
        destName: String,
        avoidTolls: Boolean = false,
        avoidMotorways: Boolean = false,
        isMotorbike: Boolean = false,
        isHeavyTruck: Boolean = false
    ): List<NavRoute> = withContext(Dispatchers.IO) {
        val rKey = "${(fromLat * 500).toInt()}_${(fromLon * 500).toInt()}_${(toLat * 500).toInt()}_${(toLon * 500).toInt()}_${avoidTolls}_${avoidMotorways}_${isMotorbike}_${isHeavyTruck}"
        routeCache[rKey]?.let { return@withContext it }
        val excludes = buildList {
            if (avoidTolls) add("toll")
            if (avoidMotorways) add("motorway")
        }
        val excludeParam = if (excludes.isNotEmpty()) "&exclude=${excludes.joinToString(",")}" else ""
        val endpoints = buildList {
            add("https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true&annotations=speed&alternatives=3$excludeParam")
            if (excludeParam.isNotEmpty()) {
                add("https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true&annotations=speed&alternatives=3")
            }
            add("https://routing.openstreetmap.de/routed-car/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true&annotations=speed&alternatives=3$excludeParam")
            if (excludeParam.isNotEmpty()) {
                add("https://routing.openstreetmap.de/routed-car/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true&annotations=speed&alternatives=3")
            }
        }

        for (ep in endpoints) {
            val res = queryOsrmUrl(ep, destName, toLat, toLon).toMutableList()
            if (res.isNotEmpty()) {
                if (res.size < 2) {
                    val baseDist = res[0].totalDistanceMeters.toDouble().coerceAtLeast(1000.0)
                    val baseDur = res[0].totalDurationSec.toDouble().coerceAtLeast(60.0)
                    val smartAltUrls = buildList {
                        if (!avoidTolls) {
                            add("https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true&annotations=speed&exclude=toll")
                        }
                        val baseCoords = res[0].coordinates
                        val mid = baseCoords.getOrNull(baseCoords.size / 2) ?: ((fromLat + toLat) / 2.0 to (fromLon + toLon) / 2.0)
                        val offsetMeters = (baseDist * 0.035).coerceIn(600.0, 4000.0)
                        val brg = bearingBetween(fromLat, fromLon, toLat, toLon)
                        val rad = Math.toRadians(brg + 90.0)
                        val vLat = mid.first + (offsetMeters * cos(rad)) / 111320.0
                        val vLon = mid.second + (offsetMeters * sin(rad)) / (111320.0 * cos(Math.toRadians(mid.first)).coerceAtLeast(0.2))
                        add("https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$vLon,$vLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true&annotations=speed")
                    }
                    val altRoutes = coroutineScope {
                        smartAltUrls.map { u ->
                            async { queryOsrmUrl(u, destName, toLat, toLon).firstOrNull() }
                        }.mapNotNull { it.await() }
                    }
                    for (alt in altRoutes) {
                        val reasonable = alt.totalDistanceMeters <= baseDist * 1.40 && alt.totalDurationSec <= baseDur * 1.50
                        val isDup = res.any { existing ->
                            kotlin.math.abs(existing.totalDistanceMeters - alt.totalDistanceMeters) < 250 &&
                                kotlin.math.abs(existing.totalDurationSec - alt.totalDurationSec) < 30
                        }
                        if (reasonable && !isDup && res.size < 3) {
                            res.add(alt)
                        }
                    }
                }
                val finalRoutes = rankAndLabelRoutes(res, avoidTolls, avoidMotorways, isMotorbike, isHeavyTruck)
                if (routeCache.size > 20) routeCache.clear()
                routeCache[rKey] = finalRoutes
                return@withContext finalRoutes
            }
        }

        val totalDist = haversineMeters(fromLat, fromLon, toLat, toLon).roundToInt().coerceAtLeast(500)
        val stepsCount = 30
        val pts = (0..stepsCount).map { i ->
            val t = i.toDouble() / stepsCount
            (fromLat + (toLat - fromLat) * t) to (fromLon + (toLon - fromLon) * t)
        }
        listOf(
            NavRoute(
                routeLabel = "Tuyến ngoại tuyến (Chưa tải được bản đồ đường)",
                summaryRoads = "Đang dùng hướng tuyến tạm",
                destinationName = destName,
                destLat = toLat,
                destLon = toLon,
                totalDistanceMeters = totalDist,
                totalDurationSec = (totalDist / 14).coerceAtLeast(60),
                coordinates = pts,
                segmentSpeedsKmh = List(stepsCount) { 60.0 },
                steps = listOf(
                    RouteStep("Đi thẳng hướng $destName", "Đang chờ kết nối mạng", totalDist, toLat, toLon, 60)
                )
            )
        )
    }

    suspend fun fetchRoadRouteVia(
        fromLat: Double,
        fromLon: Double,
        viaLat: Double,
        viaLon: Double,
        toLat: Double,
        toLon: Double,
        destName: String,
        avoidTolls: Boolean = false,
        avoidMotorways: Boolean = false
    ): NavRoute? = withContext(Dispatchers.IO) {
        val excludes = buildList {
            if (avoidTolls) add("toll")
            if (avoidMotorways) add("motorway")
        }
        val excludeParam = if (excludes.isNotEmpty()) "&exclude=${excludes.joinToString(",")}" else ""
        val endpoints = listOf(
            "https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$viaLon,$viaLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true&annotations=speed$excludeParam",
            "https://routing.openstreetmap.de/routed-car/route/v1/driving/$fromLon,$fromLat;$viaLon,$viaLat;$toLon,$toLat?overview=full&geometries=geojson&steps=true&annotations=speed$excludeParam"
        )
        for (ep in endpoints) {
            val res = queryOsrmUrl(ep, destName, toLat, toLon)
            if (res.isNotEmpty()) {
                val r = res.first()
                return@withContext r.copy(routeLabel = "Tuyến tự chọn · ${r.summaryRoads}")
            }
        }
        null
    }

    fun extractRouteTrafficSigns(route: NavRoute): List<SafetyPoint> {
        val out = mutableListOf<SafetyPoint>()
        val routeTag = "${route.destinationName.hashCode()}_${route.totalDistanceMeters}_${route.steps.size}"
        var lastLimit = route.steps.firstOrNull()?.speedLimitKmh ?: 50
        route.steps.forEachIndexed { idx, st ->
            val rn = st.roadName.lowercase()
            if (idx > 0 && st.speedLimitKmh != lastLimit) {
                val title = when {
                    st.speedLimitKmh <= 60 && lastLimit > 60 -> "🏘️ Sắp vào khu dân cư (${st.speedLimitKmh} km/h)"
                    st.speedLimitKmh >= 70 && lastLimit <= 60 -> "🛣️ Hết khu dân cư (${st.speedLimitKmh} km/h)"
                    else -> "🛑 Giới hạn tốc độ ${st.speedLimitKmh} km/h"
                }
                lastLimit = st.speedLimitKmh
                out.add(
                    SafetyPoint(
                        id = "route_sign_${routeTag}_$idx",
                        title = title,
                        lat = st.lat,
                        lon = st.lon,
                        bearingDeg = 0.0,
                        speedLimitKmh = st.speedLimitKmh,
                        category = SafetyCategory.BIEN_BAO
                    )
                )
            }
            if (st.speedLimitKmh >= 80 && idx % 4 == 1) {
                out.add(
                    SafetyPoint(
                        id = "route_dist_${routeTag}_$idx",
                        title = "📏 Đoạn đường đo khoảng cách an toàn (${safeFollowingDistanceMeters(st.speedLimitKmh)}m)",
                        lat = st.lat,
                        lon = st.lon,
                        bearingDeg = 0.0,
                        speedLimitKmh = st.speedLimitKmh,
                        category = SafetyCategory.BIEN_BAO
                    )
                )
            } else if ("cầu" in rn || "đèo" in rn || "hầm" in rn) {
                out.add(
                    SafetyPoint(
                        id = "route_nopass_${routeTag}_$idx",
                        title = "⚠️ Đoạn đường cấm vượt (${st.roadName})",
                        lat = st.lat,
                        lon = st.lon,
                        bearingDeg = 0.0,
                        speedLimitKmh = st.speedLimitKmh,
                        category = SafetyCategory.BIEN_BAO
                    )
                )
            }
        }
        return out
    }

    private val overpassEndpoints = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter"
    )

    private fun queryOverpassWithFallback(query: String, timeoutMs: Int = 6000): String? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        for (ep in overpassEndpoints) {
            val body = runCatching {
                val url = URL("$ep?data=$encoded")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "LaiXeVietNav/2.10")
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                }
                if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else null
            }.getOrNull()
            if (!body.isNullOrBlank()) return body
        }
        return null
    }

    private fun parseOsmMaxSpeed(raw: String): Int? {
        val s = raw.trim().lowercase()
        if (s.isBlank()) return null
        if ("urban" in s) return 50
        if ("rural" in s) return 80
        if ("motorway" in s) return 120
        val firstPart = s.split(";", ",", "|").firstOrNull()?.trim().orEmpty()
        return firstPart.filter { it.isDigit() }.toIntOrNull()?.takeIf { it in 20..120 }
    }

    suspend fun reverseGeocodeAddress(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        runCatching {
            val nomUrl = URL(
                "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lon&accept-language=vi&addressdetails=1&zoom=18"
            )
            val conn = (nomUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/2.59 (contact@laixeviet.vn)")
                setRequestProperty("Accept", "application/json")
                connectTimeout = 2800
                readTimeout = 3500
            }
            if (conn.responseCode in 200..299) {
                val obj = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val addr = obj.optJSONObject("address")
                if (addr != null) {
                    val house = addr.optString("house_number", "").trim()
                    val road = addr.optString("road", "").ifBlank { addr.optString("pedestrian", "") }.trim()
                    val streetPart = when {
                        house.isNotBlank() && road.isNotBlank() -> "$house $road"
                        road.isNotBlank() -> road
                        else -> ""
                    }
                    val ward = addr.optString("suburb", "")
                        .ifBlank { addr.optString("quarter", "") }
                        .ifBlank { addr.optString("village", "") }
                        .ifBlank { addr.optString("town", "") }.trim()
                    val district = addr.optString("city_district", "")
                        .ifBlank { addr.optString("county", "") }
                        .ifBlank { addr.optString("city", "") }
                        .ifBlank { addr.optString("state", "") }.trim()
                    val joined = listOf(streetPart, ward, district).filter { it.isNotBlank() }.distinct().joinToString(", ")
                    if (joined.isNotBlank()) return@withContext joined
                }
                val disp = obj.optString("display_name", "").split(",").map { it.trim() }.filter { it.isNotBlank() }
                if (disp.isNotEmpty()) return@withContext disp.take(3).joinToString(", ")
            }
        }
        runCatching {
            val pUrl = URL("https://photon.komoot.io/reverse?lat=$lat&lon=$lon")
            val conn = (pUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/2.59 (Android)")
                connectTimeout = 2500
                readTimeout = 3000
            }
            if (conn.responseCode in 200..299) {
                val feat = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    .optJSONArray("features")?.optJSONObject(0)
                val props = feat?.optJSONObject("properties")
                if (props != null) {
                    val parts = listOf(
                        props.optString("street", "").ifBlank { props.optString("name", "") }.trim(),
                        props.optString("district", "").ifBlank { props.optString("city", "") }.trim(),
                        props.optString("state", "").trim()
                    ).filter { it.isNotBlank() }.distinct()
                    if (parts.isNotEmpty()) return@withContext parts.joinToString(", ")
                }
            }
        }
        null
    }

    suspend fun fetchCurrentRoadInfo(lat: Double, lon: Double, expectedRoadName: String = ""): RoadSpeedInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val queryClose = "[out:json][timeout:5];way(around:28,$lat,$lon)[\"highway\"];out tags geom 15;"
            var body = queryOverpassWithFallback(queryClose, timeoutMs = 4500)
            var elements = body?.let { JSONObject(it).optJSONArray("elements") }
            if (elements == null || elements.length() == 0) {
                val queryWide = "[out:json][timeout:5];way(around:50,$lat,$lon)[\"highway\"];out tags geom 15;"
                body = queryOverpassWithFallback(queryWide, timeoutMs = 4500)
                elements = body?.let { JSONObject(it).optJSONArray("elements") }
            }
            if (elements == null || elements.length() == 0) return@withContext null

            val ignoredWays = setOf("footway", "path", "cycleway", "steps", "pedestrian", "track", "bridleway", "corridor")
            val priority = listOf("motorway", "trunk", "primary", "secondary", "tertiary", "unclassified", "residential", "motorway_link", "trunk_link", "primary_link", "living_street", "service")
            val expNorm = normalizeForSearch(expectedRoadName)
            var bestTags: JSONObject? = null
            var bestScore = Double.MAX_VALUE
            for (i in 0 until elements.length()) {
                val el = elements.getJSONObject(i)
                val tags = el.optJSONObject("tags") ?: continue
                val hw = tags.optString("highway", "")
                if (hw in ignoredWays) continue
                val geomArr = el.optJSONArray("geometry")
                var distMeters = 15.0
                if (geomArr != null && geomArr.length() >= 2) {
                    val pts = ArrayList<Pair<Double, Double>>(geomArr.length())
                    for (g in 0 until geomArr.length()) {
                        val pt = geomArr.getJSONObject(g)
                        pts.add(pt.getDouble("lat") to pt.getDouble("lon"))
                    }
                    distMeters = minDistanceToRouteSegmentsMeters(lat, lon, pts)
                }
                val baseRank = priority.indexOf(hw).let { if (it >= 0) it.toDouble() else 20.0 }
                val candName = tags.optString("name:vi").ifBlank { tags.optString("name").ifBlank { tags.optString("ref") } }
                val candNorm = normalizeForSearch(candName)
                val nameBonus = if (expNorm.length >= 3 && candNorm.isNotEmpty() && (candNorm.contains(expNorm) || expNorm.contains(candNorm))) -8.0 else 0.0
                val hasMax = if (tags.has("maxspeed") || tags.has("maxspeed:forward")) -1.0 else 0.0
                val score = distMeters * 0.65 + baseRank * 1.4 + nameBonus + hasMax
                if (score < bestScore) {
                    bestScore = score
                    bestTags = tags
                }
            }
            val tags = bestTags ?: return@withContext null
            val hw = tags.optString("highway", "")
            val roadName = tags.optString("name:vi").ifBlank {
                tags.optString("name").ifBlank {
                    tags.optString("ref").ifBlank { "Đường bộ Việt Nam" }
                }
            }
            val rawMax = tags.optString("maxspeed").ifBlank { tags.optString("maxspeed:forward") }
            val explicitMax = parseOsmMaxSpeed(rawMax)
            val lanes = tags.optString("lanes", "").toIntOrNull() ?: 2
            val isOneway = tags.optString("oneway", "") == "yes"
            val isDual = tags.optString("dual_carriageway", "") == "yes" ||
                tags.optString("divider", "") == "yes" ||
                isOneway ||
                lanes >= 4
            val isTunnel = tags.optString("tunnel", "") == "yes"
            val zone = (tags.optString("maxspeed:type", "") + " " + tags.optString("zone:traffic", "") + " " + rawMax).lowercase()
            val rnLower = roadName.lowercase()
            val isUrban = "urban" in zone || "vn:urban" in zone ||
                hw in listOf("residential", "living_street") ||
                (hw in listOf("secondary", "tertiary") && (rnLower.startsWith("phố ") || rnLower.contains("quận ") || rnLower.contains("phường ")))

            val limit = explicitMax ?: when {
                isTunnel -> if (isUrban && !isDual) 50 else 60
                hw == "motorway" -> {
                    val known = inferSpeedLimitKmh(roadName, if (isOneway && lanes >= 3) 110.0 else 90.0)
                    when {
                        known in listOf(80, 90, 100, 120) && roadName != "Đường bộ Việt Nam" -> known
                        isOneway && lanes >= 3 -> 120
                        isOneway || lanes >= 4 -> 100
                        else -> 90
                    }
                }
                hw in listOf("motorway_link", "trunk_link", "primary_link") -> 50
                hw == "trunk" || hw == "primary" -> when {
                    isUrban && isDual -> 60
                    isUrban -> 50
                    isDual -> 90
                    else -> 80
                }
                hw == "secondary" -> when {
                    isUrban && isDual -> 60
                    isUrban -> 50
                    isDual -> 90
                    else -> 80
                }
                hw == "tertiary" -> if (isUrban) 50 else 70
                hw == "living_street" || hw == "service" -> 30
                hw == "residential" -> 50
                hw == "unclassified" -> if (isUrban) 50 else 60
                else -> inferSpeedLimitKmh(roadName, 50.0)
            }
            RoadSpeedInfo(roadName = roadName, speedLimitKmh = limit, isUrban = isUrban, highwayType = hw)
        }.getOrNull()
    }

    suspend fun fetchOverpassSafetyPointsForRoute(route: NavRoute): List<SafetyPoint> = coroutineScope {
        val coords = route.coordinates
        if (coords.isEmpty()) return@coroutineScope emptyList()
        val sampleCount = (route.totalDistanceMeters / 15000).coerceIn(3, 10)
        val sampleIndices = (0..sampleCount).map { step ->
            ((coords.lastIndex.toDouble() * step) / sampleCount).roundToInt().coerceIn(0, coords.lastIndex)
        }.distinct()
        sampleIndices.map { idx ->
            async {
                val (lat, lon) = coords[idx]
                fetchOverpassSafetyPoints(lat, lon)
            }
        }.flatMap { it.await() }.distinctBy { it.id }
    }

    suspend fun fetchOverpassSafetyPoints(lat: Double, lon: Double): List<SafetyPoint> = withContext(Dispatchers.IO) {
        runCatching {
            val query = "[out:json][timeout:9];(" +
                "node['highway'='speed_camera'](around:16000,$lat,$lon);" +
                "node['enforcement'='maxspeed'](around:16000,$lat,$lon);" +
                "node['man_made'='surveillance'](around:12000,$lat,$lon);" +
                "node['traffic_sign'](around:12000,$lat,$lon);" +
                "node['hazard'](around:12000,$lat,$lon);" +
                "node['railway'='level_crossing'](around:12000,$lat,$lon);" +
                "node['highway'='traffic_signals'](around:4500,$lat,$lon);" +
                "node['barrier'='toll_booth'](around:15000,$lat,$lon);" +
                "node['traffic_calming'](around:4000,$lat,$lon);" +
                "way['maxspeed'](around:8000,$lat,$lon);" +
                "way['overtaking'='no'](around:10000,$lat,$lon);" +
                "way['tunnel'='yes']['highway'](around:12000,$lat,$lon);" +
                "way['motor_vehicle'='no'](around:8000,$lat,$lon);" +
                ");out center 220;"
            val body = queryOverpassWithFallback(query, timeoutMs = 7000) ?: return@withContext emptyList()
            val elements = JSONObject(body).optJSONArray("elements") ?: return@withContext emptyList()
            val list = mutableListOf<SafetyPoint>()
            val seenSpeedGrid = HashSet<String>()
            for (i in 0 until elements.length()) {
                val el = elements.getJSONObject(i)
                val elType = el.optString("type", "node")
                val center = el.optJSONObject("center")
                val elLat = if (!el.isNull("lat")) el.optDouble("lat", Double.NaN) else center?.optDouble("lat", Double.NaN) ?: Double.NaN
                val elLon = if (!el.isNull("lon")) el.optDouble("lon", Double.NaN) else center?.optDouble("lon", Double.NaN) ?: Double.NaN
                if (elLat.isNaN() || elLon.isNaN()) continue
                val tags = el.optJSONObject("tags")
                val hw = tags?.optString("highway", "") ?: ""
                val enf = tags?.optString("enforcement", "") ?: ""
                val mm = tags?.optString("man_made", "") ?: ""
                val rw = tags?.optString("railway", "") ?: ""
                val hz = tags?.optString("hazard", "") ?: ""
                val mv = tags?.optString("motor_vehicle", "") ?: ""
                val barrier = tags?.optString("barrier", "") ?: ""
                val calming = tags?.optString("traffic_calming", "") ?: ""
                val overtaking = tags?.optString("overtaking", "") ?: ""
                val tunnel = tags?.optString("tunnel", "") ?: ""
                val ts = tags?.optString("traffic_sign", "")?.lowercase() ?: ""
                val rawMax = tags?.optString("maxspeed", "")?.ifBlank { tags.optString("maxspeed:forward", "") } ?: ""
                val maxSpd = parseOsmMaxSpeed(rawMax) ?: 0
                val roadLabel = tags?.optString("name:vi")?.ifBlank { tags.optString("name", "") }.orEmpty()

                if (elType == "way" && maxSpd > 0 && mv != "no" && overtaking != "no" && tunnel != "yes") {
                    val gridKey = "${(elLat * 140).toInt()}_${(elLon * 140).toInt()}_$maxSpd"
                    if (!seenSpeedGrid.add(gridKey)) continue
                }

                val (title, cat, spd) = when {
                    hw == "speed_camera" || enf == "maxspeed" -> {
                        val t = if (maxSpd > 0) "🎯 Camera tốc độ ($maxSpd km/h)" else "🎯 Camera tốc độ"
                        Triple(t, SafetyCategory.CAMERA_TOC_DO, maxSpd)
                    }
                    mm == "surveillance" -> Triple("📷 Camera giao thông", SafetyCategory.CAMERA_GIAO_THONG, maxSpd)
                    hw == "traffic_signals" -> Triple("🚦 Đèn xanh đỏ", SafetyCategory.CAMERA_DEN_DO, 0)
                    barrier == "toll_booth" -> Triple("🚧 Trạm thu phí (Giảm tốc 40 km/h)", SafetyCategory.BIEN_BAO, if (maxSpd > 0) maxSpd else 40)
                    rw == "level_crossing" -> Triple("🚆 Giao cắt đường sắt", SafetyCategory.BIEN_BAO, if (maxSpd > 0) maxSpd else 40)
                    tunnel == "yes" -> Triple("🚇 Hầm đường bộ (${if (maxSpd > 0) maxSpd else 60} km/h)", SafetyCategory.BIEN_BAO, if (maxSpd > 0) maxSpd else 60)
                    overtaking == "no" -> Triple("⚠️ Đoạn đường cấm vượt", SafetyCategory.BIEN_BAO, maxSpd)
                    calming.isNotBlank() -> Triple("⚠️ Gờ giảm tốc", SafetyCategory.BIEN_BAO, if (maxSpd > 0) maxSpd else 30)
                    mv == "no" || "p.102" in ts || "p.103" in ts -> Triple("⛔ Đường cấm / Cấm ô tô", SafetyCategory.BIEN_BAO, 0)
                    "r.420" in ts || "city_limit" in ts -> Triple("🏘️ Bắt đầu khu dân cư (${if (maxSpd > 0) maxSpd else 50} km/h)", SafetyCategory.BIEN_BAO, if (maxSpd > 0) maxSpd else 50)
                    "r.421" in ts -> Triple("🛣️ Hết khu dân cư (${if (maxSpd > 0) maxSpd else 80} km/h)", SafetyCategory.BIEN_BAO, if (maxSpd > 0) maxSpd else 80)
                    "dp.133" in ts -> Triple("✅ Hết cấm vượt", SafetyCategory.BIEN_BAO, maxSpd)
                    "p.125" in ts -> Triple("⚠️ Bắt đầu cấm vượt", SafetyCategory.BIEN_BAO, maxSpd)
                    "dp.134" in ts || "dp.135" in ts -> Triple("✅ Hết hạn chế tốc độ", SafetyCategory.BIEN_BAO, if (maxSpd > 0) maxSpd else 80)
                    "p.127" in ts || maxSpd > 0 -> {
                        val s = if (maxSpd > 0) maxSpd else 50
                        val suffix = if (roadLabel.isNotBlank()) " · $roadLabel" else ""
                        Triple("🛑 Biển tốc độ $s km/h$suffix", SafetyCategory.BIEN_BAO, s)
                    }
                    hz.isNotBlank() -> Triple("⚠️ Biển cảnh báo nguy hiểm", SafetyCategory.BIEN_BAO, maxSpd)
                    ts.isNotBlank() -> Triple("⚠️ Biển báo giao thông", SafetyCategory.BIEN_BAO, maxSpd)
                    else -> Triple("📷 Camera phạt nguội", SafetyCategory.CAMERA_PHAT_NGUOI, maxSpd)
                }
                list.add(SafetyPoint("osm_${elType}_${el.optLong("id")}", title, elLat, elLon, 0.0, spd, cat))
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun translateManeuver(type: String, modifier: String, road: String, exitNum: Int = 0): String {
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
            "roundabout", "rotary", "exit roundabout", "exit rotary" -> if (exitNum > 0) {
                if (road.isNotBlank() && road != "Đường phía trước") "Vào vòng xuyến, ra lối thứ $exitNum vào $road"
                else "Vào vòng xuyến, ra lối thứ $exitNum"
            } else {
                "Vào vòng xuyến, ra lối $road"
            }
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
