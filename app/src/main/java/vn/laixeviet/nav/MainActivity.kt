package vn.laixeviet.nav

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import vn.laixeviet.nav.engine.*
import vn.laixeviet.nav.ui.CockpitOverlay
import vn.laixeviet.nav.ui.ConvoyMember
import vn.laixeviet.nav.ui.EvStation
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private val kalman = KalmanFilter2D()
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    private val defaultLat = 11.5964
    private val defaultLon = 108.9736

    private val vnStreetStyleJson = """
    {
      "version": 8,
      "name": "LaiXeVietTraffic",
      "sources": {
        "vn-streets": {
          "type": "raster",
          "tiles": [
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}"
          ],
          "tileSize": 256,
          "attribution": "Esri ArcGIS"
        }
      },
      "layers": [
        {
          "id": "vn-streets-layer",
          "type": "raster",
          "source": "vn-streets",
          "minzoom": 0,
          "maxzoom": 19
        }
      ]
    }
    """.trimIndent()

    private val baseSafetyPoints = listOf(
        SafetyPoint("ba_ql1a", "📷 Camera phạt nguội QL1A Bảo An", 11.6120, 108.9820, 28.0, 50),
        SafetyPoint("ba_cl_1", "📷 Camera Cao tốc Cam Lâm (90 km/h)", 11.7850, 109.0620, 28.0, 90),
        SafetyPoint("cr_1", "🚦 Camera đèn đỏ Ngã 3 Cam Ranh", 11.9980, 109.2150, 10.0, 60),
        SafetyPoint("hn_hp_1", "📷 Camera AI Cao tốc HN-HP", 20.9200, 106.2500, 102.0, 120),
        SafetyPoint("dn_hv_1", "🚇 Hầm Hải Vân (60 km/h)", 16.1850, 108.1300, 145.0, 60),
        SafetyPoint("hcm_lt_1", "🚧 Trạm BOT Long Phước", 10.7932, 106.8420, 96.0, 60)
    )

    private val convoyMembers = listOf(
        ConvoyMember("xe2", "Xe 2 · Anh Tuấn", 11.5930, 108.9710, 420),
        ConvoyMember("xe3", "Xe 3 · Chị Lan", 11.5895, 108.9685, 860)
    )

    private val evStations = listOf(
        EvStation("ev_ba", "Trạm sạc EV Bảo An (Khánh Hòa)", 11.6010, 108.9780, "150kW"),
        EvStation("ev_cr", "Trạm sạc Bãi Dài Cam Ranh", 12.0200, 109.2050, "120kW"),
        EvStation("ev_ap", "Trạm sạc EV & Xăng Dầu An Phú", 10.8012, 106.7510, "150kW")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(this)
        tts = TextToSpeech(this, this)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )

        setContent {
            val scope = rememberCoroutineScope()
            var carLat by remember { mutableDoubleStateOf(defaultLat) }
            var carLon by remember { mutableDoubleStateOf(defaultLon) }
            var carBearing by remember { mutableDoubleStateOf(0.0) }
            var speedKmh by remember { mutableIntStateOf(0) }
            var speedLimit by remember { mutableIntStateOf(50) }
            var safetyScore by remember { mutableIntStateOf(100) }
            var isHudMode by remember { mutableStateOf(false) }
            var isNavigating by remember { mutableStateOf(true) }
            var isRerouting by remember { mutableStateOf(false) }
            var lastRerouteMs by remember { mutableLongStateOf(0L) }
            var lastSpeedWarnMs by remember { mutableLongStateOf(0L) }
            var isConvoyEnabled by remember { mutableStateOf(false) }
            var showEvStations by remember { mutableStateOf(true) }
            var showTrafficLayer by remember { mutableStateOf(true) }
            var isOffRoute by remember { mutableStateOf(false) }
            var activeRoute by remember { mutableStateOf<NavRoute?>(null) }
            var safetyPoints by remember { mutableStateOf(baseSafetyPoints) }
            var searchResults by remember { mutableStateOf<List<SearchPlace>>(emptyList()) }
            var isSearching by remember { mutableStateOf(false) }
            var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
            var spokenAlertId by remember { mutableStateOf<String?>(null) }

            val (smoothLat, smoothLon) = kalman.update(carLat, carLon, highNoise = false)

            // Quét camera phạt nguội & biển báo phía trước (hoặc gần nhất trong bán kính 800m nếu đang đứng yên)
            val alerts = remember(smoothLat, smoothLon, carBearing, speedKmh, safetyPoints) {
                val cone = ForwardConeEngine.scan(smoothLat, smoothLon, carBearing, speedKmh.coerceAtLeast(40), safetyPoints)
                if (cone.isNotEmpty()) cone
                else safetyPoints.mapNotNull { pt ->
                    val d = RoutingClient.haversineMeters(smoothLat, smoothLon, pt.lat, pt.lon).toInt()
                    if (d <= 600) ConeAlert(pt, d) else null
                }.sortedBy { it.distanceMeters }.take(2)
            }

            // Tải dữ liệu camera phạt nguội, đèn giao thông thực tế quanh vị trí hiện tại từ Overpass API
            LaunchedEffect(Unit) {
                val osmPoints = RoutingClient.fetchOverpassSafetyPoints(defaultLat, defaultLon)
                if (osmPoints.isNotEmpty()) {
                    safetyPoints = baseSafetyPoints + osmPoints
                }
            }

            LaunchedEffect(alerts) {
                val first = alerts.firstOrNull()
                if (first != null && spokenAlertId != first.point.id) {
                    spokenAlertId = first.point.id
                    speedLimit = first.point.speedLimitKmh
                    tts?.speak("Phía trước ${first.distanceMeters} mét có ${first.point.title}", TextToSpeech.QUEUE_FLUSH, null, "cam")
                }
            }

            // Theo dõi GPS thực tế liên tục từ điện thoại (KHÔNG giả lập di chuyển)
            DisposableEffect(isNavigating) {
                val hasFine = ContextCompat.checkSelfPermission(
                    this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

                val callback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        val loc = result.lastLocation ?: return
                        carLat = loc.latitude
                        carLon = loc.longitude
                        if (loc.hasBearing()) carBearing = loc.bearing.toDouble()
                        if (loc.hasSpeed()) {
                            val gpsSpeed = (loc.speed * 3.6f).toInt()
                            speedKmh = gpsSpeed
                            val now = System.currentTimeMillis()
                            if (gpsSpeed > speedLimit && now - lastSpeedWarnMs > 8000L) {
                                lastSpeedWarnMs = now
                                safetyScore = (safetyScore - 5).coerceAtLeast(0)
                                tts?.speak("Vượt quá tốc độ cho phép $speedLimit ki lô mét trên giờ", TextToSpeech.QUEUE_FLUSH, null, "overspeed")
                            }
                        }

                        val route = activeRoute
                        if (isNavigating && route != null && route.coordinates.size >= 2) {
                            val distToRoad = RoutingClient.minDistanceToRouteSegmentsMeters(carLat, carLon, route.coordinates)
                            val now = System.currentTimeMillis()
                            if (distToRoad > 35.0) {
                                isOffRoute = true
                                if (!isRerouting && now - lastRerouteMs > 10000L) {
                                    isRerouting = true
                                    lastRerouteMs = now
                                    tts?.speak("Bạn đã đi lệch tuyến, đang tính toán lại đường đi", TextToSpeech.QUEUE_FLUSH, null, "reroute")
                                    scope.launch {
                                        val updated = RoutingClient.fetchRoadRoute(carLat, carLon, route.destLat, route.destLon, route.destinationName)
                                        if (updated != null) {
                                            activeRoute = updated
                                            isOffRoute = false
                                        }
                                        isRerouting = false
                                    }
                                }
                            } else {
                                isOffRoute = false
                            }
                        }

                        mapRef?.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder().target(LatLng(carLat, carLon)).bearing(carBearing).tilt(40.0).zoom(15.5).build()
                            )
                        )
                    }
                }

                if (hasFine) {
                    @SuppressLint("MissingPermission")
                    fun startUpdates() {
                        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L).build()
                        fusedLocationClient.requestLocationUpdates(req, callback, Looper.getMainLooper())
                    }
                    startUpdates()
                }
                onDispose { fusedLocationClient.removeLocationUpdates(callback) }
            }

            // Cập nhật các lớp bản đồ MapLibre: xe, tuyến đường, mật độ giao thông 3 màu, camera
            LaunchedEffect(activeRoute, safetyPoints, isConvoyEnabled, showEvStations, showTrafficLayer, smoothLat, smoothLon, mapRef) {
                mapRef?.getStyle { style ->
                    style.getSourceAs<GeoJsonSource>("car-source")?.setGeoJson(buildFeatureCollection(listOf(smoothLat to smoothLon)))
                    style.getSourceAs<GeoJsonSource>("camera-source")?.setGeoJson(buildFeatureCollection(safetyPoints.map { it.lat to it.lon }))

                    val routeCoords = activeRoute?.coordinates.orEmpty()
                    style.getSourceAs<GeoJsonSource>("route-source")?.setGeoJson(
                        if (routeCoords.size >= 2) buildLineLatLon(routeCoords) else emptyFeatureCollection()
                    )

                    if (showTrafficLayer && routeCoords.size >= 2) {
                        val speeds = activeRoute?.segmentSpeedsKmh.orEmpty()
                        val greenSegs = mutableListOf<List<Pair<Double, Double>>>()
                        val amberSegs = mutableListOf<List<Pair<Double, Double>>>()
                        val redSegs = mutableListOf<List<Pair<Double, Double>>>()
                        for (i in 0 until routeCoords.lastIndex) {
                            val spd = speeds.getOrElse(i) { 50.0 }
                            val seg = listOf(routeCoords[i], routeCoords[i + 1])
                            when {
                                spd < 25.0 -> redSegs.add(seg)
                                spd < 45.0 -> amberSegs.add(seg)
                                else -> greenSegs.add(seg)
                            }
                        }
                        style.getSourceAs<GeoJsonSource>("traffic-green-source")?.setGeoJson(buildMultiLineLatLon(greenSegs))
                        style.getSourceAs<GeoJsonSource>("traffic-amber-source")?.setGeoJson(buildMultiLineLatLon(amberSegs))
                        style.getSourceAs<GeoJsonSource>("traffic-red-source")?.setGeoJson(buildMultiLineLatLon(redSegs))
                    } else {
                        style.getSourceAs<GeoJsonSource>("traffic-green-source")?.setGeoJson(emptyFeatureCollection())
                        style.getSourceAs<GeoJsonSource>("traffic-amber-source")?.setGeoJson(emptyFeatureCollection())
                        style.getSourceAs<GeoJsonSource>("traffic-red-source")?.setGeoJson(emptyFeatureCollection())
                    }

                    style.getSourceAs<GeoJsonSource>("convoy-source")?.setGeoJson(
                        if (isConvoyEnabled) buildFeatureCollection(convoyMembers.map { it.lat to it.lon }) else emptyFeatureCollection()
                    )
                    style.getSourceAs<GeoJsonSource>("ev-source")?.setGeoJson(
                        if (showEvStations) buildFeatureCollection(evStations.map { it.lat to it.lon }) else emptyFeatureCollection()
                    )
                }
            }

            val currentStep = remember(smoothLat, smoothLon, activeRoute) {
                activeRoute?.steps?.minByOrNull { RoutingClient.haversineMeters(smoothLat, smoothLon, it.lat, it.lon) }
            }
            val turnText = currentStep?.instruction ?: "Chọn điểm đến để bắt đầu dẫn đường"
            val stepDistText = if (currentStep != null) {
                val d = RoutingClient.haversineMeters(smoothLat, smoothLon, currentStep.lat, currentStep.lon).toInt()
                if (d >= 1000) String.format("Còn %.1f km", d / 1000.0) else "Còn $d m"
            } else "GPS Thời gian thực"

            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        MapView(ctx).apply {
                            onCreate(null)
                            getMapAsync { map ->
                                mapRef = map
                                map.setStyle(Style.Builder().fromJson(vnStreetStyleJson)) { style ->
                                    style.addSource(GeoJsonSource("route-source", emptyFeatureCollection()))
                                    style.addLayer(LineLayer("route-layer", "route-source").withProperties(
                                        PropertyFactory.lineWidth(9f), PropertyFactory.lineColor("#1D4ED8"), PropertyFactory.lineOpacity(0.55f)
                                    ))
                                    style.addSource(GeoJsonSource("traffic-green-source", emptyFeatureCollection()))
                                    style.addLayer(LineLayer("traffic-green-layer", "traffic-green-source").withProperties(
                                        PropertyFactory.lineWidth(5f), PropertyFactory.lineColor("#10B981"), PropertyFactory.lineOpacity(0.95f)
                                    ))
                                    style.addSource(GeoJsonSource("traffic-amber-source", emptyFeatureCollection()))
                                    style.addLayer(LineLayer("traffic-amber-layer", "traffic-amber-source").withProperties(
                                        PropertyFactory.lineWidth(5f), PropertyFactory.lineColor("#F59E0B"), PropertyFactory.lineOpacity(0.95f)
                                    ))
                                    style.addSource(GeoJsonSource("traffic-red-source", emptyFeatureCollection()))
                                    style.addLayer(LineLayer("traffic-red-layer", "traffic-red-source").withProperties(
                                        PropertyFactory.lineWidth(5f), PropertyFactory.lineColor("#EF4444"), PropertyFactory.lineOpacity(0.95f)
                                    ))
                                    style.addSource(GeoJsonSource("camera-source", buildFeatureCollection(safetyPoints.map { it.lat to it.lon })))
                                    style.addLayer(CircleLayer("camera-layer", "camera-source").withProperties(
                                        PropertyFactory.circleRadius(8f), PropertyFactory.circleColor("#EF4444"),
                                        PropertyFactory.circleStrokeWidth(2.5f), PropertyFactory.circleStrokeColor("#FFFFFF")
                                    ))
                                    style.addSource(GeoJsonSource("convoy-source", emptyFeatureCollection()))
                                    style.addLayer(CircleLayer("convoy-layer", "convoy-source").withProperties(
                                        PropertyFactory.circleRadius(7f), PropertyFactory.circleColor("#6366F1"),
                                        PropertyFactory.circleStrokeWidth(2f), PropertyFactory.circleStrokeColor("#FFFFFF")
                                    ))
                                    style.addSource(GeoJsonSource("ev-source", buildFeatureCollection(evStations.map { it.lat to it.lon })))
                                    style.addLayer(CircleLayer("ev-layer", "ev-source").withProperties(
                                        PropertyFactory.circleRadius(7f), PropertyFactory.circleColor("#10B981"),
                                        PropertyFactory.circleStrokeWidth(2f), PropertyFactory.circleStrokeColor("#FFFFFF")
                                    ))
                                    style.addSource(GeoJsonSource("car-source", buildFeatureCollection(listOf(smoothLat to smoothLon))))
                                    style.addLayer(CircleLayer("car-layer", "car-source").withProperties(
                                        PropertyFactory.circleRadius(10f), PropertyFactory.circleColor("#1D4ED8"),
                                        PropertyFactory.circleStrokeWidth(3f), PropertyFactory.circleStrokeColor("#FFFFFF")
                                    ))
                                }
                                map.cameraPosition = CameraPosition.Builder()
                                    .target(LatLng(defaultLat, defaultLon))
                                    .zoom(15.5)
                                    .tilt(40.0)
                                    .build()
                            }
                        }
                    }
                )
                CockpitOverlay(
                    speedKmh = speedKmh,
                    speedLimitKmh = speedLimit,
                    safetyScore = safetyScore,
                    turnText = turnText,
                    nextStepDistText = stepDistText,
                    activeRoute = activeRoute,
                    alerts = alerts,
                    isHudMode = isHudMode,
                    isNavigating = isNavigating,
                    isRerouting = isRerouting,
                    isConvoyEnabled = isConvoyEnabled,
                    showEvStations = showEvStations,
                    showTrafficLayer = showTrafficLayer,
                    isOffRoute = isOffRoute,
                    searchResults = searchResults,
                    isSearching = isSearching,
                    onSearchQuery = { query ->
                        scope.launch {
                            isSearching = true
                            searchResults = RoutingClient.searchVietnamPlaces(query)
                            isSearching = false
                        }
                    },
                    onSelectDestination = { place ->
                        scope.launch {
                            val newRoute = RoutingClient.fetchRoadRoute(carLat, carLon, place.lat, place.lon, place.name)
                            if (newRoute != null) {
                                activeRoute = newRoute
                                isNavigating = true
                                isOffRoute = false
                                tts?.speak("Bắt đầu dẫn đường thực tế tới ${place.name}", TextToSpeech.QUEUE_FLUSH, null, "nav")
                                val osmPts = RoutingClient.fetchOverpassSafetyPoints(carLat, carLon)
                                if (osmPts.isNotEmpty()) safetyPoints = baseSafetyPoints + osmPts
                            }
                        }
                    },
                    onToggleNavigation = { isNavigating = !isNavigating },
                    onToggleHud = { isHudMode = !isHudMode },
                    onToggleConvoy = { isConvoyEnabled = !isConvoyEnabled },
                    onToggleEv = { showEvStations = !showEvStations },
                    onToggleTraffic = { showTrafficLayer = !showTrafficLayer },
                    onRecenterGps = {
                        mapRef?.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder().target(LatLng(carLat, carLon)).bearing(carBearing).zoom(15.5).tilt(40.0).build()
                            )
                        )
                    }
                )
            }
        }
    }

    private fun emptyFeatureCollection(): String = """{"type":"FeatureCollection","features":[]}"""

    private fun buildFeatureCollection(coords: List<Pair<Double, Double>>): String {
        val features = coords.joinToString(",") { (lat, lon) ->
            """{"type":"Feature","geometry":{"type":"Point","coordinates":[$lon,$lat]}}"""
        }
        return """{"type":"FeatureCollection","features":[$features]}"""
    }

    private fun buildLineLatLon(latLonPts: List<Pair<Double, Double>>): String {
        val coords = latLonPts.joinToString(",") { (lat, lon) -> "[$lon,$lat]" }
        return """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"LineString","coordinates":[$coords]}}]}"""
    }

    private fun buildMultiLineLatLon(segments: List<List<Pair<Double, Double>>>): String {
        if (segments.isEmpty()) return emptyFeatureCollection()
        val features = segments.joinToString(",") { seg ->
            val coords = seg.joinToString(",") { (lat, lon) -> "[$lon,$lat]" }
            """{"type":"Feature","geometry":{"type":"LineString","coordinates":[$coords]}}"""
        }
        return """{"type":"FeatureCollection","features":[$features]}"""
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("vi", "VN")
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}
