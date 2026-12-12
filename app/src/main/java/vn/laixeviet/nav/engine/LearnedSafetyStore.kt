package vn.laixeviet.nav.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object LearnedSafetyStore {
    private const val PREFS_NAME = "laixeviet_ai_learned_safety"
    private const val KEY_POINTS = "learned_points_json"

    fun loadAll(context: Context): List<SafetyPoint> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_POINTS, null) ?: return emptyList()
        return parseJsonArray(raw)
    }

    fun exportJsonString(context: Context): String {
        val points = loadAll(context)
        val root = JSONObject().apply {
            put("app", "LaiXeViet")
            put("version", 2)
            put("exportedAtMs", System.currentTimeMillis())
            put("points", toJsonArray(points))
        }
        return root.toString(2)
    }

    fun importJsonString(context: Context, rawJson: String): Int {
        return runCatching {
            val trimmed = rawJson.trim()
            val incoming = if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                parseJsonArray(obj.optJSONArray("points")?.toString() ?: "[]")
            } else {
                parseJsonArray(trimmed)
            }
            if (incoming.isEmpty()) return 0
            val existing = loadAll(context).toMutableList()
            var added = 0
            for (pt in incoming) {
                val dup = existing.any {
                    it.id == pt.id || (RoutingClient.haversineMeters(it.lat, it.lon, pt.lat, pt.lon) < 80.0 && it.category == pt.category)
                }
                if (!dup) {
                    existing.add(0, pt)
                    added++
                }
            }
            saveList(context, existing.take(500))
            added
        }.getOrDefault(0)
    }

    fun learnPoint(
        context: Context,
        title: String,
        lat: Double,
        lon: Double,
        bearing: Double,
        speedLimitKmh: Int,
        category: SafetyCategory,
        learnSource: String = "MANUAL",
        address: String = ""
    ): SafetyPoint {
        val existing = loadAll(context).toMutableList()
        val nearIdx = existing.indexOfFirst {
            RoutingClient.haversineMeters(it.lat, it.lon, lat, lon) < 120.0 && it.category == category
        }
        val cleanAddr = address.trim()
        val point = SafetyPoint(
            id = if (nearIdx >= 0) existing[nearIdx].id else "ai_learned_${System.currentTimeMillis()}",
            title = title,
            lat = lat,
            lon = lon,
            bearingDeg = bearing,
            speedLimitKmh = speedLimitKmh,
            category = category,
            learnSource = learnSource,
            address = cleanAddr.ifBlank { if (nearIdx >= 0) existing[nearIdx].address else "" },
            learnedAtMs = System.currentTimeMillis()
        )
        if (nearIdx >= 0) {
            existing[nearIdx] = point
        } else {
            existing.add(0, point)
        }
        saveList(context, existing.take(500))
        return point
    }

    fun saveExternalPoint(context: Context, point: SafetyPoint) {
        val existing = loadAll(context).toMutableList()
        if (existing.any { it.id == point.id }) return
        existing.add(0, point)
        saveList(context, existing.take(500))
    }

    fun updatePoint(
        context: Context,
        id: String,
        newTitle: String,
        newCategory: SafetyCategory,
        newSpeedLimitKmh: Int
    ): SafetyPoint? {
        val existing = loadAll(context).toMutableList()
        val idx = existing.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val updated = existing[idx].copy(
            title = newTitle.trim().ifBlank { existing[idx].title },
            category = newCategory,
            speedLimitKmh = newSpeedLimitKmh
        )
        existing[idx] = updated
        saveList(context, existing)
        return updated
    }

    fun deletePoint(context: Context, id: String) {
        val existing = loadAll(context).filterNot { it.id == id }
        saveList(context, existing)
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_POINTS)
            .apply()
    }

    private fun parseJsonArray(raw: String): List<SafetyPoint> {
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<SafetyPoint>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val catName = o.optString("category", SafetyCategory.BIEN_BAO.name)
                val cat = runCatching { SafetyCategory.valueOf(catName) }.getOrDefault(SafetyCategory.BIEN_BAO)
                list.add(
                    SafetyPoint(
                        id = o.getString("id"),
                        title = o.getString("title"),
                        lat = o.getDouble("lat"),
                        lon = o.getDouble("lon"),
                        bearingDeg = o.optDouble("bearing", 0.0),
                        speedLimitKmh = o.optInt("speedLimitKmh", 50),
                        category = cat,
                        learnSource = o.optString("learnSource", "MANUAL"),
                        address = o.optString("address", ""),
                        learnedAtMs = o.optLong("learnedAtMs", 0L)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun toJsonArray(points: List<SafetyPoint>): JSONArray {
        val arr = JSONArray()
        points.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("title", p.title)
                    put("lat", p.lat)
                    put("lon", p.lon)
                    put("bearing", p.bearingDeg)
                    put("speedLimitKmh", p.speedLimitKmh)
                    put("category", p.category.name)
                    put("learnSource", p.learnSource)
                    put("address", p.address)
                    put("learnedAtMs", p.learnedAtMs)
                }
            )
        }
        return arr
    }

    private fun saveList(context: Context, points: List<SafetyPoint>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_POINTS, toJsonArray(points).toString())
            .apply()
    }
}
