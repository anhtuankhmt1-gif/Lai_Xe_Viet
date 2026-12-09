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
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import vn.laixeviet.nav.engine.ForwardConeEngine
import vn.laixeviet.nav.engine.KalmanFilter2D
import vn.laixeviet.nav.engine.SafetyPoint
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
            var carLat by remember { mutableDoubleStateOf(defaultLat) }
            var carLon by remember { mutableDoubleStateOf(defaultLon) }
            var carBearing by remember { mutableDoubleStateOf(28.0) }
            var speedKmh by remember { mutableIntStateOf(48) }
            val speedLimit by remember { mutableIntStateOf(50) }
            var safetyScore by remember { mutableIntStateOf(100) }
            var isHudMode by remember { mutableStateOf(false) }
            var isConvoyEnabled by remember { mutableStateOf(true) }
            var showEvStations by remember { mutableStateOf(true) }
            var showTrafficLayer by remember { mutableStateOf(true) }
            var isLiveGpsEnabled by remember { mutableStateOf(true) }
            var isLaneDrifting by remember { mutableStateOf(false) }
            var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }

            val (smoothLat, smoothLon) = kalman.update(carLat, carLon, highNoise = false)
            val alerts = ForwardConeEngine.scan(smoothLat, smoothLon, carBearing, speedKmh, vnSafetyPoints)

            DisposableEffect(isLiveGpsEnabled) {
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
                            if (gpsSpeed >= speedLimit + 3) {
                                safetyScore = (safetyScore - 5).coerceAtLeast(0)
                                tts?.speak("Bạn đang vượt quá tốc độ cho phép", TextToSpeech.QUEUE_FLUSH, null, "overspeed")
                            }
                        }
                        mapRef?.animateCamera(CameraUpdateFactory.newLatLng(LatLng(carLat, carLon)))
                    }
                }

                if (isLiveGpsEnabled && hasFine) {
                    @SuppressLint("MissingPermission")
                    fun startUpdates() {
                        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L).build()
                        fusedLocationClient.requestLocationUpdates(req, callback, Looper.getMainLooper())
                    }
                    startUpdates()
                }

                onDispose {
                    fusedLocationClient.removeLocationUpdates(callback)
                }
            }

            LaunchedEffect(isConvoyEnabled, showEvStations, showTrafficLayer, smoothLat, smoothLon, mapRef) {
                mapRef?.getStyle { style ->
                    style.getSourceAs<GeoJsonSource>("car-source")?.setGeoJson(
                        buildFeatureCollection(listOf(smoothLat to smoothLon))
                    )
                    style.getSourceAs<GeoJsonSource>("convoy-source")?.setGeoJson(
                        if (isConvoyEnabled) buildFeatureCollection(convoyMembers.map { it.lat to it.lon })
                        else emptyFeatureCollection()
                    )
                    style.getSourceAs<GeoJsonSource>("ev-source")?.setGeoJson(
                        if (showEvStations) buildFeatureCollection(evStations.map { it.lat to it.lon })
                        else emptyFeatureCollection()
                    )
                    val trafficLines = if (showTrafficLayer) {
                        listOf(
                            "traffic-green-source" to listOf(108.9736 to 11.5964, 109.0620 to 11.7850),
                            "traffic-amber-source" to listOf(109.0620 to 11.7850, 109.2150 to 11.9980),
                            "traffic-red-source" to listOf(109.2150 to 11.9980, 109.1917 to 12.2450)
                        )
                    } else {
                        listOf(
                            "traffic-green-source" to emptyList(),
                            "traffic-amber-source" to emptyList(),
                            "traffic-red-source" to emptyList()
                        )
                    }
                    trafficLines.forEach { (srcId, pts) ->
                        style.getSourceAs<GeoJsonSource>(srcId)?.setGeoJson(
                            if (pts.size >= 2) buildLineCollection(pts) else emptyFeatureCollection()
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        MapView(ctx).apply {
                            onCreate(null)
                            getMapAsync { map ->
                                mapRef = map
                                map.setStyle(Style.Builder().fromJson(vnStreetStyleJson)) { style ->
                                    style.addSource(GeoJsonSource("traffic-green-source", buildLineCollection(listOf(108.9736 to 11.5964, 109.0620 to 11.7850))))
                                    style.addLayer(LineLayer("traffic-green-layer", "traffic-green-source").withProperties(
                                        PropertyFactory.lineWidth(7f), PropertyFactory.lineColor("#10B981"), PropertyFactory.lineOpacity(0.8f)
                                    ))
                                    style.addSource(GeoJsonSource("traffic-amber-source", buildLineCollection(listOf(109.0620 to 11.7850, 109.2150 to 11.9980))))
                                    style.addLayer(LineLayer("traffic-amber-layer", "traffic-amber-source").withProperties(
                                        PropertyFactory.lineWidth(7f), PropertyFactory.lineColor("#F59E0B"), PropertyFactory.lineOpacity(0.8f)
                                    ))
                                    style.addSource(GeoJsonSource("traffic-red-source", buildLineCollection(listOf(109.2150 to 11.9980, 109.1917 to 12.2450))))
                                    style.addLayer(LineLayer("traffic-red-layer", "traffic-red-source").withProperties(
                                        PropertyFactory.lineWidth(7f), PropertyFactory.lineColor("#EF4444"), PropertyFactory.lineOpacity(0.8f)
                                    ))

                                    style.addSource(GeoJsonSource("camera-source", buildLabeledPointCollection(vnSafetyPoints.map { Triple(it.lat, it.lon, it.title) })))
                                    style.addLayer(CircleLayer("camera-layer", "camera-source").withProperties(
                                        PropertyFactory.circleRadius(8f),
                                        PropertyFactory.circleColor("#EF4444"),
                                        PropertyFactory.circleStrokeWidth(2.5f),
                                        PropertyFactory.circleStrokeColor("#FFFFFF")
                                    ))
                                    style.addLayer(SymbolLayer("camera-label-layer", "camera-source").withProperties(
                                        PropertyFactory.textField("{title}"),
                                        PropertyFactory.textSize(11f),
                                        PropertyFactory.textOffset(arrayOf(0f, 1.4f)),
                                        PropertyFactory.textColor("#1E293B"),
                                        PropertyFactory.textHaloColor("#FFFFFF"),
                                        PropertyFactory.textHaloWidth(1.5f)
                                    ))

                                    style.addSource(GeoJsonSource("convoy-source", buildFeatureCollection(convoyMembers.map { it.lat to it.lon })))
                                    style.addLayer(CircleLayer("convoy-layer", "convoy-source").withProperties(
                                        PropertyFactory.circleRadius(7f),
                                        PropertyFactory.circleColor("#3B82F6"),
                                        PropertyFactory.circleStrokeWidth(2f),
                                        PropertyFactory.circleStrokeColor("#FFFFFF")
                                    ))
                                    style.addSource(GeoJsonSource("ev-source", buildFeatureCollection(evStations.map { it.lat to it.lon })))
                                    style.addLayer(CircleLayer("ev-layer", "ev-source").withProperties(
                                        PropertyFactory.circleRadius(7f),
                                        PropertyFactory.circleColor("#10B981"),
                                        PropertyFactory.circleStrokeWidth(2f),
                                        PropertyFactory.circleStrokeColor("#FFFFFF")
                                    ))
                                    style.addSource(GeoJsonSource("car-source", buildFeatureCollection(listOf(smoothLat to smoothLon))))
                                    style.addLayer(CircleLayer("car-layer", "car-source").withProperties(
                                        PropertyFactory.circleRadius(10f),
                                        PropertyFactory.circleColor("#2563EB"),
                                        PropertyFactory.circleStrokeWidth(3f),
                                        PropertyFactory.circleStrokeColor("#FFFFFF")
                                    ))
                                }
                                map.cameraPosition = CameraPosition.Builder()
                                    .target(LatLng(defaultLat, defaultLon))
                                    .zoom(13.5)
                                    .build()
                            }
                        }
                    }
                )
                CockpitOverlay(
                    locationLabel = if (isLiveGpsEnabled) "📍 GPS Bảo An, Khánh Hòa" else "📍 Mô phỏng Bảo An, Khánh Hòa",
                    speedKmh = speedKmh,
                    speedLimitKmh = speedLimit,
                    safetyScore = safetyScore,
                    turnText = "Đi thẳng hướng Cao tốc Cam Lâm – Nha Trang",
                    alerts = alerts,
                    isHudMode = isHudMode,
                    isConvoyEnabled = isConvoyEnabled,
                    showEvStations = showEvStations,
                    showTrafficLayer = showTrafficLayer,
                    isLiveGpsEnabled = isLiveGpsEnabled,
                    isLaneDrifting = isLaneDrifting,
                    convoyMembers = convoyMembers,
                    evStations = evStations,
                    onToggleHud = { isHudMode = !isHudMode },
                    onToggleConvoy = { isConvoyEnabled = !isConvoyEnabled },
                    onToggleEv = { showEvStations = !showEvStations },
                    onToggleTraffic = { showTrafficLayer = !showTrafficLayer },
                    onToggleLiveGps = { isLiveGpsEnabled = !isLiveGpsEnabled },
                    onToggleLaneDrift = {
                        isLaneDrifting = !isLaneDrifting
                        if (isLaneDrifting) {
                            safetyScore = (safetyScore - 5).coerceAtLeast(0)
                            tts?.speak("Cảnh báo lệch làn đường", TextToSpeech.QUEUE_FLUSH, null, "ldws")
                        }
                    },
                    onAdjustSpeed = { delta ->
                        val nextSpeed = (speedKmh + delta).coerceIn(0, 140)
                        speedKmh = nextSpeed
                        if (nextSpeed >= speedLimit + 3) {
                            safetyScore = (safetyScore - 5).coerceAtLeast(0)
                            tts?.speak("Vượt quá tốc độ cho phép", TextToSpeech.QUEUE_FLUSH, null, "overspeed")
                        }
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

    private fun buildLabeledPointCollection(items: List<Triple<Double, Double, String>>): String {
        val features = items.joinToString(",") { (lat, lon, title) ->
            val safeTitle = title.replace("\"", "'")
            """{"type":"Feature","properties":{"title":"$safeTitle"},"geometry":{"type":"Point","coordinates":[$lon,$lat]}}"""
        }
        return """{"type":"FeatureCollection","features":[$features]}"""
    }

    private fun buildLineCollection(lonLatPts: List<Pair<Double, Double>>): String {
        val coords = lonLatPts.joinToString(",") { (lon, lat) -> "[$lon,$lat]" }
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
