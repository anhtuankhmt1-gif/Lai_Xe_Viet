package vn.laixeviet.nav.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    suspend fun publishLearnedPoint(context: Context, point: SafetyPoint): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("id", point.id)
                put("title", point.title)
                put("lat", point.lat)
                put("lon", point.lon)
                put("bearing", point.bearingDeg)
                put("speedLimitKmh", point.speedLimitKmh)
                put("category", point.category.name)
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

    suspend fun fetchCommunityPoints(context: Context): List<SafetyPoint> = withContext(Dispatchers.IO) {
        runCatching {
            val myDevice = getLocalDeviceId(context)
            val rejected = getRejectedIds(context)
            val conn = (URL("$TOPIC_URL/json?poll=1&since=72h").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "LaiXeVietNav/2.19")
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
                            category = cat
                        )
                    )
                }
            }
            out.distinctBy { it.id }
        }.getOrDefault(emptyList())
    }
}
