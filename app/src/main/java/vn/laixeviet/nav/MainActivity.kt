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
import vn.laixeviet.nav.car.CarNavState
import vn.laixeviet.nav.engine.*
import vn.laixeviet.nav.ui.CockpitOverlay
import vn.laixeviet.nav.ui.ConvoyMember
import vn.laixeviet.nav.ui.EvStation
import vn.laixeviet.nav.ui.VoiceProfile
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private val kalman = KalmanFilter2D()
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    private val defaultLat = 11.5964
    private val defaultLon = 108.9736
    private val openFreeMap3DStyle = "https://tiles.openfreemap.org/styles/liberty"

    private val baseSafetyPoints = VietnamSafetyCatalog.nationwidePoints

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
            var voiceProfile by remember { mutableStateOf(VoiceProfile.NU_CHUAN) }
            var isConvoyEnabled by remember { mutableStateOf(false) }
            var showEvStations by remember { mutableStateOf(true) }
            var showTrafficLayer by remember { mutableStateOf(true) }
            var showCameraLayer by remember { mutableStateOf(true) }
            var isOffRoute by remember { mutableStateOf(false) }
            var pinnedLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
            var routes by remember { mutableStateOf<List<NavRoute>>(emptyList()) }
            var selectedRouteIndex by remember { mutableIntStateOf(0) }
            var safetyPoints by remember { mutableStateOf(baseSafetyPoints) }
            var searchResults by remember { mutableStateOf<List<SearchPlace>>(emptyList()) }
            var isSearching by remember { mutableStateOf(false) }
            var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
            var spokenAlertId by remember { mutableStateOf<String?>(null) }

            val activeRoute = routes.getOrNull(selectedRouteIndex)
            val (smoothLat, smoothLon) = kalman.update(carLat, carLon, highNoise = false)

            // Áp dụng giọng đọc đã chọn
            LaunchedEffect(voiceProfile) {
                tts?.setPitch(voiceProfile.pitch)
                tts?.setSpeechRate(voiceProfile.rate)
            }

            // Quét camera phạt nguội & biển báo gần nhất trong bán kính 2.5km
            val alerts = remember(smoothLat, smoothLon, safetyPoints, showCameraLayer) {
                if (!showCameraLayer) emptyList()
                else safetyPoints.mapNotNull { pt ->
                    val d = RoutingClient.haversineMeters(smoothLat, smoothLon, pt.lat, pt.lon).toInt()
                    if (d <= 2500) ConeAlert(pt, d) else null
                }.sortedBy { it.distanceMeters }.take(2)
            }

            // Tự động tải camera & biển báo OSM quanh vị trí hiện tại
            LaunchedEffect(Unit) {
                val osmPoints = RoutingClient.fetchOverpassSafetyPoints(defaultLat, defaultLon)
                if (osmPoints.isNotEmpty()) safetyPoints = (baseSafetyPoints + osmPoints).distinctBy { it.id }
            }

            // Cập nhật giới hạn tốc độ động theo tên đường / chặng hiện tại & camera gần nhất
            val currentStep = remember(smoothLat, smoothLon, activeRoute) {
                activeRoute?.steps?.minByOrNull { RoutingClient.haversineMeters(smoothLat, smoothLon, it.lat, it.lon) }
            }
            LaunchedEffect(currentStep, alerts) {
                val nearestCam = alerts.firstOrNull()
                if (nearestCam != null && nearestCam.distanceMeters <= 800) {
                    speedLimit = nearestCam.point.speedLimitKmh
                } else if (currentStep != null) {
                    speedLimit = currentStep.speedLimitKmh
                }
            }

            LaunchedEffect(alerts, isVoiceEnabled) {
                val first = alerts.firstOrNull()
                if (first != null && first.distanceMeters <= 1200 && spokenAlertId != first.point.id) {
                    spokenAlertId = first.point.id
                    if (isVoiceEnabled) {
                        tts?.speak("Phía trước ${first.distanceMeters} mét có ${first.point.title}", TextToSpeech.QUEUE_FLUSH, null, "cam")
                    }
                }
            }

            // Đồng bộ dữ liệu lên Android Auto
            LaunchedEffect(currentStep, speedLimit) {
                CarNavState.currentInstruction = currentStep?.instruction ?: "Đi thẳng theo tuyến đường"
                CarNavState.speedLimitKmh = speedLimit
                if (currentStep != null) {
                    CarNavState.distanceMeters = RoutingClient.haversineMeters(smoothLat, smoothLon, currentStep.lat, currentStep.lon).toInt()
                }
            }

            // Theo dõi GPS thực tế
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
                                        val updated = RoutingClient.fetchRoadRoutes(carLat, carLon, route.destLat, route.destLon, route.destinationName)
                                        if (updated.isNotEmpty()) {
                                            routes = updated
                                            selectedRouteIndex = 0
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

            // Chế độ giả lập di chuyển
            LaunchedEffect(isSimulating, activeRoute) {
                if (!isSimulating) return@LaunchedEffect
                if (routes.isEmpty()) {
                    val fetched = RoutingClient.fetchRoadRoutes(carLat, carLon, 11.9980, 109.2150, "Cam Ranh (Giả lập)")
                    if (fetched.isNotEmpty()) {
                        routes = fetched
                        selectedRouteIndex = 0
                    }
                }
                val pts = routes.getOrNull(selectedRouteIndex)?.coordinates ?: return@LaunchedEffect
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

            // Cập nhật MapLibre layers (vẽ cả tuyến chính + tuyến thay thế + mật độ giao thông + camera)
            LaunchedEffect(routes, selectedRouteIndex, safetyPoints, pinnedLocation, isConvoyEnabled, showEvStations, showTrafficLayer, showCameraLayer, smoothLat, smoothLon, mapRef) {
                mapRef?.getStyle { style ->
                    style.getSourceAs<GeoJsonSource>("car-source")?.setGeoJson(buildFeatureCollection(listOf(smoothLat to smoothLon)))
                    style.getSourceAs<GeoJsonSource>("pin-source")?.setGeoJson(
                        if (pinnedLocation != null) buildFeatureCollection(listOf(pinnedLocation!!)) else emptyFeatureCollection()
                    )
                    val activePts = if (showCameraLayer) safetyPoints else emptyList()
                    style.getSourceAs<GeoJsonSource>("cam-phat-nguoi-src")?.setGeoJson(
                        buildFeatureCollection(activePts.filter { it.category == SafetyCategory.CAMERA_PHAT_NGUOI }.map { it.lat to it.lon })
                    )
                    style.getSourceAs<GeoJsonSource>("cam-toc-do-src")?.setGeoJson(
                        buildFeatureCollection(activePts.filter { it.category == SafetyCategory.CAMERA_TOC_DO }.map { it.lat to it.lon })
                    )
                    style.getSourceAs<GeoJsonSource>("cam-den-do-src")?.setGeoJson(
                        buildFeatureCollection(activePts.filter { it.category == SafetyCategory.CAMERA_DEN_DO }.map { it.lat to it.lon })
                    )
                    style.getSourceAs<GeoJsonSource>("cam-gt-src")?.setGeoJson(
                        buildFeatureCollection(activePts.filter { it.category == SafetyCategory.CAMERA_GIAO_THONG }.map { it.lat to it.lon })
                    )
                    style.getSourceAs<GeoJsonSource>("bien-bao-src")?.setGeoJson(
                        buildFeatureCollection(activePts.filter { it.category == SafetyCategory.BIEN_BAO }.map { it.lat to it.lon })
                    )

                    val altSegs = routes.mapIndexedNotNull { idx, r -> if (idx != selectedRouteIndex) r.coordinates else null }
                    style.getSourceAs<GeoJsonSource>("alt-route-source")?.setGeoJson(buildMultiLineLatLon(altSegs))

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

            val turnText = currentStep?.instruction ?: "Nhấn giữ bản đồ để ghim hoặc bấm Tìm đường"
            val stepDistText = if (currentStep != null) {
                val d = RoutingClient.haversineMeters(smoothLat, smoothLon, currentStep.lat, currentStep.lon).toInt()
                if (d >= 1000) String.format("Còn %.1f km · Giới hạn %d km/h", d / 1000.0, speedLimit) else "Còn $d m · Giới hạn $speedLimit km/h"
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
                                    style.addSource(GeoJsonSource("alt-route-source", emptyFeatureCollection()))
                                    style.addLayer(LineLayer("alt-route-layer", "alt-route-source").withProperties(
                                        PropertyFactory.lineWidth(6f), PropertyFactory.lineColor("#64748B"), PropertyFactory.lineOpacity(0.6f)
                                    ))
                                    style.addSource(GeoJsonSource("route-source", emptyFeatureCollection()))
                                    style.addLayer(LineLayer("route-layer", "route-source").withProperties(
                                        PropertyFactory.lineWidth(9f), PropertyFactory.lineColor("#1D4ED8"), PropertyFactory.lineOpacity(0.6f)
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
                                    listOf(
                                        Triple("cam-phat-nguoi-src", "cam-phat-nguoi-layer", "#EF4444"),
                                        Triple("cam-toc-do-src", "cam-toc-do-layer", "#F97316"),
                                        Triple("cam-den-do-src", "cam-den-do-layer", "#E11D48"),
                                        Triple("cam-gt-src", "cam-gt-layer", "#8B5CF6"),
                                        Triple("bien-bao-src", "bien-bao-layer", "#F59E0B")
                                    ).forEach { (srcId, layerId, hex) ->
                                        style.addSource(GeoJsonSource(srcId, emptyFeatureCollection()))
                                        style.addLayer(CircleLayer(layerId, srcId).withProperties(
                                            PropertyFactory.circleRadius(8f), PropertyFactory.circleColor(hex),
                                            PropertyFactory.circleStrokeWidth(2.5f), PropertyFactory.circleStrokeColor("#FFFFFF")
                                        ))
                                    }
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
                    routes = routes,
                    selectedRouteIndex = selectedRouteIndex,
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
                    voiceProfile = voiceProfile,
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
                            val fetched = RoutingClient.fetchRoadRoutes(carLat, carLon, place.lat, place.lon, place.name)
                            if (fetched.isNotEmpty()) {
                                routes = fetched
                                selectedRouteIndex = 0
                                simIndex = 0
                                isNavigating = true
                                isOffRoute = false
                                isFollowGps = true
                                if (isVoiceEnabled) {
                                    tts?.speak("Tìm thấy ${fetched.size} tuyến đường tới ${place.name}", TextToSpeech.QUEUE_FLUSH, null, "nav")
                                }
                                val osmPts = RoutingClient.fetchOverpassSafetyPoints((carLat + place.lat) / 2, (carLon + place.lon) / 2)
                                if (osmPts.isNotEmpty()) safetyPoints = (safetyPoints + osmPts).distinctBy { it.id }
                            }
                        }
                    },
                    onSelectRouteIndex = { idx ->
                        selectedRouteIndex = idx
                        simIndex = 0
                    },
                    onRouteToPin = {
                        val pin = pinnedLocation ?: return@CockpitOverlay
                        scope.launch {
                            val fetched = RoutingClient.fetchRoadRoutes(carLat, carLon, pin.first, pin.second, "Điểm đã ghim")
                            if (fetched.isNotEmpty()) {
                                routes = fetched
                                selectedRouteIndex = 0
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
                    onSelectVoiceProfile = { voiceProfile = it },
                    onTestVoice = {
                        tts?.setPitch(voiceProfile.pitch)
                        tts?.setSpeechRate(voiceProfile.rate)
                        tts?.speak("Xin chào, tôi là trợ lý dẫn đường Lái Xe Việt", TextToSpeech.QUEUE_FLUSH, null, "test")
                    },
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
