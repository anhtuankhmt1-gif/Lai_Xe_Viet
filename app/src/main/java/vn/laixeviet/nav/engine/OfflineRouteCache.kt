package vn.laixeviet.nav.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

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
    private const val KEY_RECENTS = "recent_searches_json"

    fun isPeakHourNow(): Boolean {
        val cal = Calendar.getInstance()
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return (mins in 360..540) || (mins in 990..1170) // 06:00-09:00 & 16:30-19:30
    }

    fun saveLastRoute(context: Context, route: NavRoute) {
        runCatching {
            val obj = JSONObject().apply {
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
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_ROUTE, obj.toString()).apply()
        }
    }

    fun loadLastRoute(context: Context): NavRoute? = runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ROUTE, null) ?: return null
        val obj = JSONObject(raw)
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
        NavRoute(
            routeLabel = obj.getString("routeLabel") + " (Ngoại tuyến)",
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
}
