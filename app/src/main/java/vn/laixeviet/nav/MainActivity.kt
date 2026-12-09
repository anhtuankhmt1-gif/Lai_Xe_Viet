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
import kotlinx.coroutines.delay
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

    private val vnSafetyPoints = listOf(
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
            var carBearing by remember { mutableDoubleStateOf(28.0) }
            var speedKmh by remember { mutableIntStateOf(0) }
            var speedLimit by remember { mutableIntStateOf(50) }
            var safetyScore by remember { mutableIntStateOf(100) }
            var isHudMode by remember { mutableStateOf(false) }
            var isSimulating by remember { mutableStateOf(false) }
            var simIndex by remember { mutableIntStateOf(0) }
            var isConvoyEnabled by remember { mutableStateOf(false) }
            var showEvStations by remember { mutableStateOf(true) }
            var showTrafficLayer by remember { mutableStateOf(true) }
            var isLaneDrifting by remember { mutableStateOf(false) }
            var activeRoute by remember { mutableStateOf<NavRoute?>(null) }
            var searchResults by remember { mutableStateOf<List<SearchPlace>>(emptyList()) }
            var isSearching by remember { mutableStateOf(false) }
            var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
            var spokenAlertId by remember { mutableStateOf<String?>(null) }

            val (smoothLat, smoothLon) = kalman.update(carLat, carLon, highNoise = false)
            val alerts = ForwardConeEngine.scan(smoothLat, smoothLon, carBearing, speedKmh.coerceAtLeast(30), vnSafetyPoints)

            // Tự động tải tuyến đường mặc định Bảo An -> Nha Trang theo đường bộ thực tế (OSRM)
            LaunchedEffect(Unit) {
                val route = RoutingClient.fetchRoadRoute(defaultLat, defaultLon, 12.2450, 109.1917, "TP. Nha Trang")
                if (route != null) activeRoute = route
            }

            // Tự động phát giọng nói khi có camera phạt nguội phía trước
            LaunchedEffect(alerts) {
                val first = alerts.firstOrNull()
                if (first != null && spokenAlertId != first.point.id) {
                    spokenAlertId = first.point.id
                    speedLimit = first.point.speedLimitKmh
                    tts?.speak("Phía trước ${first.distanceMeters} mét có ${first.point.title}", TextToSpeech.QUEUE_FLUSH, null, "cam")
                }
            }

            // Theo dõi GPS thực tế liên tục khi không ở chế độ mô phỏng
            DisposableEffect(isSimulating) {
                val hasFine = ContextCompat.checkSelfPermission(
                    this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

                val callback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        if (isSimulating) return
                        val loc = result.lastLocation ?: return
                        carLat = loc.latitude
                        carLon = loc.longitude
                        if (loc.hasBearing()) carBearing = loc.bearing.toDouble()
                        if (loc.hasSpeed()) {
                            val gpsSpeed = (loc.speed * 3.6f).toInt()
                            speedKmh = gpsSpeed
                            if (gpsSpeed >= speedLimit + 3) {
                                safetyScore = (safetyScore - 5).coerceAtLeast(0)
                                tts?.speak("Vượt quá tốc độ cho phép", TextToSpeech.QUEUE_FLUSH, null, "overspeed")
                            }
                        }
                        val routePts = activeRoute?.coordinates.orEmpty()
                        isLaneDrifting = routePts.isNotEmpty() && RoutingClient.minDistanceToRouteMeters(carLat, carLon, routePts) > 25.0
                        mapRef?.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder().target(LatLng(carLat, carLon)).bearing(carBearing).tilt(40.0).zoom(15.5).build()
                            )
                        )
                    }
                }

                if (!isSimulating && hasFine) {
                    @SuppressLint("MissingPermission")
                    fun startUpdates() {
                        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L).build()
                        fusedLocationClient.requestLocationUpdates(req, callback, Looper.getMainLooper())
                    }
                    startUpdates()
                }
                onDispose { fusedLocationClient.removeLocationUpdates(callback) }
            }

            // Chế độ chạy thử dọc theo tuyến đường thực tế OSRM
            LaunchedEffect(isSimulating, activeRoute) {
                val pts = activeRoute?.coordinates ?: return@LaunchedEffect
                if (!isSimulating || pts.size < 2) return@LaunchedEffect
                while (isSimulating) {
                    val idx = simIndex.coerceIn(0, pts.lastIndex - 1)
                    val (aLat, aLon) = pts[idx]
                    val (bLat, bLon) = pts[idx + 1]
                    carLat = aLat
                    carLon = aLon
                    carBearing = RoutingClient.bearingBetween(aLat, aLon, bLat, bLon)
                    speedKmh = if (speedLimit >= 80) 82 else 52
                    mapRef?.animateCamera(
                        CameraUpdateFactory.newCameraPosition(
                            CameraPosition.Builder().target(LatLng(carLat, carLon)).bearing(carBearing).tilt(45.0).zoom(15.5).build()
                        )
                    )
                    simIndex = if (idx + 2 < pts.size) idx + 1 else 0
                    delay(700L)
                }
            }

            // Cập nhật các lớp bản đồ MapLibre
            LaunchedEffect(activeRoute, isConvoyEnabled, showEvStations, showTrafficLayer, smoothLat, smoothLon, mapRef) {
                mapRef?.getStyle { style ->
                    style.getSourceAs<GeoJsonSource>("car-source")?.setGeoJson(buildFeatureCollection(listOf(smoothLat to smoothLon)))
                    val routeCoords = activeRoute?.coordinates.orEmpty()
                    style.getSourceAs<GeoJsonSource>("route-source")?.setGeoJson(
                        if (routeCoords.size >= 2) buildLineLatLon(routeCoords) else emptyFeatureCollection()
                    )
                    style.getSourceAs<GeoJsonSource>("traffic-source")?.setGeoJson(
                        if (showTrafficLayer && routeCoords.size >= 2) buildLineLatLon(routeCoords.take((routeCoords.size / 3).coerceAtLeast(2)))
                        else emptyFeatureCollection()
                    )
                    style.getSourceAs<GeoJsonSource>("convoy-source")?.setGeoJson(
                        if (isConvoyEnabled) buildFeatureCollection(convoyMembers.map { it.lat to it.lon }) else emptyFeatureCollection()
                    )
                    style.getSourceAs<GeoJsonSource>("ev-source")?.setGeoJson(
                        if (showEvStations) buildFeatureCollection(evStations.map { it.lat to it.lon }) else emptyFeatureCollection()
                    )
                }
            }

            // Tính toán chỉ dẫn rẽ hiện tại theo bước gần nhất
            val currentStep = remember(smoothLat, smoothLon, activeRoute) {
                val steps = activeRoute?.steps.orEmpty()
                steps.minByOrNull { RoutingClient.haversineMeters(smoothLat, smoothLon, it.lat, it.lon) }
            }
            val turnText = currentStep?.instruction ?: "Đang tải tuyến đường thực tế..."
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
                                    style.addLayer(
                                        LineLayer("route-layer", "route-source").withProperties(
                                            PropertyFactory.lineWidth(8f),
                                            PropertyFactory.lineColor("#2563EB"),
                                            PropertyFactory.lineOpacity(0.85f)
                                        )
                                    )
                                    style.addSource(GeoJsonSource("traffic-source", emptyFeatureCollection()))
                                    style.addLayer(
                                        LineLayer("traffic-layer", "traffic-source").withProperties(
                                            PropertyFactory.lineWidth(5f),
                                            PropertyFactory.lineColor("#10B981"),
                                            PropertyFactory.lineOpacity(0.9f)
                                        )
                                    )
                                    style.addSource(GeoJsonSource("camera-source", buildFeatureCollection(vnSafetyPoints.map { it.lat to it.lon })))
                                    style.addLayer(
                                        CircleLayer("camera-layer", "camera-source").withProperties(
                                            PropertyFactory.circleRadius(8f),
                                            PropertyFactory.circleColor("#EF4444"),
                                            PropertyFactory.circleStrokeWidth(2.5f),
                                            PropertyFactory.circleStrokeColor("#FFFFFF")
                                        )
                                    )
                                    style.addSource(GeoJsonSource("convoy-source", emptyFeatureCollection()))
                                    style.addLayer(
                                        CircleLayer("convoy-layer", "convoy-source").withProperties(
                                            PropertyFactory.circleRadius(7f),
                                            PropertyFactory.circleColor("#6366F1"),
                                            PropertyFactory.circleStrokeWidth(2f),
                                            PropertyFactory.circleStrokeColor("#FFFFFF")
                                        )
                                    )
                                    style.addSource(GeoJsonSource("ev-source", buildFeatureCollection(evStations.map { it.lat to it.lon })))
                                    style.addLayer(
                                        CircleLayer("ev-layer", "ev-source").withProperties(
                                            PropertyFactory.circleRadius(7f),
                                            PropertyFactory.circleColor("#10B981"),
                                            PropertyFactory.circleStrokeWidth(2f),
                                            PropertyFactory.circleStrokeColor("#FFFFFF")
                                        )
                                    )
                                    style.addSource(GeoJsonSource("car-source", buildFeatureCollection(listOf(smoothLat to smoothLon))))
                                    style.addLayer(
                                        CircleLayer("car-layer", "car-source").withProperties(
                                            PropertyFactory.circleRadius(10f),
                                            PropertyFactory.circleColor("#1D4ED8"),
                                            PropertyFactory.circleStrokeWidth(3f),
                                            PropertyFactory.circleStrokeColor("#FFFFFF")
                                        )
                                    )
                                }
                                map.cameraPosition = CameraPosition.Builder()
                                    .target(LatLng(defaultLat, defaultLon))
                                    .zoom(15.0)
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
                    isSimulating = isSimulating,
                    isConvoyEnabled = isConvoyEnabled,
                    showEvStations = showEvStations,
                    showTrafficLayer = showTrafficLayer,
                    isLaneDrifting = isLaneDrifting,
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
                                simIndex = 0
                                isSimulating = true
                                tts?.speak("Bắt đầu dẫn đường tới ${place.name}", TextToSpeech.QUEUE_FLUSH, null, "nav")
                            }
                        }
                    },
                    onToggleSimulation = { isSimulating = !isSimulating },
                    onToggleHud = { isHudMode = !isHudMode },
                    onToggleConvoy = { isConvoyEnabled = !isConvoyEnabled },
                    onToggleEv = { showEvStations = !showEvStations },
                    onToggleTraffic = { showTrafficLayer = !showTrafficLayer },
                    onRecenterGps = {
                        isSimulating = false
                        mapRef?.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder().target(LatLng(carLat, carLon)).zoom(15.5).tilt(40.0).build()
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
