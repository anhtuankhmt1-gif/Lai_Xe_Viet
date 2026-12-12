package vn.laixeviet.nav

import android.Manifest
import android.annotation.SuppressLint
import android.accounts.AccountManager
import android.app.Activity
import android.content.Intent
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Bundle
import android.net.Uri
import android.location.GnssStatus
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import android.os.Looper
import android.view.Gravity
import android.os.Handler
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.text.Normalizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import vn.laixeviet.nav.car.CarNavState
import vn.laixeviet.nav.car.NavigationForegroundService
import vn.laixeviet.nav.engine.*
import vn.laixeviet.nav.ui.*
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var toneGen: ToneGenerator? = null
    private val kalman = KalmanFilter2D()
    private var fusedLocationClient: FusedLocationProviderClient? = null
    private var onVoiceResultCallback: ((List<String>) -> Unit)? = null
    private var steeringVoiceTrigger: (() -> Unit)? = null
    private var isVoiceModalActive = false
    private var ttsReadyNonce by mutableIntStateOf(0)

    private val defaultLat = 11.5964
    private val defaultLon = 108.9736
    private val openFreeMap3DStyle = "https://tiles.openfreemap.org/styles/liberty"
    private val googleRoadStyleJson = """
        {
          "version": 8,
          "sources": {
            "google-roads": {
              "type": "raster",
              "tiles": [
                "https://mt0.google.com/vt/lyrs=m,traffic&hl=vi&x={x}&y={y}&z={z}",
                "https://mt1.google.com/vt/lyrs=m,traffic&hl=vi&x={x}&y={y}&z={z}",
                "https://mt2.google.com/vt/lyrs=m,traffic&hl=vi&x={x}&y={y}&z={z}",
                "https://mt3.google.com/vt/lyrs=m,traffic&hl=vi&x={x}&y={y}&z={z}"
              ],
              "tileSize": 256
            }
          },
          "layers": [
            {"id": "google-roads-layer", "type": "raster", "source": "google-roads", "minzoom": 0, "maxzoom": 20}
          ]
        }
    """.trimIndent()
    private val darkNightStyleUrl = "https://basemaps.cartocdn.com/gl/dark-matter-gl-style/style.json"
    private val satelliteStyleJson = """
        {
          "version": 8,
          "sources": {
            "google-sat": {
              "type": "raster",
              "tiles": [
                "https://mt0.google.com/vt/lyrs=y&hl=vi&x={x}&y={y}&z={z}",
                "https://mt1.google.com/vt/lyrs=y&hl=vi&x={x}&y={y}&z={z}",
                "https://mt2.google.com/vt/lyrs=y&hl=vi&x={x}&y={y}&z={z}",
                "https://mt3.google.com/vt/lyrs=y&hl=vi&x={x}&y={y}&z={z}"
              ],
              "tileSize": 256
            }
          },
          "layers": [
            {"id": "google-sat-tiles", "type": "raster", "source": "google-sat", "minzoom": 0, "maxzoom": 20}
          ]
        }
    """.trimIndent()
    private val vietnamOfflineStyleJson = """
        {
          "version": 8,
          "sources": {
            "vn-base": {
              "type": "geojson",
              "data": {
                "type": "FeatureCollection",
                "features": [
                  {
                    "type": "Feature",
                    "properties": {"kind": "mainland"},
                    "geometry": {
                      "type": "Polygon",
                      "coordinates": [[
                        [102.15,22.40],[103.50,22.80],[105.30,23.35],[106.75,21.85],[108.05,21.50],
                        [106.80,20.80],[105.90,19.80],[105.70,18.60],[106.65,17.45],[107.60,16.50],
                        [108.35,15.85],[109.25,13.80],[109.45,12.60],[109.20,11.80],[108.95,11.30],
                        [108.10,10.90],[107.10,10.35],[106.60,9.60],[105.15,8.60],[104.80,9.20],
                        [104.45,10.40],[105.75,10.90],[106.05,11.60],[107.55,12.40],[107.60,14.50],
                        [107.40,16.00],[106.20,17.50],[104.90,19.30],[103.80,20.80],[102.15,22.40]
                      ]]
                    }
                  },
                  {
                    "type": "Feature",
                    "properties": {"kind": "islands"},
                    "geometry": {
                      "type": "MultiPoint",
                      "coordinates": [[111.61,16.53],[112.33,16.83],[111.92,8.64],[114.30,10.38]]
                    }
                  }
                ]
              }
            }
          },
          "layers": [
            {"id": "bg", "type": "background", "paint": {"background-color": "#0B192C"}},
            {"id": "vn-land", "type": "fill", "source": "vn-base", "filter": ["==", "kind", "mainland"], "paint": {"fill-color": "#1E293B", "fill-outline-color": "#38BDF8"}},
            {"id": "vn-islands", "type": "circle", "source": "vn-base", "filter": ["==", "kind", "islands"], "paint": {"circle-radius": 5, "circle-color": "#FBBF24"}}
          ]
        }
    """.trimIndent()

    private val osmFallbackStyleJson = """
        {
          "version": 8,
          "sources": {
            "osm": {
              "type": "raster",
              "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
              "tileSize": 256
            }
          },
          "layers": [
            {"id": "osm-tiles", "type": "raster", "source": "osm", "minzoom": 0, "maxzoom": 19}
          ]
        }
    """.trimIndent()

    private var onPermissionGrantedCallback: (() -> Unit)? = null
    private var onScreenTouchWake: (() -> Unit)? = null
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            grants[Manifest.permission.RECORD_AUDIO] == true ||
            grants[Manifest.permission.CAMERA] == true
        ) {
            onPermissionGrantedCallback?.invoke()
            onPermissionGrantedCallback = null
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev?.action == MotionEvent.ACTION_DOWN) {
            onScreenTouchWake?.invoke()
        }
        return super.dispatchTouchEvent(ev)
    }

    private var onDriveCreateCallback: ((Uri?) -> Unit)? = null
    private var onDriveOpenCallback: ((Uri?) -> Unit)? = null
    private var onGoogleAccountCallback: ((String?) -> Unit)? = null
    private val createDriveBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        onDriveCreateCallback?.invoke(uri)
        onDriveCreateCallback = null
    }
    private val openDriveBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        onDriveOpenCallback?.invoke(uri)
        onDriveOpenCallback = null
    }
    private val pickGoogleAccountLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val email = if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        } else null
        onGoogleAccountCallback?.invoke(email)
        onGoogleAccountCallback = null
    }

    override fun onPause() {
        super.onPause()
        val saved = SettingsStore.load(this).first
        if (saved.autoSyncGoogleDrive && saved.googleDriveBackupUri.isNotBlank()) {
            syncLearnedToDriveBackground(saved.googleDriveBackupUri)
        }
    }

    private fun syncLearnedToDriveBackground(uriStr: String) {
        if (uriStr.isBlank()) return
        Thread {
            runCatching {
                val uri = Uri.parse(uriStr)
                contentResolver.openOutputStream(uri, "wt")?.use { os ->
                    os.write(LearnedSafetyStore.exportJsonString(this@MainActivity).toByteArray(Charsets.UTF_8))
                    os.flush()
                }
            }
        }.start()
    }

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isVoiceModalActive = false
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                .orEmpty()
            if (matches.isNotEmpty()) {
                onVoiceResultCallback?.invoke(matches)
            }
        }
    }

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

        val initError = runCatching {
            MapLibre.getInstance(applicationContext)
        }.exceptionOrNull()?.localizedMessage

        runCatching { tts = TextToSpeech(applicationContext, this) }
        toneGen = null
        runCatching { fusedLocationClient = LocationServices.getFusedLocationProviderClient(this) }
        runCatching {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.RECORD_AUDIO
                )
            )
        }

        setContent {
            if (initError != null) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF0F172A)).padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Lỗi khởi tạo bản đồ: $initError", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                return@setContent
            }

            val scope = rememberCoroutineScope()
            val lifecycleOwner = LocalLifecycleOwner.current
            var carLat by remember { mutableDoubleStateOf(defaultLat) }
            var carLon by remember { mutableDoubleStateOf(defaultLon) }
            var carBearing by remember { mutableDoubleStateOf(0.0) }
            var targetGpsLat by remember { mutableDoubleStateOf(defaultLat) }
            var targetGpsLon by remember { mutableDoubleStateOf(defaultLon) }
            var targetGpsBearing by remember { mutableDoubleStateOf(0.0) }
            var lastGpsFixMs by remember { mutableLongStateOf(0L) }
            var lastAutoOfflineMs by remember { mutableLongStateOf(0L) }
            var lastAutoOfflineLat by remember { mutableDoubleStateOf(0.0) }
            var lastAutoOfflineLon by remember { mutableDoubleStateOf(0.0) }
            var lastMovingSpeedKmh by remember { mutableIntStateOf(0) }
            var imuHeadingDeg by remember { mutableFloatStateOf(-1f) }
            var isGpsSignalLost by remember { mutableStateOf(false) }
            var manualZoomUntilMs by remember { mutableLongStateOf(0L) }
            var speedKmh by remember { mutableIntStateOf(0) }
            var speedLimit by remember { mutableIntStateOf(50) }
            var bottomBarHeightPx by remember { mutableIntStateOf(0) }
            var bottomBarTopYPx by remember { mutableFloatStateOf(0f) }
            var lookAheadMeters by remember { mutableDoubleStateOf(180.0) }
            var lastCarGeoLat by remember { mutableDoubleStateOf(0.0) }
            var lastCarGeoLon by remember { mutableDoubleStateOf(0.0) }
            var lastLockPerp by remember { mutableStateOf<Boolean?>(null) }
            var lastCarIconRotate by remember { mutableFloatStateOf(-999f) }
            var liveRoadInfo by remember { mutableStateOf<RoadSpeedInfo?>(null) }
            var activeSignOverrideLimit by remember { mutableStateOf<Int?>(null) }
            var activeSignOverrideLat by remember { mutableDoubleStateOf(0.0) }
            var activeSignOverrideLon by remember { mutableDoubleStateOf(0.0) }
            var lastLiveRoadSpeedKmh by remember { mutableIntStateOf(-1) }
            val initialSaved = remember { SettingsStore.load(this@MainActivity) }
            var settings by remember { mutableStateOf(initialSaved.first) }
            val currentVehicleBitmap = remember(settings.vehicleIconStyle, settings.vehicleColor) {
                buildVehicleBitmap(settings.vehicleIconStyle, settings.vehicleColor)
            }
            var latestRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
            var updateStatusText by remember { mutableStateOf<String?>(null) }
            var isCheckingUpdate by remember { mutableStateOf(false) }
            var isDownloadingUpdate by remember { mutableStateOf(false) }
            var downloadProgress by remember { mutableFloatStateOf(0f) }
            var isHudMode by remember { mutableStateOf(false) }
            var isNavigating by remember { mutableStateOf(false) }
            var isPaused by remember { mutableStateOf(false) }
            var wasSimulatingBeforePause by remember { mutableStateOf(false) }
            var isSimulating by remember { mutableStateOf(false) }
            var simAutoSpeed by remember { mutableStateOf(false) }
            var simSpeedKmh by remember { mutableIntStateOf(50) }
            var simIndex by remember { mutableIntStateOf(0) }
            var isFollowGps by remember { mutableStateOf(true) }
            var isNorthUp by remember { mutableStateOf(false) }
            var isRouteOverview by remember { mutableStateOf(false) }
            var isRouteDetailsOpen by remember { mutableStateOf(false) }
            var hasLocationPerm by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                )
            }
            var hasAudioPerm by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                )
            }
            SideEffect {
                onPermissionGrantedCallback = {
                    hasLocationPerm = ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    hasAudioPerm = ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                }
            }
            var isRerouting by remember { mutableStateOf(false) }
            var lastRerouteMs by remember { mutableLongStateOf(0L) }
            var lastSpeedWarnMs by remember { mutableLongStateOf(0L) }
            var audioMode by remember { mutableStateOf(AudioMode.ALL) }
            var voiceProfile by remember { mutableStateOf(initialSaved.second) }
            var isOffRoute by remember { mutableStateOf(false) }
            var pinnedLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }
            var aiReplyBanner by remember { mutableStateOf<String?>(null) }
            var isAiVoiceOverlayOpen by remember { mutableStateOf(false) }
            var isAiListening by remember { mutableStateOf(false) }
            var aiListeningPartial by remember { mutableStateOf("") }
            var aiCameraStatus by remember { mutableStateOf(AiCameraUiStatus()) }
            var lastScreenTouchMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
            var isAutoDimmed by remember { mutableStateOf(false) }
            val aiCameraEngineRef = remember { mutableStateOf<AiCameraEngine?>(null) }

            DisposableEffect(Unit) {
                onScreenTouchWake = {
                    lastScreenTouchMs = System.currentTimeMillis()
                    if (isAutoDimmed) {
                        isAutoDimmed = false
                        val lp = window.attributes
                        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        window.attributes = lp
                    }
                }
                onDispose {
                    onScreenTouchWake = null
                }
            }

            LaunchedEffect(settings.cameraAiEnabled, settings.cameraAiAutoDim, lastScreenTouchMs) {
                if (!settings.cameraAiEnabled || !settings.cameraAiAutoDim) {
                    if (isAutoDimmed) {
                        isAutoDimmed = false
                        val lp = window.attributes
                        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        window.attributes = lp
                    }
                    return@LaunchedEffect
                }
                delay(12_000L)
                if (settings.cameraAiEnabled && settings.cameraAiAutoDim) {
                    isAutoDimmed = true
                    val lp = window.attributes
                    lp.screenBrightness = 0.02f
                    window.attributes = lp
                }
            }
            var routes by remember { mutableStateOf<List<NavRoute>>(emptyList()) }
            var selectedRouteIndex by remember { mutableIntStateOf(0) }
            var currentStepIndex by remember { mutableIntStateOf(0) }
            var learnedPoints by remember { mutableStateOf(LearnedSafetyStore.loadAll(this@MainActivity)) }
            var safetyPoints by remember { mutableStateOf((baseSafetyPoints + learnedPoints).distinctBy { it.id }) }
            val communityQueue = remember { mutableStateListOf<SafetyPoint>() }
            var pendingCommunityPoint by remember { mutableStateOf<SafetyPoint?>(null) }
            var searchResults by remember { mutableStateOf<List<SearchPlace>>(emptyList()) }
            var recentSearches by remember { mutableStateOf(OfflineRouteCache.loadRecentSearches(this@MainActivity)) }
            var incidents by remember {
                mutableStateOf(
                    listOf(
                        CommunityIncident("inc_demo_1", "Kẹt xe nhẹ", "🚗", 11.6520, 109.0020, 3),
                        CommunityIncident("inc_demo_2", "CSGT / Kiểm tra tốc độ", "👮", 11.7410, 109.0410, 5)
                    )
                )
            }
            var offlineCacheStatus by remember { mutableStateOf<String?>(null) }
            var downloadedOfflineRegions by remember { mutableStateOf<List<DownloadedRegionInfo>>(emptyList()) }
            var offlineDownloadProgress by remember { mutableIntStateOf(0) }
            var isFloatingBubbleActive by remember { mutableStateOf(FloatingBubbleState.isRunning) }
            var autoStartedBubble by remember { mutableStateOf(false) }
            var isSearching by remember { mutableStateOf(false) }
            var appliedStyleMode by remember { mutableStateOf(MapStyleMode.LIGHT_3D) }
            var mapZoomLevel by remember { mutableDoubleStateOf(15.8) }
            var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
            var mapViewRef by remember { mutableStateOf<MapView?>(null) }
            val spokenAlertTimes = remember { mutableMapOf<String, Long>() }
            val spokenExitTimes = remember { mutableMapOf<String, Long>() }
            var spokenTollId by remember { mutableStateOf<String?>(null) }

            val activeRoute = routes.getOrNull(selectedRouteIndex)
            val smoothLat = carLat
            val smoothLon = carLon
            val safeDistanceMeters = RoutingClient.safeFollowingDistanceMeters(speedKmh.coerceAtLeast(speedLimit))

            fun checkUpdate(silent: Boolean = false) {
                if (isCheckingUpdate) return
                scope.launch {
                    isCheckingUpdate = true
                    if (!silent) updateStatusText = "Đang kiểm tra phiên bản mới trên GitHub..."
                    val res = OtaUpdateManager.checkLatestRelease()
                    res.onSuccess { info ->
                        latestRelease = info
                        if (info.hasUpdate) {
                            updateStatusText = "Đã tìm thấy bản mới ${info.tagName} (${info.publishedAt})!"
                            if (silent) {
                                
                            }
                        } else if (!silent) {
                            updateStatusText = "Bạn đang dùng phiên bản mới nhất (${info.tagName})."
                        } else {
                            updateStatusText = null
                        }
                    }.onFailure { err ->
                        if (!silent) updateStatusText = err.localizedMessage ?: "Không kiểm tra được cập nhật."
                    }
                    isCheckingUpdate = false
                }
            }

            fun playAlertDing() {
                // Đã tắt tiếng bíp cảnh báo liên tục theo yêu cầu người dùng
            }

            fun applyVoiceProfile(profile: VoiceProfile) {
                val engine = tts ?: return
                runCatching {
                    val viVoices = engine.voices?.filter {
                        it.locale.language.equals("vi", ignoreCase = true) && !it.isNetworkConnectionRequired
                    }.orEmpty()
                    if (profile.isMale) {
                        val maleVoice = viVoices.firstOrNull { v ->
                            val n = v.name.lowercase()
                            n.contains("male") || n.contains("nam") || n.contains("vid") || n.contains("vic") || n.contains("gft-m")
                        } ?: viVoices.firstOrNull { v ->
                            val n = v.name.lowercase()
                            !n.contains("female") && !n.contains("nu") && !n.contains("gft") && v != engine.defaultVoice
                        }
                        if (maleVoice != null) {
                            engine.voice = maleVoice
                        }
                    } else {
                        val femaleVoice = viVoices.firstOrNull { v ->
                            val n = v.name.lowercase()
                            n.contains("female") || n.contains("nu") || n.contains("gft")
                        }
                        if (femaleVoice != null) {
                            engine.voice = femaleVoice
                        }
                    }
                    engine.setPitch(profile.pitch)
                    engine.setSpeechRate(profile.rate)
                }
            }

            fun forwardLookTarget(lat: Double, lon: Double, bearingDeg: Double, zoom: Double, is3d: Boolean): LatLng {
                val baseMeters = if (is3d) 300.0 else 205.0
                val distMeters = (baseMeters * Math.pow(2.0, 16.2 - zoom)).coerceIn(24.0, 2000.0)
                val rad = Math.toRadians(bearingDeg)
                val dLat = (distMeters * Math.cos(rad)) / 111320.0
                val dLon = (distMeters * Math.sin(rad)) / (111320.0 * Math.cos(Math.toRadians(lat)).coerceAtLeast(0.2))
                return LatLng(lat + dLat, lon + dLon)
            }

            fun offsetTargetMeters(lat: Double, lon: Double, bearingDeg: Double, distMeters: Double): LatLng {
                val rad = Math.toRadians(bearingDeg)
                val dLat = (distMeters * Math.cos(rad)) / 111320.0
                val dLon = (distMeters * Math.sin(rad)) / (111320.0 * Math.cos(Math.toRadians(lat)).coerceAtLeast(0.2))
                return LatLng(lat + dLat, lon + dLon)
            }

            fun buildCarCameraPosition(lat: Double, lon: Double, bearingDeg: Double, zoom: Double, tiltDeg: Double): CameraPosition {
                val target = offsetTargetMeters(lat, lon, bearingDeg, lookAheadMeters)
                return CameraPosition.Builder()
                    .target(target)
                    .bearing(bearingDeg)
                    .zoom(zoom)
                    .tilt(tiltDeg)
                    .build()
            }

            fun speakIfAllowed(text: String, isAlert: Boolean, utteranceId: String) {
                val allowed = when (audioMode) {
                    AudioMode.ALL -> true
                    AudioMode.ALERTS_ONLY -> isAlert
                    AudioMode.MUTE -> false
                }
                if (allowed) {
                    runCatching {
                        val qMode = if (isAlert || tts?.isSpeaking == true) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
                        tts?.speak(text, qMode, null, utteranceId)
                    }
                }
            }

            fun enterNavigationState() {
                isNavigating = true
                isFollowGps = true
                isNorthUp = false
                isRouteOverview = false
                manualZoomUntilMs = 0L
                val navRoute = activeRoute
                if (navRoute != null && navRoute.totalDistanceMeters >= 20_000 && settings.autoCacheRouteTiles) {
                    val styleUrl = when (settings.mapStyleMode) {
                        MapStyleMode.DARK_NIGHT -> "https://tiles.openfreemap.org/styles/dark"
                        MapStyleMode.SATELLITE -> "https://tiles.openfreemap.org/styles/positron"
                        MapStyleMode.LIGHT_3D -> "https://tiles.openfreemap.org/styles/liberty"
                    }
                    OfflineMapManager.autoCacheRouteCorridor(
                        this@MainActivity,
                        styleUrl,
                        navRoute.coordinates,
                        resources.displayMetrics.density
                    ) { status -> offlineCacheStatus = status }
                }
                val curveDeg = navRoute?.let { RoutingClient.upcomingCurveDegrees(it.coordinates, carLat, carLon) } ?: 0.0
                        val targetZ = RoutingClient.smartZoomForSpeed(speedKmh, settings.defaultNavZoom.toDouble(), curveDeg)
                mapZoomLevel = targetZ
                val camBearing = carBearing
                mapRef?.animateCamera(
                    CameraUpdateFactory.newCameraPosition(
                        buildCarCameraPosition(
                            carLat, carLon, camBearing, targetZ,
                            if (settings.is3dPerspective) RoutingClient.smartTiltForSpeed(speedKmh) else 0.0
                        )
                    ),
                    420
                )
            }

            val enabledSafetyPoints = remember(
                safetyPoints,
                settings.showCameraLayer,
                settings.alertCamPhatNguoi,
                settings.alertCamTocDo,
                settings.alertCamDenDo,
                settings.alertCamGiaoThong,
                settings.alertSpeedSigns
            ) {
                if (!settings.showCameraLayer) emptyList()
                else safetyPoints.filter { pt ->
                    when (pt.category) {
                        SafetyCategory.CAMERA_PHAT_NGUOI -> settings.alertCamPhatNguoi
                        SafetyCategory.CAMERA_TOC_DO -> settings.alertCamTocDo
                        SafetyCategory.CAMERA_DEN_DO -> settings.alertCamDenDo
                        SafetyCategory.CAMERA_GIAO_THONG -> settings.alertCamGiaoThong
                        SafetyCategory.BIEN_BAO -> settings.alertSpeedSigns
                    }
                }
            }
            val allConeAlerts = remember(smoothLat, smoothLon, carBearing, speedKmh, enabledSafetyPoints, activeRoute) {
                ForwardConeEngine.scan(
                    carLat = smoothLat,
                    carLon = smoothLon,
                    carBearingDeg = carBearing,
                    speedKmh = speedKmh,
                    points = enabledSafetyPoints,
                    routeCoords = activeRoute?.coordinates.orEmpty()
                )
            }
            val cameraAlerts = remember(allConeAlerts) { allConeAlerts.take(2) }

            val nearestToll = remember(smoothLat, smoothLon, settings.showTollAlerts) {
                if (!settings.showTollAlerts) null
                else RoutingClient.nationwideTolls
                    .map { t -> t to RoutingClient.haversineMeters(smoothLat, smoothLon, t.lat, t.lon).toInt() }
                    .filter { it.second <= 2000 }
                    .minByOrNull { it.second }
            }

            fun handleAiCommandCandidates(candidates: List<String>) {
                scope.launch {
                val remDist = activeRoute?.let { r ->
                    val steps = r.steps
                    if (steps.isEmpty()) r.totalDistanceMeters
                    else steps.drop(currentStepIndex.coerceIn(0, steps.size)).sumOf { it.distanceMeters }
                } ?: 0
                val remDur = if (activeRoute != null && activeRoute!!.totalDistanceMeters > 0) {
                    (activeRoute!!.totalDurationSec.toDouble() * remDist / activeRoute!!.totalDistanceMeters).toInt()
                } else 0
                val roadNow = activeRoute?.steps?.getOrNull(currentStepIndex.coerceIn(0, (activeRoute?.steps?.lastIndex ?: 0).coerceAtLeast(0)))?.roadName
                    ?: liveRoadInfo?.roadName ?: "Đường bộ Việt Nam"

                val cmd = VoiceAiAssistant.parseWithOptionalGemini(
                    candidates = candidates,
                    ctx = AiNavContext(
                        currentSpeedKmh = speedKmh,
                        speedLimitKmh = speedLimit,
                        safeDistanceMeters = safeDistanceMeters,
                        currentRoadName = roadNow,
                        remainingDistanceMeters = remDist,
                        remainingDurationSec = remDur,
                        isNavigating = isNavigating,
                        nearestCamera = cameraAlerts.firstOrNull(),
                        nearestToll = nearestToll
                    ),
                    apiKey = settings.geminiApiKey
                )
                when (cmd) {
                    is AiCommand.StopNavigation -> {
                        isNavigating = false
                        isPaused = false
                        isSimulating = false
                        speedKmh = 0
                        routes = emptyList()
                        aiReplyBanner = "Đã dừng dẫn đường."
                        speakIfAllowed("Đã dừng dẫn đường", false, "ai_stop")
                    }
                    is AiCommand.StartNavigation -> {
                        if (routes.isNotEmpty()) {
                            enterNavigationState()
                            aiReplyBanner = "Bắt đầu dẫn đường."
                            speakIfAllowed("Bắt đầu dẫn đường", false, "ai_start")
                        } else {
                            aiReplyBanner = "Chưa có tuyến đường. Hãy nói điểm đến để tôi tìm đường."
                            speakIfAllowed(aiReplyBanner!!, false, "ai_start_none")
                        }
                    }
                    is AiCommand.PauseNavigation -> {
                        isNavigating = false
                        isPaused = true
                        wasSimulatingBeforePause = isSimulating
                        isSimulating = false
                        speedKmh = 0
                        aiReplyBanner = "Đã tạm dừng dẫn đường."
                        speakIfAllowed("Đã tạm dừng", false, "ai_pause")
                    }
                    is AiCommand.ResumeNavigation -> {
                        if (routes.isNotEmpty()) {
                            enterNavigationState()
                            if (wasSimulatingBeforePause) isSimulating = true
                            aiReplyBanner = "Tiếp tục dẫn đường."
                            speakIfAllowed("Tiếp tục dẫn đường", false, "ai_resume")
                        }
                    }
                    is AiCommand.SwitchAlternateRoute -> {
                        if (routes.size > 1) {
                            selectedRouteIndex = (selectedRouteIndex + 1) % routes.size
                            aiReplyBanner = "Đã chuyển sang ${routes[selectedRouteIndex].routeLabel}."
                            speakIfAllowed("Đã chuyển tuyến đường khác", false, "ai_alt")
                        } else {
                            aiReplyBanner = "Hiện chỉ có một tuyến đường."
                        }
                    }
                    is AiCommand.ToggleSimulation -> {
                        isSimulating = cmd.enable
                        if (!cmd.enable) speedKmh = 0
                        aiReplyBanner = if (cmd.enable) "Đã bật chế độ giả lập di chuyển." else "Đã tắt chế độ giả lập."
                        speakIfAllowed(aiReplyBanner!!, false, "ai_sim")
                    }
                    is AiCommand.ToggleHud -> {
                        isHudMode = cmd.enable
                        aiReplyBanner = if (cmd.enable) "Đã bật chế độ HUD." else "Đã tắt HUD."
                    }
                    is AiCommand.Toggle3D -> {
                        settings = settings.copy(is3dPerspective = cmd.enable)
                        aiReplyBanner = if (cmd.enable) "Đã bật bản đồ 3D." else "Đã chuyển bản đồ 2D."
                        speakIfAllowed(aiReplyBanner!!, false, "ai_3d")
                    }
                    is AiCommand.SetMapStyle -> {
                        settings = settings.copy(mapStyleMode = cmd.mode)
                        aiReplyBanner = "Đã đổi giao diện bản đồ: ${cmd.mode.label}."
                        speakIfAllowed(aiReplyBanner!!, false, "ai_style")
                    }
                    is AiCommand.ZoomMap -> {
                        manualZoomUntilMs = System.currentTimeMillis() + 6000L
                        val targetZ = (mapZoomLevel + cmd.delta).coerceIn(5.0, 19.5)
                        mapZoomLevel = targetZ
                        mapRef?.animateCamera(CameraUpdateFactory.zoomTo(targetZ), 300)
                        aiReplyBanner = if (cmd.delta > 0) "Đã phóng to bản đồ." else "Đã thu nhỏ bản đồ."
                    }
                    is AiCommand.RecenterMap -> {
                        isFollowGps = true
                        isRouteOverview = false
                        isNorthUp = false
                        aiReplyBanner = "Đã đưa bản đồ về vị trí xe."
                    }
                    is AiCommand.ToggleRouteOverview -> {
                        isRouteOverview = !isRouteOverview
                        aiReplyBanner = if (isRouteOverview) "Đang xem toàn tuyến." else "Đã quay lại góc nhìn dẫn đường."
                    }
                    is AiCommand.SetAvoidTolls -> {
                        settings = settings.copy(avoidTolls = cmd.enable)
                        aiReplyBanner = if (cmd.enable) "Đã bật tránh trạm thu phí BOT." else "Đã tắt tránh trạm thu phí."
                        speakIfAllowed(aiReplyBanner!!, false, "ai_toll")
                    }
                    is AiCommand.SetAvoidMotorways -> {
                        settings = settings.copy(avoidMotorways = cmd.enable)
                        aiReplyBanner = if (cmd.enable) "Đã bật tránh đường cao tốc." else "Đã tắt tránh cao tốc."
                        speakIfAllowed(aiReplyBanner!!, false, "ai_mw")
                    }
                    is AiCommand.Mute -> {
                        audioMode = AudioMode.MUTE
                        aiReplyBanner = "Đã tắt âm thanh cảnh báo."
                    }
                    is AiCommand.Unmute -> {
                        audioMode = AudioMode.ALL
                        aiReplyBanner = "Đã bật giọng nói trợ lý AI."
                        speakIfAllowed(aiReplyBanner!!, false, "ai_unmute")
                    }
                    is AiCommand.SearchNearby -> {
                        aiReplyBanner = "Đang tìm ${cmd.label} gần đây..."
                        speakIfAllowed("Đang tìm ${cmd.label} gần bạn", false, "ai_poi")
                        scope.launch {
                            val curRouteCoords = activeRoute?.coordinates
                            val places = if (isNavigating && curRouteCoords != null && curRouteCoords.size >= 2) {
                                RoutingClient.searchAlongRoute(cmd.amenityTag, cmd.label, curRouteCoords, carLat, carLon)
                            } else {
                                RoutingClient.searchNearbyCategory(cmd.amenityTag, cmd.label, carLat, carLon)
                            }
                            val top = places.firstOrNull()
                            if (top == null) {
                                aiReplyBanner = "Chưa tìm thấy ${cmd.label} gần đây."
                                speakIfAllowed(aiReplyBanner!!, false, "ai_poi_none")
                            } else {
                                val fetched = RoutingClient.fetchRoadRoutes(
                                    carLat, carLon, top.lat, top.lon, top.name,
                                    avoidTolls = settings.avoidTolls, avoidMotorways = settings.avoidMotorways, isMotorbike = (settings.vehicleIconStyle == VehicleIconStyle.MOTORBIKE), isHeavyTruck = (settings.vehicleType == VehicleType.TRUCK_HEAVY)
                                )
                                if (fetched.isNotEmpty()) {
                                    routes = fetched
                                    selectedRouteIndex = 0
                                    simIndex = 0
                                    isOffRoute = false
                                    enterNavigationState()
                                    aiReplyBanner = "Đang dẫn đường tới ${top.name} (${top.subtitle})"
                                    speakIfAllowed("Tìm thấy ${top.name}, ${top.subtitle}. Bắt đầu dẫn đường.", false, "ai_poi_go")
                                }
                            }
                        }
                    }
                    is AiCommand.AnswerText -> {
                        aiReplyBanner = cmd.reply
                        speakIfAllowed(cmd.reply, true, "ai_ans")
                    }
                    is AiCommand.NavigateTo -> {
                        aiReplyBanner = "Đang tìm địa chỉ gần nhất cho \"${cmd.query}\"..."
                        scope.launch {
                            val places = RoutingClient.searchVietnamPlaces(cmd.query, carLat, carLon, settings.goongApiKey)
                            val top = places.minByOrNull { RoutingClient.haversineMeters(carLat, carLon, it.lat, it.lon) }
                            if (top == null) {
                                aiReplyBanner = "Không tìm thấy địa điểm \"${cmd.query}\"."
                                speakIfAllowed(aiReplyBanner!!, false, "ai_notfound")
                            } else {
                                val fetched = RoutingClient.fetchRoadRoutes(
                                    carLat, carLon, top.lat, top.lon, top.name,
                                    avoidTolls = settings.avoidTolls, avoidMotorways = settings.avoidMotorways, isMotorbike = (settings.vehicleIconStyle == VehicleIconStyle.MOTORBIKE), isHeavyTruck = (settings.vehicleType == VehicleType.TRUCK_HEAVY)
                                )
                                if (fetched.isNotEmpty()) {
                                    routes = fetched
                                    selectedRouteIndex = 0
                                    simIndex = 0
                                    isOffRoute = false
                                    enterNavigationState()
                                    val km = fetched[0].totalDistanceMeters / 1000.0
                                    val mins = (fetched[0].totalDurationSec / 60).coerceAtLeast(1)
                                    aiReplyBanner = String.format("Đang dẫn đường tới %s (gần nhất · %.1f km · %d phút)", top.name, km, mins)
                                    speakIfAllowed("Đã chọn điểm gần nhất: ${top.name}, cách ${String.format("%.1f", km)} ki lô mét.", false, "ai_nav")
                                } else {
                                    aiReplyBanner = "Không tính được tuyến đường tới ${top.name}."
                                }
                            }
                        }
                    }
                }
                }
            }

            fun handleAiCommandText(rawText: String) = handleAiCommandCandidates(listOf(rawText))

            onVoiceResultCallback = { candidates -> handleAiCommandCandidates(candidates) }

            var activeAiRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
            DisposableEffect(Unit) {
                val rec = if (SpeechRecognizer.isRecognitionAvailable(this@MainActivity)) {
                    runCatching { SpeechRecognizer.createSpeechRecognizer(this@MainActivity) }.getOrNull()
                } else null
                rec?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isAiListening = true
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        isAiListening = false
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                    override fun onError(error: Int) {
                        isAiListening = false
                        isVoiceModalActive = false
                        aiListeningPartial = ""
                        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            aiReplyBanner = "Chưa nghe rõ lệnh, hãy chạm biểu tượng mic để nói lại."
                        } else if (error != SpeechRecognizer.ERROR_CLIENT) {
                            aiReplyBanner = "Không nhận dạng được giọng nói (mã $error). Hãy chạm mic để thử lại."
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull { it.isNotBlank() }?.trim()
                        if (!partial.isNullOrBlank()) {
                            aiListeningPartial = partial
                        }
                    }
                    override fun onResults(results: Bundle?) {
                        isAiListening = false
                        isVoiceModalActive = false
                        aiListeningPartial = ""
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.map { it.trim() }
                            ?.filter { it.isNotBlank() }
                            .orEmpty()
                        if (matches.isNotEmpty()) {
                            handleAiCommandCandidates(matches)
                        }
                    }
                })
                activeAiRecognizer = rec
                onDispose {
                    runCatching { rec?.destroy() }
                    activeAiRecognizer = null
                }
            }

            fun closeAiOverlay() {
                isAiVoiceOverlayOpen = false
                isAiListening = false
                isVoiceModalActive = false
                aiListeningPartial = ""
                runCatching { activeAiRecognizer?.cancel() }
            }

            fun startVoiceRecognition(fromMicToggle: Boolean = false) {
                steeringVoiceTrigger = { startVoiceRecognition(false) }
                isAiVoiceOverlayOpen = true
                if (!hasAudioPerm) {
                    aiReplyBanner = "Vui lòng cấp quyền Micro để ra lệnh bằng giọng nói."
                    permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    return
                }
                if (fromMicToggle && isAiListening) {
                    isAiListening = false
                    isVoiceModalActive = false
                    runCatching { activeAiRecognizer?.stopListening() }
                    return
                }
                val rec = activeAiRecognizer
                if (rec == null || !SpeechRecognizer.isRecognitionAvailable(this@MainActivity)) {
                    isAiListening = false
                    isVoiceModalActive = false
                    aiReplyBanner = "Thiết bị chưa bật dịch vụ nhận dạng giọng nói Google."
                    return
                }
                aiReplyBanner = null
                aiListeningPartial = ""
                isVoiceModalActive = true
                isAiListening = true
                val started = runCatching {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "vi-VN")
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                    }
                    rec.startListening(intent)
                }.isSuccess
                if (!started) {
                    isAiListening = false
                    isVoiceModalActive = false
                    aiReplyBanner = "Không thể khởi động micro ngay lúc này. Hãy chạm mic để thử lại."
                }
            }
            steeringVoiceTrigger = { startVoiceRecognition(false) }

            fun normalizeVi(input: String): String {
                val n = Normalizer.normalize(input, Normalizer.Form.NFD)
                return n.replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
                    .replace('đ', 'd')
                    .replace('Đ', 'D')
                    .lowercase()
                    .trim()
            }

            DisposableEffect(settings.wakeWordEnabled, settings.wakeWordPhrase, hasAudioPerm) {
                val wakeNorm = normalizeVi(settings.wakeWordPhrase)
                if (!settings.wakeWordEnabled || !hasAudioPerm || wakeNorm.isBlank() ||
                    !SpeechRecognizer.isRecognitionAvailable(this@MainActivity)
                ) {
                    onDispose {}
                } else {
                val handler = Handler(Looper.getMainLooper())
                val disposed = java.util.concurrent.atomic.AtomicBoolean(false)
                val sttBusy = java.util.concurrent.atomic.AtomicBoolean(false)
                val recognizer = SpeechRecognizer.createSpeechRecognizer(this@MainActivity)
                val listenIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2800L)
                }

                // Không bao giờ đụng STREAM_RING hay STREAM_NOTIFICATION để tránh rung liên tục; chỉ dùng ADJUST_MUTE trên STREAM_SYSTEM / STREAM_MUSIC
                val audioMgr = getSystemService(AUDIO_SERVICE) as? AudioManager
                var mutedSys = false
                var mutedMusic = false
                fun muteWakeBeep() {
                    if (audioMgr == null) return
                    runCatching {
                        if (!mutedSys && !audioMgr.isStreamMute(AudioManager.STREAM_SYSTEM)) {
                            audioMgr.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
                            mutedSys = true
                        }
                        if (!mutedMusic && !audioMgr.isMusicActive && !audioMgr.isStreamMute(AudioManager.STREAM_MUSIC)) {
                            audioMgr.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                            mutedMusic = true
                        }
                    }
                }
                fun restoreWakeBeep() {
                    if (audioMgr == null) return
                    runCatching {
                        if (mutedSys) {
                            audioMgr.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
                            mutedSys = false
                        }
                        if (mutedMusic) {
                            audioMgr.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                            mutedMusic = false
                        }
                    }
                }

                // Tiền xử lý bằng AudioRecord im lặng 100%, chỉ bật SpeechRecognizer khi có giọng nói thật
                var vadThread: Thread? = null
                fun startSilentVad() {
                    if (disposed.get() || sttBusy.get()) return
                    vadThread = Thread {
                        val rate = 16000
                        val minBuf = AudioRecord.getMinBufferSize(
                            rate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT
                        ).coerceAtLeast(2048)
                        @SuppressLint("MissingPermission")
                        val rec = runCatching {
                            AudioRecord(
                                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                                rate,
                                AudioFormat.CHANNEL_IN_MONO,
                                AudioFormat.ENCODING_PCM_16BIT,
                                minBuf
                            )
                        }.getOrNull()
                        if (rec != null) {
                        val buf = ShortArray(minBuf / 2)
                        var hitFrames = 0
                        runCatching {
                            if (rec.state == AudioRecord.STATE_INITIALIZED) {
                            rec.startRecording()
                            while (!disposed.get() && !sttBusy.get()) {
                                if (tts?.isSpeaking == true || isVoiceModalActive) {
                                    hitFrames = 0
                                    Thread.sleep(250L)
                                    continue
                                }
                                val read = rec.read(buf, 0, buf.size)
                                if (read > 0) {
                                    var sum = 0.0
                                    for (i in 0 until read) {
                                        val s = buf[i].toDouble()
                                        sum += s * s
                                    }
                                    val rms = kotlin.math.sqrt(sum / read)
                                    if (rms > 650.0) {
                                        hitFrames++
                                        if (hitFrames >= 2) {
                                            sttBusy.set(true)
                                            break
                                        }
                                    } else {
                                        hitFrames = 0
                                    }
                                }
                            }
                            }
                        }
                        runCatching { rec.stop() }
                        runCatching { rec.release() }
                        }
                        if (!disposed.get() && sttBusy.get()) {
                            handler.post {
                                if (!disposed.get()) {
                                    muteWakeBeep()
                                    runCatching { recognizer.startListening(listenIntent) }
                                    handler.postDelayed({ restoreWakeBeep() }, 900L)
                                } else {
                                    sttBusy.set(false)
                                }
                            }
                        }
                    }.apply { isDaemon = true; start() }
                }

                fun scheduleVadRestart(delayMs: Long = 500L) {
                    if (disposed.get()) return
                    handler.postDelayed({
                        if (!disposed.get()) {
                            sttBusy.set(false)
                            startSilentVad()
                        }
                    }, delayMs)
                }

                fun handleWakeSpeech(raw: String): Boolean {
                    val norm = normalizeVi(raw)
                    val idx = norm.indexOf(wakeNorm)
                    if (idx < 0) return false
                    // Tắt hoàn toàn âm thanh ding & TTS phản hồi khi đánh thức AI bằng khẩu lệnh
                    val afterRaw = norm.substring((idx + wakeNorm.length).coerceAtMost(norm.length)).trim()
                    if (afterRaw.length >= 3) {
                        aiReplyBanner = "🎙️ Đã nhận khẩu lệnh: $afterRaw"
                        handleAiCommandText(afterRaw)
                    } else {
                        aiReplyBanner = "🎙️ Trợ lý AI đang nghe lệnh..."
                        handler.postDelayed({ if (!disposed.get()) startVoiceRecognition() }, 120L)
                    }
                    return true
                }

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        handler.postDelayed({ restoreWakeBeep() }, 350L)
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        muteWakeBeep()
                        handler.postDelayed({ restoreWakeBeep() }, 350L)
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                    override fun onError(error: Int) {
                        handler.postDelayed({ restoreWakeBeep() }, 350L)
                        scheduleVadRestart(650L)
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        for (item in list) {
                            if (handleWakeSpeech(item)) {
                                muteWakeBeep()
                                runCatching { recognizer.cancel() }
                                handler.postDelayed({ restoreWakeBeep() }, 350L)
                                scheduleVadRestart(2500L)
                                return
                            }
                        }
                    }
                    override fun onResults(results: Bundle?) {
                        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        var matched = false
                        for (item in list) {
                            if (handleWakeSpeech(item)) {
                                matched = true
                                break
                            }
                        }
                        scheduleVadRestart(if (matched) 2500L else 500L)
                    }
                })
                startSilentVad()
                onDispose {
                    disposed.set(true)
                    handler.removeCallbacksAndMessages(null)
                    restoreWakeBeep()
                    runCatching { vadThread?.interrupt() }
                    runCatching { recognizer.destroy() }
                }
                }
            }

            DisposableEffect(lifecycleOwner, mapViewRef) {
                val mv = mapViewRef
                val observer = LifecycleEventObserver { _, event ->
                    runCatching {
                        when (event) {
                            Lifecycle.Event.ON_START -> {
                                FloatingBubbleState.isAppForeground = true
                                mv?.onStart()
                                if (autoStartedBubble && FloatingBubbleState.isRunning) {
                                    stopService(Intent(this@MainActivity, FloatingSpeedBubbleService::class.java))
                                    isFloatingBubbleActive = false
                                    autoStartedBubble = false
                                }
                            }
                            Lifecycle.Event.ON_RESUME -> {
                                FloatingBubbleState.isAppForeground = true
                                mv?.onResume()
                            }
                            Lifecycle.Event.ON_PAUSE -> {
                                FloatingBubbleState.isAppForeground = false
                                mv?.onPause()
                            }
                            Lifecycle.Event.ON_STOP -> {
                                FloatingBubbleState.isAppForeground = false
                                mv?.onStop()
                                if (settings.showFloatingAiBubble && !FloatingBubbleState.isRunning && Settings.canDrawOverlays(this@MainActivity)) {
                                    ContextCompat.startForegroundService(
                                        this@MainActivity,
                                        Intent(this@MainActivity, FloatingSpeedBubbleService::class.java)
                                    )
                                    isFloatingBubbleActive = true
                                    autoStartedBubble = true
                                }
                            }
                            Lifecycle.Event.ON_DESTROY -> mv?.onDestroy()
                            else -> Unit
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            LaunchedEffect(aiReplyBanner) {
                if (!aiReplyBanner.isNullOrBlank()) {
                    delay(3000L)
                    aiReplyBanner = null
                }
            }

            LaunchedEffect(voiceProfile, ttsReadyNonce) {
                if (ttsReadyNonce > 0) applyVoiceProfile(voiceProfile)
            }

            fun refreshOfflineRegions() {
                OfflineMapManager.listDownloadedRegions(this@MainActivity) { list ->
                    downloadedOfflineRegions = list
                }
            }

            fun startOfflineDownload(
                name: String,
                minLat: Double, minLon: Double, maxLat: Double, maxLon: Double,
                minZoom: Double = 9.0, maxZoom: Double = 14.0
            ) {
                val styleUrl = when (settings.mapStyleMode) {
                    MapStyleMode.DARK_NIGHT -> darkNightStyleUrl
                    else -> openFreeMap3DStyle
                }
                offlineDownloadProgress = 1
                offlineCacheStatus = "Đang chuẩn bị tải $name..."
                OfflineMapManager.downloadRegion(
                    context = this@MainActivity,
                    name = name,
                    styleUrl = styleUrl,
                    minLat = minLat, minLon = minLon, maxLat = maxLat, maxLon = maxLon,
                    minZoom = minZoom, maxZoom = maxZoom,
                    density = resources.displayMetrics.density,
                    onProgress = { pct, msg ->
                        offlineDownloadProgress = pct
                        offlineCacheStatus = msg
                    },
                    onComplete = {
                        offlineDownloadProgress = 100
                        refreshOfflineRegions()
                    },
                    onError = { err ->
                        offlineDownloadProgress = 0
                        offlineCacheStatus = "Lỗi tải offline: $err"
                    }
                )
            }

            var lastOverpassLat by remember { mutableDoubleStateOf(0.0) }
            var lastOverpassLon by remember { mutableDoubleStateOf(0.0) }
            var mapViewportLat by remember { mutableDoubleStateOf(11.5964) }
            var mapViewportLon by remember { mutableDoubleStateOf(108.9736) }
            LaunchedEffect(Unit) {
                refreshOfflineRegions()
                checkUpdate(silent = true)
            }
            LaunchedEffect(settings.autoSyncCommunitySigns) {
                if (!settings.autoSyncCommunitySigns) return@LaunchedEffect
                while (settings.autoSyncCommunitySigns) {
                    val incoming = CommunitySafetySync.fetchCommunityPoints(this@MainActivity, carLat, carLon, settings.supabaseUrl, settings.supabaseAnonKey)
                    if (incoming.isNotEmpty()) {
                        val fresh = incoming.filter { inc ->
                            safetyPoints.none { ex ->
                                ex.id == inc.id || (ex.category == inc.category && RoutingClient.haversineMeters(ex.lat, ex.lon, inc.lat, inc.lon) < 80.0)
                            } && communityQueue.none { q -> q.id == inc.id }
                        }
                        if (fresh.isNotEmpty()) {
                            fresh.forEach { LearnedSafetyStore.saveExternalPoint(this@MainActivity, it) }
                            learnedPoints = LearnedSafetyStore.loadAll(this@MainActivity)
                            safetyPoints = (safetyPoints + fresh).distinctBy { it.id }
                        }
                    }
                    delay(60_000L)
                }
            }
            LaunchedEffect((carLat * 20).toInt(), (carLon * 20).toInt()) {
                val movedMeters = if (lastOverpassLat == 0.0) 99999.0 else RoutingClient.haversineMeters(lastOverpassLat, lastOverpassLon, carLat, carLon)
                if (movedMeters > 4500.0) {
                    lastOverpassLat = carLat
                    lastOverpassLon = carLon
                    val osmPoints = RoutingClient.fetchOverpassSafetyPoints(carLat, carLon)
                    if (osmPoints.isNotEmpty()) safetyPoints = (safetyPoints + osmPoints).distinctBy { it.id }
                }
            }
            LaunchedEffect((mapViewportLat * 25).toInt(), (mapViewportLon * 25).toInt()) {
                kotlinx.coroutines.delay(550L)
                val movedMeters = if (lastOverpassLat == 0.0) 99999.0 else RoutingClient.haversineMeters(lastOverpassLat, lastOverpassLon, mapViewportLat, mapViewportLon)
                if (movedMeters > 4500.0) {
                    lastOverpassLat = mapViewportLat
                    lastOverpassLon = mapViewportLon
                    val osmPoints = RoutingClient.fetchOverpassSafetyPoints(mapViewportLat, mapViewportLon)
                    if (osmPoints.isNotEmpty()) safetyPoints = (safetyPoints + osmPoints).distinctBy { it.id }
                }
            }

            LaunchedEffect(activeRoute) {
                activeSignOverrideLimit = null
                activeSignOverrideLat = 0.0
                activeSignOverrideLon = 0.0
                val cleaned = safetyPoints.filterNot {
                    it.id.startsWith("route_sign_") ||
                        it.id.startsWith("route_dist_") ||
                        it.id.startsWith("route_nopass_")
                }
                val r = activeRoute
                if (r == null) {
                    if (cleaned.size != safetyPoints.size) safetyPoints = cleaned
                    return@LaunchedEffect
                }
                val routeSigns = RoutingClient.extractRouteTrafficSigns(r)
                safetyPoints = (cleaned + routeSigns).distinctBy { it.id }
                val osmRoutePts = RoutingClient.fetchOverpassSafetyPointsForRoute(r)
                if (osmRoutePts.isNotEmpty()) {
                    safetyPoints = (safetyPoints + osmRoutePts).distinctBy { it.id }
                }
            }

            LaunchedEffect(activeRoute, selectedRouteIndex) {
                val steps = activeRoute?.steps.orEmpty()
                currentStepIndex = if (steps.size > 1) 1 else 0
            }
            LaunchedEffect(smoothLat, smoothLon, activeRoute) {
                val steps = activeRoute?.steps.orEmpty()
                if (steps.isEmpty()) return@LaunchedEffect
                var idx = currentStepIndex.coerceIn(0, steps.lastIndex)
                while (idx < steps.lastIndex) {
                    val d = RoutingClient.haversineMeters(smoothLat, smoothLon, steps[idx].lat, steps[idx].lon)
                    if (d <= 35.0) {
                        idx++
                    } else {
                        break
                    }
                }
                if (idx != currentStepIndex) currentStepIndex = idx
            }
            val currentStep = activeRoute?.steps?.getOrNull(currentStepIndex.coerceIn(0, (activeRoute?.steps?.lastIndex ?: 0).coerceAtLeast(0)))
            var liveLocationLabel by remember { mutableStateOf<String?>(null) }
            var focusedSafetyPoint by remember { mutableStateOf<SafetyPoint?>(null) }
            var gpsSignalBars by remember { mutableIntStateOf(0) }
            var gpsAccuracyMeters by remember { mutableIntStateOf(-1) }
            var gpsSatellitesUsed by remember { mutableIntStateOf(0) }
            var gpsSatellitesTotal by remember { mutableIntStateOf(0) }
            var gpsSourceLabel by remember { mutableStateOf("Đang dò") }
            var latestRawBestLoc by remember { mutableStateOf<android.location.Location?>(null) }
            var gpsRefreshTrigger by remember { mutableIntStateOf(0) }
            val currentRoadName = liveLocationLabel?.takeIf { it.isNotBlank() }
                ?: liveRoadInfo?.roadName?.takeIf { it != "Đường bộ Việt Nam" }
                ?: currentStep?.roadName?.takeIf { it != "Đường phía trước" && it != "Đường bộ Việt Nam" }
                ?: String.format(java.util.Locale.US, "%.4f, %.4f", smoothLat, smoothLon)

            val currentLanes = currentStep?.lanes.orEmpty()
            val isPeakHourActive = OfflineRouteCache.isPeakHourNow()
            val nearbyIncident = remember(smoothLat, smoothLon, incidents) {
                incidents
                    .map { it to RoutingClient.haversineMeters(smoothLat, smoothLon, it.lat, it.lon).toInt() }
                    .filter { it.second <= 1500 }
                    .minByOrNull { it.second }
            }
            val upcomingSpeedSign = remember(allConeAlerts) {
                allConeAlerts.firstOrNull {
                    (it.point.category == SafetyCategory.BIEN_BAO || it.point.category == SafetyCategory.CAMERA_TOC_DO) &&
                        it.point.speedLimitKmh > 0 && it.distanceMeters <= 1200
                }
            }
            val nextSpeedLimit: Pair<Int, Int>? = remember(upcomingSpeedSign, activeRoute, currentStepIndex, speedLimit, smoothLat, smoothLon, settings.vehicleType) {
                val sign = upcomingSpeedSign
                if (sign != null && sign.point.speedLimitKmh > 0 && sign.point.speedLimitKmh != speedLimit) {
                    val adj = (sign.point.speedLimitKmh + settings.vehicleType.speedOffsetKmh).coerceAtLeast(30)
                    if (adj != speedLimit) return@remember adj to sign.distanceMeters
                }
                val steps = activeRoute?.steps.orEmpty()
                for (i in currentStepIndex until steps.size) {
                    val st = steps[i]
                    val adj = (st.speedLimitKmh + settings.vehicleType.speedOffsetKmh).coerceAtLeast(30)
                    if (adj != speedLimit) {
                        val d = RoutingClient.haversineMeters(smoothLat, smoothLon, st.lat, st.lon).toInt()
                        if (d in 30..3000) return@remember adj to d
                    }
                }
                null
            }

            var lastRoadQueryLat by remember { mutableDoubleStateOf(0.0) }
            var lastRoadQueryLon by remember { mutableDoubleStateOf(0.0) }
            LaunchedEffect((carLat * 2000).toInt(), (carLon * 2000).toInt(), lastGpsFixMs > 0L) {
                val d = if (lastRoadQueryLat == 0.0) 9999.0 else RoutingClient.haversineMeters(lastRoadQueryLat, lastRoadQueryLon, carLat, carLon)
                if (d >= 35.0 || liveLocationLabel.isNullOrBlank()) {
                    lastRoadQueryLat = carLat
                    lastRoadQueryLon = carLon
                    val geocoded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            @Suppress("DEPRECATION")
                            val list = android.location.Geocoder(this@MainActivity, java.util.Locale("vi", "VN"))
                                .getFromLocation(carLat, carLon, 1)
                            val addr = list?.firstOrNull()
                            if (addr != null) {
                                val street = listOfNotNull(
                                    addr.subThoroughfare?.takeIf { it.isNotBlank() && it != addr.thoroughfare },
                                    addr.thoroughfare?.takeIf { it.isNotBlank() }
                                ).joinToString(" ").trim()
                                val parts = listOfNotNull(
                                    street.takeIf { it.isNotBlank() },
                                    addr.subLocality?.takeIf { it.isNotBlank() } ?: addr.locality?.takeIf { it.isNotBlank() },
                                    addr.subAdminArea?.takeIf { it.isNotBlank() },
                                    addr.adminArea?.takeIf { it.isNotBlank() }
                                ).distinct()
                                if (parts.isNotEmpty()) parts.joinToString(", ")
                                else addr.getAddressLine(0)?.takeIf { it.isNotBlank() }
                            } else null
                        }.getOrNull()
                    } ?: RoutingClient.reverseGeocodeAddress(carLat, carLon)
                    if (!geocoded.isNullOrBlank()) {
                        liveLocationLabel = geocoded
                    }
                    val info = RoutingClient.fetchCurrentRoadInfo(carLat, carLon)
                    if (info != null) {
                        if (liveRoadInfo != null && liveRoadInfo?.roadName != info.roadName) {
                            activeSignOverrideLimit = null
                        }
                        liveRoadInfo = info
                        if (liveLocationLabel.isNullOrBlank() && info.roadName != "Đường bộ Việt Nam") {
                            liveLocationLabel = info.roadName
                        }
                    }
                }
            }

            LaunchedEffect(allConeAlerts, activeRoute) {
                val rCoords = activeRoute?.coordinates.orEmpty()
                val passed = allConeAlerts.firstOrNull {
                    it.distanceMeters <= 75 &&
                        (it.point.category == SafetyCategory.BIEN_BAO || it.point.category == SafetyCategory.CAMERA_TOC_DO)
                } ?: enabledSafetyPoints
                    .filter { pt ->
                        (pt.category == SafetyCategory.BIEN_BAO || pt.category == SafetyCategory.CAMERA_TOC_DO) &&
                            pt.speedLimitKmh > 0 &&
                            (rCoords.isEmpty() || pt.category != SafetyCategory.BIEN_BAO ||
                                RoutingClient.minDistanceToRouteSegmentsMeters(pt.lat, pt.lon, rCoords) <= 80.0)
                    }
                    .map { it to RoutingClient.haversineMeters(smoothLat, smoothLon, it.lat, it.lon) }
                    .filter { it.second <= 85.0 }
                    .minByOrNull { it.second }
                    ?.let { ConeAlert(it.first, it.second.toInt()) }
                if (passed != null) {
                    val t = passed.point.title.lowercase()
                    if ("hết" in t || "kết thúc" in t || "dp.134" in t || "r.421" in t) {
                        activeSignOverrideLimit = null
                    } else if ((passed.point.category == SafetyCategory.BIEN_BAO || passed.point.category == SafetyCategory.CAMERA_TOC_DO) && passed.point.speedLimitKmh > 0) {
                        activeSignOverrideLimit = passed.point.speedLimitKmh
                        activeSignOverrideLat = passed.point.lat
                        activeSignOverrideLon = passed.point.lon
                    }
                }
                if (activeSignOverrideLimit != null && activeSignOverrideLat != 0.0) {
                    val distFromSign = RoutingClient.haversineMeters(smoothLat, smoothLon, activeSignOverrideLat, activeSignOverrideLon)
                    if (distFromSign > 800.0) {
                        activeSignOverrideLimit = null
                    }
                }
            }

            LaunchedEffect(liveRoadInfo?.speedLimitKmh) {
                val newSpd = liveRoadInfo?.speedLimitKmh ?: -1
                if (newSpd > 0 && lastLiveRoadSpeedKmh > 0 && newSpd != lastLiveRoadSpeedKmh) {
                    activeSignOverrideLimit = null
                }
                if (newSpd > 0) lastLiveRoadSpeedKmh = newSpd
            }

            LaunchedEffect(currentStep, upcomingSpeedSign, cameraAlerts, liveRoadInfo, activeSignOverrideLimit, settings.vehicleType) {
                val nearestCam = cameraAlerts.firstOrNull()
                val sign = upcomingSpeedSign
                val baseLimit = when {
                    activeSignOverrideLimit != null -> activeSignOverrideLimit!!
                    sign != null && sign.distanceMeters <= 40 -> sign.point.speedLimitKmh
                    nearestCam != null && nearestCam.distanceMeters <= 40 && nearestCam.point.speedLimitKmh > 0 -> nearestCam.point.speedLimitKmh
                    liveRoadInfo != null -> liveRoadInfo!!.speedLimitKmh
                    currentStep != null -> currentStep.speedLimitKmh
                    else -> 50
                }
                speedLimit = (baseLimit + settings.vehicleType.speedOffsetKmh).coerceIn(20, 120)
            }

            LaunchedEffect(speedKmh, speedLimit, cameraAlerts, upcomingSpeedSign, settings.speedWarningMargin) {
                FloatingBubbleState.speedKmh = speedKmh
                FloatingBubbleState.speedLimitKmh = speedLimit
                FloatingBubbleState.isOverSpeed = speedKmh > speedLimit + settings.speedWarningMargin
                val top = upcomingSpeedSign ?: cameraAlerts.firstOrNull()
                FloatingBubbleState.alertLine = if (top != null) {
                    "${top.point.title.take(18)} · ${top.distanceMeters}m"
                } else {
                    currentRoadName
                }
                isFloatingBubbleActive = FloatingBubbleState.isRunning
            }

            LaunchedEffect(activeRoute) {
                val r = activeRoute ?: return@LaunchedEffect
                OfflineRouteCache.saveLastRoute(this@MainActivity, r)
                if (settings.autoCacheRouteTiles && r.coordinates.size >= 2) {
                    val minLat = r.coordinates.minOf { it.first } - 0.05
                    val maxLat = r.coordinates.maxOf { it.first } + 0.05
                    val minLon = r.coordinates.minOf { it.second } - 0.05
                    val maxLon = r.coordinates.maxOf { it.second } + 0.05
                    val cacheName = "Tuyến ${r.destinationName.take(22)}"
                    if (downloadedOfflineRegions.none { it.name == cacheName }) {
                        startOfflineDownload(cacheName, minLat, minLon, maxLat, maxLon, 10.0, 14.0)
                    }
                }
            }

            var activeSpokenAlertPoint by remember { mutableStateOf<SafetyPoint?>(null) }
            var wasOverSpeed by remember { mutableStateOf(false) }

            LaunchedEffect(speedKmh, speedLimit, settings.speedWarningMargin) {
                val over = speedKmh > speedLimit + settings.speedWarningMargin
                if (over) {
                    wasOverSpeed = true
                } else if (wasOverSpeed) {
                    wasOverSpeed = false
                }
            }

            LaunchedEffect(activeRoute) {
                activeSpokenAlertPoint = null
                spokenAlertTimes.clear()
                spokenExitTimes.clear()
            }

            LaunchedEffect(allConeAlerts, audioMode, isNavigating, isSimulating, speedKmh, settings.alertSpeedSigns) {
                // Cảnh báo bằng giọng nói hoạt động cả khi ĐANG DẪN ĐƯỜNG lẫn LÁI XE TỰ DO (không dẫn đường)
                val isActiveDrive = isNavigating || isSimulating || speedKmh >= 5
                if (!isActiveDrive) return@LaunchedEffect
                val nowMs = System.currentTimeMillis()
                val firstAlert = allConeAlerts.firstOrNull { alert ->
                    val cat = alert.point.category
                    val allowedByType = if (cat == SafetyCategory.BIEN_BAO) settings.alertSpeedSigns else true
                    val maxDist = if (cat == SafetyCategory.BIEN_BAO) 450 else 650
                    allowedByType &&
                        alert.distanceMeters in 45..maxDist &&
                        nowMs - (spokenAlertTimes[alert.point.id] ?: 0L) > 120_000L
                }
                if (firstAlert != null) {
                    spokenAlertTimes[firstAlert.point.id] = nowMs
                    val msg = buildConciseVoiceAlert(firstAlert.point, firstAlert.distanceMeters)
                    if (msg != null) {
                        activeSpokenAlertPoint = firstAlert.point
                        speakIfAllowed(msg, isAlert = true, utteranceId = "alert_${firstAlert.point.id}")
                    }
                }
            }

            LaunchedEffect(nearestToll, audioMode, settings.dingOnAlert, isNavigating, isSimulating, speedKmh) {
                if (!isNavigating && !isSimulating && speedKmh < 5) return@LaunchedEffect
                val tollPair = nearestToll ?: return@LaunchedEffect
                if (tollPair.second <= 1200 && spokenTollId != tollPair.first.id) {
                    spokenTollId = tollPair.first.id
                    playAlertDing()
                }
            }

            LaunchedEffect(currentStep, speedLimit) {
                CarNavState.currentInstruction = currentStep?.instruction ?: "Đi thẳng theo tuyến đường"
                CarNavState.speedLimitKmh = speedLimit
                if (currentStep != null) {
                    CarNavState.distanceMeters = RoutingClient.haversineMeters(smoothLat, smoothLon, currentStep.lat, currentStep.lon).toInt()
                }
            }

            var isGpsStationary by remember { mutableStateOf(false) }
            var stationarySinceMs by remember { mutableLongStateOf(0L) }
            DisposableEffect(hasLocationPerm, isNavigating, isSimulating, isGpsStationary, gpsRefreshTrigger, settings.rerouteSensitivity, settings.gpsSpeedOffsetKmh, settings.speedWarningMargin) {
                val client = fusedLocationClient
                val locManager = getSystemService(LOCATION_SERVICE) as? LocationManager
                val hasLoc = hasLocationPerm ||
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

                fun applyGpsLocation(loc: android.location.Location) {
                    if (isSimulating) return
                    val nowMs = System.currentTimeMillis()
                    val hadInitialFix = lastGpsFixMs > 0L
                    val incomingAcc = if (loc.hasAccuracy()) loc.accuracy else 30f
                    val prevBest = latestRawBestLoc
                    val prevAgeMs = nowMs - lastGpsFixMs

                    // Lọc nguồn định vị thông minh: tránh Cell/Wi-Fi sai số lớn kéo lệch khi đang có GNSS/Fused tốt
                    val fixAgeMs = (SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000L
                    if (hadInitialFix && fixAgeMs > 20_000L && prevAgeMs < 10_000L) {
                        return
                    }
                    val prevAcc = if (prevBest != null && prevBest.hasAccuracy()) prevBest.accuracy else 999f
                    if (hadInitialFix && prevAgeMs < 8_000L && prevAcc <= 25f) {
                        val isCoarseNetwork = loc.provider == LocationManager.NETWORK_PROVIDER && incomingAcc > 28f
                        if (isCoarseNetwork || incomingAcc > 45f) {
                            return
                        }
                    }
                    // Nếu trước đó đang giữ fix thô (> 45m), cho phép fix mới cải thiện dần lên tới 180m
                    val maxAllowedAcc = if (!hadInitialFix || prevAcc > 45f) 180f else 45f
                    if (hadInitialFix && incomingAcc > maxAllowedAcc) {
                        return
                    }

                    val bigAccuracyUpgrade = prevAcc > 45f && incomingAcc <= 35f
                    latestRawBestLoc = loc
                    lastGpsFixMs = nowMs
                    gpsAccuracyMeters = if (loc.hasAccuracy()) incomingAcc.toInt() else -1
                    gpsSourceLabel = when (loc.provider) {
                        LocationManager.GPS_PROVIDER -> if (gpsSatellitesUsed > 0) "GNSS $gpsSatellitesUsed/$gpsSatellitesTotal" else "GNSS Vệ tinh"
                        LocationManager.NETWORK_PROVIDER -> "Wi-Fi/Cell"
                        else -> if (gpsSatellitesUsed > 0) "Đa nguồn ($gpsSatellitesUsed vệ tinh)" else "Fused GPS"
                    }
                    gpsSignalBars = when {
                        incomingAcc <= 10f && (gpsSatellitesUsed == 0 || gpsSatellitesUsed >= 4) -> 4
                        incomingAcc <= 20f -> 3
                        incomingAcc <= 45f -> 2
                        else -> 1
                    }
                    FloatingBubbleState.gpsSignalBars = gpsSignalBars
                    if (isGpsSignalLost) {
                        isGpsSignalLost = false
                        if (aiReplyBanner?.contains("Mất tín hiệu GPS") == true) {
                            aiReplyBanner = null
                        }
                    }
                    val gpsSpd = if (loc.hasSpeed()) ((loc.speed * 3.6f).toInt() + settings.gpsSpeedOffsetKmh).coerceAtLeast(0) else 0
                    if (!hadInitialFix || bigAccuracyUpgrade) {
                        kalman.reset(loc.latitude, loc.longitude)
                    }
                    val (filteredLat, filteredLon) = if (settings.aiGpsDenoise) {
                        kalman.update(
                            loc.latitude,
                            loc.longitude,
                            highNoise = !settings.aiGpsLatencyReduction,
                            accuracyMeters = incomingAcc
                        )
                    } else {
                        loc.latitude to loc.longitude
                    }
                    val routeForSnap = activeRoute
                    val (snappedLat, snappedLon) = if (isNavigating && routeForSnap != null) {
                        RoutingClient.snapToRoute(filteredLat, filteredLon, routeForSnap.coordinates, maxSnapMeters = 36.0, headingDeg = if (loc.hasBearing()) loc.bearing else carBearing.toFloat())
                    } else {
                        filteredLat to filteredLon
                    }
                    val jumpMeters = RoutingClient.haversineMeters(carLat, carLon, snappedLat, snappedLon)
                    // Bỏ trôi GPS khi xe đứng yên (< 3 km/h và lệch nhỏ hơn sai số), trừ khi vừa nâng cấp độ chính xác
                    if (gpsSpd < 3 && jumpMeters < 6.0 && hadInitialFix && !bigAccuracyUpgrade) {
                        return
                    }
                    if (gpsSpd >= 10) lastMovingSpeedKmh = gpsSpd
                    val nowLocMs = System.currentTimeMillis()
                    if (!isNavigating && !isSimulating && gpsSpd < 3 && jumpMeters < 15.0) {
                        if (stationarySinceMs == 0L) stationarySinceMs = nowLocMs
                        else if (nowLocMs - stationarySinceMs >= 10_000L && !isGpsStationary) {
                            isGpsStationary = true
                        }
                    } else {
                        stationarySinceMs = 0L
                        if (isGpsStationary) isGpsStationary = false
                    }
                    targetGpsLat = snappedLat
                    targetGpsLon = snappedLon
                    if (!hadInitialFix || jumpMeters > 90.0 || bigAccuracyUpgrade) {
                        carLat = snappedLat
                        carLon = snappedLon
                    }
                    if (loc.hasBearing() && gpsSpd >= 4) targetGpsBearing = loc.bearing.toDouble()
                }

                val callback = object : LocationCallback() {
                    override fun onLocationAvailability(availability: LocationAvailability) {
                        if (!isSimulating && hasLoc && !availability.isLocationAvailable) {
                            isGpsSignalLost = true
                            gpsSignalBars = 0
                            FloatingBubbleState.gpsSignalBars = 0
                            aiReplyBanner = "📡 Mất tín hiệu GPS! Đang chờ định vị lại..."
                        }
                    }
                    override fun onLocationResult(result: LocationResult) {
                        if (isSimulating) return
                        val loc = result.lastLocation ?: return
                        applyGpsLocation(loc)
                        val routeForSnap = activeRoute
                        val (snappedLat, snappedLon) = targetGpsLat to targetGpsLon
                        if (loc.hasBearing()) targetGpsBearing = loc.bearing.toDouble()
                        if (loc.hasSpeed()) {
                            val gpsSpeed = (loc.speed * 3.6f).toInt() + settings.gpsSpeedOffsetKmh
                            speedKmh = gpsSpeed
                            val now = System.currentTimeMillis()
                            if (gpsSpeed > speedLimit + settings.speedWarningMargin && now - lastSpeedWarnMs > 8000L) {
                                lastSpeedWarnMs = now
                                playAlertDing()
                                speakIfAllowed("Vượt quá tốc độ cho phép $speedLimit ki lô mét trên giờ", isAlert = true, utteranceId = "overspeed")
                            }
                        }

                        val route = activeRoute
                        if (isNavigating && route != null && route.coordinates.size >= 2) {
                            val distToRoad = RoutingClient.minDistanceToRouteSegmentsMeters(carLat, carLon, route.coordinates)
                            val now = System.currentTimeMillis()
                            if (distToRoad > settings.rerouteSensitivity.thresholdMeters) {
                                isOffRoute = true
                                if (!isRerouting && now - lastRerouteMs > 10000L) {
                                    isRerouting = true
                                    lastRerouteMs = now
                                    speakIfAllowed("Bạn đã đi lệch tuyến, đang tính toán lại đường đi", isAlert = false, utteranceId = "reroute")
                                    scope.launch {
                                        val updated = RoutingClient.fetchRoadRoutes(
                                            carLat, carLon, route.destLat, route.destLon, route.destinationName,
                                            avoidTolls = settings.avoidTolls, avoidMotorways = settings.avoidMotorways, isMotorbike = (settings.vehicleIconStyle == VehicleIconStyle.MOTORBIKE), isHeavyTruck = (settings.vehicleType == VehicleType.TRUCK_HEAVY)
                                        )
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


                    }
                }

                val rawGnssListener = LocationListener { loc -> applyGpsLocation(loc) }
                val rawNetListener = LocationListener { loc -> applyGpsLocation(loc) }
                val rawFusedListener = LocationListener { loc -> applyGpsLocation(loc) }
                val gnssCallback = object : GnssStatus.Callback() {
                    override fun onSatelliteStatusChanged(status: GnssStatus) {
                        var used = 0
                        val total = status.satelliteCount
                        for (i in 0 until total) {
                            if (status.usedInFix(i)) used++
                        }
                        gpsSatellitesUsed = used
                        gpsSatellitesTotal = total
                    }
                }

                if (!isSimulating && hasLoc) {
                    @SuppressLint("MissingPermission")
                    fun startUpdates() {
                        // Nguồn 1: Google Fused Location Provider
                        if (client != null) {
                            runCatching {
                                client.lastLocation.addOnSuccessListener { loc ->
                                    if (loc != null) applyGpsLocation(loc)
                                }
                                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).addOnSuccessListener { loc ->
                                    if (loc != null) applyGpsLocation(loc)
                                }
                                val req = if (isGpsStationary && !isNavigating && gpsAccuracyMeters in 1..18) {
                                    LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 5000L)
                                        .setMinUpdateDistanceMeters(8f)
                                        .build()
                                } else {
                                    LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
                                        .setMinUpdateIntervalMillis(500L)
                                        .setMinUpdateDistanceMeters(1.5f)
                                        .setWaitForAccurateLocation(true)
                                        .build()
                                }
                                client.requestLocationUpdates(req, callback, Looper.getMainLooper())
                            }
                        }
                        // Nguồn 2: Phần cứng GNSS vệ tinh trực tiếp (GPS/GLONASS/Galileo/BeiDou) + Network Wi-Fi/Cell + Platform Fused
                        if (locManager != null) {
                            runCatching {
                                locManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { applyGpsLocation(it) }
                                if (locManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                                    locManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 800L, 0f, rawGnssListener, Looper.getMainLooper())
                                }
                            }
                            runCatching {
                                if (locManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                                    locManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 4000L, 10f, rawNetListener, Looper.getMainLooper())
                                }
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                runCatching {
                                    if (locManager.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
                                        locManager.requestLocationUpdates(LocationManager.FUSED_PROVIDER, 1500L, 2f, rawFusedListener, Looper.getMainLooper())
                                    }
                                }
                            }
                            runCatching {
                                locManager.registerGnssStatusCallback(gnssCallback, Handler(Looper.getMainLooper()))
                            }
                        }
                    }
                    startUpdates()
                }
                onDispose {
                    runCatching { client?.removeLocationUpdates(callback) }
                    runCatching { locManager?.removeUpdates(rawGnssListener) }
                    runCatching { locManager?.removeUpdates(rawNetListener) }
                    runCatching { locManager?.removeUpdates(rawFusedListener) }
                    runCatching { locManager?.unregisterGnssStatusCallback(gnssCallback) }
                }
            }

            var lastCamMoveLat = 0.0
            var lastCamMoveLon = 0.0
            var lastCamMoveBearing = -999.0
            var lastCamMoveZoom = -1.0
            var lastCamMoveTilt = -1.0
            var smoothCamBearing = carBearing

            fun syncCarAndCamera(lat: Double, lon: Double, bearing: Double, follow: Boolean) {
                val map = mapRef ?: return
                val useComposeCar = follow && !isNorthUp && !isRouteOverview
                map.style?.let { st ->
                    if (lastLockPerp != useComposeCar) {
                        lastLockPerp = useComposeCar
                        val vis = if (useComposeCar) Property.NONE else Property.VISIBLE
                        st.getLayerAs<SymbolLayer>("car-layer")?.setProperties(
                            PropertyFactory.visibility(vis),
                            PropertyFactory.iconAnchor("center"),
                            PropertyFactory.iconRotationAlignment("map")
                        )
                        st.getLayerAs<CircleLayer>("car-halo-layer")?.setProperties(
                            PropertyFactory.visibility(Property.NONE)
                        )
                    }
                    if (!useComposeCar) {
                        if (kotlin.math.abs(lat - lastCarGeoLat) > 1e-6 || kotlin.math.abs(lon - lastCarGeoLon) > 1e-6) {
                            lastCarGeoLat = lat
                            lastCarGeoLon = lon
                            st.getSourceAs<GeoJsonSource>("car-source")?.setGeoJson(
                                buildFeatureCollection(listOf(lat to lon))
                            )
                        }
                        val targetRotate = bearing.toFloat()
                        if (kotlin.math.abs(targetRotate - lastCarIconRotate) > 0.8f) {
                            lastCarIconRotate = targetRotate
                            st.getLayerAs<SymbolLayer>("car-layer")?.setProperties(
                                PropertyFactory.iconRotate(targetRotate)
                            )
                        }
                    }
                }
                if (follow) {
                    val targetCamBearing = if (isNorthUp) 0.0 else bearing
                    val bErr = (targetCamBearing - smoothCamBearing + 540.0) % 360.0 - 180.0
                    smoothCamBearing = if (kotlin.math.abs(bErr) < 0.05) targetCamBearing
                    else (smoothCamBearing + bErr.coerceIn(-4.0, 4.0) * 0.58 + 360.0) % 360.0

                    val targetTilt = if (settings.is3dPerspective) RoutingClient.smartTiltForSpeed(speedKmh) else 0.0
                    val moved = kotlin.math.abs(lat - lastCamMoveLat) > 1e-7 ||
                        kotlin.math.abs(lon - lastCamMoveLon) > 1e-7 ||
                        kotlin.math.abs(((smoothCamBearing - lastCamMoveBearing + 540.0) % 360.0) - 180.0) > 0.05 ||
                        kotlin.math.abs(mapZoomLevel - lastCamMoveZoom) > 0.003 ||
                        kotlin.math.abs(targetTilt - lastCamMoveTilt) > 0.1
                    if (moved) {
                        lastCamMoveLat = lat
                        lastCamMoveLon = lon
                        lastCamMoveBearing = smoothCamBearing
                        lastCamMoveZoom = mapZoomLevel
                        lastCamMoveTilt = targetTilt
                        map.moveCamera(
                            CameraUpdateFactory.newCameraPosition(
                                buildCarCameraPosition(lat, lon, smoothCamBearing, mapZoomLevel, targetTilt)
                            )
                        )
                    }
                    val mvH = (mapViewRef?.height ?: 0).toFloat()
                    if (mvH > 0f && kotlin.math.abs(bErr) < 6.0) {
                        val density = resources.displayMetrics.density
                        val topOfBottomBar = if (bottomBarTopYPx > 200f) bottomBarTopYPx else (mvH - 105f * density)
                        val desiredCarY = topOfBottomBar - (if (isNorthUp) 28f else (29f * settings.vehicleFollowScale)) * density
                        var adjusted = false
                        for (_iter in 0 until 4) {
                            val curScreen = runCatching { map.projection.toScreenLocation(LatLng(lat, lon)) }.getOrNull() ?: break
                            val errY = desiredCarY - curScreen.y
                            if (kotlin.math.abs(errY) < 3f) break
                            val step = errY * 0.65 * Math.pow(2.0, 16.0 - mapZoomLevel)
                            lookAheadMeters = (lookAheadMeters + step).coerceIn(10.0, 12000.0)
                            map.moveCamera(
                                CameraUpdateFactory.newCameraPosition(
                                    buildCarCameraPosition(lat, lon, smoothCamBearing, mapZoomLevel, targetTilt)
                                )
                            )
                            adjusted = true
                        }
                        if (adjusted) {
                            lastCamMoveLat = lat
                            lastCamMoveLon = lon
                            lastCamMoveBearing = smoothCamBearing
                            lastCamMoveZoom = mapZoomLevel
                            lastCamMoveTilt = targetTilt
                        }
                    }
                }
            }

            LaunchedEffect(bottomBarTopYPx, isRouteDetailsOpen) {
                if (bottomBarTopYPx > 120f && isFollowGps && !isRouteOverview) {
                    syncCarAndCamera(carLat, carLon, carBearing, true)
                }
            }

            DisposableEffect(Unit) {
                val sm = getSystemService(SensorManager::class.java)
                val rotSensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                val listener = object : SensorEventListener {
                    private val rotMat = FloatArray(9)
                    private val orient = FloatArray(3)
                    override fun onSensorChanged(event: SensorEvent) {
                        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                            SensorManager.getRotationMatrixFromVector(rotMat, event.values)
                            SensorManager.getOrientation(rotMat, orient)
                            val deg = ((Math.toDegrees(orient[0].toDouble()) + 360.0) % 360.0).toFloat()
                            imuHeadingDeg = deg
                        }
                    }
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
                }
                if (sm != null && rotSensor != null) {
                    sm.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_NORMAL)
                }
                onDispose {
                    sm?.unregisterListener(listener)
                }
            }

            LaunchedEffect(hasLocationPerm, isSimulating) {
                if (isSimulating || !hasLocationPerm) return@LaunchedEffect
                while (!isSimulating) {
                    delay(1000L)
                    val nowMs = System.currentTimeMillis()
                    val elapsed = if (lastGpsFixMs > 0L) nowMs - lastGpsFixMs else 0L
                    // Dead Reckoning (nội suy vị trí bằng vận tốc + IMU trong hầm khi tạm mất GPS)
                    val drRoute = activeRoute
                    if (isNavigating && drRoute != null && elapsed in 2_500L..22_000L && lastMovingSpeedKmh >= 10) {
                        val stepMeters = (lastMovingSpeedKmh / 3.6) * 1.0
                        val brgRad = Math.toRadians(if (imuHeadingDeg >= 0f) imuHeadingDeg.toDouble() else carBearing)
                        val dLatDr = (stepMeters * kotlin.math.cos(brgRad)) / 111320.0
                        val dLonDr = (stepMeters * kotlin.math.sin(brgRad)) / (111320.0 * kotlin.math.cos(Math.toRadians(targetGpsLat)).coerceAtLeast(0.2))
                        val (snLat, snLon) = RoutingClient.snapToRoute(targetGpsLat + dLatDr, targetGpsLon + dLonDr, drRoute.coordinates, maxSnapMeters = 45.0)
                        targetGpsLat = snLat
                        targetGpsLon = snLon
                    }
                    if (lastGpsFixMs > 0L && elapsed > 12_000L) {
                        if (!isGpsSignalLost) {
                            isGpsSignalLost = true
                            val movedFromLastAuto = RoutingClient.haversineMeters(lastAutoOfflineLat, lastAutoOfflineLon, carLat, carLon)
                            if (nowMs - lastAutoOfflineMs > 10 * 60_000L || movedFromLastAuto > 8000.0) {
                                lastAutoOfflineMs = nowMs
                                lastAutoOfflineLat = carLat
                                lastAutoOfflineLon = carLon
                                aiReplyBanner = "📡 Mất GPS — đang tự động tải bản đồ quanh xe..."
                                startOfflineDownload(
                                    name = "Tự động quanh xe (${String.format("%.2f, %.2f", carLat, carLon)})",
                                    minLat = carLat - 0.14, minLon = carLon - 0.14,
                                    maxLat = carLat + 0.14, maxLon = carLon + 0.14,
                                    minZoom = 10.0, maxZoom = 15.0
                                )
                            } else {
                                aiReplyBanner = "📡 Mất tín hiệu GPS! Đang chờ định vị lại..."
                            }
                        }
                    }
                }
            }

            LaunchedEffect(isSimulating) {
                if (isSimulating) return@LaunchedEffect
                var lastNs = System.nanoTime()
                while (!isSimulating) {
                    val nowNs = System.nanoTime()
                    val dtSec = ((nowNs - lastNs) / 1_000_000_000.0).coerceIn(0.004, 0.05)
                    lastNs = nowNs
                    val posAlpha = 1.0 - kotlin.math.exp(-8.0 * dtSec)
                    val rotAlpha = 1.0 - kotlin.math.exp(-5.5 * dtSec)
                    val dLat = targetGpsLat - carLat
                    val dLon = targetGpsLon - carLon
                    val hasPosDelta = kotlin.math.abs(dLat) > 1e-7 || kotlin.math.abs(dLon) > 1e-7
                    if (hasPosDelta) {
                        carLat += dLat * posAlpha
                        carLon += dLon * posAlpha
                    }
                    val bDiff = (targetGpsBearing - carBearing + 540.0) % 360.0 - 180.0
                    val hasRotDelta = kotlin.math.abs(bDiff) > 0.25
                    if (hasRotDelta) {
                        val maxStep = 90.0 * dtSec
                        val delta = (bDiff * rotAlpha).coerceIn(-maxStep, maxStep)
                        carBearing = (carBearing + delta + 360.0) % 360.0
                    }
                    // Chỉ bám camera liên tục khi xe đang di chuyển (>= 3 km/h) hoặc đang hội tụ vị trí mới
                    val isMoving = speedKmh >= 3 || hasPosDelta || hasRotDelta
                    if (isMoving) {
                        if (isFollowGps && System.currentTimeMillis() > manualZoomUntilMs) {
                            val curveDeg = activeRoute?.let { RoutingClient.upcomingCurveDegrees(it.coordinates, carLat, carLon) } ?: 0.0
                        val targetZ = RoutingClient.smartZoomForSpeed(speedKmh, settings.defaultNavZoom.toDouble(), curveDeg)
                            mapZoomLevel += (targetZ - mapZoomLevel) * (1.0 - kotlin.math.exp(-2.5 * dtSec))
                        }
                        syncCarAndCamera(carLat, carLon, carBearing, isFollowGps)
                    }
                    delay(if (isMoving) 16L else 120L)
                }
            }

            LaunchedEffect(isSimulating, selectedRouteIndex) {
                if (!isSimulating) return@LaunchedEffect
                if (routes.isEmpty()) {
                    aiReplyBanner = "⏳ Đang tạo tuyến giả lập..."
                    val fetched = RoutingClient.fetchRoadRoutes(
                        carLat, carLon, 11.9980, 109.2150, "Cam Ranh (Giả lập)",
                        avoidTolls = settings.avoidTolls, avoidMotorways = settings.avoidMotorways, isMotorbike = (settings.vehicleIconStyle == VehicleIconStyle.MOTORBIKE), isHeavyTruck = (settings.vehicleType == VehicleType.TRUCK_HEAVY)
                    )
                    if (fetched.isNotEmpty()) {
                        routes = fetched
                        selectedRouteIndex = 0
                        simIndex = 0
                        currentStepIndex = 1
                    }
                }
                val pts = routes.getOrNull(selectedRouteIndex)?.coordinates ?: return@LaunchedEffect
                if (pts.size < 2) return@LaunchedEffect
                if (simIndex == 0 && pts.size >= 2) {
                    carLat = pts[0].first
                    carLon = pts[0].second
                    carBearing = RoutingClient.bearingBetween(pts[0].first, pts[0].second, pts[1].first, pts[1].second)
                }
                speedKmh = simSpeedKmh
                enterNavigationState()

                var segOffsetMeters = 0.0
                var lastSimNs = System.nanoTime()
                while (isSimulating) {
                    val nowSimNs = System.nanoTime()
                    val dtSec = ((nowSimNs - lastSimNs) / 1_000_000_000.0).coerceIn(0.004, 0.05)
                    lastSimNs = nowSimNs
                    val currentPts = routes.getOrNull(selectedRouteIndex)?.coordinates ?: pts
                    if (currentPts.size < 2) break
                    var idx = simIndex.coerceIn(0, currentPts.lastIndex - 1)
                    val (aLat, aLon) = currentPts[idx]
                    val (bLat, bLon) = currentPts[idx + 1]
                    val segLenMeters = RoutingClient.haversineMeters(aLat, aLon, bLat, bLon).coerceAtLeast(1.0)

                    val effectiveSimSpeed = if (simAutoSpeed) speedLimit.coerceIn(20, 120) else simSpeedKmh
                    if (simAutoSpeed && simSpeedKmh != effectiveSimSpeed) simSpeedKmh = effectiveSimSpeed
                    val stepMeters = (effectiveSimSpeed.coerceAtLeast(10) / 3.6) * dtSec
                    segOffsetMeters += stepMeters
                    while (segOffsetMeters >= segLenMeters && idx + 1 < currentPts.lastIndex) {
                        segOffsetMeters -= segLenMeters
                        idx++
                        simIndex = idx
                    }
                    if (idx >= currentPts.lastIndex) {
                        idx = 0
                        simIndex = 0
                        segOffsetMeters = 0.0
                    }

                    val (p1Lat, p1Lon) = currentPts[idx]
                    val (p2Lat, p2Lon) = currentPts[(idx + 1).coerceAtMost(currentPts.lastIndex)]
                    val len = RoutingClient.haversineMeters(p1Lat, p1Lon, p2Lat, p2Lon).coerceAtLeast(1.0)
                    val frac = (segOffsetMeters / len).coerceIn(0.0, 1.0)

                    val curLat = p1Lat + (p2Lat - p1Lat) * frac
                    val curLon = p1Lon + (p2Lon - p1Lon) * frac
                    var lookIdx = (idx + 1).coerceAtMost(currentPts.lastIndex)
                    while (lookIdx < currentPts.lastIndex &&
                        RoutingClient.haversineMeters(curLat, curLon, currentPts[lookIdx].first, currentPts[lookIdx].second) < 14.0
                    ) {
                        lookIdx++
                    }
                    val targetBearing = RoutingClient.bearingBetween(
                        curLat, curLon,
                        currentPts[lookIdx].first, currentPts[lookIdx].second
                    )
                    val diff = (targetBearing - carBearing + 540.0) % 360.0 - 180.0
                    val rotAlpha = 1.0 - kotlin.math.exp(-5.5 * dtSec)
                    val maxTurn = 95.0 * dtSec
                    carBearing = (carBearing + (diff * rotAlpha).coerceIn(-maxTurn, maxTurn) + 360.0) % 360.0
                    carLat = curLat
                    carLon = curLon
                    speedKmh = simSpeedKmh

                    val now = System.currentTimeMillis()
                    if (speedKmh > speedLimit + settings.speedWarningMargin && now - lastSpeedWarnMs > 8000L) {
                        lastSpeedWarnMs = now
                        playAlertDing()
                        speakIfAllowed("Cảnh báo vượt quá tốc độ cho phép $speedLimit ki lô mét trên giờ", isAlert = true, utteranceId = "overspeed")
                    }

                    if (isFollowGps && System.currentTimeMillis() > manualZoomUntilMs) {
                        val curveDeg = activeRoute?.let { RoutingClient.upcomingCurveDegrees(it.coordinates, carLat, carLon) } ?: 0.0
                        val targetZ = RoutingClient.smartZoomForSpeed(speedKmh, settings.defaultNavZoom.toDouble(), curveDeg)
                        mapZoomLevel += (targetZ - mapZoomLevel) * 0.04
                    }
                    syncCarAndCamera(curLat, curLon, carBearing, isFollowGps)
                    delay(16L)
                }
            }

            LaunchedEffect(isFollowGps, isNorthUp, isRouteOverview, carLat, carLon, carBearing, settings.vehicleFreeScale, mapRef) {
                val useComposeCar = isFollowGps && !isNorthUp && !isRouteOverview
                mapRef?.getStyle { st ->
                    lastLockPerp = useComposeCar
                    val vis = if (useComposeCar) Property.NONE else Property.VISIBLE
                    if (!useComposeCar) {
                        lastCarGeoLat = carLat
                        lastCarGeoLon = carLon
                        lastCarIconRotate = carBearing.toFloat()
                        val mapCarScale = (58f * resources.displayMetrics.density / 156f) * settings.vehicleFreeScale
                        st.getSourceAs<GeoJsonSource>("car-source")?.setGeoJson(
                            buildFeatureCollection(listOf(carLat to carLon))
                        )
                        st.getLayerAs<SymbolLayer>("car-layer")?.setProperties(
                            PropertyFactory.visibility(Property.VISIBLE),
                            PropertyFactory.iconRotate(carBearing.toFloat()),
                            PropertyFactory.iconSize(mapCarScale)
                        )
                    } else {
                        st.getLayerAs<SymbolLayer>("car-layer")?.setProperties(PropertyFactory.visibility(vis))
                    }
                    st.getLayerAs<CircleLayer>("car-halo-layer")?.setProperties(PropertyFactory.visibility(Property.NONE))
                }
            }

            LaunchedEffect(settings.defaultNavZoom, settings.is3dPerspective, isFollowGps, isNorthUp, isRouteOverview, mapRef) {
                if (isFollowGps && !isRouteOverview) {
                    val curveDeg = activeRoute?.let { RoutingClient.upcomingCurveDegrees(it.coordinates, carLat, carLon) } ?: 0.0
                    mapZoomLevel = RoutingClient.smartZoomForSpeed(speedKmh, settings.defaultNavZoom.toDouble(), curveDeg)
                    syncCarAndCamera(carLat, carLon, carBearing, true)
                }
            }

            LaunchedEffect(settings.vehicleIconStyle, settings.vehicleColor, settings.vehicleIconSize, settings.vehicleIconScale, settings.vehicleFreeScale, mapRef) {
                mapRef?.getStyle { style ->
                    val useComposeCar = isFollowGps && !isNorthUp && !isRouteOverview
                    val vis = if (useComposeCar) Property.NONE else Property.VISIBLE
                    lastLockPerp = useComposeCar
                    lastCarGeoLat = 0.0
                    lastCarGeoLon = 0.0
                    val mapCarScale = (58f * resources.displayMetrics.density / 156f) * settings.vehicleFreeScale
                    style.addImage("car-icon-img", buildVehicleBitmap(settings.vehicleIconStyle, settings.vehicleColor))
                    style.getLayerAs<SymbolLayer>("car-layer")?.setProperties(
                        PropertyFactory.visibility(vis),
                        PropertyFactory.iconSize(mapCarScale)
                    )
                    style.getLayerAs<CircleLayer>("car-halo-layer")?.setProperties(
                        PropertyFactory.visibility(Property.NONE)
                    )
                }
                if (isFollowGps) syncCarAndCamera(carLat, carLon, carBearing, true)
            }

            LaunchedEffect(routes, selectedRouteIndex, safetyPoints, incidents, pinnedLocation, focusedSafetyPoint, settings, isNavigating, isSimulating, (smoothLat * 1500).toInt(), (smoothLon * 1500).toInt(), speedKmh, mapRef) {
                mapRef?.getStyle { style ->
                    val pinPts = buildList {
                        pinnedLocation?.let { add(it) }
                        focusedSafetyPoint?.let { add(it.lat to it.lon) }
                    }
                    style.getSourceAs<GeoJsonSource>("pin-source")?.setGeoJson(
                        if (pinPts.isNotEmpty()) buildFeatureCollection(pinPts) else emptyFeatureCollection()
                    )

                    val camPts = enabledSafetyPoints
                    val rCoords = activeRoute?.coordinates.orEmpty()
                    val isMovingOrNav = isNavigating || isSimulating || speedKmh >= 5
                    val nearbyRadiusM = 650.0
                    fun isNearCar(pt: SafetyPoint): Boolean {
                        if (focusedSafetyPoint?.id == pt.id) return true
                        if (!isMovingOrNav) return false
                        val dist = RoutingClient.haversineMeters(smoothLat, smoothLon, pt.lat, pt.lon)
                        if (dist > nearbyRadiusM) return false
                        return rCoords.isEmpty() || RoutingClient.minDistanceToRouteSegmentsMeters(pt.lat, pt.lon, rCoords) <= 80.0
                    }
                    val nearbySigns = camPts.filter { it.category == SafetyCategory.BIEN_BAO && isNearCar(it) }
                    style.getSourceAs<GeoJsonSource>("bien-bao-src")?.setGeoJson(
                        buildBienBaoFeatureCollection(nearbySigns)
                    )
                    style.getSourceAs<GeoJsonSource>("cam-phat-nguoi-src")?.setGeoJson(
                        buildFeatureCollection(camPts.filter { it.category == SafetyCategory.CAMERA_PHAT_NGUOI && isNearCar(it) }.map { it.lat to it.lon })
                    )
                    style.getSourceAs<GeoJsonSource>("cam-toc-do-src")?.setGeoJson(
                        buildFeatureCollection(camPts.filter { it.category == SafetyCategory.CAMERA_TOC_DO && isNearCar(it) }.map { it.lat to it.lon })
                    )
                    style.getSourceAs<GeoJsonSource>("cam-den-do-src")?.setGeoJson(
                        buildFeatureCollection(camPts.filter { it.category == SafetyCategory.CAMERA_DEN_DO && isNearCar(it) }.map { it.lat to it.lon })
                    )
                    style.getSourceAs<GeoJsonSource>("cam-gt-src")?.setGeoJson(
                        buildFeatureCollection(camPts.filter { it.category == SafetyCategory.CAMERA_GIAO_THONG && isNearCar(it) }.map { it.lat to it.lon })
                    )

                    val routePalette = listOf("#2563EB", "#10B981", "#F59E0B", "#A855F7")
                    val altFeatures = routes.mapIndexedNotNull { idx, r ->
                        if (idx == selectedRouteIndex || r.coordinates.size < 2) null
                        else {
                            val col = routePalette[idx % routePalette.size]
                            val coords = r.coordinates.joinToString(",") { (la, lo) -> "[$lo,$la]" }
                            """{"type":"Feature","properties":{"color":"$col","routeIndex":$idx},"geometry":{"type":"LineString","coordinates":[$coords]}}"""
                        }
                    }
                    val altFc = if (altFeatures.isEmpty()) emptyFeatureCollection() else """{"type":"FeatureCollection","features":[${altFeatures.joinToString(",")}]}"""
                    style.getSourceAs<GeoJsonSource>("alt-route-source")?.setGeoJson(altFc)

                    val activeLineColor = if (routes.size > 1) {
                        routePalette[selectedRouteIndex.coerceAtLeast(0) % routePalette.size]
                    } else {
                        settings.routeLineColorMode.hexColor
                    }
                    style.getLayerAs<LineLayer>("route-layer")?.setProperties(
                        PropertyFactory.lineColor(activeLineColor)
                    )
                    val routeCoords = activeRoute?.coordinates.orEmpty()
                    style.getSourceAs<GeoJsonSource>("route-source")?.setGeoJson(
                        if (routeCoords.size >= 2) buildLineLatLon(routeCoords) else emptyFeatureCollection()
                    )
                    style.getSourceAs<GeoJsonSource>("traffic-green-source")?.setGeoJson(emptyFeatureCollection())
                    style.getSourceAs<GeoJsonSource>("traffic-amber-source")?.setGeoJson(emptyFeatureCollection())
                    style.getSourceAs<GeoJsonSource>("traffic-red-source")?.setGeoJson(emptyFeatureCollection())

                    val hideClutter = settings.focusNavigationMode && isNavigating
                    style.getSourceAs<GeoJsonSource>("convoy-source")?.setGeoJson(
                        if (!hideClutter && settings.isConvoyEnabled) buildFeatureCollection(convoyMembers.map { it.lat to it.lon }) else emptyFeatureCollection()
                    )
                    style.getSourceAs<GeoJsonSource>("ev-source")?.setGeoJson(
                        if (!hideClutter && settings.showEvStations) buildFeatureCollection(evStations.map { it.lat to it.lon }) else emptyFeatureCollection()
                    )
                    style.getSourceAs<GeoJsonSource>("incident-source")?.setGeoJson(
                        buildFeatureCollection(incidents.map { it.lat to it.lon })
                    )
                }
            }

            fun setupMapLayers(style: Style) {
                runCatching {
                    if (style.getSource("openmaptiles") != null && style.getLayer("laixeviet-3d-buildings") == null) {
                        val bld = FillExtrusionLayer("laixeviet-3d-buildings", "openmaptiles").apply {
                            sourceLayer = "building"
                            minZoom = 14.5f
                            setProperties(
                                PropertyFactory.fillExtrusionColor("#CBD5E1"),
                                PropertyFactory.fillExtrusionOpacity(0.75f),
                                PropertyFactory.fillExtrusionHeight(Expression.coalesce(Expression.get("render_height"), Expression.literal(12.0))),
                                PropertyFactory.fillExtrusionBase(Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0.0)))
                            )
                        }
                        style.addLayer(bld)
                    }
                }
                for (layer in style.layers) {
                    if (layer is SymbolLayer) {
                        layer.setProperties(
                            PropertyFactory.textField(
                                Expression.coalesce(
                                    Expression.get("name:vi"),
                                    Expression.get("name:latin"),
                                    Expression.get("name:en"),
                                    Expression.get("name")
                                )
                            )
                        )
                    }
                }
                style.addSource(GeoJsonSource("alt-route-source", emptyFeatureCollection()))
                style.addLayer(LineLayer("alt-route-layer", "alt-route-source").withProperties(
                    PropertyFactory.lineWidth(6.5f),
                    PropertyFactory.lineColor(Expression.coalesce(Expression.get("color"), Expression.literal("#64748B"))),
                    PropertyFactory.lineOpacity(0.82f),
                    PropertyFactory.lineCap("round"),
                    PropertyFactory.lineJoin("round")
                ))
                style.addSource(GeoJsonSource("route-source", emptyFeatureCollection()))
                style.addLayer(LineLayer("route-casing-layer", "route-source").withProperties(
                    PropertyFactory.lineWidth(11f), PropertyFactory.lineColor("#FFFFFF"), PropertyFactory.lineOpacity(0.95f), PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")
                ))
                style.addLayer(LineLayer("route-layer", "route-source").withProperties(
                    PropertyFactory.lineWidth(7f), PropertyFactory.lineColor("#2563EB"), PropertyFactory.lineOpacity(0.98f), PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")
                ))
                style.addSource(GeoJsonSource("traffic-green-source", emptyFeatureCollection()))
                style.addLayer(LineLayer("traffic-green-layer", "traffic-green-source").withProperties(
                    PropertyFactory.lineWidth(4.5f), PropertyFactory.lineColor("#10B981"), PropertyFactory.lineOpacity(0.95f), PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")
                ))
                style.addSource(GeoJsonSource("traffic-amber-source", emptyFeatureCollection()))
                style.addLayer(LineLayer("traffic-amber-layer", "traffic-amber-source").withProperties(
                    PropertyFactory.lineWidth(4.5f), PropertyFactory.lineColor("#F59E0B"), PropertyFactory.lineOpacity(0.95f), PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")
                ))
                style.addSource(GeoJsonSource("traffic-red-source", emptyFeatureCollection()))
                style.addLayer(LineLayer("traffic-red-layer", "traffic-red-source").withProperties(
                    PropertyFactory.lineWidth(4.5f), PropertyFactory.lineColor("#EF4444"), PropertyFactory.lineOpacity(0.95f), PropertyFactory.lineCap("round"), PropertyFactory.lineJoin("round")
                ))
                style.addImage("icon-cam-phat-nguoi", buildSafetyIconBitmap(SafetyCategory.CAMERA_PHAT_NGUOI))
                style.addImage("icon-cam-toc-do", buildSafetyIconBitmap(SafetyCategory.CAMERA_TOC_DO))
                style.addImage("icon-cam-den-do", buildSafetyIconBitmap(SafetyCategory.CAMERA_DEN_DO))
                style.addImage("icon-cam-gt", buildSafetyIconBitmap(SafetyCategory.CAMERA_GIAO_THONG))
                style.addImage("icon-bien-bao", buildSafetyIconBitmap(SafetyCategory.BIEN_BAO))
                listOf(20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120).forEach { spd ->
                    style.addImage("icon-speed-$spd", buildSpeedSignBitmap(spd))
                    style.addImage("icon-speed-end-$spd", buildQcvnSignBitmap(VietnamSignKind.SPEED_LIMIT_END, spd))
                }
                style.addImage("icon-kdc-start", buildQcvnSignBitmap(VietnamSignKind.RESIDENTIAL_START))
                style.addImage("icon-kdc-end", buildQcvnSignBitmap(VietnamSignKind.RESIDENTIAL_END))
                style.addImage("icon-no-overtake", buildQcvnSignBitmap(VietnamSignKind.NO_OVERTAKING_START))
                style.addImage("icon-no-overtake-end", buildQcvnSignBitmap(VietnamSignKind.NO_OVERTAKING_END))
                style.addImage("icon-safe-distance", buildQcvnSignBitmap(VietnamSignKind.SAFE_DISTANCE))
                style.addImage("icon-warn-bump", buildQcvnSignBitmap(VietnamSignKind.SPEED_BUMP))
                style.addImage("icon-warn-rail", buildQcvnSignBitmap(VietnamSignKind.RAILWAY_CROSSING))
                style.addImage("icon-warn-tunnel", buildQcvnSignBitmap(VietnamSignKind.TUNNEL))
                style.addImage("icon-toll-booth", buildQcvnSignBitmap(VietnamSignKind.TOLL_BOOTH))
                style.addImage("icon-no-entry", buildQcvnSignBitmap(VietnamSignKind.NO_ENTRY))
                listOf(
                    Triple("cam-phat-nguoi-src", "cam-phat-nguoi-layer", "icon-cam-phat-nguoi"),
                    Triple("cam-toc-do-src", "cam-toc-do-layer", "icon-cam-toc-do"),
                    Triple("cam-den-do-src", "cam-den-do-layer", "icon-cam-den-do"),
                    Triple("cam-gt-src", "cam-gt-layer", "icon-cam-gt")
                ).forEach { (srcId, layerId, iconId) ->
                    style.addSource(GeoJsonSource(srcId, emptyFeatureCollection()))
                    style.addLayer(SymbolLayer(layerId, srcId).withProperties(
                        PropertyFactory.iconImage(iconId),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true),
                        PropertyFactory.iconSize(1.65f)
                    ))
                }
                style.addSource(GeoJsonSource("bien-bao-src", emptyFeatureCollection()))
                style.addLayer(SymbolLayer("bien-bao-layer", "bien-bao-src").withProperties(
                    PropertyFactory.iconImage(Expression.coalesce(Expression.get("iconId"), Expression.literal("icon-bien-bao"))),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(1.70f)
                ))
                style.addImage("icon-convoy", buildMapMarkerBitmap("convoy"))
                style.addImage("icon-ev", buildMapMarkerBitmap("ev"))
                style.addImage("icon-pin", buildMapMarkerBitmap("pin"))
                style.addImage("icon-incident", buildMapMarkerBitmap("incident"))

                style.addSource(GeoJsonSource("convoy-source", emptyFeatureCollection()))
                style.addLayer(SymbolLayer("convoy-layer", "convoy-source").withProperties(
                    PropertyFactory.iconImage("icon-convoy"),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(0.75f)
                ))
                style.addSource(GeoJsonSource("ev-source", buildFeatureCollection(evStations.map { it.lat to it.lon })))
                style.addLayer(SymbolLayer("ev-layer", "ev-source").withProperties(
                    PropertyFactory.iconImage("icon-ev"),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(0.75f)
                ))
                style.addSource(GeoJsonSource("pin-source", emptyFeatureCollection()))
                style.addLayer(SymbolLayer("pin-layer", "pin-source").withProperties(
                    PropertyFactory.iconImage("icon-pin"),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(0.95f)
                ))
                style.addSource(GeoJsonSource("incident-source", emptyFeatureCollection()))
                style.addLayer(SymbolLayer("incident-layer", "incident-source").withProperties(
                    PropertyFactory.iconImage("icon-incident"),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconSize(0.85f)
                ))
                val initComposeCar = isFollowGps && !isNorthUp && !isRouteOverview
                val initVis = if (initComposeCar) Property.NONE else Property.VISIBLE
                lastLockPerp = initComposeCar
                lastCarGeoLat = 0.0
                lastCarGeoLon = 0.0
                style.addImage("car-icon-img", buildVehicleBitmap(settings.vehicleIconStyle, settings.vehicleColor))
                style.addSource(GeoJsonSource("car-source", buildFeatureCollection(listOf(smoothLat to smoothLon))))
                val initMapCarScale = (58f * resources.displayMetrics.density / 156f) * settings.vehicleFreeScale
                style.addLayer(CircleLayer("car-halo-layer", "car-source").withProperties(
                    PropertyFactory.visibility(Property.NONE),
                    PropertyFactory.circleRadius(0f),
                    PropertyFactory.circleColor("#0F172A"),
                    PropertyFactory.circleOpacity(0f)
                ))
                style.addLayer(SymbolLayer("car-layer", "car-source").withProperties(
                    PropertyFactory.visibility(initVis),
                    PropertyFactory.iconImage("car-icon-img"),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconAnchor("center"),
                    PropertyFactory.iconRotationAlignment("map"),
                    PropertyFactory.iconPitchAlignment("viewport"),
                    PropertyFactory.iconRotate(carBearing.toFloat()),
                    PropertyFactory.iconSize(initMapCarScale)
                ))
            }

            LaunchedEffect(settings.mapStyleMode, mapRef) {
                val map = mapRef ?: return@LaunchedEffect
                if (appliedStyleMode != settings.mapStyleMode) {
                    appliedStyleMode = settings.mapStyleMode
                    val builder = when (settings.mapStyleMode) {
                        MapStyleMode.LIGHT_3D -> Style.Builder().fromUri(openFreeMap3DStyle)
                        MapStyleMode.DARK_NIGHT -> Style.Builder().fromUri(darkNightStyleUrl)
                        MapStyleMode.SATELLITE -> Style.Builder().fromJson(satelliteStyleJson)
                    }
                    map.setStyle(builder) { style ->
                        setupMapLayers(style)
                    }
                }
            }

            LaunchedEffect(settings.is3dPerspective) {
                val map = mapRef ?: return@LaunchedEffect
                val cam = map.cameraPosition
                map.animateCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder(cam)
                            .tilt(if (settings.is3dPerspective) RoutingClient.smartTiltForSpeed(speedKmh) else 0.0)
                            .build()
                    )
                )
            }

            val turnText = currentStep?.instruction ?: "Đi thẳng theo tuyến đường"
            val nextManeuverDistMeters = if (currentStep != null) {
                RoutingClient.haversineMeters(smoothLat, smoothLon, currentStep.lat, currentStep.lon).toInt()
            } else -1
            var stoppedLightId by remember { mutableStateOf<String?>(null) }
            var stoppedLightAtMs by remember { mutableLongStateOf(0L) }
            LaunchedEffect(speedKmh, cameraAlerts) {
                val redLight = cameraAlerts.firstOrNull { it.point.category == SafetyCategory.CAMERA_DEN_DO && it.distanceMeters <= 55 }
                if (speedKmh <= 2 && redLight != null) {
                    if (stoppedLightId != redLight.point.id) {
                        stoppedLightId = redLight.point.id
                        stoppedLightAtMs = System.currentTimeMillis()
                    }
                } else if (speedKmh >= 12 && stoppedLightId != null) {
                    val waitSec = ((System.currentTimeMillis() - stoppedLightAtMs) / 1000L).toInt()
                    if (waitSec in 8..180) {
                        OfflineRouteCache.recordRedWait(this@MainActivity, stoppedLightId!!, waitSec)
                    }
                    stoppedLightId = null
                    stoppedLightAtMs = 0L
                }
            }

            LaunchedEffect(isNavigating, turnText, nextManeuverDistMeters, speedLimit, currentLanes, audioMode, settings.allowAndroidAuto) {
                CarNavState.currentInstruction = turnText
                CarNavState.distanceMeters = if (nextManeuverDistMeters > 0) nextManeuverDistMeters else 500
                CarNavState.speedLimitKmh = speedLimit
                CarNavState.laneSummary = currentLanes.filter { it.valid }.joinToString("/") { it.indications.firstOrNull() ?: "thẳng" }
                CarNavState.isMuted = (audioMode == AudioMode.MUTE)
                CarNavState.onToggleMute = {
                    audioMode = if (audioMode == AudioMode.MUTE) AudioMode.ALL else AudioMode.MUTE
                }
                CarNavState.onQuickReportTraffic = {
                    val newInc = CommunityIncident("inc_aa_${System.currentTimeMillis()}", "Kẹt xe", "🚗", carLat, carLon, 1)
                    incidents = listOf(newInc) + incidents
                    aiReplyBanner = "🚗 Đã báo kẹt xe từ màn hình ô tô!"
                }
                val r = activeRoute
                if (r != null) {
                    CarNavState.remainingKm = r.totalDistanceMeters / 1000.0
                    CarNavState.remainingDurationSec = r.totalDurationSec.toLong()
                }
                CarNavState.notifyUpdated()
                if (isNavigating && settings.allowAndroidAuto) {
                    NavigationForegroundService.startOrUpdate(
                        this@MainActivity,
                        "Lái Xe Việt · Giới hạn $speedLimit km/h",
                        turnText
                    )
                } else {
                    NavigationForegroundService.stop(this@MainActivity)
                }
            }

            val spokenTurnKeys = remember { mutableSetOf<String>() }
            LaunchedEffect(activeRoute, isNavigating) {
                spokenTurnKeys.clear()
            }
            fun formatTurnForSpeech(raw: String): String {
                return raw
                    .replace(Regex("\\bQL\\.?\\s*(\\d+)", RegexOption.IGNORE_CASE), "Quốc lộ $1")
                    .replace(Regex("\\bĐT\\.?\\s*(\\d+)", RegexOption.IGNORE_CASE), "Tỉnh lộ $1")
                    .replace(Regex("\\bTL\\.?\\s*(\\d+)", RegexOption.IGNORE_CASE), "Tỉnh lộ $1")
                    .replace(Regex("\\bCT\\.?\\s*(\\d+)", RegexOption.IGNORE_CASE), "Cao tốc $1")
                    .replace("TP.", "Thành phố ")
                    .replace("km/h", "ki lô mét trên giờ")
                    .trim()
            }

            LaunchedEffect(isNavigating, activeRoute, currentStepIndex, nextManeuverDistMeters, turnText, settings.turnAnnounceMeters) {
                if (!isNavigating || activeRoute == null || nextManeuverDistMeters < 0) {
                    return@LaunchedEffect
                }
                val nearTrigger = settings.turnAnnounceMeters.coerceAtLeast(85)
                val bucket = when {
                    nextManeuverDistMeters <= nearTrigger -> "now"
                    nextManeuverDistMeters in (nearTrigger + 1)..280 -> "near"
                    nextManeuverDistMeters in 420..850 -> "far"
                    else -> ""
                }
                if (bucket.isNotEmpty()) {
                    val key = "${currentStepIndex}_$bucket"
                    if (spokenTurnKeys.add(key)) {
                        val spokenTurn = formatTurnForSpeech(turnText)
                        val followStep = activeRoute?.steps?.getOrNull(currentStepIndex + 1)
                        val laneHint = currentStep?.lanes?.firstOrNull { it.valid }?.indications?.firstOrNull()?.let { ind ->
                            when {
                                "right" in ind -> " Chú ý đi vào làn bên phải."
                                "left" in ind -> " Chú ý đi vào làn bên trái."
                                else -> ""
                            }
                        }.orEmpty()
                        val spoken = when (bucket) {
                            "now" -> {
                                val base = if (nextManeuverDistMeters > 25) "Sắp tới, $spokenTurn" else "Bây giờ, $spokenTurn"
                                val followHint = if (followStep != null && followStep.distanceMeters in 20..180) {
                                    ", sau đó ${formatTurnForSpeech(followStep.instruction)}"
                                } else ""
                                "$base$followHint"
                            }
                            "near" -> {
                                val rounded = ((nextManeuverDistMeters + 25) / 50) * 50
                                "Còn $rounded mét nữa, $spokenTurn.$laneHint"
                            }
                            else -> {
                                val distSay = if (nextManeuverDistMeters >= 1000) {
                                    String.format("%.1f ki lô mét", nextManeuverDistMeters / 1000.0)
                                } else {
                                    "${((nextManeuverDistMeters + 50) / 100) * 100} mét"
                                }
                                "Đi tiếp $distSay, chuẩn bị $spokenTurn"
                            }
                        }
                        speakIfAllowed(spoken, isAlert = false, utteranceId = "turn_$key")
                    }
                }
            }
            val stepDistText = if (nextManeuverDistMeters >= 0) {
                if (nextManeuverDistMeters >= 1000) String.format("Còn %.1f km", nextManeuverDistMeters / 1000.0) else "Còn $nextManeuverDistMeters m"
            } else if (isFollowGps) "Đang bám vị trí GPS" else "Đang xem bản đồ tự do"
            val (estTollCount, estTollVnd) = remember(activeRoute, settings.vehicleTollGroup) {
                val coords = activeRoute?.coordinates
                if (coords != null && coords.size >= 2) RoutingClient.estimateRouteTolls(coords, settings.vehicleTollGroup)
                else 0 to 0
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        MapView(ctx).apply {
                            mapViewRef = this
                            onCreate(null)
                            onStart()
                            onResume()
                            addOnDidFailLoadingMapListener {
                                getMapAsync { m ->
                                    val fallback = if (settings.offlineModeEnabled) vietnamOfflineStyleJson else osmFallbackStyleJson
                                    m.setStyle(Style.Builder().fromJson(fallback)) { setupMapLayers(it) }
                                }
                            }
                            getMapAsync { map ->
                                mapRef = map
                                val density = resources.displayMetrics.density
                                map.setMinZoomPreference(4.0)
                                map.setMaxZoomPreference(21.0)
                                map.uiSettings.isCompassEnabled = false
                                map.uiSettings.isLogoEnabled = false
                                map.uiSettings.isAttributionEnabled = false
                                map.uiSettings.isZoomGesturesEnabled = true
                                map.uiSettings.isTiltGesturesEnabled = true
                                map.uiSettings.isRotateGesturesEnabled = true
                                var gestureWasFollow = false
                                var gestureStartZoom = mapZoomLevel
                                map.addOnCameraIdleListener {
                                    val newZ = map.cameraPosition.zoom
                                    if (gestureWasFollow && kotlin.math.abs(newZ - gestureStartZoom) > 0.05) {
                                        gestureWasFollow = false
                                        manualZoomUntilMs = System.currentTimeMillis() + 15000L
                                        lookAheadMeters = (lookAheadMeters * Math.pow(2.0, gestureStartZoom - newZ)).coerceIn(10.0, 12000.0)
                                        mapZoomLevel = newZ
                                        lastCamMoveZoom = -1.0
                                        isFollowGps = true
                                        syncCarAndCamera(carLat, carLon, carBearing, true)
                                    } else {
                                        gestureWasFollow = false
                                        mapZoomLevel = newZ
                                    }
                                    map.cameraPosition.target?.let { tgt ->
                                        mapViewportLat = tgt.latitude
                                        mapViewportLon = tgt.longitude
                                    }
                                }
                                map.addOnCameraMoveStartedListener { reason ->
                                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                                        gestureWasFollow = isFollowGps
                                        gestureStartZoom = map.cameraPosition.zoom
                                        isFollowGps = false
                                    }
                                }
                                map.addOnMapLongClickListener { point ->
                                    pinnedLocation = point.latitude to point.longitude
                                    true
                                }
                                map.addOnMapClickListener { point ->
                                    val currentRoutes = routes
                                    if (currentRoutes.isNotEmpty()) {
                                        val screenPt = runCatching { map.projection.toScreenLocation(point) }.getOrNull()
                                        fun distPointToSegPx(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
                                            val dx = x2 - x1
                                            val dy = y2 - y1
                                            val len2 = dx * dx + dy * dy
                                            val t = if (len2 > 0.0001f) (((px - x1) * dx + (py - y1) * dy) / len2).coerceIn(0f, 1f) else 0f
                                            val cx = x1 + t * dx
                                            val cy = y1 + t * dy
                                            return kotlin.math.hypot((px - cx).toDouble(), (py - cy).toDouble()).toFloat()
                                        }
                                        fun routeScreenDistPx(coords: List<Pair<Double, Double>>): Float {
                                            if (screenPt == null || coords.size < 2) return Float.MAX_VALUE
                                            val step = maxOf(1, coords.size / 140)
                                            var prev = runCatching { map.projection.toScreenLocation(LatLng(coords[0].first, coords[0].second)) }.getOrNull() ?: return Float.MAX_VALUE
                                            var minPx = Float.MAX_VALUE
                                            var i = step
                                            while (i < coords.size) {
                                                val cur = runCatching { map.projection.toScreenLocation(LatLng(coords[i].first, coords[i].second)) }.getOrNull()
                                                if (cur != null) {
                                                    val d = distPointToSegPx(screenPt.x, screenPt.y, prev.x, prev.y, cur.x, cur.y)
                                                    if (d < minPx) minPx = d
                                                    prev = cur
                                                }
                                                i += step
                                            }
                                            val last = runCatching { map.projection.toScreenLocation(LatLng(coords.last().first, coords.last().second)) }.getOrNull()
                                            if (last != null) {
                                                val d = distPointToSegPx(screenPt.x, screenPt.y, prev.x, prev.y, last.x, last.y)
                                                if (d < minPx) minPx = d
                                            }
                                            return minPx
                                        }

                                        val renderedAltIdx = if (screenPt != null) {
                                            val box = android.graphics.RectF(screenPt.x - 48f * density, screenPt.y - 48f * density, screenPt.x + 48f * density, screenPt.y + 48f * density)
                                            runCatching {
                                                map.queryRenderedFeatures(box, "alt-route-layer")
                                                    .firstOrNull()
                                                    ?.getNumberProperty("routeIndex")
                                                    ?.toInt()
                                            }.getOrNull()
                                        } else null

                                        val altHitPx = 46f * density
                                        var bestAltIdx = renderedAltIdx?.takeIf { it in currentRoutes.indices && it != selectedRouteIndex } ?: -1
                                        var bestAltPx = if (bestAltIdx >= 0) 0f else Float.MAX_VALUE
                                        var activeRoutePx = Float.MAX_VALUE
                                        currentRoutes.forEachIndexed { idx, r ->
                                            val pxDist = routeScreenDistPx(r.coordinates)
                                            if (idx == selectedRouteIndex) {
                                                activeRoutePx = pxDist
                                            } else if (bestAltIdx < 0 && pxDist < bestAltPx) {
                                                bestAltPx = pxDist
                                                bestAltIdx = idx
                                            }
                                        }
                                        if (bestAltIdx >= 0 && bestAltPx <= altHitPx) {
                                            selectedRouteIndex = bestAltIdx
                                            simIndex = 0
                                            currentStepIndex = 1
                                            val chosen = currentRoutes[bestAltIdx]
                                            val km = chosen.totalDistanceMeters / 1000.0
                                            val mins = (chosen.totalDurationSec / 60).coerceAtLeast(1)
                                            aiReplyBanner = String.format("✓ Đã chọn Tuyến %d (%.1f km · %d phút)", bestAltIdx + 1, km, mins)
                                            speakIfAllowed("Đã chọn tuyến ${bestAltIdx + 1}", isAlert = false, utteranceId = "route_tap")
                                            return@addOnMapClickListener true
                                        }
                                        val curRoute = currentRoutes.getOrNull(selectedRouteIndex)
                                        if (!isNavigating && curRoute != null && activeRoutePx > 28f * density) {
                                            aiReplyBanner = "⏳ Đang tính tuyến tự chọn qua điểm vừa chạm..."
                                            scope.launch {
                                                val customRoute = RoutingClient.fetchRoadRouteVia(
                                                    carLat, carLon,
                                                    point.latitude, point.longitude,
                                                    curRoute.destLat, curRoute.destLon,
                                                    curRoute.destinationName,
                                                    avoidTolls = settings.avoidTolls,
                                                    avoidMotorways = settings.avoidMotorways
                                                )
                                                if (customRoute != null) {
                                                    val updated = if (routes.size >= 4) {
                                                        routes.take(3) + customRoute
                                                    } else {
                                                        routes + customRoute
                                                    }
                                                    routes = updated
                                                    val newIdx = updated.lastIndex
                                                    selectedRouteIndex = newIdx
                                                    simIndex = 0
                                                    currentStepIndex = 1
                                                    val km = customRoute.totalDistanceMeters / 1000.0
                                                    val mins = (customRoute.totalDurationSec / 60).coerceAtLeast(1)
                                                    aiReplyBanner = String.format("✓ Tuyến tự chọn %d (%.1f km · %d phút)", newIdx + 1, km, mins)
                                                    speakIfAllowed("Đã tạo tuyến tự chọn", isAlert = false, utteranceId = "route_custom")
                                                } else {
                                                    aiReplyBanner = "Không tìm được đường qua điểm vừa chạm."
                                                }
                                            }
                                            return@addOnMapClickListener true
                                        }
                                    }
                                    false
                                }
                                map.setStyle(Style.Builder().fromUri(openFreeMap3DStyle)) { style ->
                                    setupMapLayers(style)
                                }
                                map.cameraPosition = CameraPosition.Builder()
                                    .target(LatLng(defaultLat, defaultLon))
                                    .zoom(settings.defaultNavZoom.toDouble())
                                    .tilt(50.0)
                                    .build()
                            }
                        }
                    }
                )
                val camLifecycleOwner = LocalLifecycleOwner.current
                LaunchedEffect(speedKmh, settings.cameraAiSaveCrops) {
                    aiCameraEngineRef.value?.currentSpeedKmh = speedKmh
                    aiCameraEngineRef.value?.saveCropThumbnails = settings.cameraAiSaveCrops
                }
                LaunchedEffect(upcomingSpeedSign, cameraAlerts) {
                    if (isAutoDimmed && (upcomingSpeedSign != null || cameraAlerts.isNotEmpty())) {
                        lastScreenTouchMs = System.currentTimeMillis()
                        isAutoDimmed = false
                        val lp = window.attributes
                        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        window.attributes = lp
                    }
                }
                DisposableEffect(settings.cameraAiEnabled, camLifecycleOwner) {
                    val hasCamPerm = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (settings.cameraAiEnabled && hasCamPerm) {
                        val engine = AiCameraEngine(
                            context = this@MainActivity,
                            lifecycleOwner = camLifecycleOwner,
                            onStatusChanged = { st -> aiCameraStatus = st },
                            onLearnedSign = { title, spd, cat ->
                                LearnedSafetyStore.learnPoint(
                                    this@MainActivity,
                                    title,
                                    carLat,
                                    carLon,
                                    carBearing,
                                    spd,
                                    cat,
                                    learnSource = "AI_AUTO",
                                    address = currentRoadName
                                )
                                val refreshed = LearnedSafetyStore.loadAll(this@MainActivity)
                                learnedPoints = refreshed
                                safetyPoints = (baseSafetyPoints + refreshed).distinctBy { it.id }
                                if (spd > 0) speedLimit = spd
                                if (settings.autoSyncGoogleDrive) {
                                    syncLearnedToDriveBackground(settings.googleDriveBackupUri)
                                }
                            },
                            onDetectedRoadName = { road ->
                                if (liveLocationLabel.isNullOrBlank() || liveLocationLabel?.startsWith("Đang") == true) {
                                    liveLocationLabel = road
                                }
                            }
                        )
                        engine.currentSpeedKmh = speedKmh
                        engine.saveCropThumbnails = settings.cameraAiSaveCrops
                        aiCameraEngineRef.value = engine
                        engine.start()
                        onDispose {
                            engine.stop()
                            aiCameraEngineRef.value = null
                        }
                    } else {
                        aiCameraStatus = AiCameraUiStatus()
                        onDispose {}
                    }
                }

                CockpitOverlay(
                    state = CockpitUiState(
                        speedKmh = speedKmh,
                        speedLimitKmh = speedLimit,
                        carBearing = carBearing,
                        upcomingSpeedSign = upcomingSpeedSign,
                        nextSpeedLimit = nextSpeedLimit,
                        currentLanes = currentLanes,
                        nearbyIncident = nearbyIncident,
                        isPeakHourActive = isPeakHourActive,
                        isFloatingBubbleActive = isFloatingBubbleActive,
                        currentRoadName = currentRoadName,
                        offlineCacheStatus = offlineCacheStatus,
                        downloadedOfflineRegions = downloadedOfflineRegions,
                        offlineDownloadProgress = offlineDownloadProgress,
                        safeDistanceMeters = safeDistanceMeters,
                        turnText = turnText,
                        nextStepDistText = stepDistText,
                        routes = routes,
                        selectedRouteIndex = selectedRouteIndex,
                        cameraAlerts = cameraAlerts,
                        nearestToll = nearestToll,
                        pinnedLocation = pinnedLocation,
                        aiReplyBanner = aiReplyBanner,
                        settings = settings,
                        latestRelease = latestRelease,
                        updateStatusText = updateStatusText,
                        isCheckingUpdate = isCheckingUpdate,
                        isDownloadingUpdate = isDownloadingUpdate,
                        downloadProgress = downloadProgress,
                        isHudMode = isHudMode,
                        isNavigating = isNavigating,
                        isSimulating = isSimulating,
                        simSpeedKmh = simSpeedKmh,
                        isFollowGps = isFollowGps,
                        isRerouting = isRerouting,
                        isOffRoute = isOffRoute,
                        audioMode = audioMode,
                        voiceProfile = voiceProfile,
                        searchResults = searchResults,
                        recentSearches = recentSearches,
                        isSearching = isSearching,
                        learnedCount = learnedPoints.size,
                        learnedPoints = learnedPoints,
                        isNorthUp = isNorthUp,
                        isRouteOverview = isRouteOverview,
                        isPaused = isPaused,
                        simAutoSpeed = simAutoSpeed,
                        vehicleBitmap = currentVehicleBitmap,
                        pendingCommunityPoint = pendingCommunityPoint,
                        estimatedTollCount = estTollCount,
                        estimatedTollVnd = estTollVnd,
                        nextManeuverDistanceMeters = nextManeuverDistMeters,
                        currentStep = currentStep,
                        gpsSignalBars = gpsSignalBars,
                        gpsAccuracyMeters = gpsAccuracyMeters,
                        gpsSourceLabel = gpsSourceLabel,
                        gpsSatellitesUsed = gpsSatellitesUsed,
                        isAiVoiceOverlayOpen = isAiVoiceOverlayOpen,
                        isAiListening = isAiListening,
                        aiListeningPartial = aiListeningPartial,
                        aiCameraStatus = aiCameraStatus
                    ),
                    cb = CockpitCallbacks(
                        onSearchQuery = { query ->
                        scope.launch {
                            isSearching = true
                            searchResults = RoutingClient.searchVietnamPlaces(query, carLat, carLon, settings.goongApiKey)
                            isSearching = false
                        }
                    },
                        onSearchCategory = { amenityTag, label ->
                        scope.launch {
                            isSearching = true
                            searchResults = RoutingClient.searchNearbyCategory(amenityTag, label, carLat, carLon)
                            isSearching = false
                        }
                    },
                        onSelectDestination = { place ->
                        recentSearches = (listOf(place) + recentSearches.filterNot { it.name == place.name }).take(6)
                        OfflineRouteCache.saveRecentSearches(this@MainActivity, recentSearches)
                        scope.launch {
                            val fetched = RoutingClient.fetchRoadRoutes(
                                carLat, carLon, place.lat, place.lon, place.name,
                                avoidTolls = settings.avoidTolls, avoidMotorways = settings.avoidMotorways, isMotorbike = (settings.vehicleIconStyle == VehicleIconStyle.MOTORBIKE), isHeavyTruck = (settings.vehicleType == VehicleType.TRUCK_HEAVY)
                            )
                            val resolvedRoutes = if (fetched.isNotEmpty()) {
                                fetched
                            } else {
                                OfflineRouteCache.findCachedRoute(this@MainActivity, place.lat, place.lon, place.name)?.let { listOf(it) }.orEmpty()
                            }
                            if (resolvedRoutes.isNotEmpty()) {
                                routes = resolvedRoutes
                                selectedRouteIndex = 0
                                simIndex = 0
                                isOffRoute = false
                                isNavigating = false
                                isFollowGps = false
                                mapRef?.let { map ->
                                    val b = LatLngBounds.Builder()
                                    resolvedRoutes.forEach { r ->
                                        r.coordinates.forEach { (la, lo) -> b.include(LatLng(la, lo)) }
                                    }
                                    map.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 140), 500)
                                }
                                speakIfAllowed("Đã tìm thấy ${resolvedRoutes.size} tuyến đường tới ${place.name}. Hãy chọn tuyến và bấm bắt đầu.", isAlert = false, utteranceId = "nav")
                                val osmPts = RoutingClient.fetchOverpassSafetyPoints((carLat + place.lat) / 2, (carLon + place.lon) / 2)
                                if (osmPts.isNotEmpty()) safetyPoints = (safetyPoints + osmPts).distinctBy { it.id }
                            }
                        }
                    },
                        onSelectRouteIndex = { idx ->
                        selectedRouteIndex = idx
                        simIndex = 0
                        currentStepIndex = 1
                        val chosen = routes.getOrNull(idx)
                        if (chosen != null) {
                            val km = chosen.totalDistanceMeters / 1000.0
                            val mins = (chosen.totalDurationSec / 60).coerceAtLeast(1)
                            aiReplyBanner = String.format("Đã chuyển sang Tuyến %d (%.1f km · %d phút)", idx + 1, km, mins)
                            speakIfAllowed(
                                String.format("Đã chọn tuyến %d, khoảng cách %.1f ki lô mét, dự kiến %d phút.", idx + 1, km, mins),
                                isAlert = false,
                                utteranceId = "route_switch"
                            )
                        }
                        if (isNavigating) {
                            enterNavigationState()
                        }
                    },
                        onRouteToPin = {
                        pinnedLocation?.let { pin ->
                            pinnedLocation = null
                            aiReplyBanner = "⏳ Đang tìm đường tới điểm đã ghim..."
                            scope.launch {
                                val fetched = RoutingClient.fetchRoadRoutes(
                                    smoothLat, smoothLon, pin.first, pin.second, "Điểm đã ghim",
                                    avoidTolls = settings.avoidTolls, avoidMotorways = settings.avoidMotorways, isMotorbike = (settings.vehicleIconStyle == VehicleIconStyle.MOTORBIKE), isHeavyTruck = (settings.vehicleType == VehicleType.TRUCK_HEAVY)
                                )
                                if (fetched.isNotEmpty()) {
                                    routes = fetched
                                    selectedRouteIndex = 0
                                    simIndex = 0
                                    currentStepIndex = 1
                                    isOffRoute = false
                                    enterNavigationState()
                                    val km = fetched[0].totalDistanceMeters / 1000.0
                                    val mins = (fetched[0].totalDurationSec / 60).coerceAtLeast(1)
                                    aiReplyBanner = String.format("Đang dẫn đường tới điểm đã ghim (%.1f km · %d phút)", km, mins)
                                    speakIfAllowed("Bắt đầu dẫn đường đến điểm đã ghim", isAlert = false, utteranceId = "pin")
                                } else {
                                    aiReplyBanner = "Không tìm được tuyến đường tới điểm đã ghim."
                                }
                            }
                        }
                    },
                        onClearPin = { pinnedLocation = null },
                        onStartNavigationMode = { enterNavigationState() },
                        onPreviewRouteOverview = {
                            val pts = activeRoute?.coordinates.orEmpty()
                            val map = mapRef
                            if (pts.size >= 2 && map != null) {
                                isFollowGps = false
                                val b = LatLngBounds.Builder()
                                pts.forEach { (la, lo) -> b.include(LatLng(la, lo)) }
                                map.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 140), 500)
                            }
                        },
                        onStopNavigationMode = { isNavigating = false; isPaused = true; wasSimulatingBeforePause = isSimulating; isSimulating = false; speedKmh = 0 },
                        onEndNavigationMode = { isNavigating = false; isPaused = false; wasSimulatingBeforePause = false; routes = emptyList(); isSimulating = false; speedKmh = 0; isRouteOverview = false },
                        onStartVoiceCommand = { startVoiceRecognition(fromMicToggle = true) },
                        onOpenAiOverlay = { startVoiceRecognition(fromMicToggle = false) },
                        onCloseAiOverlay = { closeAiOverlay() },
                        onSubmitAiCommand = { cmdText -> handleAiCommandText(cmdText) },
                        onDismissAiBanner = { aiReplyBanner = null },
                        onToggleSimulating = {
                        isSimulating = !isSimulating
                        if (!isSimulating) speedKmh = 0
                    },
                        onChangeSimSpeed = {
                            simAutoSpeed = false
                            simSpeedKmh = it
                            if (isSimulating) speedKmh = it
                        },
                        onEnableSimAutoSpeed = {
                            simAutoSpeed = true
                            simSpeedKmh = speedLimit.coerceIn(20, 120)
                            if (isSimulating) speedKmh = simSpeedKmh
                        },
                        onToggleHud = { isHudMode = !isHudMode },
                        onFocusSafetyPoint = { pt ->
                            focusedSafetyPoint = pt
                            isFollowGps = false
                            mapRef?.animateCamera(
                                CameraUpdateFactory.newCameraPosition(
                                    CameraPosition.Builder()
                                        .target(LatLng(pt.lat, pt.lon))
                                        .zoom(17.2)
                                        .tilt(35.0)
                                        .build()
                                ),
                                500
                            )
                            val d = RoutingClient.haversineMeters(carLat, carLon, pt.lat, pt.lon).toInt()
                            aiReplyBanner = "📍 ${pt.title} (cách xe ${d}m)"
                        },
                        onToggleFollowGps = {
                        focusedSafetyPoint = null
                        mapRef?.cancelTransitions()
                        if (isFollowGps) {
                            isFollowGps = false
                            syncCarAndCamera(carLat, carLon, carBearing, false)
                        } else {
                            isRouteOverview = false
                            isFollowGps = true
                            isNorthUp = false
                            manualZoomUntilMs = 0L
                            val curveDeg = activeRoute?.let { RoutingClient.upcomingCurveDegrees(it.coordinates, carLat, carLon) } ?: 0.0
                            val targetZ = RoutingClient.smartZoomForSpeed(speedKmh, settings.defaultNavZoom.toDouble(), curveDeg)
                            mapZoomLevel = targetZ
                            lookAheadMeters = (220.0 * Math.pow(2.0, 17.2 - targetZ)).coerceIn(40.0, 2500.0)
                            @SuppressLint("MissingPermission")
                            val hasLoc = ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (!isSimulating && hasLoc) {
                                runCatching {
                                    fusedLocationClient?.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)?.addOnSuccessListener { loc ->
                                        if (loc != null) {
                                            carLat = loc.latitude
                                            carLon = loc.longitude
                                            targetGpsLat = loc.latitude
                                            targetGpsLon = loc.longitude
                                            if (loc.hasBearing()) {
                                                carBearing = loc.bearing.toDouble()
                                                targetGpsBearing = carBearing
                                            }
                                            syncCarAndCamera(loc.latitude, loc.longitude, carBearing, true)
                                        }
                                    }
                                }
                            }
                            syncCarAndCamera(carLat, carLon, carBearing, true)
                        }
                    },
                        onResetNorth = {
                        isNorthUp = !isNorthUp
                        val targetBearing = if (isNorthUp) 0.0 else carBearing
                        mapRef?.let { map ->
                            map.animateCamera(
                                CameraUpdateFactory.newCameraPosition(
                                    buildCarCameraPosition(
                                        carLat, carLon, targetBearing, mapZoomLevel,
                                        if (settings.is3dPerspective) RoutingClient.smartTiltForSpeed(speedKmh) else 0.0
                                    )
                                ),
                                280
                            )
                        }
                    },
                        onZoomIn = {
                        manualZoomUntilMs = System.currentTimeMillis() + 15000L
                        val oldZ = mapZoomLevel
                        val newZ = (oldZ + 1.5).coerceIn(4.0, 21.0)
                        mapZoomLevel = newZ
                        if (isFollowGps) {
                            lookAheadMeters = (lookAheadMeters * Math.pow(2.0, oldZ - newZ)).coerceIn(10.0, 6000.0)
                            syncCarAndCamera(carLat, carLon, carBearing, true)
                        } else {
                            mapRef?.animateCamera(CameraUpdateFactory.zoomTo(newZ), 250)
                        }
                    },
                        onZoomOut = {
                        manualZoomUntilMs = System.currentTimeMillis() + 15000L
                        val oldZ = mapZoomLevel
                        val newZ = (oldZ - 1.5).coerceIn(4.0, 21.0)
                        mapZoomLevel = newZ
                        if (isFollowGps) {
                            lookAheadMeters = (lookAheadMeters * Math.pow(2.0, oldZ - newZ)).coerceIn(10.0, 6000.0)
                            syncCarAndCamera(carLat, carLon, carBearing, true)
                        } else {
                            mapRef?.animateCamera(CameraUpdateFactory.zoomTo(newZ), 250)
                        }
                    },
                        onCycleMapStyle = {
                        val next = when (settings.mapStyleMode) {
                            MapStyleMode.LIGHT_3D -> MapStyleMode.DARK_NIGHT
                            MapStyleMode.DARK_NIGHT -> MapStyleMode.SATELLITE
                            MapStyleMode.SATELLITE -> MapStyleMode.LIGHT_3D
                        }
                        settings = settings.copy(mapStyleMode = next)
                    },
                        onToggle3dPerspective = {
                        settings = settings.copy(is3dPerspective = !settings.is3dPerspective)
                    },
                        onCycleAudioMode = {
                        audioMode = when (audioMode) {
                            AudioMode.ALL -> AudioMode.ALERTS_ONLY
                            AudioMode.ALERTS_ONLY -> AudioMode.MUTE
                            AudioMode.MUTE -> AudioMode.ALL
                        }
                    },
                        onSelectVoiceProfile = {
                        voiceProfile = it
                        applyVoiceProfile(it)
                        SettingsStore.save(this@MainActivity, settings, it)
                    },
                        onTestVoice = {
                        applyVoiceProfile(voiceProfile)
                        runCatching {
                            tts?.speak("Xin chào, tôi là trợ lý dẫn đường Lái Xe Việt", TextToSpeech.QUEUE_FLUSH, null, "test")
                        }
                    },
                        onUpdateSettings = { newSettings ->
                        val routeOptChanged = newSettings.avoidTolls != settings.avoidTolls || newSettings.avoidMotorways != settings.avoidMotorways
                        settings = newSettings
                        SettingsStore.save(this@MainActivity, newSettings, voiceProfile)
                        if (routeOptChanged && activeRoute != null) {
                            scope.launch {
                                val updated = RoutingClient.fetchRoadRoutes(
                                    smoothLat, smoothLon,
                                    activeRoute.destLat, activeRoute.destLon,
                                    activeRoute.destinationName,
                                    newSettings.avoidTolls, newSettings.avoidMotorways
                                )
                                if (updated.isNotEmpty()) {
                                    routes = updated
                                    selectedRouteIndex = 0
                                }
                            }
                        }
                    },
                        onCheckForUpdate = { checkUpdate(silent = false) },
                        onRefreshGps = {
                        gpsRefreshTrigger++
                        lastRoadQueryLat = 0.0
                        aiReplyBanner = "🎯 Đang lấy lại tọa độ vệ tinh GNSS chính xác..."
                    },
                        onTapGpsRefreshAndLearn = {
                        gpsRefreshTrigger++
                        lastRoadQueryLat = 0.0
                        isFollowGps = true
                        aiReplyBanner = "🛰️ Đang lấy lại GPS, cập nhật địa chỉ & AI tự học..."
                        val lm = getSystemService(LOCATION_SERVICE) as? LocationManager
                        val hasLoc = hasLocationPerm ||
                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        fun processFreshFixAndLearn(tLat: Double, tLon: Double, accMeters: Int) {
                            carLat = tLat
                            carLon = tLon
                            targetGpsLat = tLat
                            targetGpsLon = tLon
                            kalman.reset(tLat, tLon)
                            syncCarAndCamera(tLat, tLon, carBearing, true)
                            scope.launch {
                                val geocoded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching {
                                        @Suppress("DEPRECATION")
                                        val list = android.location.Geocoder(this@MainActivity, java.util.Locale("vi", "VN"))
                                            .getFromLocation(tLat, tLon, 1)
                                        val addr = list?.firstOrNull()
                                        if (addr != null) {
                                            val street = listOfNotNull(
                                                addr.subThoroughfare?.takeIf { it.isNotBlank() && it != addr.thoroughfare },
                                                addr.thoroughfare?.takeIf { it.isNotBlank() }
                                            ).joinToString(" ").trim()
                                            val parts = listOfNotNull(
                                                street.takeIf { it.isNotBlank() },
                                                addr.subLocality?.takeIf { it.isNotBlank() } ?: addr.locality?.takeIf { it.isNotBlank() },
                                                addr.subAdminArea?.takeIf { it.isNotBlank() },
                                                addr.adminArea?.takeIf { it.isNotBlank() }
                                            ).distinct()
                                            if (parts.isNotEmpty()) parts.joinToString(", ")
                                            else addr.getAddressLine(0)?.takeIf { it.isNotBlank() }
                                        } else null
                                    }.getOrNull()
                                } ?: RoutingClient.reverseGeocodeAddress(tLat, tLon)
                                val info = RoutingClient.fetchCurrentRoadInfo(tLat, tLon)
                                if (info != null) liveRoadInfo = info
                                val finalAddr = geocoded?.takeIf { it.isNotBlank() }
                                    ?: info?.roadName?.takeIf { it != "Đường bộ Việt Nam" }
                                    ?: String.format(java.util.Locale.US, "%.5f, %.5f", tLat, tLon)
                                liveLocationLabel = finalAddr
                                val learned = LearnedSafetyStore.learnPoint(
                                    this@MainActivity,
                                    title = "📍 Điểm GPS: $finalAddr",
                                    lat = tLat,
                                    lon = tLon,
                                    bearing = carBearing,
                                    speedLimitKmh = speedLimit,
                                    category = SafetyCategory.BIEN_BAO,
                                    learnSource = "AI_AUTO",
                                    address = finalAddr
                                )
                                learnedPoints = LearnedSafetyStore.loadAll(this@MainActivity)
                                safetyPoints = (safetyPoints + learned).distinctBy { it.id }
                                if (settings.autoSyncGoogleDrive) {
                                    syncLearnedToDriveBackground(settings.googleDriveBackupUri)
                                }
                                val accStr = if (accMeters > 0) " (±${accMeters}m)" else ""
                                aiReplyBanner = "🛰️ Đã cập nhật GPS & AI tự học: $finalAddr$accStr"
                            }
                        }
                        val fClient = fusedLocationClient
                        if (hasLoc && fClient != null && !isSimulating) {
                            @SuppressLint("MissingPermission")
                            val task = fClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                            task.addOnSuccessListener { loc ->
                                if (loc != null) {
                                    latestRawBestLoc = loc
                                    lastGpsFixMs = System.currentTimeMillis()
                                    val acc = if (loc.hasAccuracy()) loc.accuracy.toInt() else -1
                                    gpsAccuracyMeters = acc
                                    processFreshFixAndLearn(loc.latitude, loc.longitude, acc)
                                } else {
                                    @SuppressLint("MissingPermission")
                                    val gnssLast = runCatching { lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
                                    val lat = gnssLast?.latitude ?: carLat
                                    val lon = gnssLast?.longitude ?: carLon
                                    val acc = if (gnssLast != null && gnssLast.hasAccuracy()) gnssLast.accuracy.toInt() else gpsAccuracyMeters
                                    processFreshFixAndLearn(lat, lon, acc)
                                }
                            }.addOnFailureListener {
                                processFreshFixAndLearn(carLat, carLon, gpsAccuracyMeters)
                            }
                        } else {
                            processFreshFixAndLearn(carLat, carLon, gpsAccuracyMeters)
                        }
                    },
                        onReportIncident = { type, emoji ->
                        val raw = latestRawBestLoc
                        val rLat = if (raw != null && (System.currentTimeMillis() - lastGpsFixMs) < 8_000L && (!raw.hasAccuracy() || raw.accuracy <= 25f)) raw.latitude else carLat
                        val rLon = if (raw != null && (System.currentTimeMillis() - lastGpsFixMs) < 8_000L && (!raw.hasAccuracy() || raw.accuracy <= 25f)) raw.longitude else carLon
                        val inc = CommunityIncident(
                            id = "inc_${System.currentTimeMillis()}",
                            type = type,
                            emoji = emoji,
                            lat = rLat,
                            lon = rLon
                        )
                        incidents = listOf(inc) + incidents
                        aiReplyBanner = "Đã báo cáo $emoji $type tại $currentRoadName."
                        speakIfAllowed("Đã ghi nhận báo cáo $type", false, "inc_rep")
                    },
                        onReportIncidentAt = { type, emoji, useMapCenter ->
                        val target = if (useMapCenter) mapRef?.cameraPosition?.target else null
                        val raw = latestRawBestLoc
                        val (rLat, rLon) = when {
                            target != null -> target.latitude to target.longitude
                            raw != null && (System.currentTimeMillis() - lastGpsFixMs) < 8_000L && (!raw.hasAccuracy() || raw.accuracy <= 25f) -> raw.latitude to raw.longitude
                            else -> carLat to carLon
                        }
                        val inc = CommunityIncident(
                            id = "inc_${System.currentTimeMillis()}",
                            type = type,
                            emoji = emoji,
                            lat = rLat,
                            lon = rLon
                        )
                        incidents = listOf(inc) + incidents
                        val whereLabel = if (useMapCenter) String.format(java.util.Locale.US, "tâm bản đồ (%.4f, %.4f)", rLat, rLon) else currentRoadName
                        aiReplyBanner = "Đã báo cáo $emoji $type tại $whereLabel."
                        speakIfAllowed("Đã ghi nhận báo cáo $type", false, "inc_rep")
                    },
                        onConfirmIncident = { incId ->
                        incidents = incidents.map { if (it.id == incId) it.copy(confirmCount = it.confirmCount + 1) else it }
                    },
                        onDismissIncident = { incId ->
                        incidents = incidents.filterNot { it.id == incId }
                    },
                        onToggleFloatingBubble = {
                        if (FloatingBubbleState.isRunning) {
                            stopService(Intent(this@MainActivity, FloatingSpeedBubbleService::class.java))
                            isFloatingBubbleActive = false
                        } else if (!Settings.canDrawOverlays(this@MainActivity)) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")
                            )
                            startActivity(intent)
                            aiReplyBanner = "Hãy cấp quyền Hiển thị trên ứng dụng khác rồi bấm lại nút 🫧."
                        } else {
                            ContextCompat.startForegroundService(this@MainActivity, Intent(this@MainActivity, FloatingSpeedBubbleService::class.java))
                            isFloatingBubbleActive = true
                            aiReplyBanner = "Đã bật bong bóng tốc độ nổi — có thể mở Google Maps song song."
                        }
                    },
                        onDownloadOfflineMap = {
                        startOfflineDownload(
                            name = "Quanh xe (${String.format("%.2f, %.2f", carLat, carLon)})",
                            minLat = carLat - 0.22, minLon = carLon - 0.22,
                            maxLat = carLat + 0.22, maxLon = carLon + 0.22,
                            minZoom = 9.0, maxZoom = 15.0
                        )
                    },
                        onDownloadPresetOfflineRegion = { preset ->
                        startOfflineDownload(
                            name = preset.name,
                            minLat = preset.minLat, minLon = preset.minLon,
                            maxLat = preset.maxLat, maxLon = preset.maxLon,
                            minZoom = preset.minZoom, maxZoom = preset.maxZoom
                        )
                    },
                        onDeleteOfflineRegion = { regId ->
                        OfflineMapManager.deleteRegion(this@MainActivity, regId) {
                            refreshOfflineRegions()
                            offlineCacheStatus = "Đã xóa vùng bản đồ ngoại tuyến."
                        }
                    },
                        onRefreshOfflineRegions = { refreshOfflineRegions() },
                        onDownloadAndInstallUpdate = { apkUrl ->
                        if (!isDownloadingUpdate) {
                            scope.launch {
                            isDownloadingUpdate = true
                            downloadProgress = 0f
                            updateStatusText = "Đang tải bản cập nhật..."
                            val res = OtaUpdateManager.downloadAndInstallApk(this@MainActivity, apkUrl) { p ->
                                downloadProgress = p
                            }
                            res.onSuccess {
                                updateStatusText = "Đã tải xong! Hãy bấm Cài đặt / Cập nhật trên màn hình."
                            }.onFailure { err ->
                                updateStatusText = "Lỗi tải bản cập nhật: ${err.localizedMessage}"
                            }
                                isDownloadingUpdate = false
                            }
                        }
                    },
                        onSaveSettings = {
                        SettingsStore.save(this@MainActivity, settings, voiceProfile)
                        aiReplyBanner = "✅ Đã lưu toàn bộ cài đặt ứng dụng."
                    },
                        onLearnSafetyPointAt = { title, category, speedLimitKmh, useMapCenter ->
                        val target = if (useMapCenter) mapRef?.cameraPosition?.target else null
                        val raw = latestRawBestLoc
                        val (rLat, rLon) = when {
                            target != null -> target.latitude to target.longitude
                            raw != null && (System.currentTimeMillis() - lastGpsFixMs) < 8_000L && (!raw.hasAccuracy() || raw.accuracy <= 25f) -> raw.latitude to raw.longitude
                            else -> carLat to carLon
                        }
                        scope.launch {
                            val resolvedAddr = if (useMapCenter || currentRoadName.contains(",")) {
                                RoutingClient.reverseGeocodeAddress(rLat, rLon) ?: currentRoadName
                            } else currentRoadName
                            if (settings.askBeforeLearningFromOthers) {
                                pendingCommunityPoint = SafetyPoint(
                                    id = "pending_local_${System.currentTimeMillis()}",
                                    title = title,
                                    lat = rLat,
                                    lon = rLon,
                                    bearingDeg = carBearing,
                                    speedLimitKmh = speedLimitKmh,
                                    category = category
                                )
                            } else {
                                val learned = LearnedSafetyStore.learnPoint(
                                    this@MainActivity,
                                    title = title,
                                    lat = rLat,
                                    lon = rLon,
                                    bearing = carBearing,
                                    speedLimitKmh = speedLimitKmh,
                                    category = category,
                                    learnSource = "MANUAL",
                                    address = resolvedAddr
                                )
                                learnedPoints = LearnedSafetyStore.loadAll(this@MainActivity)
                                if (settings.autoSyncGoogleDrive) {
                                    syncLearnedToDriveBackground(settings.googleDriveBackupUri)
                                }
                                safetyPoints = (safetyPoints + learned).distinctBy { it.id }
                                aiReplyBanner = "🧠 Đã học tại $resolvedAddr: $title (${speedLimitKmh} km/h)"
                                speakIfAllowed("AI đã học $title tại vị trí này", false, "ai_learn")
                                if (settings.autoSyncCommunitySigns) {
                                    CommunitySafetySync.publishLearnedPoint(this@MainActivity, learned, settings.supabaseUrl, settings.supabaseAnonKey)
                                }
                            }
                        }
                    },
                        onLearnSafetyPoint = { title, category, speedLimitKmh ->
                        if (settings.askBeforeLearningFromOthers) {
                            pendingCommunityPoint = SafetyPoint(
                                id = "pending_local_${System.currentTimeMillis()}",
                                title = title,
                                lat = smoothLat,
                                lon = smoothLon,
                                bearingDeg = carBearing,
                                speedLimitKmh = speedLimitKmh,
                                category = category
                            )
                        } else {
                            val learned = LearnedSafetyStore.learnPoint(
                                this@MainActivity,
                                title = title,
                                lat = smoothLat,
                                lon = smoothLon,
                                bearing = carBearing,
                                speedLimitKmh = speedLimitKmh,
                                category = category,
                                learnSource = "MANUAL",
                                address = currentRoadName
                            )
                            learnedPoints = LearnedSafetyStore.loadAll(this@MainActivity)
                            if (settings.autoSyncGoogleDrive) {
                                syncLearnedToDriveBackground(settings.googleDriveBackupUri)
                            }
                            safetyPoints = (safetyPoints + learned).distinctBy { it.id }
                            aiReplyBanner = "🧠 AI đã học & cập nhật: $title (${speedLimitKmh} km/h)"
                            speakIfAllowed("AI đã học $title tại vị trí này", false, "ai_learn")
                            if (settings.autoSyncCommunitySigns) {
                                scope.launch {
                                    CommunitySafetySync.publishLearnedPoint(this@MainActivity, learned, settings.supabaseUrl, settings.supabaseAnonKey)
                                }
                            }
                        }
                    },
                        onAcceptCommunityPoint = {
                        val pt = pendingCommunityPoint
                        if (pt != null) {
                            val learned = LearnedSafetyStore.learnPoint(
                                this@MainActivity,
                                title = pt.title,
                                lat = pt.lat,
                                lon = pt.lon,
                                bearing = pt.bearingDeg,
                                speedLimitKmh = pt.speedLimitKmh,
                                category = pt.category
                            )
                            learnedPoints = LearnedSafetyStore.loadAll(this@MainActivity)
                            safetyPoints = (safetyPoints + learned).distinctBy { it.id }
                            pendingCommunityPoint = null
                            aiReplyBanner = "✅ Đã lưu & cập nhật sang máy khác: ${learned.title}"
                            speakIfAllowed("Đã lưu ${learned.title}", false, "ai_learn")
                            if (settings.autoSyncCommunitySigns) {
                                scope.launch {
                                    CommunitySafetySync.publishLearnedPoint(this@MainActivity, learned, settings.supabaseUrl, settings.supabaseAnonKey)
                                }
                            }
                        }
                    },
                        onRejectCommunityPoint = {
                        pendingCommunityPoint = null
                        aiReplyBanner = "✕ Đã bỏ qua biển báo vừa chọn."
                    },
                        onUpdateLearnedPoint = { id, newTitle, newCat, newSpd ->
                        val updated = LearnedSafetyStore.updatePoint(this@MainActivity, id, newTitle, newCat, newSpd)
                        if (updated != null) {
                            learnedPoints = LearnedSafetyStore.loadAll(this@MainActivity)
                            safetyPoints = safetyPoints.map { if (it.id == id) updated else it }
                            aiReplyBanner = "✅ Đã cập nhật biển báo: ${updated.title} (${updated.speedLimitKmh} km/h)"
                            if (settings.autoSyncCommunitySigns) {
                                scope.launch {
                                    CommunitySafetySync.publishLearnedPoint(this@MainActivity, updated, settings.supabaseUrl, settings.supabaseAnonKey)
                                }
                            }
                        }
                    },
                        onDeleteLearnedPoint = { id ->
                        LearnedSafetyStore.deletePoint(this@MainActivity, id)
                        learnedPoints = LearnedSafetyStore.loadAll(this@MainActivity)
                        safetyPoints = safetyPoints.filterNot { it.id == id }
                        aiReplyBanner = "🗑️ Đã xóa biển báo khỏi danh sách đã học."
                    },
                        onVoteSafetyPoint = { pointId, isStillThere, curConf ->
                        scope.launch {
                            CommunitySafetySync.votePoint(
                                this@MainActivity,
                                pointId,
                                isStillThere,
                                curConf,
                                settings.supabaseUrl,
                                settings.supabaseAnonKey
                            )
                        }
                        if (!isStillThere) {
                            safetyPoints = safetyPoints.filterNot { it.id == pointId }
                            aiReplyBanner = "✕ Đã báo hết cảnh báo này."
                        } else {
                            aiReplyBanner = "✓ Đã xác nhận cảnh báo vẫn còn."
                        }
                    },
                        onClearLearnedPoints = {
                        LearnedSafetyStore.clearAll(this@MainActivity)
                        val oldIds = learnedPoints.map { it.id }.toSet()
                        learnedPoints = emptyList()
                        safetyPoints = safetyPoints.filterNot { it.id in oldIds }
                        aiReplyBanner = "🗑️ Đã xóa dữ liệu biển báo AI đã học."
                    },
                        onBottomBarHeightPx = { h -> if (h > 0) bottomBarHeightPx = h },
                        onBottomBarTopY = { y -> if (y > 200f) bottomBarTopYPx = y },
                        onToggleRouteOverview = {
                        val r = activeRoute
                        if (!isRouteOverview && r != null && r.coordinates.size >= 2) {
                            isRouteOverview = true
                            isFollowGps = false
                            val boundsBuilder = LatLngBounds.Builder()
                            r.coordinates.forEach { (la, lo) -> boundsBuilder.include(LatLng(la, lo)) }
                            boundsBuilder.include(LatLng(carLat, carLon))
                            mapRef?.animateCamera(
                                CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 90, 320, 90, 360),
                                450
                            )
                        } else {
                            isRouteOverview = false
                            isFollowGps = true
                            manualZoomUntilMs = 0L
                            syncCarAndCamera(carLat, carLon, carBearing, true)
                        }
                    },
                        onPauseNavigationMode = {
                            isPaused = true
                            isNavigating = false
                            wasSimulatingBeforePause = isSimulating
                            isSimulating = false
                            speedKmh = 0
                            aiReplyBanner = "⏸ Đã tạm dừng dẫn đường"
                        },
                        onResumeNavigationMode = {
                            isPaused = false
                            isNavigating = true
                            isRouteOverview = false
                            isFollowGps = true
                            if (wasSimulatingBeforePause) {
                                isSimulating = true
                            }
                            aiReplyBanner = "▶ Tiếp tục dẫn đường"
                        },
                        onRouteDetailsVisibilityChanged = { open ->
                            isRouteDetailsOpen = open
                            if (open) {
                                isFollowGps = true
                                isRouteOverview = false
                                syncCarAndCamera(carLat, carLon, carBearing, true)
                            }
                        },
                        onToggleWakeWord = {
                            if (!settings.wakeWordEnabled) {
                                val audioOk = ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (audioOk) {
                                    val updated = settings.copy(wakeWordEnabled = true)
                                    settings = updated
                                    SettingsStore.save(this@MainActivity, updated, voiceProfile)
                                    aiReplyBanner = "🎙️ Đã bật đánh thức AI: \"${updated.wakeWordPhrase}\""
                                } else {
                                    onPermissionGrantedCallback = {
                                        val updated = settings.copy(wakeWordEnabled = true)
                                        settings = updated
                                        SettingsStore.save(this@MainActivity, updated, voiceProfile)
                                        aiReplyBanner = "🎙️ Đã bật đánh thức AI: \"${updated.wakeWordPhrase}\""
                                    }
                                    permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                }
                            } else {
                                val updated = settings.copy(wakeWordEnabled = false)
                                settings = updated
                                SettingsStore.save(this@MainActivity, updated, voiceProfile)
                                aiReplyBanner = "🎙️ Đã tắt đánh thức AI bằng khẩu lệnh"
                            }
                        },
                        onPickGoogleDriveAccount = {
                            onGoogleAccountCallback = { email ->
                                if (!email.isNullOrBlank()) {
                                    val updated = settings.copy(
                                        googleDriveAccountEmail = email,
                                        autoSyncGoogleDrive = true
                                    )
                                    settings = updated
                                    SettingsStore.save(this@MainActivity, updated, voiceProfile)
                                    if (updated.googleDriveBackupUri.isBlank()) {
                                        onDriveCreateCallback = { uri ->
                                            if (uri != null) {
                                                runCatching {
                                                    contentResolver.takePersistableUriPermission(
                                                        uri,
                                                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                                    )
                                                }
                                                val linked = settings.copy(
                                                    googleDriveAccountEmail = email,
                                                    googleDriveBackupUri = uri.toString(),
                                                    autoSyncGoogleDrive = true
                                                )
                                                settings = linked
                                                SettingsStore.save(this@MainActivity, linked, voiceProfile)
                                                syncLearnedToDriveBackground(uri.toString())
                                                aiReplyBanner = "☁️ Đã liên kết tài khoản $email & tự động lưu Drive"
                                            }
                                        }
                                        createDriveBackupLauncher.launch("laixeviet_ai_${email.substringBefore("@")}.json")
                                    } else {
                                        syncLearnedToDriveBackground(updated.googleDriveBackupUri)
                                        aiReplyBanner = "☁️ Đã chọn tài khoản $email & đồng bộ Google Drive"
                                    }
                                }
                            }
                            val accIntent = AccountManager.newChooseAccountIntent(
                                null, null, arrayOf("com.google"), null, null, null, null
                            )
                            runCatching { pickGoogleAccountLauncher.launch(accIntent) }
                                .onFailure {
                                    aiReplyBanner = "Thiết bị chưa có trình chọn tài khoản Google, hãy dùng nút Lưu lên Drive."
                                }
                        },
                        onBackupToGoogleDrive = {
                            onDriveCreateCallback = { uri ->
                                if (uri != null) {
                                    runCatching {
                                        contentResolver.takePersistableUriPermission(
                                            uri,
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                        )
                                    }
                                    val updated = settings.copy(
                                        googleDriveBackupUri = uri.toString(),
                                        autoSyncGoogleDrive = true
                                    )
                                    settings = updated
                                    SettingsStore.save(this@MainActivity, updated, voiceProfile)
                                    syncLearnedToDriveBackground(uri.toString())
                                    aiReplyBanner = "☁️ Đã lưu dữ liệu AI (${learnedPoints.size} điểm) lên Google Drive"
                                }
                            }
                            createDriveBackupLauncher.launch("laixeviet_ai_learned.json")
                        },
                        onImportFromGoogleDrive = {
                            onDriveOpenCallback = { uri ->
                                if (uri != null) {
                                    runCatching {
                                        contentResolver.takePersistableUriPermission(
                                            uri,
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                        )
                                    }
                                    val raw = runCatching {
                                        contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                                    }.getOrNull().orEmpty()
                                    val added = LearnedSafetyStore.importJsonString(this@MainActivity, raw)
                                    val refreshed = LearnedSafetyStore.loadAll(this@MainActivity)
                                    learnedPoints = refreshed
                                    safetyPoints = (baseSafetyPoints + refreshed).distinctBy { it.id }
                                    val updated = settings.copy(googleDriveBackupUri = uri.toString())
                                    settings = updated
                                    SettingsStore.save(this@MainActivity, updated, voiceProfile)
                                    aiReplyBanner = "📥 Đã nạp +$added điểm AI tự học từ Google Drive"
                                }
                            }
                            openDriveBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        onBindCameraPreview = { provider -> aiCameraEngineRef.value?.attachPreviewSurfaceProvider(provider) },
                        onToggleCameraAi = {
                            lastScreenTouchMs = System.currentTimeMillis()
                            if (!settings.cameraAiEnabled) {
                                val hasCamPerm = ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCamPerm) {
                                    val updated = settings.copy(cameraAiEnabled = true)
                                    settings = updated
                                    SettingsStore.save(this@MainActivity, updated, voiceProfile)
                                    aiReplyBanner = "📷 Đã bật Camera AI tự học (0 MB video)"
                                } else {
                                    onPermissionGrantedCallback = {
                                        val updated = settings.copy(cameraAiEnabled = true)
                                        settings = updated
                                        SettingsStore.save(this@MainActivity, updated, voiceProfile)
                                        aiReplyBanner = "📷 Đã bật Camera AI tự học (0 MB video)"
                                    }
                                    permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                                }
                            } else {
                                val updated = settings.copy(cameraAiEnabled = false)
                                settings = updated
                                SettingsStore.save(this@MainActivity, updated, voiceProfile)
                                aiReplyBanner = "📷 Đã tắt Camera AI"
                            }
                        }
                    )
                )
            }
        }
    }

    private fun buildConciseVoiceAlert(pt: SafetyPoint, distanceMeters: Int = 0): String? {
        val t = pt.title.lowercase()
        val distPrefix = if (distanceMeters >= 120) {
            val rounded = ((distanceMeters + 25) / 50) * 50
            "Phía trước $rounded mét có "
        } else {
            "Sắp tới "
        }
        return when (pt.category) {
            SafetyCategory.CAMERA_PHAT_NGUOI -> "${distPrefix}camera phạt nguội"
            SafetyCategory.CAMERA_GIAO_THONG -> "${distPrefix}camera giao thông"
            SafetyCategory.CAMERA_TOC_DO -> if (pt.speedLimitKmh in 20..120) {
                "${distPrefix}camera tốc độ ${pt.speedLimitKmh} ki lô mét trên giờ"
            } else "${distPrefix}camera tốc độ"
            SafetyCategory.CAMERA_DEN_DO -> "${distPrefix}camera đèn đỏ"
            SafetyCategory.BIEN_BAO -> when {
                "hết" in t && "dân cư" in t -> "Sắp hết khu dân cư"
                "hết" in t && "giới hạn" in t -> "Sắp hết đoạn giới hạn tốc độ"
                "dân cư" in t -> "${distPrefix}khu dân cư"
                "cấm vượt" in t -> "${distPrefix}biển cấm vượt"
                "cấm quay" in t -> "${distPrefix}biển cấm quay đầu"
                "thu phí" in t -> "${distPrefix}trạm thu phí"
                "đường sắt" in t -> "${distPrefix}giao cắt đường sắt"
                "hầm" in t -> "${distPrefix}hầm đường bộ"
                pt.speedLimitKmh in 20..120 -> "${distPrefix}biển giới hạn tốc độ ${pt.speedLimitKmh}"
                else -> null
            }
        }
    }

    private fun buildExitVoiceAlert(pt: SafetyPoint): String? {
        val t = pt.title.lowercase()
        return when (pt.category) {
            SafetyCategory.CAMERA_PHAT_NGUOI -> "Sắp hết khu vực camera phạt nguội"
            SafetyCategory.CAMERA_GIAO_THONG -> "Sắp hết khu vực camera giao thông"
            SafetyCategory.CAMERA_TOC_DO -> "Sắp hết khu vực camera tốc độ"
            SafetyCategory.CAMERA_DEN_DO -> "Sắp hết khu vực camera đèn đỏ"
            SafetyCategory.BIEN_BAO -> when {
                "dân cư" in t -> "Sắp hết khu dân cư"
                "cấm vượt" in t -> "Sắp hết đoạn cấm vượt"
                pt.speedLimitKmh in 20..120 -> "Sắp hết biển giới hạn tốc độ ${pt.speedLimitKmh}"
                else -> "Sắp hết biển cảnh báo"
            }
        }
    }

    private fun buildMapMarkerBitmap(kind: String): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = size / 2f
        val cy = size / 2f

        when (kind) {
            "pin" -> {
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, 24f, 20f, paint)
                paint.color = android.graphics.Color.parseColor("#EF4444")
                canvas.drawCircle(cx, 24f, 16f, paint)
                val tip = Path().apply {
                    moveTo(cx - 13f, 34f)
                    lineTo(cx + 13f, 34f)
                    lineTo(cx, 58f)
                    close()
                }
                canvas.drawPath(tip, paint)
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, 24f, 6f, paint)
            }
            "ev" -> {
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, cy, 26f, paint)
                paint.color = android.graphics.Color.parseColor("#059669")
                canvas.drawCircle(cx, cy, 22f, paint)
                val bolt = Path().apply {
                    moveTo(cx + 4f, 14f)
                    lineTo(cx - 9f, 34f)
                    lineTo(cx, 34f)
                    lineTo(cx - 4f, 50f)
                    lineTo(cx + 10f, 29f)
                    lineTo(cx + 1f, 29f)
                    close()
                }
                paint.color = android.graphics.Color.parseColor("#FEF08A")
                canvas.drawPath(bolt, paint)
            }
            "convoy" -> {
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, cy, 26f, paint)
                paint.color = android.graphics.Color.parseColor("#4F46E5")
                canvas.drawCircle(cx, cy, 22f, paint)
                paint.color = android.graphics.Color.WHITE
                canvas.drawRoundRect(RectF(cx - 11f, 18f, cx + 11f, 46f), 6f, 6f, paint)
                paint.color = android.graphics.Color.parseColor("#1E1B4B")
                canvas.drawRoundRect(RectF(cx - 8f, 22f, cx + 8f, 31f), 3f, 3f, paint)
            }
            else -> { // incident
                val diamond = Path().apply {
                    moveTo(cx, 6f)
                    lineTo(size - 6f, cy)
                    lineTo(cx, size - 6f)
                    lineTo(6f, cy)
                    close()
                }
                paint.color = android.graphics.Color.parseColor("#F59E0B")
                canvas.drawPath(diamond, paint)
                paint.color = android.graphics.Color.WHITE
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                canvas.drawPath(diamond, paint)
                paint.style = Paint.Style.FILL
                paint.color = android.graphics.Color.parseColor("#0F172A")
                paint.textSize = 28f
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                canvas.drawText("!", cx, cy + 10f, paint)
            }
        }
        return bmp
    }

    private fun buildSafetyIconBitmap(category: SafetyCategory): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = size / 2f
        val cy = size / 2f

        if (category == SafetyCategory.BIEN_BAO) {
            val tri = Path().apply {
                moveTo(cx, 6f)
                lineTo(size - 6f, size - 8f)
                lineTo(6f, size - 8f)
                close()
            }
            paint.color = android.graphics.Color.parseColor("#FACC15")
            paint.style = Paint.Style.FILL
            canvas.drawPath(tri, paint)
            paint.color = android.graphics.Color.parseColor("#DC2626")
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f
            canvas.drawPath(tri, paint)
            paint.style = Paint.Style.FILL
            paint.color = android.graphics.Color.parseColor("#0F172A")
            paint.textSize = 28f
            paint.textAlign = Paint.Align.CENTER
            paint.isFakeBoldText = true
            canvas.drawText("!", cx, size - 15f, paint)
            return bmp
        }

        val bgHex = when (category) {
            SafetyCategory.CAMERA_PHAT_NGUOI -> "#DC2626"
            SafetyCategory.CAMERA_TOC_DO -> "#EA580C"
            SafetyCategory.CAMERA_DEN_DO -> "#E11D48"
            SafetyCategory.CAMERA_GIAO_THONG -> "#7C3AED"
            SafetyCategory.BIEN_BAO -> "#FACC15"
        }
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(cx, cy, 29f, paint)
        paint.color = android.graphics.Color.parseColor(bgHex)
        canvas.drawCircle(cx, cy, 25f, paint)

        if (category == SafetyCategory.CAMERA_DEN_DO) {
            paint.color = android.graphics.Color.parseColor("#0F172A")
            canvas.drawRoundRect(RectF(cx - 8f, 14f, cx + 8f, 50f), 4f, 4f, paint)
            paint.color = android.graphics.Color.RED
            canvas.drawCircle(cx, 21f, 3.5f, paint)
            paint.color = android.graphics.Color.YELLOW
            canvas.drawCircle(cx, 32f, 3.5f, paint)
            paint.color = android.graphics.Color.GREEN
            canvas.drawCircle(cx, 43f, 3.5f, paint)
        } else {
            // Camera body + lens
            paint.color = android.graphics.Color.WHITE
            canvas.drawRoundRect(RectF(17f, 23f, 41f, 41f), 4f, 4f, paint)
            val lens = Path().apply {
                moveTo(41f, 28f)
                lineTo(49f, 23f)
                lineTo(49f, 41f)
                lineTo(41f, 36f)
                close()
            }
            canvas.drawPath(lens, paint)
            paint.color = android.graphics.Color.parseColor(bgHex)
            canvas.drawCircle(29f, 32f, 4.5f, paint)
        }
        return bmp
    }

    private fun buildVehicleBitmap(style: VehicleIconStyle, vehicleColor: VehicleColor): Bitmap {
        val resId = when (style) {
            VehicleIconStyle.CAR_BLUE -> R.drawable.xe_con
            VehicleIconStyle.SUV_WHITE -> R.drawable.xe_suv
            VehicleIconStyle.PICKUP -> R.drawable.xe_ban_tai
            VehicleIconStyle.TRUCK_LIGHT -> R.drawable.xe_tai_nhe
            VehicleIconStyle.TRUCK -> R.drawable.xe_tai
            VehicleIconStyle.TRUCK_CONT -> R.drawable.xe_cont
            VehicleIconStyle.MOTORBIKE -> R.drawable.xe_may
        }
        val raw = BitmapFactory.decodeResource(resources, resId)
            ?: return Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val w = raw.width
        val h = raw.height
        val pixels = IntArray(w * h)
        raw.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((pixels[row + x] ushr 24) > 36) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val cropped = if (maxX >= minX && maxY >= minY) {
            Bitmap.createBitmap(raw, minX, minY, maxX - minX + 1, maxY - minY + 1)
        } else raw
        val targetH = 156
        val targetW = ((cropped.width.toFloat() / cropped.height.toFloat().coerceAtLeast(1f)) * targetH).toInt().coerceAtLeast(32)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (vehicleColor == VehicleColor.WHITE) return scaled
        val tint = android.graphics.Color.parseColor(vehicleColor.hexColor)
        val tR = android.graphics.Color.red(tint) / 255f
        val tG = android.graphics.Color.green(tint) / 255f
        val tB = android.graphics.Color.blue(tint) / 255f
        val out = scaled.copy(Bitmap.Config.ARGB_8888, true)
        val sPixels = IntArray(targetW * targetH)
        out.getPixels(sPixels, 0, targetW, 0, 0, targetW, targetH)
        for (i in sPixels.indices) {
            val px = sPixels[i]
            val a = (px ushr 24) and 0xFF
            if (a < 20) continue
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val minC = minOf(r, minOf(g, b))
            val maxC = maxOf(r, maxOf(g, b))
            if (minC >= 180 && (maxC - minC) <= 34) {
                val nr = (r * tR).toInt().coerceIn(0, 255)
                val ng = (g * tG).toInt().coerceIn(0, 255)
                val nb = (b * tB).toInt().coerceIn(0, 255)
                sPixels[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        out.setPixels(sPixels, 0, targetW, 0, 0, targetW, targetH)
        return out
    }

    private fun emptyFeatureCollection(): String = """{"type":"FeatureCollection","features":[]}"""

    private fun buildSpeedSignBitmap(speedKmh: Int): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = size / 2f
        val cy = size / 2f
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(cx, cy, 29f, paint)
        paint.color = android.graphics.Color.parseColor("#DC2626")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 7f
        canvas.drawCircle(cx, cy, 24.5f, paint)
        paint.style = Paint.Style.FILL
        paint.color = android.graphics.Color.parseColor("#0F172A")
        paint.textAlign = Paint.Align.CENTER
        paint.isFakeBoldText = true
        paint.textSize = if (speedKmh >= 100) 21f else 25f
        val fm = paint.fontMetrics
        val textY = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(speedKmh.toString(), cx, textY, paint)
        return bmp
    }

    private fun buildQcvnSignBitmap(kind: VietnamSignKind, speedKmh: Int = 0): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = size / 2f
        val cy = size / 2f

        fun drawWarnTri() {
            val tri = Path().apply {
                moveTo(cx, 6f)
                lineTo(size - 6f, size - 8f)
                lineTo(6f, size - 8f)
                close()
            }
            paint.color = android.graphics.Color.parseColor("#FACC15")
            paint.style = Paint.Style.FILL
            canvas.drawPath(tri, paint)
            paint.color = android.graphics.Color.parseColor("#DC2626")
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f
            paint.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(tri, paint)
            paint.style = Paint.Style.FILL
        }

        when (kind) {
            VietnamSignKind.SPEED_LIMIT_END -> {
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, cy, 29f, paint)
                paint.color = android.graphics.Color.parseColor("#334155")
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                canvas.drawCircle(cx, cy, 27f, paint)
                paint.style = Paint.Style.FILL
                paint.color = android.graphics.Color.parseColor("#64748B")
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                paint.textSize = if (speedKmh >= 100) 20f else 24f
                val fm = paint.fontMetrics
                canvas.drawText(if (speedKmh > 0) "$speedKmh" else "50", cx, cy - (fm.ascent + fm.descent) / 2f, paint)
                paint.color = android.graphics.Color.parseColor("#1E293B")
                paint.strokeWidth = 2.6f
                listOf(-8f, -2.5f, 2.5f, 8f).forEach { off ->
                    canvas.drawLine(cx - 17f + off, cy + 17f + off * 0.4f, cx + 17f + off, cy - 17f + off * 0.4f, paint)
                }
            }
            VietnamSignKind.RESIDENTIAL_START, VietnamSignKind.RESIDENTIAL_END -> {
                paint.color = android.graphics.Color.parseColor("#1D4ED8")
                canvas.drawRoundRect(RectF(4f, 12f, 60f, 52f), 7f, 7f, paint)
                paint.color = android.graphics.Color.WHITE
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.5f
                canvas.drawRoundRect(RectF(6f, 14f, 58f, 50f), 5f, 5f, paint)
                paint.style = Paint.Style.FILL
                canvas.drawRect(14f, 30f, 24f, 43f, paint)
                canvas.drawRect(27f, 23f, 37f, 43f, paint)
                canvas.drawRect(40f, 32f, 50f, 43f, paint)
                val roof = Path().apply { moveTo(39f, 33f); lineTo(45f, 24f); lineTo(51f, 33f); close() }
                canvas.drawPath(roof, paint)
                if (kind == VietnamSignKind.RESIDENTIAL_END) {
                    paint.color = android.graphics.Color.parseColor("#EF4444")
                    paint.strokeWidth = 5.5f
                    paint.strokeCap = Paint.Cap.ROUND
                    canvas.drawLine(9f, 47f, 55f, 17f, paint)
                }
            }
            VietnamSignKind.NO_OVERTAKING_START -> {
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, cy, 29f, paint)
                paint.color = android.graphics.Color.parseColor("#DC2626")
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 6.5f
                canvas.drawCircle(cx, cy, 24.5f, paint)
                paint.style = Paint.Style.FILL
                canvas.drawRoundRect(RectF(17f, 24f, 29f, 40f), 3f, 3f, paint)
                paint.color = android.graphics.Color.parseColor("#0F172A")
                canvas.drawRoundRect(RectF(35f, 24f, 47f, 40f), 3f, 3f, paint)
            }
            VietnamSignKind.NO_OVERTAKING_END -> {
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, cy, 29f, paint)
                paint.color = android.graphics.Color.parseColor("#334155")
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                canvas.drawCircle(cx, cy, 27f, paint)
                paint.style = Paint.Style.FILL
                paint.color = android.graphics.Color.parseColor("#64748B")
                canvas.drawRoundRect(RectF(17f, 24f, 29f, 40f), 3f, 3f, paint)
                canvas.drawRoundRect(RectF(35f, 24f, 47f, 40f), 3f, 3f, paint)
                paint.color = android.graphics.Color.parseColor("#1E293B")
                paint.strokeWidth = 2.6f
                listOf(-8f, -2.5f, 2.5f, 8f).forEach { off ->
                    canvas.drawLine(cx - 17f + off, cy + 17f + off * 0.4f, cx + 17f + off, cy - 17f + off * 0.4f, paint)
                }
            }
            VietnamSignKind.SAFE_DISTANCE -> {
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, cy, 29f, paint)
                paint.color = android.graphics.Color.parseColor("#DC2626")
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 6.5f
                canvas.drawCircle(cx, cy, 24.5f, paint)
                paint.style = Paint.Style.FILL
                paint.color = android.graphics.Color.parseColor("#0F172A")
                canvas.drawRoundRect(RectF(17f, 21f, 27f, 30f), 2.5f, 2.5f, paint)
                canvas.drawRoundRect(RectF(37f, 21f, 47f, 30f), 2.5f, 2.5f, paint)
                paint.color = android.graphics.Color.parseColor("#DC2626")
                paint.strokeWidth = 3f
                canvas.drawLine(22f, 36f, 42f, 36f, paint)
                paint.color = android.graphics.Color.parseColor("#0F172A")
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                paint.textSize = 13f
                canvas.drawText("50m", cx, 49f, paint)
            }
            VietnamSignKind.SPEED_BUMP -> {
                drawWarnTri()
                paint.color = android.graphics.Color.parseColor("#0F172A")
                val bump = Path().apply {
                    moveTo(18f, 47f)
                    quadTo(25f, 34f, 32f, 47f)
                    quadTo(39f, 34f, 46f, 47f)
                    close()
                }
                canvas.drawPath(bump, paint)
            }
            VietnamSignKind.RAILWAY_CROSSING -> {
                drawWarnTri()
                paint.color = android.graphics.Color.parseColor("#0F172A")
                paint.strokeWidth = 3f
                canvas.drawLine(21f, 36f, 43f, 36f, paint)
                canvas.drawLine(19f, 46f, 45f, 46f, paint)
                listOf(24f, 32f, 40f).forEach { x -> canvas.drawLine(x, 32f, x, 49f, paint) }
            }
            VietnamSignKind.TUNNEL -> {
                drawWarnTri()
                paint.color = android.graphics.Color.parseColor("#0F172A")
                val arch = Path().apply {
                    moveTo(22f, 48f); lineTo(22f, 36f)
                    quadTo(cx, 24f, 42f, 36f)
                    lineTo(42f, 48f); close()
                }
                canvas.drawPath(arch, paint)
            }
            VietnamSignKind.TOLL_BOOTH -> {
                paint.color = android.graphics.Color.parseColor("#1D4ED8")
                canvas.drawRoundRect(RectF(5f, 11f, 59f, 53f), 7f, 7f, paint)
                paint.color = android.graphics.Color.WHITE
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.5f
                canvas.drawRoundRect(RectF(7f, 13f, 57f, 51f), 5f, 5f, paint)
                paint.style = Paint.Style.FILL
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                paint.textSize = 18f
                val fm = paint.fontMetrics
                canvas.drawText("BOT", cx, cy - (fm.ascent + fm.descent) / 2f, paint)
            }
            VietnamSignKind.NO_ENTRY -> {
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(cx, cy, 29f, paint)
                paint.color = android.graphics.Color.parseColor("#DC2626")
                canvas.drawCircle(cx, cy, 26f, paint)
                paint.color = android.graphics.Color.WHITE
                canvas.drawRoundRect(RectF(14f, 27f, 50f, 37f), 2.5f, 2.5f, paint)
            }
            else -> return buildSafetyIconBitmap(SafetyCategory.BIEN_BAO)
        }
        return bmp
    }

    private fun buildBienBaoFeatureCollection(points: List<SafetyPoint>): String {
        val allowedSpeeds = setOf(20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120)
        val features = points.joinToString(",") { pt ->
            val (kind, _) = resolveVietnamSignKind(pt)
            val iconId = when (kind) {
                VietnamSignKind.RESIDENTIAL_START -> "icon-kdc-start"
                VietnamSignKind.RESIDENTIAL_END -> "icon-kdc-end"
                VietnamSignKind.NO_OVERTAKING_START -> "icon-no-overtake"
                VietnamSignKind.NO_OVERTAKING_END -> "icon-no-overtake-end"
                VietnamSignKind.SAFE_DISTANCE -> "icon-safe-distance"
                VietnamSignKind.SPEED_BUMP -> "icon-warn-bump"
                VietnamSignKind.RAILWAY_CROSSING -> "icon-warn-rail"
                VietnamSignKind.TUNNEL -> "icon-warn-tunnel"
                VietnamSignKind.TOLL_BOOTH -> "icon-toll-booth"
                VietnamSignKind.NO_ENTRY -> "icon-no-entry"
                VietnamSignKind.SPEED_LIMIT_END ->
                    if (pt.speedLimitKmh in allowedSpeeds) "icon-speed-end-${pt.speedLimitKmh}" else "icon-bien-bao"
                VietnamSignKind.SPEED_LIMIT_START ->
                    if (pt.speedLimitKmh in allowedSpeeds) "icon-speed-${pt.speedLimitKmh}" else "icon-bien-bao"
                else -> "icon-bien-bao"
            }
            """{"type":"Feature","properties":{"iconId":"$iconId"},"geometry":{"type":"Point","coordinates":[${pt.lon},${pt.lat}]}}"""
        }
        return """{"type":"FeatureCollection","features":[$features]}"""
    }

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

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOICE_ASSIST || keyCode == KeyEvent.KEYCODE_HEADSETHOOK) {
            steeringVoiceTrigger?.invoke()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            runCatching {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                val res = tts?.setLanguage(Locale("vi", "VN"))
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale("vi"))
                }
                ttsReadyNonce++
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            runCatching { stopService(Intent(this, FloatingSpeedBubbleService::class.java)) }
            FloatingBubbleState.isRunning = false
        }
        runCatching { toneGen?.release() }
        runCatching { tts?.shutdown() }
        super.onDestroy()
    }
}
