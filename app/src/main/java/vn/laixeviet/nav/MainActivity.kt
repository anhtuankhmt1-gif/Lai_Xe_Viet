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
    private val openFreeMap3DStyle = "https://tiles.openfreemap.org/styles/liberty"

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
            var speedWarningMargin by remember { mutableIntStateOf(0) }
            var safetyScore by remember { mutableIntStateOf(100) }
            var isHudMode by remember { mutableStateOf(false) }
            var isNavigating by remember { mutableStateOf(true) }
            var isSimulating by remember { mutableStateOf(false) }
            var simSpeedKmh by remember { mutableIntStateOf(58) }
            var simIndex by remember { mutableIntStateOf(0) }
            var isFollowGps by remember { mutableStateOf(true) }
            var isRerouting by remember { mutableStateOf(false) }
            var lastRerouteMs by remember { mutableLongStateOf(0L) }
            var lastSpeedWarnMs by remember { mutableLongStateOf(0L) }
            var isVoiceEnabled by remember { mutableStateOf(true) }
            var isConvoyEnabled by remember { mutableStateOf(false) }
            var showEvStations by remember { mutableStateOf(true) }
            var showTrafficLayer by remember { mutableStateOf(true) }
            var showCameraLayer by remember { mutableStateOf(true) }
            var isOffRoute by remember { mutableStateOf(false) }
            var pinnedLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
            var activeRoute by remember { mutableStateOf<NavRoute?>(null) }
            var safetyPoints by remember { mutableStateOf(baseSafetyPoints) }
            var searchResults by remember { mutableStateOf<List<SearchPlace>>(emptyList()) }
            var isSearching by remember { mutableStateOf(false) }
            var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
            var spokenAlertId by remember { mutableStateOf<String?>(null) }

            val (smoothLat, smoothLon) = kalman.update(carLat, carLon, highNoise = false)

            val alerts = remember(smoothLat, smoothLon, carBearing, speedKmh, safetyPoints, showCameraLayer) {
                if (!showCameraLayer) emptyList()
                else {
                    val cone = ForwardConeEngine.scan(smoothLat, smoothLon, carBearing, speedKmh.coerceAtLeast(40), safetyPoints)
                    if (cone.isNotEmpty()) cone
                    else safetyPoints.mapNotNull { pt ->
                        val d = RoutingClient.haversineMeters(smoothLat, smoothLon, pt.lat, pt.lon).toInt()
                        if (d <= 600) ConeAlert(pt, d) else null
                    }.sortedBy { it.distanceMeters }.take(2)
                }
            }

            LaunchedEffect(Unit) {
                val osmPoints = RoutingClient.fetchOverpassSafetyPoints(defaultLat, defaultLon)
                if (osmPoints.isNotEmpty()) safetyPoints = baseSafetyPoints + osmPoints
            }

            LaunchedEffect(alerts, isVoiceEnabled) {
                val first = alerts.firstOrNull()
                if (first != null && spokenAlertId != first.point.id) {
                    spokenAlertId = first.point.id
                    speedLimit = first.point.speedLimitKmh
                    if (isVoiceEnabled) {
                        tts?.speak("Phía trước ${first.distanceMeters} mét có ${first.point.title}", TextToSpeech.QUEUE_FLUSH, null, "cam")
                    }
                }
            }

            // Theo dõi GPS thực tế (chỉ di chuyển camera khi isFollowGps == true)
            DisposableEffect(isNavigating, isSimulating) {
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
                            val now = System.currentTimeMillis()
                            if (gpsSpeed > speedLimit + speedWarningMargin && now - lastSpeedWarnMs > 8000L) {
                                lastSpeedWarnMs = now
                                safetyScore = (safetyScore - 5).coerceAtLeast(0)
                                if (isVoiceEnabled) {
                                    tts?.speak("Vượt quá tốc độ cho phép $speedLimit ki lô mét trên giờ", TextToSpeech.QUEUE_FLUSH, null, "overspeed")
                                }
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
                                    if (isVoiceEnabled) {
                                        tts?.speak("Bạn đã đi lệch tuyến, đang tính toán lại đường đi", TextToSpeech.QUEUE_FLUSH, null, "reroute")
                                    }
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

                        if (isFollowGps) {
                            mapRef?.animateCamera(
                                CameraUpdateFactory.newCameraPosition(
                                    CameraPosition.Builder().target(LatLng(carLat, carLon)).bearing(carBearing).tilt(50.0).zoom(16.0).build()
                                )
                            )
                        }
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

            // Chế độ giả lập di chuyển dọc tuyến đường để kiểm tra tính năng
            LaunchedEffect(isSimulating, activeRoute) {
                if (!isSimulating) return@LaunchedEffect
                var simRoute = activeRoute
                if (simRoute == null) {
                    simRoute = RoutingClient.fetchRoadRoute(carLat, carLon, 11.9980, 109.2150, "Cam Ranh (Giả lập)")
                    if (simRoute != null) activeRoute = simRoute
                }
                val pts = simRoute?.coordinates ?: return@LaunchedEffect
                if (pts.size < 2) return@LaunchedEffect

                while (isSimulating) {
                    val idx = simIndex.coerceIn(0, pts.lastIndex - 1)
                    val (aLat, aLon) = pts[idx]
                    val (bLat, bLon) = pts[idx + 1]
                    carLat = aLat
                    carLon = aLon
                    carBearing = RoutingClient.bearingBetween(aLat, aLon, bLat, bLon)
                    speedKmh = simSpeedKmh

                    val now = System.currentTimeMillis()
                    if (speedKmh > speedLimit + speedWarningMargin && now - lastSpeedWarnMs > 8000L) {
                        lastSpeedWarnMs = now
                        safetyScore = (safetyScore - 5).coerceAtLeast(0)
                        if (isVoiceEnabled) {
                            tts?.speak("Cảnh báo vượt quá tốc độ cho phép $speedLimit ki lô mét trên giờ", TextToSpeech.QUEUE_FLUSH, null, "overspeed")
                        }
                    }

                    if (isFollowGps) {
                        mapRef?.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder().target(LatLng(carLat, carLon)).bearing(carBearing).tilt(50.0).zoom(16.0).build()
                            )
                        )
                    }
                    simIndex = if (idx + 2 < pts.size) idx + 1 else 0
                    delay(650L)
                }
            }

            // Cập nhật các lớp bản đồ MapLibre
            LaunchedEffect(activeRoute, safetyPoints, pinnedLocation, isConvoyEnabled, showEvStations, showTrafficLayer, showCameraLayer, smoothLat, smoothLon, mapRef) {
                mapRef?.getStyle { style ->
                    style.getSourceAs<GeoJsonSource>("car-source")?.setGeoJson(buildFeatureCollection(listOf(smoothLat to smoothLon)))
                    style.getSourceAs<GeoJsonSource>("pin-source")?.setGeoJson(
                        if (pinnedLocation != null) buildFeatureCollection(listOf(pinnedLocation!!)) else emptyFeatureCollection()
                    )
                    style.getSourceAs<GeoJsonSource>("camera-source")?.setGeoJson(
                        if (showCameraLayer) buildFeatureCollection(safetyPoints.map { it.lat to it.lon }) else emptyFeatureCollection()
                    )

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
            val turnText = currentStep?.instruction ?: "Nhấn giữ bản đồ để ghim hoặc bấm Tìm đường"
            val stepDistText = if (currentStep != null) {
                val d = RoutingClient.haversineMeters(smoothLat, smoothLon, currentStep.lat, currentStep.lon).toInt()
                if (d >= 1000) String.format("Còn %.1f km", d / 1000.0) else "Còn $d m"
            } else if (isFollowGps) "Đang bám vị trí GPS" else "Đang xem bản đồ tự do"

            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        MapView(ctx).apply {
                            onCreate(null)
                            getMapAsync { map ->
                                mapRef = map
                                map.addOnCameraMoveStartedListener { reason ->
                                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                                        isFollowGps = false
                                    }
                                }
                                map.addOnMapLongClickListener { point ->
                                    pinnedLocation = point.latitude to point.longitude
                                    true
                                }
                                map.setStyle(openFreeMap3DStyle) { style ->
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
                                    style.addSource(GeoJsonSource("pin-source", emptyFeatureCollection()))
                                    style.addLayer(CircleLayer("pin-layer", "pin-source").withProperties(
                                        PropertyFactory.circleRadius(10f), PropertyFactory.circleColor("#F59E0B"),
                                        PropertyFactory.circleStrokeWidth(3f), PropertyFactory.circleStrokeColor("#FFFFFF")
                                    ))
                                    style.addSource(GeoJsonSource("car-source", buildFeatureCollection(listOf(smoothLat to smoothLon))))
                                    style.addLayer(CircleLayer("car-layer", "car-source").withProperties(
                                        PropertyFactory.circleRadius(10f), PropertyFactory.circleColor("#1D4ED8"),
                                        PropertyFactory.circleStrokeWidth(3f), PropertyFactory.circleStrokeColor("#FFFFFF")
                                    ))
                                }
                                map.cameraPosition = CameraPosition.Builder()
                                    .target(LatLng(defaultLat, defaultLon))
                                    .zoom(16.0)
                                    .tilt(50.0)
                                    .build()
                            }
                        }
                    }
                )
                CockpitOverlay(
                    speedKmh = speedKmh,
                    speedLimitKmh = speedLimit,
                    speedWarningMargin = speedWarningMargin,
                    safetyScore = safetyScore,
                    turnText = turnText,
                    nextStepDistText = stepDistText,
                    activeRoute = activeRoute,
                    alerts = alerts,
                    pinnedLocation = pinnedLocation,
                    isHudMode = isHudMode,
                    isNavigating = isNavigating,
                    isSimulating = isSimulating,
                    simSpeedKmh = simSpeedKmh,
                    isFollowGps = isFollowGps,
                    isRerouting = isRerouting,
                    isOffRoute = isOffRoute,
                    isVoiceEnabled = isVoiceEnabled,
                    isConvoyEnabled = isConvoyEnabled,
                    showEvStations = showEvStations,
                    showTrafficLayer = showTrafficLayer,
                    showCameraLayer = showCameraLayer,
                    searchResults = searchResults,
                    isSearching = isSearching,
                    onSearchQuery = { query ->
                        scope.launch {
                            isSearching = true
                            searchResults = RoutingClient.searchVietnamPlaces(query, carLat, carLon)
                            isSearching = false
                        }
                    },
                    onSelectDestination = { place ->
                        scope.launch {
                            val newRoute = RoutingClient.fetchRoadRoute(carLat, carLon, place.lat, place.lon, place.name)
                            if (newRoute != null) {
                                activeRoute = newRoute
                                simIndex = 0
                                isNavigating = true
                                isOffRoute = false
                                isFollowGps = true
                                if (isVoiceEnabled) {
                                    tts?.speak("Bắt đầu dẫn đường tới ${place.name}", TextToSpeech.QUEUE_FLUSH, null, "nav")
                                }
                                val osmPts = RoutingClient.fetchOverpassSafetyPoints(carLat, carLon)
                                if (osmPts.isNotEmpty()) safetyPoints = baseSafetyPoints + osmPts
                            }
                        }
                    },
                    onRouteToPin = {
                        val pin = pinnedLocation ?: return@CockpitOverlay
                        scope.launch {
                            val newRoute = RoutingClient.fetchRoadRoute(carLat, carLon, pin.first, pin.second, "Điểm đã ghim")
                            if (newRoute != null) {
                                activeRoute = newRoute
                                simIndex = 0
                                isNavigating = true
                                isOffRoute = false
                                isFollowGps = true
                                if (isVoiceEnabled) {
                                    tts?.speak("Bắt đầu dẫn đường tới điểm đã ghim", TextToSpeech.QUEUE_FLUSH, null, "pin")
                                }
                            }
                        }
                    },
                    onClearPin = { pinnedLocation = null },
                    onToggleNavigation = { isNavigating = !isNavigating },
                    onToggleSimulating = {
                        isSimulating = !isSimulating
                        if (!isSimulating) speedKmh = 0
                    },
                    onChangeSimSpeed = { simSpeedKmh = it },
                    onToggleHud = { isHudMode = !isHudMode },
                    onToggleFollowGps = {
                        isFollowGps = !isFollowGps
                        if (isFollowGps) {
                            mapRef?.animateCamera(
                                CameraUpdateFactory.newCameraPosition(
                                    CameraPosition.Builder().target(LatLng(carLat, carLon)).bearing(carBearing).zoom(16.0).tilt(50.0).build()
                                )
                            )
                        }
                    },
                    onToggleVoice = { isVoiceEnabled = !isVoiceEnabled },
                    onToggleTraffic = { showTrafficLayer = !showTrafficLayer },
                    onToggleCameras = { showCameraLayer = !showCameraLayer },
                    onToggleEv = { showEvStations = !showEvStations },
                    onToggleConvoy = { isConvoyEnabled = !isConvoyEnabled },
                    onChangeSpeedMargin = { speedWarningMargin = it }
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
