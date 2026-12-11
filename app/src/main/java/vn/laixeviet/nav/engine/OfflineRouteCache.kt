package vn.laixeviet.nav.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.abs

data class CommunityIncident(
    val id: String,
    val type: String,
    val emoji: String,
    val lat: Double,
    val lon: Double,
    val confirmCount: Int = 1,
    val timestampMs: Long = System.currentTimeMillis()
)

object OfflineRouteCache {
    private const val PREFS = "laixeviet_offline_cache"
    private const val KEY_ROUTE = "last_route_json"
    private const val KEY_ROUTE_LIBRARY = "route_library_json"
    private const val KEY_RECENTS = "recent_searches_json"
    private const val KEY_LIGHT_CYCLES = "traffic_light_cycles_json"

    fun isPeakHourNow(): Boolean {
        val cal = Calendar.getInstance()
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return (mins in 360..540) || (mins in 990..1170) // 06:00-09:00 & 16:30-19:30
    }

    private fun routeToJson(route: NavRoute): JSONObject = JSONObject().apply {
        put("routeLabel", route.routeLabel)
        put("summaryRoads", route.summaryRoads)
        put("destinationName", route.destinationName)
        put("destLat", route.destLat)
        put("destLon", route.destLon)
        put("totalDistanceMeters", route.totalDistanceMeters)
        put("totalDurationSec", route.totalDurationSec)
        put("coordinates", JSONArray().apply {
            route.coordinates.forEach { (lat, lon) ->
                put(JSONArray().put(lat).put(lon))
            }
        })
        put("steps", JSONArray().apply {
            route.steps.forEach { st ->
                put(JSONObject().apply {
                    put("instruction", st.instruction)
                    put("roadName", st.roadName)
                    put("distanceMeters", st.distanceMeters)
                    put("lat", st.lat)
                    put("lon", st.lon)
                    put("speedLimitKmh", st.speedLimitKmh)
                })
            }
        })
    }

    private fun routeFromJson(obj: JSONObject): NavRoute {
        val coordsArr = obj.getJSONArray("coordinates")
        val coords = List(coordsArr.length()) { i ->
            val p = coordsArr.getJSONArray(i)
            p.getDouble(0) to p.getDouble(1)
        }
        val stepsArr = obj.getJSONArray("steps")
        val steps = List(stepsArr.length()) { i ->
            val s = stepsArr.getJSONObject(i)
            RouteStep(
                instruction = s.getString("instruction"),
                roadName = s.getString("roadName"),
                distanceMeters = s.getInt("distanceMeters"),
                lat = s.getDouble("lat"),
                lon = s.getDouble("lon"),
                speedLimitKmh = s.getInt("speedLimitKmh")
            )
        }
        val baseLabel = obj.getString("routeLabel").removeSuffix(" (Ngoại tuyến)")
        return NavRoute(
            routeLabel = "$baseLabel (Ngoại tuyến)",
            summaryRoads = obj.getString("summaryRoads"),
            destinationName = obj.getString("destinationName"),
            destLat = obj.getDouble("destLat"),
            destLon = obj.getDouble("destLon"),
            totalDistanceMeters = obj.getInt("totalDistanceMeters"),
            totalDurationSec = obj.getInt("totalDurationSec"),
            coordinates = coords,
            segmentSpeedsKmh = List((coords.size - 1).coerceAtLeast(1)) { 60.0 },
            steps = steps
        )
    }

    fun saveLastRoute(context: Context, route: NavRoute) {
        runCatching {
            val obj = routeToJson(route)
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_ROUTE, obj.toString()).apply()
            saveRouteToLibrary(context, route)
        }
    }

    fun saveRouteToLibrary(context: Context, route: NavRoute) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val arr = JSONArray(prefs.getString(KEY_ROUTE_LIBRARY, "[]") ?: "[]")
            val next = JSONArray()
            next.put(routeToJson(route))
            for (i in 0 until arr.length()) {
                if (next.length() >= 10) break
                val item = arr.getJSONObject(i)
                val sameDest = item.optString("destinationName").equals(route.destinationName, ignoreCase = true)
                if (!sameDest) next.put(item)
            }
            prefs.edit().putString(KEY_ROUTE_LIBRARY, next.toString()).apply()
        }
    }

    fun loadCachedRoutes(context: Context): List<NavRoute> = runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ROUTE_LIBRARY, null)
            ?: return loadLastRoute(context)?.let { listOf(it) } ?: emptyList()
        val arr = JSONArray(raw)
        List(arr.length()) { i -> routeFromJson(arr.getJSONObject(i)) }
    }.getOrDefault(emptyList())

    fun findCachedRoute(context: Context, destLat: Double, destLon: Double, destName: String): NavRoute? {
        val all = loadCachedRoutes(context)
        return all.firstOrNull {
            it.destinationName.equals(destName, ignoreCase = true) ||
                (abs(it.destLat - destLat) < 0.015 && abs(it.destLon - destLon) < 0.015)
        } ?: loadLastRoute(context)?.takeIf {
            abs(it.destLat - destLat) < 0.02 && abs(it.destLon - destLon) < 0.02
        }
    }

    fun loadLastRoute(context: Context): NavRoute? = runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ROUTE, null) ?: return null
        routeFromJson(JSONObject(raw))
    }.getOrNull()

    fun saveRecentSearches(context: Context, list: List<SearchPlace>) {
        runCatching {
            val arr = JSONArray()
            list.take(8).forEach { p ->
                arr.put(JSONObject().apply {
                    put("name", p.name)
                    put("lat", p.lat)
                    put("lon", p.lon)
                    put("subtitle", p.subtitle)
                })
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_RECENTS, arr.toString()).apply()
        }
    }

    fun loadRecentSearches(context: Context): List<SearchPlace> = runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_RECENTS, null) ?: return emptyList()
        val arr = JSONArray(raw)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            SearchPlace(o.getString("name"), o.getDouble("lat"), o.getDouble("lon"), o.optString("subtitle", ""))
        }
    }.getOrDefault(emptyList())

    fun recordRedWait(context: Context, lightId: String, waitSec: Int) {
        if (waitSec !in 8..180) return
        runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val obj = JSONObject(prefs.getString(KEY_LIGHT_CYCLES, "{}") ?: "{}")
            val prev = obj.optInt(lightId, 0)
            val blended = if (prev > 0) ((prev * 0.65) + (waitSec * 0.35)).toInt() else waitSec
            obj.put(lightId, blended)
            prefs.edit().putString(KEY_LIGHT_CYCLES, obj.toString()).apply()
        }
    }

    fun getEstimatedCycleSec(context: Context, lightId: String): Int? = runCatching {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val obj = JSONObject(prefs.getString(KEY_LIGHT_CYCLES, "{}") ?: "{}")
        val v = obj.optInt(lightId, 0)
        if (v > 0) v else null
    }.getOrNull()
}
