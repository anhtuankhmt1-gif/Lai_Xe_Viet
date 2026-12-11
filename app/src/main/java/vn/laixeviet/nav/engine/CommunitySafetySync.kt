package vn.laixeviet.nav.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

object CommunitySafetySync {
    private const val TOPIC_URL = "https://ntfy.sh/laixeviet_community_safety_v1"
    private const val PREFS_NAME = "laixeviet_community_sync"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_REJECTED_IDS = "rejected_ids"

    fun getLocalDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var id = prefs.getString(KEY_DEVICE_ID, null)
        if (id.isNullOrBlank()) {
            id = UUID.randomUUID().toString().take(12)
            prefs.edit().putString(KEY_DEVICE_ID, id).apply()
        }
        return id
    }

    fun getRejectedIds(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_REJECTED_IDS, emptySet()) ?: emptySet()
    }

    fun markRejected(context: Context, pointId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = (prefs.getStringSet(KEY_REJECTED_IDS, emptySet()) ?: emptySet()).toMutableSet()
        next.add(pointId)
        if (next.size > 500) {
            val trimmed = next.toList().takeLast(400).toSet()
            prefs.edit().putStringSet(KEY_REJECTED_IDS, trimmed).apply()
        } else {
            prefs.edit().putStringSet(KEY_REJECTED_IDS, next).apply()
        }
    }

    private fun defaultTtlMs(point: SafetyPoint): Long {
        if (point.expiresAtMs > 0L) return point.expiresAtMs
        val isTemp = point.title.contains("kẹt", true) ||
            point.title.contains("tai nạn", true) ||
            point.title.contains("csgt", true) ||
            point.title.contains("bắn tốc độ", true)
        val durationMs = if (isTemp) 2L * 3600_000L else 30L * 24L * 3600_000L
        return System.currentTimeMillis() + durationMs
    }

    suspend fun publishLearnedPoint(
        context: Context,
        point: SafetyPoint,
        supabaseUrl: String = "",
        supabaseAnonKey: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        val expMs = defaultTtlMs(point)
        val sbUrl = supabaseUrl.trim().trimEnd('/')
        val sbKey = supabaseAnonKey.trim()
        if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
            val ok = runCatching {
                val payload = JSONObject().apply {
                    put("id", point.id)
                    put("title", point.title)
                    put("lat", point.lat)
                    put("lon", point.lon)
                    put("bearing_deg", point.bearingDeg)
                    put("speed_limit", point.speedLimitKmh)
                    put("category", point.category.name)
                    put("confidence", point.confidence.coerceAtLeast(1))
                    put("expires_at_ms", expMs)
                    put("device_id", getLocalDeviceId(context))
                }.toString()
                val conn = (URL("$sbUrl/rest/v1/community_safety_points").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("apikey", sbKey)
                    setRequestProperty("Authorization", "Bearer $sbKey")
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Prefer", "resolution=merge-duplicates")
                    connectTimeout = 3500
                    readTimeout = 3500
                }
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                conn.responseCode in 200..299
            }.getOrDefault(false)
            if (ok) return@withContext true
        }

        runCatching {
            val payload = JSONObject().apply {
                put("id", point.id)
                put("title", point.title)
                put("lat", point.lat)
                put("lon", point.lon)
                put("bearing", point.bearingDeg)
                put("speedLimitKmh", point.speedLimitKmh)
                put("category", point.category.name)
                put("confidence", point.confidence.coerceAtLeast(1))
                put("expiresAtMs", expMs)
                put("deviceId", getLocalDeviceId(context))
                put("ts", System.currentTimeMillis())
            }.toString()

            val conn = (URL(TOPIC_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                setRequestProperty("Title", "LaiXeViet-AI-Sync")
                connectTimeout = 4000
                readTimeout = 4000
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            conn.responseCode in 200..299
        }.getOrDefault(false)
    }

    suspend fun votePoint(
        context: Context,
        pointId: String,
        isStillThere: Boolean,
        currentConfidence: Int = 1,
        supabaseUrl: String = "",
        supabaseAnonKey: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isStillThere) {
            markRejected(context, pointId)
        }
        val sbUrl = supabaseUrl.trim().trimEnd('/')
        val sbKey = supabaseAnonKey.trim()
        if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
            val nextConf = if (isStillThere) (currentConfidence + 1).coerceAtMost(99) else (currentConfidence - 1).coerceAtLeast(0)
            return@withContext runCatching {
                val payload = JSONObject().put("confidence", nextConf).toString()
                val conn = (URL("$sbUrl/rest/v1/community_safety_points?id=eq.$pointId").openConnection() as HttpURLConnection).apply {
                    requestMethod = "PATCH"
                    doOutput = true
                    setRequestProperty("apikey", sbKey)
                    setRequestProperty("Authorization", "Bearer $sbKey")
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 3000
                    readTimeout = 3000
                }
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                conn.responseCode in 200..299
            }.getOrDefault(false)
        }
        true
    }

    suspend fun fetchCommunityPoints(
        context: Context,
        nearLat: Double = 0.0,
        nearLon: Double = 0.0,
        supabaseUrl: String = "",
        supabaseAnonKey: String = ""
    ): List<SafetyPoint> = withContext(Dispatchers.IO) {
        val rejected = getRejectedIds(context)
        val nowMs = System.currentTimeMillis()
        val sbUrl = supabaseUrl.trim().trimEnd('/')
        val sbKey = supabaseAnonKey.trim()
        if (sbUrl.isNotBlank() && sbKey.isNotBlank()) {
            val fromSb = runCatching {
                val bboxFilter = if (nearLat != 0.0 || nearLon != 0.0) {
                    val minLat = nearLat - 0.55
                    val maxLat = nearLat + 0.55
                    val minLon = nearLon - 0.55
                    val maxLon = nearLon + 0.55
                    "&lat=gte.$minLat&lat=lte.$maxLat&lon=gte.$minLon&lon=lte.$maxLon"
                } else ""
                val reqUrl = "$sbUrl/rest/v1/community_safety_points?select=*&confidence=gt.0&expires_at_ms=gt.$nowMs$bboxFilter&limit=200"
                val conn = (URL(reqUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("apikey", sbKey)
                    setRequestProperty("Authorization", "Bearer $sbKey")
                    connectTimeout = 3500
                    readTimeout = 4000
                }
                if (conn.responseCode !in 200..299) return@runCatching emptyList()
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                val list = mutableListOf<SafetyPoint>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optString("id")
                    if (id.isBlank() || id in rejected) continue
                    val cat = runCatching { SafetyCategory.valueOf(o.optString("category")) }
                        .getOrDefault(SafetyCategory.BIEN_BAO)
                    list.add(
                        SafetyPoint(
                            id = id,
                            title = o.optString("title"),
                            lat = o.optDouble("lat"),
                            lon = o.optDouble("lon"),
                            bearingDeg = o.optDouble("bearing_deg", 0.0),
                            speedLimitKmh = o.optInt("speed_limit", 50),
                            category = cat,
                            confidence = o.optInt("confidence", 1),
                            expiresAtMs = o.optLong("expires_at_ms", 0L)
                        )
                    )
                }
                list
            }.getOrDefault(emptyList())
            if (fromSb.isNotEmpty()) return@withContext fromSb
        }

        runCatching {
            val myDevice = getLocalDeviceId(context)
            val conn = (URL("$TOPIC_URL/json?poll=1&since=72h").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/2.23")
                connectTimeout = 4500
                readTimeout = 5000
            }
            if (conn.responseCode !in 200..299) return@withContext emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val out = mutableListOf<SafetyPoint>()
            for (line in body.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                runCatching {
                    val envelope = JSONObject(trimmed)
                    if (envelope.optString("event") != "message") return@runCatching
                    val msgRaw = envelope.optString("message", "")
                    if (!msgRaw.startsWith("{")) return@runCatching
                    val o = JSONObject(msgRaw)
                    if (o.optString("deviceId") == myDevice) return@runCatching
                    val id = o.getString("id")
                    if (id in rejected) return@runCatching
                    val expMs = o.optLong("expiresAtMs", 0L)
                    if (expMs in 1..nowMs) return@runCatching
                    val cat = runCatching { SafetyCategory.valueOf(o.getString("category")) }
                        .getOrDefault(SafetyCategory.BIEN_BAO)
                    out.add(
                        SafetyPoint(
                            id = id,
                            title = o.getString("title"),
                            lat = o.getDouble("lat"),
                            lon = o.getDouble("lon"),
                            bearingDeg = o.optDouble("bearing", 0.0),
                            speedLimitKmh = o.optInt("speedLimitKmh", 50),
                            category = cat,
                            confidence = o.optInt("confidence", 1),
                            expiresAtMs = expMs
                        )
                    )
                }
            }
            out.distinctBy { it.id }
        }.getOrDefault(emptyList())
    }

    fun mergeAndDeduplicatePoints(points: List<SafetyPoint>): List<SafetyPoint> {
        val merged = mutableListOf<SafetyPoint>()
        for (pt in points) {
            val matchIdx = merged.indexOfFirst { existing ->
                existing.category == pt.category &&
                    RoutingClient.haversineMeters(existing.lat, existing.lon, pt.lat, pt.lon) <= 60.0
            }
            if (matchIdx >= 0) {
                val cur = merged[matchIdx]
                merged[matchIdx] = cur.copy(
                    confidence = (cur.confidence + pt.confidence).coerceAtMost(99),
                    expiresAtMs = maxOf(cur.expiresAtMs, pt.expiresAtMs)
                )
            } else {
                merged.add(pt)
            }
        }
        return merged
    }
}
