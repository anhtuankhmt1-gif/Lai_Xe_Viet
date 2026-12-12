package vn.laixeviet.nav.ui

import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import vn.laixeviet.nav.R
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import vn.laixeviet.nav.BuildConfig
import vn.laixeviet.nav.engine.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ConvoyMember(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val distanceBehindMeters: Int
)

data class EvStation(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val powerLabel: String
)

enum class VoiceProfile(val label: String, val pitch: Float, val rate: Float, val isMale: Boolean = false) {
    NU_CHUAN("Nữ chuẩn", 1.02f, 1.0f, false),
    NU_NHE("Nữ nhẹ nhàng", 1.08f, 0.96f, false),
    NU_TRONG("Nữ trong trẻo", 1.14f, 1.04f, false),
    NAM_TRAM("Nam trầm", 0.88f, 0.95f, true),
    NAM_CHUAN("Nam chuẩn", 0.96f, 1.02f, true),
    NHANH_GON("Nhanh gọn", 1.02f, 1.18f, false),
    CHAM_RAI("Chậm rõ ràng", 0.98f, 0.86f, false)
}

enum class AudioMode(val label: String) {
    ALL("🔊 Đầy đủ"),
    ALERTS_ONLY("🔔 Chỉ cảnh báo"),
    MUTE("🔇 Tắt tiếng")
}

private enum class SettingsTab(val label: String) {
    ALERTS("Cảnh báo"),
    NAV("Dẫn đường"),
    AI_GPS("AI & GPS"),
    UPDATE("Cập nhật")
}

data class CockpitUiState(
    val speedKmh: Int,
    val speedLimitKmh: Int,
    val carBearing: Double,
    val upcomingSpeedSign: ConeAlert?,
    val nextSpeedLimit: Pair<Int, Int>? = null,
    val currentLanes: List<LaneInfo>,
    val nearbyIncident: Pair<CommunityIncident, Int>?,
    val isPeakHourActive: Boolean,
    val isFloatingBubbleActive: Boolean,
    val currentRoadName: String,
    val offlineCacheStatus: String?,
    val downloadedOfflineRegions: List<DownloadedRegionInfo>,
    val offlineDownloadProgress: Int,
    val safeDistanceMeters: Int,
    val turnText: String,
    val nextStepDistText: String,
    val routes: List<NavRoute>,
    val selectedRouteIndex: Int,
    val cameraAlerts: List<ConeAlert>,
    val nearestToll: Pair<TollBooth, Int>?,
    val pinnedLocation: Pair<Double, Double>?,
    val aiReplyBanner: String?,
    val settings: AppSettings,
    val latestRelease: ReleaseInfo?,
    val updateStatusText: String?,
    val isCheckingUpdate: Boolean,
    val isDownloadingUpdate: Boolean,
    val downloadProgress: Float,
    val isHudMode: Boolean,
    val isNavigating: Boolean,
    val isSimulating: Boolean,
    val simSpeedKmh: Int,
    val isFollowGps: Boolean,
    val isRerouting: Boolean,
    val isOffRoute: Boolean,
    val audioMode: AudioMode,
    val voiceProfile: VoiceProfile,
    val searchResults: List<SearchPlace>,
    val recentSearches: List<SearchPlace>,
    val isSearching: Boolean,
    val learnedCount: Int = 0,
    val learnedPoints: List<SafetyPoint> = emptyList(),
    val isNorthUp: Boolean = false,
    val isRouteOverview: Boolean = false,
    val isPaused: Boolean = false,
    val simAutoSpeed: Boolean = true,
    val vehicleBitmap: android.graphics.Bitmap? = null,
    val pendingCommunityPoint: SafetyPoint? = null,
    val estimatedTollCount: Int = 0,
    val estimatedTollVnd: Int = 0,
    val nextManeuverDistanceMeters: Int = -1,
    val gpsSignalBars: Int = 0,
    val gpsAccuracyMeters: Int = -1,
    val gpsSourceLabel: String = "",
    val gpsSatellitesUsed: Int = 0,
    val isAiVoiceOverlayOpen: Boolean = false,
    val isAiListening: Boolean = false,
    val aiListeningPartial: String = "",
    val aiCameraStatus: AiCameraUiStatus = AiCameraUiStatus(),
    val currentStep: RouteStep? = null
)

class CockpitCallbacks(
    val onSearchQuery: (String) -> Unit,
    val onSearchCategory: (String, String) -> Unit,
    val onSelectDestination: (SearchPlace) -> Unit,
    val onSelectRouteIndex: (Int) -> Unit,
    val onRouteToPin: () -> Unit,
    val onClearPin: () -> Unit,
    val onStartNavigationMode: () -> Unit,
    val onPreviewRouteOverview: () -> Unit,
    val onStopNavigationMode: () -> Unit,
    val onEndNavigationMode: () -> Unit,
    val onStartVoiceCommand: () -> Unit,
    val onSubmitAiCommand: (String) -> Unit,
    val onDismissAiBanner: () -> Unit,
    val onToggleSimulating: () -> Unit,
    val onChangeSimSpeed: (Int) -> Unit,
    val onToggleHud: () -> Unit,
    val onToggleFollowGps: () -> Unit,
    val onResetNorth: () -> Unit,
    val onZoomIn: () -> Unit,
    val onZoomOut: () -> Unit,
    val onCycleMapStyle: () -> Unit,
    val onToggle3dPerspective: () -> Unit,
    val onCycleAudioMode: () -> Unit,
    val onSelectVoiceProfile: (VoiceProfile) -> Unit,
    val onTestVoice: () -> Unit,
    val onUpdateSettings: (AppSettings) -> Unit,
    val onCheckForUpdate: () -> Unit,
    val onReportIncident: (String, String) -> Unit,
    val onConfirmIncident: (String) -> Unit,
    val onDismissIncident: (String) -> Unit,
    val onToggleFloatingBubble: () -> Unit,
    val onDownloadOfflineMap: () -> Unit,
    val onDownloadPresetOfflineRegion: (OfflinePresetRegion) -> Unit,
    val onDeleteOfflineRegion: (Long) -> Unit,
    val onRefreshOfflineRegions: () -> Unit,
    val onDownloadAndInstallUpdate: (String) -> Unit,
    val onSaveSettings: () -> Unit,
    val onLearnSafetyPoint: (String, SafetyCategory, Int) -> Unit,
    val onClearLearnedPoints: () -> Unit,
    val onUpdateLearnedPoint: (String, String, SafetyCategory, Int) -> Unit = { _, _, _, _ -> },
    val onDeleteLearnedPoint: (String) -> Unit = {},
    val onBottomBarHeightPx: (Int) -> Unit = {},
    val onBottomBarTopY: (Float) -> Unit = {},
    val onToggleRouteOverview: () -> Unit = {},
    val onPauseNavigationMode: () -> Unit = {},
    val onFocusSafetyPoint: (SafetyPoint) -> Unit = {},
    val onResumeNavigationMode: () -> Unit = {},
    val onRouteDetailsVisibilityChanged: (Boolean) -> Unit = {},
    val onEnableSimAutoSpeed: () -> Unit = {},
    val onAcceptCommunityPoint: () -> Unit = {},
    val onRejectCommunityPoint: () -> Unit = {},
    val onVoteSafetyPoint: (String, Boolean, Int) -> Unit = { _, _, _ -> },
    val onOpenAiOverlay: () -> Unit = {},
    val onCloseAiOverlay: () -> Unit = {},
    val onToggleCameraAi: () -> Unit = {},
    val onBindCameraPreview: (Preview.SurfaceProvider?) -> Unit = {},
    val onToggleWakeWord: () -> Unit = {},
    val onOpenNotificationAccess: () -> Unit = {},
    val onOpenAccessibilitySettings: () -> Unit = {},
    val onRefreshGps: () -> Unit = {},
    val onTapGpsRefreshAndLearn: () -> Unit = {},
    val onReportIncidentAt: (String, String, Boolean) -> Unit = { _, _, _ -> },
    val onLearnSafetyPointAt: (String, SafetyCategory, Int, Boolean) -> Unit = { _, _, _, _ -> },
    val onPickGoogleDriveAccount: () -> Unit = {},
    val onBackupToGoogleDrive: () -> Unit = {},
    val onImportFromGoogleDrive: () -> Unit = {}
)

data class LiveTrafficCamera(
    val id: String,
    val name: String,
    val city: String,
    val lat: Double,
    val lon: Double,
    val status: String,
    val streamUrl: String
)

private data class SignOption(val kind: VietnamSignKind, val label: String, val learnTitle: String, val cat: SafetyCategory, val spd: Int)

private val curatedLiveCameras = listOf(
    LiveTrafficCamera("cam_pr", "Ngã 5 Phủ Hà – Phan Rang", "Khánh Hòa", 11.5685, 108.9912, "🟢 Thông thoáng", "https://www.windy.com/webcams"),
    LiveTrafficCamera("cam_nt", "Cửa ngõ Nha Trang – Mã Vòng", "Khánh Hòa", 12.2485, 109.1815, "🟡 Đông nhẹ", "https://www.windy.com/webcams"),
    LiveTrafficCamera("cam_hx", "Ngã tư Hàng Xanh", "TP.HCM", 10.8015, 106.7115, "🔴 Đông xe", "https://giaothong.hochiminhcity.gov.vn/"),
    LiveTrafficCamera("cam_ap", "Nút giao An Phú – Mai Chí Thọ", "TP.HCM", 10.7932, 106.7520, "🟡 Đông nhẹ", "https://giaothong.hochiminhcity.gov.vn/"),
    LiveTrafficCamera("cam_td", "Ngã tư Thủ Đức – Xa lộ Hà Nội", "TP.HCM", 10.8495, 106.7740, "🟢 Thông thoáng", "https://giaothong.hochiminhcity.gov.vn/"),
    LiveTrafficCamera("cam_nts", "Ngã tư Sở – Trường Chinh", "Hà Nội", 21.0033, 105.8201, "🔴 Đông xe", "https://giaothong.hanoi.gov.vn/"),
    LiveTrafficCamera("cam_cd", "Cầu Chương Dương", "Hà Nội", 21.0385, 105.8620, "🟡 Đông nhẹ", "https://giaothong.hanoi.gov.vn/"),
    LiveTrafficCamera("cam_cr", "Cầu Rồng – Nguyễn Văn Linh", "Đà Nẵng", 16.0611, 108.2275, "🟢 Thông thoáng", "https://www.windy.com/webcams")
)

private fun formatDurationVi(totalMinutes: Int): String {
    val m = totalMinutes.coerceAtLeast(1)
    return if (m >= 60) {
        val h = m / 60
        val rem = m % 60
        if (rem == 0) "${h}g" else "${h}g ${rem}p"
    } else {
        "$m phút"
    }
}

private fun formatTollVnd(vnd: Int): String {
    if (vnd <= 0) return "0đ"
    val k = vnd / 1000
    return "$k.000đ"
}

private fun formatEtaTime(totalDurationSec: Int): String {
    val etaMs = System.currentTimeMillis() + totalDurationSec.coerceAtLeast(60) * 1000L
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(etaMs))
}

@Composable
fun CockpitOverlay(
    state: CockpitUiState,
    cb: CockpitCallbacks,
    modifier: Modifier = Modifier
) {
    val activeRoute = state.routes.getOrNull(state.selectedRouteIndex)
    val isOver = state.speedKmh > state.speedLimitKmh + state.settings.speedWarningMargin
    var showSettingsSheet by remember { mutableStateOf(false) }
    var activeSettingsTab by remember { mutableStateOf(SettingsTab.ALERTS) }
    var showRouteDetailsSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showReportSheet by remember { mutableStateOf(false) }
    var showMapStylePicker by remember { mutableStateOf(false) }
    var showLiveCamSheet by remember { mutableStateOf(false) }
    var aiInputText by remember { mutableStateOf("") }
    var searchInputText by remember { mutableStateOf("") }
    val density = LocalDensity.current
    var rootWidthPx by remember { mutableFloatStateOf(1080f) }
    var rootHeightPx by remember { mutableFloatStateOf(2200f) }
    var aiBtnOffsetX by remember { mutableFloatStateOf(0f) }
    var aiBtnOffsetY by remember { mutableFloatStateOf(0f) }
    var showSimSlider by remember(state.isSimulating) { mutableStateOf(false) }
    var showLearnHistorySheet by remember { mutableStateOf(false) }

    LaunchedEffect(searchInputText, showSearchSheet) {
        val q = searchInputText.trim()
        if (showSearchSheet && q.length >= 2) {
            delay(250L)
            cb.onSearchQuery(q)
        }
    }

    LaunchedEffect(showRouteDetailsSheet) {
        cb.onRouteDetailsVisibilityChanged(showRouteDetailsSheet)
    }

    if (state.isHudMode) {
        HudMirrorOverlay(state = state, isOver = isOver, onExitHud = cb.onToggleHud, modifier = modifier)
        return
    }

    val anyModalOpen = state.isAiVoiceOverlayOpen || showSearchSheet || showReportSheet || showLearnHistorySheet || showRouteDetailsSheet || showSettingsSheet || showMapStylePicker || showLiveCamSheet

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .onSizeChanged { sz ->
                if (sz.width > 0) rootWidthPx = sz.width.toFloat()
                if (sz.height > 0) rootHeightPx = sz.height.toFloat()
            }
    ) {
        if (!anyModalOpen) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                CockpitTopHud(
                    state = state,
                    cb = cb,
                    isOver = isOver,
                    onOpenSearchSheet = { showSearchSheet = true },
                    onOpenMapPicker = { showMapStylePicker = true },
                    onOpenLiveCameras = { showLiveCamSheet = true },
                    onOpenUpdateSettings = {
                        activeSettingsTab = SettingsTab.UPDATE
                        showSettingsSheet = true
                    }
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    CockpitLeftSimControls(
                        isSimulating = state.isSimulating,
                        simSpeedKmh = state.simSpeedKmh,
                        simAutoSpeed = state.simAutoSpeed,
                        showSimSlider = showSimSlider,
                        onToggleSimSlider = { showSimSlider = !showSimSlider },
                        cb = cb,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                }

                CockpitBottomArea(
                    state = state,
                    cb = cb,
                    activeRoute = activeRoute,
                    onOpenSettingsSheet = { showSettingsSheet = true },
                    onOpenSearchSheet = { showSearchSheet = true },
                    onOpenRouteDetails = { showRouteDetailsSheet = true },
                    onOpenReportSheet = { showReportSheet = true },
                    onClearModalsForPinRoute = {
                        showRouteDetailsSheet = false
                        showSettingsSheet = false
                        cb.onCloseAiOverlay()
                        showSearchSheet = false
                        showMapStylePicker = false
                    }
                )
            }



            state.pendingCommunityPoint?.let { cpt ->
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 86.dp)
                        .fillMaxWidth()
                        .background(Color(0xF51E1B4B), RoundedCornerShape(16.dp))
                        .border(1.5.dp, Color(0xFF818CF8), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "🧠 Xác nhận AI học biển báo trên máy này",
                        color = Color(0xFFA5B4FC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (cpt.speedLimitKmh > 0) "${cpt.title} (${cpt.speedLimitKmh} km/h)" else cpt.title,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(Color(0xFF059669), RoundedCornerShape(10.dp))
                                .clickable { cb.onAcceptCommunityPoint() }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("✓ Lưu & chia sẻ", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(Color(0xFF334155), RoundedCornerShape(10.dp))
                                .clickable { cb.onRejectCommunityPoint() }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("✕ Bỏ qua", color = Color(0xFFE2E8F0), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            // Nút Trợ lý AI mặc định ngay trên nút Cài đặt, kéo thả tự do sát 2 mép trái/phải
            val aiBtnSizePx = with(density) { 56.dp.toPx() }
            val snapMarginPx = with(density) { 28.dp.toPx() }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 122.dp)
                    .offset {
                        val maxX = (rootWidthPx - aiBtnSizePx).coerceAtLeast(0f)
                        IntOffset(aiBtnOffsetX.coerceIn(0f, maxX).roundToInt(), aiBtnOffsetY.roundToInt())
                    }
                    .pointerInput(rootWidthPx, rootHeightPx) {
                        detectDragGestures(
                            onDragEnd = {
                                val maxX = (rootWidthPx - aiBtnSizePx).coerceAtLeast(0f)
                                aiBtnOffsetX = when {
                                    aiBtnOffsetX <= snapMarginPx -> 0f
                                    aiBtnOffsetX >= maxX - snapMarginPx -> maxX
                                    else -> aiBtnOffsetX.coerceIn(0f, maxX)
                                }
                            }
                        ) { change, dragAmount ->
                            change.consume()
                            val maxX = (rootWidthPx - aiBtnSizePx).coerceAtLeast(0f)
                            aiBtnOffsetX = (aiBtnOffsetX + dragAmount.x).coerceIn(0f, maxX)
                            val minY = -(rootHeightPx * 0.68f)
                            val maxY = with(density) { 80.dp.toPx() }
                            aiBtnOffsetY = (aiBtnOffsetY + dragAmount.y).coerceIn(minY, maxY)
                        }
                    }
                    .size(58.dp)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xAD2563EB), Color(0xAD7C3AED), Color(0x99DB2777))
                        ),
                        CircleShape
                    )
                    .clickable { cb.onOpenAiOverlay() },
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        drawCircle(
                            color = Color(0x55E0F2FE),
                            radius = w * 0.43f,
                            style = Stroke(width = 1.6f)
                        )
                        val sx = w * 0.77f
                        val sy = h * 0.22f
                        val sr = w * 0.14f
                        val spark = Path().apply {
                            moveTo(sx, sy - sr)
                            quadraticTo(sx, sy, sx + sr, sy)
                            quadraticTo(sx, sy, sx, sy + sr)
                            quadraticTo(sx, sy, sx - sr, sy)
                            quadraticTo(sx, sy, sx, sy - sr)
                            close()
                        }
                        drawPath(spark, color = Color(0xFFE0F2FE))
                    }
                    Text(
                        "AI",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp
                    )
                }
            }
        }

        if (showLiveCamSheet) {
            LiveTrafficCameraSheet(
                onSelectCameraDestination = { cam ->
                    showLiveCamSheet = false
                    cb.onSelectDestination(SearchPlace(cam.name, cam.lat, cam.lon, cam.city))
                },
                onClose = { showLiveCamSheet = false }
            )
        }

        if (showMapStylePicker) {
            MapStylePickerSheet(
                settings = state.settings,
                onUpdateSettings = cb.onUpdateSettings,
                onClose = { showMapStylePicker = false }
            )
        }

        if (state.isAiVoiceOverlayOpen) {
            AiVoiceBarOverlay(
                aiReplyBanner = state.aiReplyBanner,
                isListening = state.isAiListening,
                partialText = state.aiListeningPartial,
                settings = state.settings,
                onUpdateSettings = cb.onUpdateSettings,
                onStartVoice = cb.onStartVoiceCommand,
                onClose = cb.onCloseAiOverlay
            )
        }

        if (showSearchSheet) {
            RouteSearchSheet(
                searchInputText = searchInputText,
                onSearchInputChange = { searchInputText = it },
                isSearching = state.isSearching,
                searchResults = state.searchResults,
                recentSearches = state.recentSearches,
                cb = cb,
                onClose = { showSearchSheet = false }
            )
        }

        if (showReportSheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showReportSheet = false }
            ) {
                IncidentReportSheet(
                    learnedCount = state.learnedCount,
                    currentAddress = state.currentRoadName,
                    gpsAccuracyMeters = state.gpsAccuracyMeters,
                    gpsSourceLabel = state.gpsSourceLabel,
                    isFollowGps = state.isFollowGps,
                    onRefreshGps = cb.onRefreshGps,
                    onReportIncident = { type, emoji, useMapCenter ->
                        cb.onReportIncidentAt(type, emoji, useMapCenter)
                    },
                    onLearnSafetyPoint = { title, cat, spd, useMapCenter ->
                        cb.onLearnSafetyPointAt(title, cat, spd, useMapCenter)
                    },
                    onClearLearnedPoints = cb.onClearLearnedPoints,
                    onOpenLearnHistory = {
                        showReportSheet = false
                        showLearnHistorySheet = true
                    },
                    onClose = { showReportSheet = false },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                )
            }
        }

        if (showLearnHistorySheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showLearnHistorySheet = false }
            ) {
                LearnHistorySheet(
                    learnedPoints = state.learnedPoints,
                    onUpdateLearnedPoint = cb.onUpdateLearnedPoint,
                    onDeleteLearnedPoint = cb.onDeleteLearnedPoint,
                    onClearLearnedPoints = cb.onClearLearnedPoints,
                    onClose = { showLearnHistorySheet = false },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                )
            }
        }

        if (showRouteDetailsSheet && activeRoute != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showRouteDetailsSheet = false }
            ) {
                RouteDetailsSheet(
                    routes = state.routes,
                    selectedRouteIndex = state.selectedRouteIndex,
                    activeRoute = activeRoute,
                    isNavigating = state.isNavigating,
                    isPaused = state.isPaused,
                    settings = state.settings,
                    onUpdateSettings = cb.onUpdateSettings,
                    onSelectRouteIndex = { idx ->
                        cb.onSelectRouteIndex(idx)
                    },
                    onStartNavigationMode = cb.onStartNavigationMode,
                    onPauseNavigationMode = cb.onPauseNavigationMode,
                    onResumeNavigationMode = cb.onResumeNavigationMode,
                    onEndNavigationMode = cb.onEndNavigationMode,
                    onClose = { showRouteDetailsSheet = false },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                        .onGloballyPositioned { coords ->
                            val y = coords.positionInRoot().y
                            if (y > 120f) cb.onBottomBarTopY(y)
                        }
                )
            }
        }

        if (showSettingsSheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showSettingsSheet = false }
            ) {
                SettingsModalSheet(
                    state = state,
                    cb = cb,
                    onOpenLearnHistory = { showLearnHistorySheet = true },
                    activeSettingsTab = activeSettingsTab,
                    onSelectTab = { tab ->
                        activeSettingsTab = tab
                        if (tab == SettingsTab.NAV) cb.onRefreshOfflineRegions()
                    },
                    onClose = { showSettingsSheet = false },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                )
            }
        }
    }
}

@Composable
private fun HudMirrorOverlay(
    state: CockpitUiState,
    isOver: Boolean,
    onExitHud: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { onExitHud() }
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.graphicsLayer { scaleX = -1f },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("CHẾ ĐỘ KÍNH LÁI HUD (CHẠM ĐỂ THOÁT)", color = Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            if (state.isOffRoute) {
                Text("🔄 ĐANG TÍNH LẠI ĐƯỜNG ĐI", color = Color(0xFFEF4444), fontSize = 18.sp, fontWeight = FontWeight.Black)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${state.speedKmh}",
                        color = if (isOver) Color(0xFFEF4444) else Color(0xFF38BDF8),
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text("KM/H", color = Color(0xFF94A3B8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .background(Color.Black, CircleShape)
                        .border(6.dp, Color.Red, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${state.speedLimitKmh}", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                }
            }
            Text("↑ ${state.turnText}", color = Color(0xFF34D399), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CockpitTopHud(
    state: CockpitUiState,
    cb: CockpitCallbacks,
    isOver: Boolean,
    onOpenSearchSheet: () -> Unit,
    onOpenMapPicker: () -> Unit,
    onOpenLiveCameras: () -> Unit,
    onOpenUpdateSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeRoute = state.routes.getOrNull(state.selectedRouteIndex)
    val nearestAlert = state.upcomingSpeedSign ?: state.cameraAlerts.firstOrNull()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (state.isNavigating && activeRoute != null) {
            val tl = state.turnText.lowercase()
            val turnArrow = when {
                "quay đầu" in tl -> "↺"
                "vòng xuyến" in tl || "bùng binh" in tl -> "⟳"
                "chếch trái" in tl || "nhẹ sang trái" in tl -> "↖"
                "chếch phải" in tl || "nhẹ sang phải" in tl -> "↗"
                "trái" in tl -> "↰"
                "phải" in tl -> "↱"
                "đến" in tl || "đích" in tl -> "🏁"
                else -> "↑"
            }
            val km = activeRoute.totalDistanceMeters / 1000.0
            val mins = (activeRoute.totalDurationSec / 60).coerceAtLeast(1)
            val durStr = formatDurationVi(mins)
            val etaStr = formatEtaTime(activeRoute.totalDurationSec)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xF7065F46), RoundedCornerShape(18.dp))
                    .border(1.5.dp, Color(0xFF34D399), RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrafficManeuverSignIcon(
                        turnText = state.turnText,
                        step = state.currentStep,
                        modifier = Modifier.size(58.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            state.nextStepDistText,
                            color = Color(0xFFA7F3D0),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            state.turnText,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                }
                val activeSteps = activeRoute?.steps.orEmpty()
                val curIdx = if (state.currentStep != null) activeSteps.indexOf(state.currentStep) else -1
                val nextAfterStep = if (curIdx >= 0) activeSteps.getOrNull(curIdx + 1) else null
                if (nextAfterStep != null && nextAfterStep.distanceMeters in 15..600) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x88022C22), RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Sau đó (${nextAfterStep.distanceMeters}m):", color = Color(0xFF6EE7B7), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Text(
                            nextAfterStep.instruction,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (state.estimatedTollVnd > 0) {
                    Text(
                        "🚧 Phí BOT dự kiến: ~${formatTollVnd(state.estimatedTollVnd)} (${state.estimatedTollCount} trạm · Nhóm ${state.settings.vehicleTollGroup})",
                        color = Color(0xFFFDE68A),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

            }
        } else {
            val freeDriveAlert = state.upcomingSpeedSign ?: state.cameraAlerts.firstOrNull()
            if (freeDriveAlert != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xEE0F172A), RoundedCornerShape(14.dp))
                        .border(1.2.dp, Color(0xFFF59E0B), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (freeDriveAlert.point.category == SafetyCategory.BIEN_BAO) "🛑" else "📷",
                        fontSize = 18.sp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            freeDriveAlert.point.title,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Cảnh báo phía trước · Cách ${freeDriveAlert.distanceMeters} m",
                            color = Color(0xFFFDE68A),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (freeDriveAlert.point.speedLimitKmh in 20..120) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(Color.White, CircleShape)
                                .border(3.dp, Color(0xFFEF4444), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${freeDriveAlert.point.speedLimitKmh}",
                                color = Color.Black,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        val effectiveLanes = if (state.isNavigating && state.currentLanes.isNotEmpty()) {
            state.currentLanes
        } else emptyList()
        if (effectiveLanes.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .background(Color(0xEE0F172A), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFF10B981), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Làn hiện tại:", color = Color(0xFF6EE7B7), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                effectiveLanes.forEachIndexed { idx, lane ->
                    val ind = lane.indications.firstOrNull() ?: "straight"
                    val arrow = when {
                        ind.contains("uturn") -> "↺"
                        ind.contains("slight left") -> "↖"
                        ind.contains("left") -> "↰"
                        ind.contains("slight right") -> "↗"
                        ind.contains("right") -> "↱"
                        else -> "↑"
                    }
                    Column(
                        modifier = Modifier
                            .background(
                                if (lane.valid) Color(0xFF059669) else Color(0xFF1E293B),
                                RoundedCornerShape(8.dp)
                            )
                            .border(
                                width = if (lane.valid) 1.5.dp else 1.dp,
                                color = if (lane.valid) Color(0xFF6EE7B7) else Color(0xFF334155),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            arrow,
                            color = if (lane.valid) Color.White else Color(0xFF64748B),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            if (lane.valid) "L${idx + 1}" else "·",
                            color = if (lane.valid) Color(0xFFA7F3D0) else Color(0xFF475569),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val uniformSignSize = 62.dp
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = uniformSignSize)
                            .height(uniformSignSize)
                            .background(if (isOver) Color(0xF0B91C1C) else Color(0xF00F172A), RoundedCornerShape(16.dp))
                            .border(2.dp, if (isOver) Color(0xFFFCA5A5) else Color(0xFF334155), RoundedCornerShape(16.dp))
                            .padding(horizontal = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("${state.speedKmh}", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                        Text("KM/H", color = Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }

                    VietnamTrafficSignIcon(
                        kind = VietnamSignKind.SPEED_LIMIT_START,
                        valueText = "${state.speedLimitKmh}",
                        size = uniformSignSize
                    )
                }

                // Biển báo chuẩn đồng nhất kích thước luôn nằm phía dưới đồng hồ tốc độ
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    val camAlert = state.cameraAlerts.firstOrNull { it.point.category != SafetyCategory.BIEN_BAO }
                    val signAlert = state.upcomingSpeedSign ?: state.cameraAlerts.firstOrNull { it.point.category == SafetyCategory.BIEN_BAO }
                    val topAlerts = listOfNotNull(camAlert, signAlert).distinctBy { it.point.id }.take(2)
                    topAlerts.forEach { al ->
                        val (sKind, sVal) = resolveVietnamSignKind(al.point)
                        Column(
                            modifier = Modifier.clickable { cb.onFocusSafetyPoint(al.point) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            VietnamTrafficSignIcon(kind = sKind, valueText = sVal, size = uniformSignSize)
                            Text(
                                "${al.distanceMeters}m",
                                color = Color(0xFF0F172A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .background(Color(0xE6FFFFFF), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (topAlerts.size < 2 && signAlert == null) {
                        state.nextSpeedLimit?.let { (nextLim, nextDist) ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                VietnamTrafficSignIcon(
                                    kind = VietnamSignKind.SPEED_LIMIT_START,
                                    valueText = "$nextLim",
                                    size = uniformSignSize
                                )
                                Text(
                                    "${nextDist}m",
                                    color = Color(0xFF0F172A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .background(Color(0xE6FFFFFF), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Cụm nút nhanh đồng bộ 40.dp (Sóng GPS, Cập nhật & Âm thanh)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val gBars = if (state.isSimulating) 4 else state.gpsSignalBars.coerceIn(0, 4)
                val gColor = when {
                    gBars >= 3 -> Color(0xFF34D399)
                    gBars == 2 -> Color(0xFFFBBF24)
                    else -> Color(0xFFF87171)
                }
                val gpsPulseTransition = rememberInfiniteTransition(label = "gpsWave")
                val gpsWavePhase by gpsPulseTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = if (gBars > 0) 1400 else 900, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "gpsWavePhase"
                )
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .background(Color(0xF00F172A), RoundedCornerShape(20.dp))
                        .border(1.dp, gColor.copy(alpha = if (gBars > 0) 0.55f else 0.7f), RoundedCornerShape(20.dp))
                        .clickable { cb.onTapGpsRefreshAndLearn() }
                        .padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Canvas(modifier = Modifier.size(22.dp)) {
                        val w = size.width
                        val h = size.height
                        val origin = Offset(w * 0.24f, h * 0.76f)
                        // Vệ tinh nhỏ ở góc dưới-trái phát sóng hướng lên-phải
                        drawCircle(color = gColor, radius = w * 0.11f, center = origin)
                        drawLine(
                            color = gColor.copy(alpha = 0.85f),
                            start = Offset(origin.x - w * 0.14f, origin.y - h * 0.14f),
                            end = Offset(origin.x + w * 0.14f, origin.y + h * 0.14f),
                            strokeWidth = 2.2f,
                            cap = StrokeCap.Round
                        )
                        // 3 vòng sóng vệ tinh động lan tỏa
                        val activeArcs = if (gBars <= 0) 3 else gBars.coerceAtMost(3)
                        for (ring in 1..3) {
                            val rFrac = ((gpsWavePhase + (ring - 1) * 0.33f) % 1f)
                            val radius = w * (0.24f + rFrac * 0.62f)
                            val baseAlpha = (1f - rFrac).coerceIn(0.1f, 0.95f)
                            val ringAlpha = if (gBars == 0) baseAlpha * 0.85f else if (ring <= activeArcs) baseAlpha else 0.14f
                            drawArc(
                                color = gColor.copy(alpha = ringAlpha),
                                startAngle = -85f,
                                sweepAngle = 80f,
                                useCenter = false,
                                topLeft = Offset(origin.x - radius, origin.y - radius),
                                size = Size(radius * 2f, radius * 2f),
                                style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                            )
                        }
                    }

                    if (!state.isSimulating && state.gpsAccuracyMeters in 1..150) {
                        Text("${state.gpsAccuracyMeters}m", color = gColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    } else if (!state.isSimulating && gBars == 0) {
                        Text("GPS", color = gColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                val rel = state.latestRelease
                if ((rel != null && rel.hasUpdate) || state.isDownloadingUpdate) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color(0xFF0284C7), CircleShape)
                            .border(1.5.dp, Color(0xFF7DD3FC), CircleShape)
                            .clickable(enabled = !state.isDownloadingUpdate && rel != null) {
                                if (rel != null) cb.onDownloadAndInstallUpdate(rel.downloadUrl)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (state.isDownloadingUpdate) "${(state.downloadProgress * 100).toInt()}%" else "⬇️",
                            color = Color.White,
                            fontSize = if (state.isDownloadingUpdate) 10.sp else 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            if (state.settings.cameraAiEnabled) Color(0xFF0284C7) else Color(0xF00F172A),
                            CircleShape
                        )
                        .border(
                            1.5.dp,
                            if (state.settings.cameraAiEnabled) Color(0xFF7DD3FC) else Color(0xFF334155),
                            CircleShape
                        )
                        .clickable { cb.onToggleCameraAi() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("📷", fontSize = 16.sp)
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color(0xF00F172A), CircleShape)
                        .border(1.dp, Color(0xFF334155), CircleShape)
                        .clickable { cb.onCycleAudioMode() },
                    contentAlignment = Alignment.Center
                ) {
                    val audioIcon = when (state.audioMode) {
                        AudioMode.ALL -> "🔊"
                        AudioMode.ALERTS_ONLY -> "🔔"
                        AudioMode.MUTE -> "🔇"
                    }
                    Text(audioIcon, fontSize = 16.sp)
                }
            }
        }
        if (state.settings.cameraAiEnabled) {
            var showCamPreview by remember(state.settings.cameraAiEnabled) { mutableStateOf(true) }
            var expandCamPreview by remember { mutableStateOf(false) }
            val pillBorder = when (state.aiCameraStatus.phase) {
                AiLearningPhase.LEARNED -> Color(0xFF10B981)
                AiLearningPhase.LEARNING -> Color(0xFFFBBF24)
                else -> Color(0xFF38BDF8)
            }
            val dotChar = when (state.aiCameraStatus.phase) {
                AiLearningPhase.LEARNED -> "✓"
                AiLearningPhase.LEARNING -> "◉"
                else -> "●"
            }
            Row(
                modifier = Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(Color(0xE60F172A), RoundedCornerShape(14.dp))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
                        .clickable { showCamPreview = !showCamPreview }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (showCamPreview) "👁️ Ẩn cam" else "📷 Xem cam",
                        color = Color(0xFFBAE6FD),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (state.aiCameraStatus.statusLabel.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .background(Color(0xE60F172A), RoundedCornerShape(14.dp))
                            .border(1.dp, pillBorder, RoundedCornerShape(14.dp))
                            .clickable { cb.onToggleCameraAi() }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(dotChar, color = pillBorder, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Text(
                            state.aiCameraStatus.statusLabel,
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (showCamPreview) {
                val previewW = if (expandCamPreview) 240.dp else 164.dp
                val previewH = if (expandCamPreview) 168.dp else 112.dp
                DisposableEffect(Unit) {
                    onDispose { cb.onBindCameraPreview(null) }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.End)
                        .size(previewW, previewH)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF020617))
                        .border(1.5.dp, pillBorder, RoundedCornerShape(14.dp))
                        .clickable { expandCamPreview = !expandCamPreview }
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                            }.also { pv ->
                                cb.onBindCameraPreview(pv.surfaceProvider)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Đường căn góc camera sau
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawLine(
                            color = Color(0x8838BDF8),
                            start = Offset(cx - 18f, cy),
                            end = Offset(cx + 18f, cy),
                            strokeWidth = 2f
                        )
                        drawLine(
                            color = Color(0x8838BDF8),
                            start = Offset(cx, cy - 18f),
                            end = Offset(cx, cy + 18f),
                            strokeWidth = 2f
                        )
                    }
                    Text(
                        if (expandCamPreview) "🎯 Chạm để thu nhỏ" else "🎯 Căn góc · Chạm phóng to",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color(0x99000000))
                            .padding(vertical = 3.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun CockpitLeftSimControls(
    isSimulating: Boolean,
    simSpeedKmh: Int,
    simAutoSpeed: Boolean,
    showSimSlider: Boolean,
    onToggleSimSlider: () -> Unit,
    cb: CockpitCallbacks,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .background(Color(0xCC0F172A), RoundedCornerShape(20.dp))
                .border(1.dp, if (isSimulating) Color(0xFF38BDF8) else Color(0xFF334155), RoundedCornerShape(20.dp))
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(if (isSimulating) Color(0xFFDC2626) else Color(0xFF0284C7), CircleShape)
                    .border(1.5.dp, if (isSimulating) Color(0xFFFCA5A5) else Color(0xFF7DD3FC), CircleShape)
                    .clickable { cb.onToggleSimulating() },
                contentAlignment = Alignment.Center
            ) {
                Text(if (isSimulating) "⏹" else "▶", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            if (isSimulating) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color(0xFF0369A1), CircleShape)
                        .border(1.5.dp, Color(0xFF7DD3FC), CircleShape)
                        .clickable { onToggleSimSlider() },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$simSpeedKmh", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Text("km/h", color = Color(0xFFE0F2FE), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (isSimulating && showSimSlider) {
            Column(
                modifier = Modifier
                    .width(205.dp)
                    .background(Color(0xF50F172A), RoundedCornerShape(16.dp))
                    .border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (simAutoSpeed) "Theo biển báo" else "Tốc độ tự chọn", color = Color(0xFFBAE6FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .background(Color(0xFF1E293B), RoundedCornerShape(6.dp))
                                .border(1.dp, Color(0xFF475569), RoundedCornerShape(6.dp))
                                .clickable { cb.onChangeSimSpeed((simSpeedKmh - 10).coerceAtLeast(20)) }
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) { Text("−10", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        Text("$simSpeedKmh km/h", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                        Box(
                            modifier = Modifier
                                .background(Color(0xFF1E293B), RoundedCornerShape(6.dp))
                                .border(1.dp, Color(0xFF475569), RoundedCornerShape(6.dp))
                                .clickable { cb.onChangeSimSpeed((simSpeedKmh + 10).coerceAtMost(140)) }
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) { Text("+10", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (simAutoSpeed) Color(0xFF059669) else Color(0xFF1E293B), RoundedCornerShape(8.dp))
                        .border(1.dp, if (simAutoSpeed) Color(0xFF34D399) else Color(0xFF475569), RoundedCornerShape(8.dp))
                        .clickable {
                            if (simAutoSpeed) cb.onChangeSimSpeed(simSpeedKmh) else cb.onEnableSimAutoSpeed()
                        }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (simAutoSpeed) "✓ Theo biển báo (chạm để tự chỉnh)" else "🔄 Bật tự động theo biển báo",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = simSpeedKmh.toFloat().coerceIn(20f, 140f),
                    onValueChange = { cb.onChangeSimSpeed(it.roundToInt()) },
                    valueRange = 20f..140f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF38BDF8),
                        activeTrackColor = Color(0xFF0284C7),
                        inactiveTrackColor = Color(0xFF334155)
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(40, 60, 80, 100, 120).forEach { preset ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (simSpeedKmh == preset) Color(0xFF0284C7) else Color(0xFF1E293B),
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { cb.onChangeSimSpeed(preset) }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$preset", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}



@Composable
private fun CockpitBottomArea(
    state: CockpitUiState,
    cb: CockpitCallbacks,
    activeRoute: NavRoute?,
    onOpenSettingsSheet: () -> Unit,
    onOpenSearchSheet: () -> Unit,
    onOpenRouteDetails: () -> Unit,
    onOpenReportSheet: () -> Unit,
    onClearModalsForPinRoute: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        // Vị trí điểm đến / ghim đặt phía trên thanh lộ trình
        state.pinnedLocation?.let { pin ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xF21E293B), RoundedCornerShape(14.dp))
                    .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("📌 Điểm đã ghim", color = Color(0xFFFBBF24), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(String.format("%.4f, %.4f", pin.first, pin.second), color = Color.White, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = cb.onClearPin,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) { Text("Xóa", color = Color.White, fontSize = 11.sp) }
                    Button(
                        onClick = {
                            onClearModalsForPinRoute()
                            cb.onRouteToPin()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) { Text("Dẫn đường", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }

        if (activeRoute != null && !state.isNavigating && state.routes.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val routeChipColors = listOf(Color(0xFF2563EB), Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFA855F7))
                state.routes.forEachIndexed { idx, r ->
                    val isSel = idx == state.selectedRouteIndex
                    val rColor = routeChipColors[idx % routeChipColors.size]
                    val rKm = r.totalDistanceMeters / 1000.0
                    val rMins = (r.totalDurationSec / 60).coerceAtLeast(1)
                    Row(
                        modifier = Modifier
                            .background(if (isSel) Color(0xF50F172A) else Color(0xE60F172A), RoundedCornerShape(10.dp))
                            .border(if (isSel) 2.dp else 1.dp, if (isSel) rColor else Color(0xFF334155), RoundedCornerShape(10.dp))
                            .clickable { cb.onSelectRouteIndex(idx) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .background(rColor, CircleShape)
                        )
                        Text(
                            String.format("%sTuyến %d · %.1f km (%d phút)", if (isSel) "✓ " else "", idx + 1, rKm, rMins),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Bố cục ngang hàng: [Tìm kiếm / Cài đặt] | [Xe + Thanh lộ trình] | [Cảnh báo / Định vị]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Cột trái: Tìm kiếm (trên) + Cài đặt (dưới)
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xF5FFFFFF), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                        .clickable { onOpenSearchSheet() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("🔍", fontSize = 18.sp)
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xF5FFFFFF), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                        .clickable { onOpenSettingsSheet() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("☰", color = Color(0xFF0F172A), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Cột giữa: Xe 3D đuôi sát thanh lộ trình + Thanh lộ trình
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (state.isFollowGps && !state.isNorthUp && !state.isRouteOverview && state.vehicleBitmap != null) {
                    val vScale = state.settings.vehicleFollowScale.coerceIn(0.5f, 2.2f)
                    val vHeightDp = (58f * vScale).dp
                    Box(
                        modifier = Modifier.fillMaxWidth().height(vHeightDp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Image(
                            bitmap = state.vehicleBitmap.asImageBitmap(),
                            contentDescription = "Phương tiện",
                            contentScale = androidx.compose.ui.layout.ContentScale.FillHeight,
                            modifier = Modifier.height(vHeightDp)
                        )
                    }
                }
                if (activeRoute != null) {
                val km = activeRoute.totalDistanceMeters / 1000.0
                val mins = (activeRoute.totalDurationSec / 60).coerceAtLeast(1)
                val durStr = formatDurationVi(mins)
                val etaStr = formatEtaTime(activeRoute.totalDurationSec)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            cb.onBottomBarHeightPx(coords.size.height)
                            val y = coords.positionInRoot().y
                            if (y > 0f) cb.onBottomBarTopY(y)
                        }
                        .heightIn(min = 84.dp)
                        .background(Color(0xF5FFFFFF), RoundedCornerShape(16.dp))
                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
                        .clickable { onOpenRouteDetails() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            activeRoute.destinationName,
                            color = Color(0xFF0284C7),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            String.format("%s · %.1f km · Đến %s", durStr, km, etaStr),
                            color = Color(0xFF0F172A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val curLocationText = if (state.currentRoadName.isNotBlank()) {
                            "📍 ${state.currentRoadName}"
                        } else {
                            "📍 Giới hạn ${state.speedLimitKmh} km/h"
                        }
                        Text(
                            curLocationText,
                            color = Color(0xFF334155),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .background(
                                    when {
                                        state.isPaused -> Color(0xFF059669)
                                        !state.isNavigating -> Color(0xFF2563EB)
                                        else -> Color(0xFFD97706)
                                    },
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    when {
                                        state.isPaused -> cb.onResumeNavigationMode()
                                        !state.isNavigating -> cb.onStartNavigationMode()
                                        else -> cb.onPauseNavigationMode()
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                when {
                                    state.isPaused -> "▶"
                                    !state.isNavigating -> "▶ Đi"
                                    else -> "⏸"
                                },
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(Color(0xFFDC2626), RoundedCornerShape(8.dp))
                                .clickable { cb.onEndNavigationMode() }
                                .padding(horizontal = 7.dp, vertical = 6.dp)
                        ) { Text("✕", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            cb.onBottomBarHeightPx(coords.size.height)
                            val y = coords.positionInRoot().y
                            if (y > 0f) cb.onBottomBarTopY(y)
                        }
                        .heightIn(min = 84.dp)
                        .background(Color(0xF5FFFFFF), RoundedCornerShape(16.dp))
                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        state.currentRoadName,
                        color = Color(0xFF0EA5E9),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Giới hạn ${state.speedLimitKmh} km/h · An toàn ${state.safeDistanceMeters}m",
                        color = Color(0xFF334155),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${if (state.isFollowGps) "📍 Đang bám GPS" else "🗺️ Xem bản đồ tự do"} · Giữ để ghim",
                        color = Color(0xFF64748B),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            }

            // Cột phải: Cảnh báo (trên) + Định vị sát góc dưới phải (dưới)
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xF5FFFFFF), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                        .clickable { onOpenReportSheet() },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .background(Color(0xFFF59E0B), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("!", color = Color(0xFF0F172A), fontSize = 14.sp, fontWeight = FontWeight.Black)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xF5FFFFFF), RoundedCornerShape(12.dp))
                        .border(1.dp, if (state.isFollowGps) Color(0xFF0EA5E9) else Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                        .clickable { cb.onToggleFollowGps() },
                    contentAlignment = Alignment.Center
                ) {
                    val tgtColor = if (state.isFollowGps) Color(0xFF0EA5E9) else Color(0xFF475569)
                    Canvas(modifier = Modifier.size(20.dp)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension * 0.32f
                        val stroke = Stroke(width = 2.dp.toPx())
                        drawCircle(color = tgtColor, radius = r, center = c, style = stroke)
                        drawCircle(color = tgtColor, radius = 2.5.dp.toPx(), center = c)
                        val len = size.minDimension * 0.16f
                        drawLine(tgtColor, Offset(c.x, c.y - r - len), Offset(c.x, c.y - r + 1f), strokeWidth = 2.dp.toPx())
                        drawLine(tgtColor, Offset(c.x, c.y + r - 1f), Offset(c.x, c.y + r + len), strokeWidth = 2.dp.toPx())
                        drawLine(tgtColor, Offset(c.x - r - len, c.y), Offset(c.x - r + 1f, c.y), strokeWidth = 2.dp.toPx())
                        drawLine(tgtColor, Offset(c.x + r - 1f, c.y), Offset(c.x + r + len, c.y), strokeWidth = 2.dp.toPx())
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveTrafficCameraSheet(
    onSelectCameraDestination: (LiveTrafficCamera) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClose() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .align(Alignment.Center)
                .background(Color(0xFA0F172A), RoundedCornerShape(20.dp))
                .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("📹 Camera giao thông trực tiếp", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Đóng", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onClose() }.padding(4.dp))
            }
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(curatedLiveCameras) { cam ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cam.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("${cam.city} · ${cam.status}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cam.streamUrl)))
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("📺 Xem trực tiếp", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            Button(
                                onClick = { onSelectCameraDestination(cam) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("🧭 Dẫn đường", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapStylePickerSheet(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClose() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
                .background(Color(0xFA0F172A), RoundedCornerShape(20.dp))
                .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🗺️ Chế độ hiển thị bản đồ", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Đóng", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onClose() }.padding(4.dp))
            }

            OptionChipRow(
                title = "Góc nhìn:",
                options = listOf(false to "2D (Phẳng)", true to "3D (Nghiêng)"),
                selected = settings.is3dPerspective
            ) { onUpdateSettings(settings.copy(is3dPerspective = it)) }

            OptionChipRow(
                title = "Nền bản đồ:",
                options = listOf(
                    MapStyleMode.LIGHT_3D to "Giao thông",
                    MapStyleMode.DARK_NIGHT to "Ban đêm",
                    MapStyleMode.SATELLITE to "Vệ tinh"
                ),
                selected = settings.mapStyleMode
            ) { onUpdateSettings(settings.copy(mapStyleMode = it)) }

            SettingsSwitchRow("🚦 Hiển thị lớp giao thông 3 màu", settings.showTrafficLayer) {
                onUpdateSettings(settings.copy(showTrafficLayer = !settings.showTrafficLayer))
            }
        }
    }
}

@Composable
private fun AiVoiceBarOverlay(
    aiReplyBanner: String?,
    isListening: Boolean,
    partialText: String,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onStartVoice: () -> Unit,
    onClose: () -> Unit
) {
    var showGuide by remember { mutableStateOf(false) }
    var showAiSettings by remember { mutableStateOf(false) }
    var apiKeyText by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }

    if (showAiSettings) {
        // Giao diện Cài đặt AI giống hình 3 (kiểu Mimi)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF1F5F9))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "<",
                        color = Color(0xFF0F172A),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { showAiSettings = false }
                            .padding(end = 16.dp, top = 4.dp, bottom = 4.dp)
                    )
                    Text(
                        "Cài đặt Trợ lý AI",
                        color = Color(0xFF0F172A),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Nhóm 1: Kết nối & Vô lăng
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(Color(0xFF4F46E5), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) { Text("🤖", fontSize = 15.sp) }
                        Text("Trợ lý Giọng nói AI", color = Color(0xFF0F172A), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF8FAFC), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("🎙️", fontSize = 18.sp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Nhấn nút trên vô lăng hoặc chạm mic để ra lệnh giọng nói trực tiếp",
                                color = Color(0xFF334155),
                                fontSize = 13.sp
                            )
                            Text(
                                "Hỗ trợ dẫn đường, tìm cây xăng, hỏi tốc độ, camera",
                                color = Color(0xFF0284C7),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    OutlinedTextField(
                        value = apiKeyText,
                        onValueChange = {
                            apiKeyText = it
                            onUpdateSettings(settings.copy(geminiApiKey = it.trim()))
                        },
                        label = { Text("Gemini API Key (tùy chọn để hiểu ngữ cảnh sâu hơn)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedBorderColor = Color(0xFF0284C7),
                            unfocusedBorderColor = Color(0xFFCBD5E1)
                        )
                    )
                }

                // Nhóm 2: Bong bóng AI
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(Color(0xFFE0F2FE), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) { Text("⊞", color = Color(0xFF0284C7), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                        Text("Bong bóng AI", color = Color(0xFF0F172A), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Hiển thị bong bóng AI", color = Color(0xFF1E293B), fontSize = 14.sp)
                        Switch(
                            checked = settings.showFloatingAiBubble,
                            onCheckedChange = { onUpdateSettings(settings.copy(showFloatingAiBubble = it)) }
                        )
                    }
                    // Đã tắt tính năng luôn lắng nghe bằng giọng nói
                }

                // Nhóm 3: Giải trí & Điều hướng mặc định
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(Color(0xFFE0E7FF), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) { Text("🎵", fontSize = 15.sp) }
                        Text("Giải trí & Điều hướng", color = Color(0xFF0F172A), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    listOf(
                        "Ứng dụng bản đồ mặc định" to "Lái Xe Việt (Tự động)",
                        "Ứng dụng điều khiển nhạc mặc định" to "Tự động",
                        "Ứng dụng video mặc định" to "Tự động"
                    ).forEach { (title, sub) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, color = Color(0xFF0F172A), fontSize = 14.sp)
                                Text(sub, color = Color(0xFF64748B), fontSize = 12.sp)
                            }
                            Text(">", color = Color(0xFF94A3B8), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClose() }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showGuide) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xF50F172A), RoundedCornerShape(16.dp))
                        .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("🎙️ Hướng dẫn ra lệnh giọng nói thông minh", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    listOf(
                        "• \"Dẫn đường đến Bitexco\" / \"Đi Nha Trang\"",
                        "• \"Tìm cây xăng gần nhất\" / \"Tìm trạm sạc EV\"",
                        "• \"Phía trước có camera phạt nguội không?\"",
                        "• \"Tốc độ tối đa đường này bao nhiêu?\"",
                        "• \"Tránh trạm thu phí\" / \"Tạm dừng dẫn đường\""
                    ).forEach { tip ->
                        Text(tip, color = Color.White, fontSize = 12.sp)
                    }
                }
            }

            if (!aiReplyBanner.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xE60F172A), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(aiReplyBanner, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Khung AI nền trắng bo tròn 4 góc, nút mic thu nhỏ + dòng chữ nghe lệnh ngay dưới mic
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .background(Color.White, RoundedCornerShape(24.dp))
                    .border(1.5.dp, Color(0xFFE2E8F0), RoundedCornerShape(24.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable { showGuide = !showGuide }
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(Color(0xFF0F172A), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("?", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    }
                    Text("HƯỚNG DẪN", color = Color(0xFF0F172A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(if (isListening) Color(0xFF0284C7) else Color(0xFF0369A1), CircleShape)
                            .border(if (isListening) 2.5.dp else 1.5.dp, if (isListening) Color(0xFF38BDF8) else Color(0xFF7DD3FC), CircleShape)
                            .clickable { onStartVoice() },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(20.dp)) {
                            val w = size.width
                            val h = size.height
                            val cx = w / 2f
                            val micColor = Color.White
                            drawRoundRect(
                                color = micColor,
                                topLeft = Offset(cx - w * 0.16f, h * 0.12f),
                                size = Size(w * 0.32f, h * 0.44f),
                                cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
                            )
                            val arcStroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
                            drawArc(
                                color = micColor,
                                startAngle = 0f,
                                sweepAngle = 180f,
                                useCenter = false,
                                topLeft = Offset(cx - w * 0.28f, h * 0.26f),
                                size = Size(w * 0.56f, h * 0.44f),
                                style = arcStroke
                            )
                            drawLine(
                                color = micColor,
                                start = Offset(cx, h * 0.70f),
                                end = Offset(cx, h * 0.86f),
                                strokeWidth = w * 0.09f,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = micColor,
                                start = Offset(cx - w * 0.18f, h * 0.86f),
                                end = Offset(cx + w * 0.18f, h * 0.86f),
                                strokeWidth = w * 0.09f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    val micSubText = when {
                        isListening && partialText.isNotBlank() -> partialText
                        isListening -> "Đang nghe lệnh..."
                        else -> "Nhấn mic để nói"
                    }
                    Text(
                        text = micSubText,
                        color = if (isListening) Color(0xFF0284C7) else Color(0xFF334155),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable { showAiSettings = true }
                ) {
                    Text("⚙️", fontSize = 24.sp)
                    Text("CÀI ĐẶT", color = Color(0xFF0F172A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun RouteSearchSheet(
    searchInputText: String,
    onSearchInputChange: (String) -> Unit,
    isSearching: Boolean,
    searchResults: List<SearchPlace>,
    recentSearches: List<SearchPlace>,
    cb: CockpitCallbacks,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClose() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .align(Alignment.TopCenter)
                .background(Color(0xFA0F172A), RoundedCornerShape(20.dp))
                .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🔍 Tìm đường toàn quốc", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Đóng", color = Color(0xFF94A3B8), fontSize = 12.sp,
                    modifier = Modifier.clickable { onClose() }.padding(4.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchInputText,
                    onValueChange = onSearchInputChange,
                    placeholder = { Text("Nhập địa điểm, tên đường, tọa độ...", fontSize = 12.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (searchInputText.isNotBlank()) {
                            cb.onSearchQuery(searchInputText)
                        }
                    }),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color(0xFF475569)
                    )
                )
                Button(
                    onClick = {
                        if (searchInputText.isNotBlank()) {
                            cb.onSearchQuery(searchInputText)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) { Text(if (isSearching) "..." else "Tìm", color = Color.White, fontSize = 12.sp) }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple("fuel", "Trạm xăng", "⛽ Trạm xăng"),
                    Triple("charging_station", "Trạm sạc EV", "⚡ Sạc EV"),
                    Triple("parking", "Bãi đỗ xe", "🅿️ Bãi đỗ"),
                    Triple("restaurant", "Quán ăn", "🍜 Quán ăn"),
                    Triple("hospital", "Bệnh viện", "🏥 Bệnh viện")
                ).forEach { (tag, lbl, chipText) ->
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF064E3B), RoundedCornerShape(8.dp))
                            .border(1.dp, Color(0xFF10B981), RoundedCornerShape(8.dp))
                            .clickable { cb.onSearchCategory(tag, lbl) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) { Text(chipText, color = Color(0xFFA7F3D0), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    SearchPlace("TP. Hồ Chí Minh", 10.7756, 106.7019, "Miền Nam"),
                    SearchPlace("Hà Nội", 21.0245, 105.8412, "Miền Bắc"),
                    SearchPlace("Đà Nẵng", 16.0680, 108.2210, "Miền Trung"),
                    SearchPlace("Nha Trang", 12.2450, 109.1917, "Khánh Hòa"),
                    SearchPlace("Cam Ranh", 11.9980, 109.2150, "Khánh Hòa"),
                    SearchPlace("Đà Lạt", 11.9400, 108.4375, "Lâm Đồng"),
                    SearchPlace("Cần Thơ", 10.0370, 105.7880, "Miền Tây")
                ).forEach { preset ->
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF1E293B), RoundedCornerShape(8.dp))
                            .clickable {
                                cb.onSelectDestination(preset)
                                onClose()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) { Text(preset.name, color = Color(0xFF93C5FD), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                }
            }

            if (searchInputText.isBlank() && searchResults.isEmpty() && recentSearches.isNotEmpty()) {
                Text("Tìm gần đây:", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                LazyColumn(modifier = Modifier.heightIn(max = 150.dp)) {
                    items(recentSearches) { place ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    cb.onSelectDestination(place)
                                    onClose()
                                }
                                .padding(vertical = 6.dp, horizontal = 6.dp)
                        ) {
                            Text("🕒 ${place.name}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            if (place.subtitle.isNotBlank()) Text(place.subtitle, color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                        HorizontalDivider(color = Color(0xFF1E293B))
                    }
                }
            }

            if (isSearching && searchResults.isEmpty()) {
                Text("⏳ Đang tìm kiếm toàn quốc...", color = Color(0xFF93C5FD), fontSize = 12.sp)
            } else if (searchResults.isNotEmpty()) {
                LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                    items(searchResults) { place ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    cb.onSelectDestination(place)
                                    onClose()
                                }
                                .padding(vertical = 7.dp, horizontal = 6.dp)
                        ) {
                            Text("📍 ${place.name}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            if (place.subtitle.isNotBlank()) Text(place.subtitle, color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                        HorizontalDivider(color = Color(0xFF1E293B))
                    }
                }
            }
        }
    }
}

@Composable
private fun IncidentReportSheet(
    learnedCount: Int,
    currentAddress: String,
    gpsAccuracyMeters: Int,
    gpsSourceLabel: String,
    isFollowGps: Boolean,
    onRefreshGps: () -> Unit,
    onReportIncident: (String, String, Boolean) -> Unit,
    onLearnSafetyPoint: (String, SafetyCategory, Int, Boolean) -> Unit,
    onClearLearnedPoints: () -> Unit,
    onOpenLearnHistory: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFA0F172A), RoundedCornerShape(20.dp))
            .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("⚠️ Báo cáo & Học Thủ Công", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Đóng", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onClose() }.padding(4.dp))
        }

        var useMapCenter by remember { mutableStateOf(!isFollowGps) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                .border(1.dp, if (gpsAccuracyMeters in 1..25) Color(0xFF334155) else Color(0xFFF59E0B), RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val accText = if (gpsAccuracyMeters > 0) "±${gpsAccuracyMeters}m" else "Chưa rõ sai số"
            val srcText = gpsSourceLabel.ifBlank { "GPS" }
            Text(
                "📍 $currentAddress ($srcText · $accText)",
                color = if (gpsAccuracyMeters in 1..30) Color(0xFF34D399) else Color(0xFFFBBF24),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (!useMapCenter) Color(0xFF059669) else Color(0xFF0F172A), RoundedCornerShape(8.dp))
                        .border(1.dp, if (!useMapCenter) Color(0xFF34D399) else Color(0xFF334155), RoundedCornerShape(8.dp))
                        .clickable { useMapCenter = false }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🚗 Vị trí xe hiện tại", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (useMapCenter) Color(0xFF2563EB) else Color(0xFF0F172A), RoundedCornerShape(8.dp))
                        .border(1.dp, if (useMapCenter) Color(0xFF60A5FA) else Color(0xFF334155), RoundedCornerShape(8.dp))
                        .clickable { useMapCenter = true }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎯 Tâm bản đồ đang xem", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        var isStartSign by remember { mutableStateOf(true) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "✋ Học thủ công (biển chuẩn · $learnedCount):",
                color = Color(0xFFFBBF24),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 6.dp)
            )
            Row(
                modifier = Modifier
                    .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(if (isStartSign) Color(0xFF059669) else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { isStartSign = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) { Text("▶ Bắt đầu", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                Box(
                    modifier = Modifier
                        .background(if (!isStartSign) Color(0xFFDC2626) else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { isStartSign = false }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) { Text("⏹ Kết thúc", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            }
        }

        // Biển báo chuẩn QCVN (Khu dân cư, Cấm vượt, Khoảng cách, Camera)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val options = listOf(
                if (isStartSign) SignOption(VietnamSignKind.RESIDENTIAL_START, "Vào KDC", "🏘️ Bắt đầu khu dân cư (AI học)", SafetyCategory.BIEN_BAO, 50)
                else SignOption(VietnamSignKind.RESIDENTIAL_END, "Hết KDC", "🛣️ Hết khu dân cư (AI học)", SafetyCategory.BIEN_BAO, 80),
                if (isStartSign) SignOption(VietnamSignKind.NO_OVERTAKING_START, "Cấm vượt", "⚠️ Bắt đầu cấm vượt (AI học)", SafetyCategory.BIEN_BAO, 0)
                else SignOption(VietnamSignKind.NO_OVERTAKING_END, "Hết cấm vượt", "✅ Hết cấm vượt (AI học)", SafetyCategory.BIEN_BAO, 0),
                SignOption(VietnamSignKind.CAMERA_PHAT_NGUOI, "Cam nguội", "📷 Camera phạt nguội (AI học)", SafetyCategory.CAMERA_PHAT_NGUOI, 50),
                SignOption(VietnamSignKind.CAMERA_DEN_DO, "Cam đèn đỏ", "🚦 Camera đèn đỏ (AI học)", SafetyCategory.CAMERA_DEN_DO, 50)
            )
            options.forEach { opt ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(Color(0xFF1E1B4B), RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFF6366F1), RoundedCornerShape(10.dp))
                        .clickable {
                            onLearnSafetyPoint(opt.learnTitle, opt.cat, opt.spd, useMapCenter)
                            onClose()
                        }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    VietnamTrafficSignIcon(kind = opt.kind, size = 34.dp)
                    Text(opt.label, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        // Biển giới hạn tốc độ chuẩn QCVN (Bắt đầu P.127 / Kết thúc DP.134)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(40, 50, 60, 80, 100, 120).forEach { spd ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                        .border(1.dp, if (isStartSign) Color(0xFFEF4444) else Color(0xFF64748B), RoundedCornerShape(10.dp))
                        .clickable {
                            val title = if (isStartSign) "🛑 Biển tốc độ $spd km/h (AI học)" else "✅ Hết giới hạn tốc độ $spd km/h (AI học)"
                            val cat = if (isStartSign) SafetyCategory.BIEN_BAO else SafetyCategory.BIEN_BAO
                            val targetSpd = if (isStartSign) spd else 80
                            onLearnSafetyPoint(title, cat, targetSpd, useMapCenter)
                            onClose()
                        }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    VietnamTrafficSignIcon(
                        kind = if (isStartSign) VietnamSignKind.SPEED_LIMIT_START else VietnamSignKind.SPEED_LIMIT_END,
                        valueText = "$spd",
                        size = 34.dp
                    )
                }
            }
        }

        Text("🚨 Báo cáo sự cố tức thời:", color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("🚗" to "Kẹt xe", "💥" to "Tai nạn", "🚧" to "Thi công", "🌊" to "Đường ngập").forEach { (emoji, label) ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                        .clickable {
                            onReportIncident(label, emoji, useMapCenter)
                            onClose()
                        }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(emoji, fontSize = 18.sp)
                    Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .background(Color(0xFF1E1B4B), RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0xFF6366F1), RoundedCornerShape(8.dp))
                    .clickable { onOpenLearnHistory() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    "🧠 Xem lịch sử AI học ($learnedCount)",
                    color = Color(0xFFA5B4FC),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (learnedCount > 0) {
                Text(
                    "🗑️ Xóa ($learnedCount)",
                    color = Color(0xFFF87171),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        onClearLearnedPoints()
                        onClose()
                    }.padding(4.dp)
                )
            }
        }
    }
}

@Composable
private fun LearnHistorySheet(
    learnedPoints: List<SafetyPoint>,
    onUpdateLearnedPoint: (String, String, SafetyCategory, Int) -> Unit,
    onDeleteLearnedPoint: (String) -> Unit,
    onClearLearnedPoints: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var learnFilter by remember { mutableStateOf("ALL") }
    var editingPointId by remember { mutableStateOf<String?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editSpeed by remember { mutableStateOf(50) }
    var editCategory by remember { mutableStateOf(SafetyCategory.BIEN_BAO) }

    val autoCount = remember(learnedPoints) { learnedPoints.count { it.learnSource == "AI_AUTO" } }
    val manualCount = learnedPoints.size - autoCount
    val filteredLearned = remember(learnedPoints, learnFilter) {
        when (learnFilter) {
            "AI_AUTO" -> learnedPoints.filter { it.learnSource == "AI_AUTO" }
            "MANUAL" -> learnedPoints.filter { it.learnSource != "AI_AUTO" }
            else -> learnedPoints
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .background(Color(0xFA0F172A), RoundedCornerShape(20.dp))
            .border(1.dp, Color(0xFF6366F1), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("🧠 Lịch sử AI đã học (${learnedPoints.size})", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("🤖 Tự học: $autoCount · ✋ Thủ công: $manualCount", color = Color(0xFF94A3B8), fontSize = 10.5.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (learnedPoints.isNotEmpty()) {
                    Text(
                        "Xóa hết",
                        color = Color(0xFFFCA5A5),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onClearLearnedPoints() }.padding(4.dp)
                    )
                }
                Text(
                    "Đóng",
                    color = Color(0xFF38BDF8),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onClose() }.padding(4.dp)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL" to "Tất cả (${learnedPoints.size})", "AI_AUTO" to "🤖 Tự học ($autoCount)", "MANUAL" to "✋ Thủ công ($manualCount)").forEach { (k, lbl) ->
                val active = learnFilter == k
                Box(
                    modifier = Modifier
                        .background(if (active) Color(0xFF0284C7) else Color(0xFF1E293B), RoundedCornerShape(8.dp))
                        .border(1.dp, if (active) Color(0xFF7DD3FC) else Color(0xFF334155), RoundedCornerShape(8.dp))
                        .clickable { learnFilter = k }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(lbl, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (filteredLearned.isEmpty()) {
            Text(
                "Chưa có dữ liệu học ở mục này. Chạm biểu tượng GPS, bật Camera AI (📷) hoặc báo cáo thủ công (!) để AI ghi nhớ.",
                color = Color(0xFF94A3B8),
                fontSize = 11.5.sp,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredLearned, key = { it.id }) { pt ->
                    if (editingPointId == pt.id) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(10.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it },
                                label = { Text("Tên điểm / biển báo", fontSize = 11.sp) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFF38BDF8),
                                    unfocusedBorderColor = Color(0xFF475569)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(30, 40, 50, 60, 70, 80, 90, 100, 120).forEach { spd ->
                                    Box(
                                        modifier = Modifier
                                            .background(if (editSpeed == spd) Color(0xFF0284C7) else Color(0xFF0F172A), RoundedCornerShape(6.dp))
                                            .clickable { editSpeed = spd }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) { Text("$spd", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFF059669), RoundedCornerShape(8.dp))
                                        .clickable {
                                            onUpdateLearnedPoint(pt.id, editTitle, editCategory, editSpeed)
                                            editingPointId = null
                                        }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text("✓ Lưu", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFF334155), RoundedCornerShape(8.dp))
                                        .clickable { editingPointId = null }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text("Hủy", color = Color.White, fontSize = 11.sp) }
                            }
                        }
                    } else {
                        val isAutoAi = pt.learnSource == "AI_AUTO"
                        val srcBadge = if (isAutoAi) "🤖 AI tự học" else "✋ Thủ công"
                        val srcColor = if (isAutoAi) Color(0xFF38BDF8) else Color(0xFFFBBF24)
                        val catLabel = ForwardConeEngine.speedCategoryLabel(pt.category)
                        val timeStr = if (pt.learnedAtMs > 0L) {
                            SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(pt.learnedAtMs))
                        } else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(pt.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "$srcBadge · $catLabel" + (if (pt.speedLimitKmh > 0) " · ${pt.speedLimitKmh} km/h" else ""),
                                    color = srcColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "📍 ${pt.address.ifBlank { "Đang cập nhật địa chỉ" }}",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "🌐 ${String.format(Locale.US, "%.5f, %.5f", pt.lat, pt.lon)}${if (timeStr.isNotEmpty()) " · $timeStr" else ""}",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 9.5.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "Sửa",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(Color(0xFF0F172A), RoundedCornerShape(6.dp))
                                        .clickable {
                                            editingPointId = pt.id
                                            editTitle = pt.title
                                            editSpeed = if (pt.speedLimitKmh in 20..120) pt.speedLimitKmh else 50
                                            editCategory = pt.category
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                                Text(
                                    "Xóa",
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(Color(0xFF0F172A), RoundedCornerShape(6.dp))
                                        .clickable { onDeleteLearnedPoint(pt.id) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteDetailsSheet(
    routes: List<NavRoute>,
    selectedRouteIndex: Int,
    activeRoute: NavRoute,
    isNavigating: Boolean,
    isPaused: Boolean,
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onSelectRouteIndex: (Int) -> Unit,
    onStartNavigationMode: () -> Unit,
    onPauseNavigationMode: () -> Unit,
    onResumeNavigationMode: () -> Unit,
    onEndNavigationMode: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp, max = 420.dp)
            .background(Color(0xFA0F172A), RoundedCornerShape(20.dp))
            .border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .width(42.dp)
                .height(4.dp)
                .background(Color(0xFF475569), RoundedCornerShape(2.dp))
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🗺️ Chọn tuyến & Chi tiết lộ trình", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Thu nhỏ", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onClose() }.padding(4.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f, fill = true),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (settings.avoidTolls) Color(0xFF1E3A8A) else Color(0xFF1E293B), RoundedCornerShape(10.dp))
                            .border(1.dp, if (settings.avoidTolls) Color(0xFF60A5FA) else Color(0xFF334155), RoundedCornerShape(10.dp))
                            .clickable { onUpdateSettings(settings.copy(avoidTolls = !settings.avoidTolls)) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (settings.avoidTolls) "✓ Tránh trạm BOT" else "Tránh trạm BOT", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (settings.avoidMotorways) Color(0xFF1E3A8A) else Color(0xFF1E293B), RoundedCornerShape(10.dp))
                            .border(1.dp, if (settings.avoidMotorways) Color(0xFF60A5FA) else Color(0xFF334155), RoundedCornerShape(10.dp))
                            .clickable { onUpdateSettings(settings.copy(avoidMotorways = !settings.avoidMotorways)) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (settings.avoidMotorways) "✓ Tránh cao tốc" else "Tránh cao tốc", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            itemsIndexed(routes) { idx, r ->
                val isSel = idx == selectedRouteIndex
                val km = r.totalDistanceMeters / 1000.0
                val mins = (r.totalDurationSec / 60).coerceAtLeast(1)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSel) Color(0xFF1E3A8A) else Color(0xFF1E293B), RoundedCornerShape(12.dp))
                        .border(1.5.dp, if (isSel) Color(0xFF60A5FA) else Color(0xFF334155), RoundedCornerShape(12.dp))
                        .clickable { onSelectRouteIndex(idx) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            (if (isSel) "✓ " else "") + r.routeLabel,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(String.format("%.1f km · %d phút", km, mins), color = Color(0xFF34D399), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("Qua: ${r.summaryRoads}", color = Color(0xFFCBD5E1), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            item {
                Text("Chi tiết từng chặng rẽ (${activeRoute.steps.size} chặng):", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            itemsIndexed(activeRoute.steps) { idx, st ->
                val lowerIns = st.instruction.lowercase()
                val stepIcon = when {
                    lowerIns.contains("trái") -> "⬅️"
                    lowerIns.contains("phải") -> "➡️"
                    lowerIns.contains("vòng xuyến") -> "🔄"
                    lowerIns.contains("quay đầu") -> "↩️"
                    lowerIns.contains("đích") || lowerIns.contains("hoàn thành") -> "🏁"
                    else -> "⬆️"
                }
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stepIcon, fontSize = 14.sp, modifier = Modifier.padding(end = 6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${idx + 1}. ${st.instruction}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("${st.roadName} · Giới hạn ${st.speedLimitKmh} km/h", color = Color(0xFFFBBF24), fontSize = 10.sp)
                        }
                        Text(
                            if (st.distanceMeters >= 1000) String.format("%.1f km", st.distanceMeters / 1000.0) else "${st.distanceMeters} m",
                            color = Color(0xFF93C5FD),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    HorizontalDivider(color = Color(0xFF1E293B))
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                isPaused -> {
                    Button(
                        onClick = {
                            onClose()
                            onResumeNavigationMode()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                    ) { Text("▶ Tiếp tục", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
                !isNavigating -> {
                    Button(
                        onClick = {
                            onClose()
                            onStartNavigationMode()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) { Text("▶ Bắt đầu", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
                else -> {
                    Button(
                        onClick = {
                            onClose()
                            onPauseNavigationMode()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                    ) { Text("⏸ Tạm dừng", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }
            Button(
                onClick = {
                    onClose()
                    onEndNavigationMode()
                },
                modifier = Modifier.weight(0.7f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
            ) { Text("■ Kết thúc", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun SettingsModalSheet(
    state: CockpitUiState,
    cb: CockpitCallbacks,
    onOpenLearnHistory: () -> Unit = {},
    activeSettingsTab: SettingsTab,
    onSelectTab: (SettingsTab) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = state.settings
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 580.dp)
            .background(Color(0xFA0F172A), RoundedCornerShape(20.dp))
            .border(1.dp, Color(0xFF334155), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("⚙️ Cài đặt Lái Xe Việt", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("Xong", color = Color(0xFF38BDF8), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onClose() }.padding(4.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SettingsTab.entries.forEach { tab ->
                Box(
                    modifier = Modifier
                        .background(if (activeSettingsTab == tab) Color(0xFF2563EB) else Color(0xFF1E293B), RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(tab.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        HorizontalDivider(color = Color(0xFF1E293B))

        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeSettingsTab) {
                SettingsTab.ALERTS -> {
                    Text("Danh sách loại cảnh báo bật / tắt:", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    SettingsSwitchRow("📷 Bật toàn bộ lớp Camera & Biển báo", settings.showCameraLayer) {
                        cb.onUpdateSettings(settings.copy(showCameraLayer = !settings.showCameraLayer))
                    }
                    SettingsSwitchRow("📸 Camera phạt nguội", settings.alertCamPhatNguoi) {
                        cb.onUpdateSettings(settings.copy(alertCamPhatNguoi = !settings.alertCamPhatNguoi))
                    }
                    SettingsSwitchRow("⚡ Camera bắn tốc độ", settings.alertCamTocDo) {
                        cb.onUpdateSettings(settings.copy(alertCamTocDo = !settings.alertCamTocDo))
                    }
                    SettingsSwitchRow("🚦 Camera vượt đèn đỏ", settings.alertCamDenDo) {
                        cb.onUpdateSettings(settings.copy(alertCamDenDo = !settings.alertCamDenDo))
                    }
                    SettingsSwitchRow("📹 Camera giao thông", settings.alertCamGiaoThong) {
                        cb.onUpdateSettings(settings.copy(alertCamGiaoThong = !settings.alertCamGiaoThong))
                    }
                    SettingsSwitchRow("🚸 Biển báo tốc độ & khu dân cư", settings.alertSpeedSigns) {
                        cb.onUpdateSettings(settings.copy(alertSpeedSigns = !settings.alertSpeedSigns))
                    }
                    SettingsSwitchRow("🌐 Tự động đồng bộ AI sang máy khác", settings.autoSyncCommunitySigns) {
                        cb.onUpdateSettings(settings.copy(autoSyncCommunitySigns = !settings.autoSyncCommunitySigns))
                    }
                    SettingsSwitchRow("✅ Hỏi xác nhận trên máy trước khi AI lưu & chia sẻ biển mới", settings.askBeforeLearningFromOthers) {
                        cb.onUpdateSettings(settings.copy(askBeforeLearningFromOthers = !settings.askBeforeLearningFromOthers))
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("🗄️ Supabase PostGIS cộng đồng (tùy chọn):", color = Color(0xFF93C5FD), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = settings.supabaseUrl,
                            onValueChange = { cb.onUpdateSettings(settings.copy(supabaseUrl = it.trim())) },
                            singleLine = true,
                            placeholder = { Text("https://xxx.supabase.co (bỏ trống dùng kênh mặc định)", color = Color(0xFF64748B), fontSize = 11.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF475569)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.supabaseAnonKey,
                            onValueChange = { cb.onUpdateSettings(settings.copy(supabaseAnonKey = it.trim())) },
                            singleLine = true,
                            placeholder = { Text("Supabase Anon Key", color = Color(0xFF64748B), fontSize = 11.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF475569)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SettingsSwitchRow("🚧 Thông báo trạm thu phí & giá vé", settings.showTollAlerts) {
                        cb.onUpdateSettings(settings.copy(showTollAlerts = !settings.showTollAlerts))
                    }
                    SettingsSwitchRow("⏰ Cảnh báo cấm theo giờ cao điểm", settings.peakHourRestrictions) {
                        cb.onUpdateSettings(settings.copy(peakHourRestrictions = !settings.peakHourRestrictions))
                    }
                    SettingsSwitchRow("🔔 Âm ding khi đến cảnh báo", settings.dingOnAlert) {
                        cb.onUpdateSettings(settings.copy(dingOnAlert = !settings.dingOnAlert))
                    }
                    OptionChipRow(
                        title = "Vị trí cảnh báo:",
                        options = listOf(false to "Bên trái", true to "Bên phải"),
                        selected = settings.alertSideRight
                    ) { cb.onUpdateSettings(settings.copy(alertSideRight = it)) }
                    OptionChipRow(
                        title = "Ngưỡng báo quá tốc độ:",
                        options = listOf(0 to "+0", 3 to "+3", 5 to "+5"),
                        selected = settings.speedWarningMargin
                    ) { cb.onUpdateSettings(settings.copy(speedWarningMargin = it)) }

                    OptionChipRow(
                        title = "Loại xe (Thông tư 38/2024):",
                        options = VehicleType.entries.map { it to it.label },
                        selected = settings.vehicleType
                    ) { cb.onUpdateSettings(settings.copy(vehicleType = it)) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Giọng đọc trợ lý:", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                        Text("▶ Nghe thử", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { cb.onTestVoice() }.padding(4.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VoiceProfile.entries.forEach { vp ->
                            Box(
                                modifier = Modifier
                                    .background(if (state.voiceProfile == vp) Color(0xFF2563EB) else Color(0xFF1E293B), RoundedCornerShape(8.dp))
                                    .clickable { cb.onSelectVoiceProfile(vp) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text(vp.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF4F46E5), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        var showLearnHistory by remember { mutableStateOf(false) }
                        var editingPointId by remember { mutableStateOf<String?>(null) }
                        var editTitle by remember { mutableStateOf("") }
                        var editSpeed by remember { mutableStateOf(50) }
                        var editCategory by remember { mutableStateOf(SafetyCategory.BIEN_BAO) }

                        var learnFilter by remember { mutableStateOf("ALL") }
                        val autoCount = remember(state.learnedPoints) { state.learnedPoints.count { it.learnSource == "AI_AUTO" } }
                        val manualCount = state.learnedPoints.size - autoCount
                        val filteredLearned = remember(state.learnedPoints, learnFilter) {
                            when (learnFilter) {
                                "AI_AUTO" -> state.learnedPoints.filter { it.learnSource == "AI_AUTO" }
                                "MANUAL" -> state.learnedPoints.filter { it.learnSource != "AI_AUTO" }
                                else -> state.learnedPoints
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showLearnHistory = !showLearnHistory },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "🧠 Lịch sử AI đã học (${state.learnedPoints.size})",
                                    color = Color(0xFFA5B4FC),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "🤖 Tự học: $autoCount · ✋ Thủ công: $manualCount",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 10.sp
                                )
                            }
                            Text(
                                if (showLearnHistory) "▲ Thu gọn" else "▼ Xem lịch sử",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (showLearnHistory) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ALL" to "Tất cả", "AI_AUTO" to "🤖 AI tự học", "MANUAL" to "✋ Thủ công").forEach { (k, lbl) ->
                                val active = learnFilter == k
                                Box(
                                    modifier = Modifier
                                        .background(if (active) Color(0xFF0284C7) else Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                        .border(1.dp, if (active) Color(0xFF7DD3FC) else Color(0xFF334155), RoundedCornerShape(8.dp))
                                        .clickable { learnFilter = k }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(lbl, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            }
                            if (state.learnedPoints.isNotEmpty()) {
                                Text(
                                    "Xóa hết",
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { cb.onClearLearnedPoints() }.padding(4.dp)
                                )
                            }
                        }
                        if (filteredLearned.isEmpty()) {
                            Text(
                                "Chưa có dữ liệu học ở mục này. Bật Camera AI (📷) để tự học hoặc báo cáo thủ công (!).",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        } else {
                            filteredLearned.take(30).forEach { pt ->
                                if (editingPointId == pt.id) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF0F172A), RoundedCornerShape(10.dp))
                                            .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(10.dp))
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = editTitle,
                                            onValueChange = { editTitle = it },
                                            label = { Text("Tên biển báo / cảnh báo", fontSize = 11.sp) },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.White,
                                                focusedBorderColor = Color(0xFF38BDF8),
                                                unfocusedBorderColor = Color(0xFF475569)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            listOf(30, 40, 50, 60, 70, 80, 90, 100, 120).forEach { spd ->
                                                Box(
                                                    modifier = Modifier
                                                        .background(if (editSpeed == spd) Color(0xFF0284C7) else Color(0xFF1E293B), RoundedCornerShape(6.dp))
                                                        .clickable { editSpeed = spd }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Text("$spd", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            listOf(
                                                SafetyCategory.BIEN_BAO to "Biển báo",
                                                SafetyCategory.CAMERA_PHAT_NGUOI to "Cam phạt nguội",
                                                SafetyCategory.CAMERA_TOC_DO to "Cam tốc độ",
                                                SafetyCategory.CAMERA_DEN_DO to "Cam đèn đỏ"
                                            ).forEach { (cat, lbl) ->
                                                Box(
                                                    modifier = Modifier
                                                        .background(if (editCategory == cat) Color(0xFF4F46E5) else Color(0xFF1E293B), RoundedCornerShape(6.dp))
                                                        .clickable { editCategory = cat }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Text(lbl, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .background(Color(0xFF059669), RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        cb.onUpdateLearnedPoint(pt.id, editTitle, editCategory, editSpeed)
                                                        editingPointId = null
                                                    }
                                                    .padding(vertical = 7.dp),
                                                contentAlignment = Alignment.Center
                                            ) { Text("✓ Lưu cập nhật", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .background(Color(0xFF334155), RoundedCornerShape(8.dp))
                                                    .clickable { editingPointId = null }
                                                    .padding(vertical = 7.dp),
                                                contentAlignment = Alignment.Center
                                            ) { Text("Hủy", color = Color.White, fontSize = 11.sp) }
                                        }
                                    }
                                } else {
                                    val isAutoAi = pt.learnSource == "AI_AUTO"
                                    val srcBadge = if (isAutoAi) "🤖 AI tự học" else "✋ Học thủ công"
                                    val srcColor = if (isAutoAi) Color(0xFF38BDF8) else Color(0xFFFBBF24)
                                    val catLabel = ForwardConeEngine.speedCategoryLabel(pt.category)
                                    val timeStr = if (pt.learnedAtMs > 0L) {
                                        SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(pt.learnedAtMs))
                                    } else ""
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                            .clickable { cb.onFocusSafetyPoint(pt) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                pt.title,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "$srcBadge · $catLabel${if (pt.speedLimitKmh > 0) " (${pt.speedLimitKmh} km/h)" else ""}",
                                                color = srcColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                "📍 Địa chỉ: ${pt.address.ifBlank { "Chưa rõ tên đường" }}",
                                                color = Color(0xFFCBD5E1),
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "🌐 Vị trí: ${String.format("%.5f, %.5f", pt.lat, pt.lon)}${if (timeStr.isNotEmpty()) " · $timeStr" else ""}",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 9.5.sp
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                "Sửa",
                                                color = Color(0xFF38BDF8),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .background(Color(0xFF1E293B), RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        editingPointId = pt.id
                                                        editTitle = pt.title
                                                        editSpeed = if (pt.speedLimitKmh in 20..120) pt.speedLimitKmh else 50
                                                        editCategory = pt.category
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                            Text(
                                                "Xóa",
                                                color = Color(0xFFFCA5A5),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .background(Color(0xFF1E293B), RoundedCornerShape(6.dp))
                                                    .clickable { cb.onDeleteLearnedPoint(pt.id) }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                }

                SettingsTab.NAV -> SettingsNavTabContent(state = state, cb = cb)

                SettingsTab.AI_GPS -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E1B4B), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFF6366F1), RoundedCornerShape(10.dp))
                            .clickable {
                                onClose()
                                onOpenLearnHistory()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        val autoC = state.learnedPoints.count { it.learnSource == "AI_AUTO" }
                        val manC = state.learnedPoints.size - autoC
                        Text(
                            "🧠 Xem lịch sử AI đã học (${state.learnedPoints.size}) · 🤖 $autoC · ✋ $manC",
                            color = Color(0xFFE0E7FF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    SettingsSwitchRow("📷 Camera AI tự học đường (0 MB video)", settings.cameraAiEnabled) {
                        cb.onToggleCameraAi()
                    }
                    SettingsSwitchRow("🌙 Tự giảm tối đa độ sáng khi chạy Camera AI", settings.cameraAiAutoDim) {
                        cb.onUpdateSettings(settings.copy(cameraAiAutoDim = !settings.cameraAiAutoDim))
                    }
                    SettingsSwitchRow("🖼️ Lưu ảnh cắt mẫu nhỏ (tối đa 50 MB LRU)", settings.cameraAiSaveCrops) {
                        cb.onUpdateSettings(settings.copy(cameraAiSaveCrops = !settings.cameraAiSaveCrops))
                    }
                    SettingsSwitchRow("🛰️ Giảm độ trễ GPS bằng AI", settings.aiGpsLatencyReduction) {
                        cb.onUpdateSettings(settings.copy(aiGpsLatencyReduction = !settings.aiGpsLatencyReduction))
                    }
                    SettingsSwitchRow("🧠 Khử nhiễu GPS bằng AI (Kalman)", settings.aiGpsDenoise) {
                        cb.onUpdateSettings(settings.copy(aiGpsDenoise = !settings.aiGpsDenoise))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val accText = if (state.gpsAccuracyMeters > 0) "±${state.gpsAccuracyMeters}m" else "Chưa rõ"
                        val srcText = state.gpsSourceLabel.ifBlank { "Đang dò vệ tinh" }
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("📡 Trạng thái định vị GPS", color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("$srcText · Sai số $accText", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                        }
                        Box(
                            modifier = Modifier
                                .background(Color(0xFF0284C7), RoundedCornerShape(8.dp))
                                .clickable { cb.onRefreshGps() }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text("🎯 Lấy lại GPS", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Hiệu chỉnh tốc độ GPS:", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                            Text("+${settings.gpsSpeedOffsetKmh} km/h", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = settings.gpsSpeedOffsetKmh.toFloat(),
                            onValueChange = { cb.onUpdateSettings(settings.copy(gpsSpeedOffsetKmh = it.toInt())) },
                            valueRange = 0f..10f,
                            steps = 9,
                            colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = Color(0xFF38BDF8))
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val bridgeContext = LocalContext.current
                        val notifOk = remember(settings.vietmapBridgeEnabled) { VietmapBridgeState.isNotificationAccessEnabled(bridgeContext) }
                        val accOk = remember(settings.vietmapBridgeEnabled) { VietmapBridgeState.isAccessibilityEnabled(bridgeContext) }
                        Text("🌉 Cầu nối tự học từ Vietmap Live", color = Color(0xFF38BDF8), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Khi chạy song song với Vietmap Live, AI tự động học giới hạn tốc độ, camera phạt nguội/tốc độ, khu dân cư và đồng bộ vào bản đồ.",
                            color = Color(0xFF94A3B8),
                            fontSize = 10.5.sp
                        )
                        SettingsSwitchRow("Tự động học từ Vietmap Live", settings.vietmapBridgeEnabled) {
                            cb.onUpdateSettings(settings.copy(vietmapBridgeEnabled = !settings.vietmapBridgeEnabled))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (notifOk) Color(0xFF065F46) else Color(0xFF0284C7), RoundedCornerShape(8.dp))
                                    .clickable { cb.onOpenNotificationAccess() }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (notifOk) "✓ Đã bật Thông báo" else "🔔 Bật đọc Thông báo",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (accOk) Color(0xFF065F46) else Color(0xFF2563EB), RoundedCornerShape(8.dp))
                                    .clickable { cb.onOpenAccessibilitySettings() }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (accOk) "✓ Đã bật Trợ năng" else "👁️ Bật đọc Màn hình",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    Text(
                        "🎙️ Trợ lý giọng nói AI: Bấm nút Mic trên màn hình hoặc vô-lăng (đã tắt nghe khẩu lệnh nền để chống rung máy & nhận nhầm).",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("☁️ Lưu trữ & Tự học từ Google Drive cá nhân", color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                .border(
                                    1.dp,
                                    if (settings.googleDriveAccountEmail.isNotBlank()) Color(0xFF34D399) else Color(0xFF334155),
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { cb.onPickGoogleDriveAccount() }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                if (settings.googleDriveAccountEmail.isNotBlank())
                                    "👤 Tài khoản Drive: ${settings.googleDriveAccountEmail} (Chạm để đổi)"
                                else
                                    "👤 Chọn tài khoản Google Drive để tự động lưu trữ",
                                color = if (settings.googleDriveAccountEmail.isNotBlank()) Color(0xFF34D399) else Color(0xFFBAE6FD),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            if (settings.googleDriveBackupUri.isNotBlank()) "✓ Đã liên kết tệp lưu trữ trên Google Drive"
                            else "Chưa liên kết tệp trên Drive. Chọn tài khoản hoặc bấm Lưu lên Drive để tự động đồng bộ.",
                            color = if (settings.googleDriveBackupUri.isNotBlank()) Color(0xFF34D399) else Color(0xFF94A3B8),
                            fontSize = 10.5.sp
                        )
                        SettingsSwitchRow("Tự động đồng bộ lên Google Drive", settings.autoSyncGoogleDrive) {
                            cb.onUpdateSettings(settings.copy(autoSyncGoogleDrive = !settings.autoSyncGoogleDrive))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFF0284C7), RoundedCornerShape(8.dp))
                                    .clickable { cb.onBackupToGoogleDrive() }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("📤 Lưu lên Drive", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFF059669), RoundedCornerShape(8.dp))
                                    .clickable { cb.onImportFromGoogleDrive() }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("📥 Nạp từ Drive", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("🧠 Gemini Flash API Key (tùy chọn cho AI thông minh):", color = Color(0xFF93C5FD), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = settings.geminiApiKey,
                            onValueChange = { cb.onUpdateSettings(settings.copy(geminiApiKey = it.trim())) },
                            singleLine = true,
                            placeholder = { Text("Dán AIza... (bỏ trống sẽ dùng AI nội bộ)", color = Color(0xFF64748B), fontSize = 11.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF475569)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SettingsSwitchRow("🤖 Hiển thị bong bóng AI nổi", settings.showFloatingAiBubble) {
                        cb.onUpdateSettings(settings.copy(showFloatingAiBubble = !settings.showFloatingAiBubble))
                    }
                }

                SettingsTab.UPDATE -> SettingsUpdateTabContent(state = state, cb = cb)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    cb.onSaveSettings()
                    onClose()
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
            ) {
                Text("💾 Lưu cài đặt", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155))
            ) {
                Text("Đóng", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SettingsNavTabContent(
    state: CockpitUiState,
    cb: CockpitCallbacks
) {
    val settings = state.settings
    OptionChipRow(
        title = "Chế độ bản đồ:",
        options = MapStyleMode.entries.map { it to it.label },
        selected = settings.mapStyleMode
    ) { cb.onUpdateSettings(settings.copy(mapStyleMode = it)) }

    SettingsSwitchRow("🏙️ Góc nhìn 3D nghiêng khi lái xe", settings.is3dPerspective) {
        cb.onUpdateSettings(settings.copy(is3dPerspective = !settings.is3dPerspective))
    }

    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("🔍 Phóng to bản đồ mặc định khi đi:", color = Color(0xFFCBD5E1), fontSize = 12.sp)
            Text(String.format("%.1fx", settings.defaultNavZoom), color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = settings.defaultNavZoom.coerceIn(14.0f, 18.0f),
            onValueChange = { cb.onUpdateSettings(settings.copy(defaultNavZoom = (it * 5f).toInt() / 5f)) },
            valueRange = 14.0f..18.0f,
            colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = Color(0xFF38BDF8))
        )
    }

    Text("Biểu tượng phương tiện trên bản đồ:", color = Color(0xFFCBD5E1), fontSize = 12.sp)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        VehicleIconStyle.entries.forEach { vs ->
            val resId = when (vs) {
                VehicleIconStyle.CAR_BLUE -> R.drawable.xe_con
                VehicleIconStyle.SUV_WHITE -> R.drawable.xe_suv
                VehicleIconStyle.PICKUP -> R.drawable.xe_ban_tai
                VehicleIconStyle.TRUCK_LIGHT -> R.drawable.xe_tai_nhe
                VehicleIconStyle.TRUCK -> R.drawable.xe_tai
                VehicleIconStyle.TRUCK_CONT -> R.drawable.xe_cont
                VehicleIconStyle.MOTORBIKE -> R.drawable.xe_may
            }
            Column(
                modifier = Modifier
                    .background(if (settings.vehicleIconStyle == vs) Color(0xFF1E3A8A) else Color(0xFF1E293B), RoundedCornerShape(10.dp))
                    .border(1.5.dp, if (settings.vehicleIconStyle == vs) Color(0xFF38BDF8) else Color(0xFF334155), RoundedCornerShape(10.dp))
                    .clickable { cb.onUpdateSettings(settings.copy(vehicleIconStyle = vs)) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = vs.label,
                    modifier = Modifier.width(46.dp).height(28.dp)
                )
                Text(vs.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    Text("Màu phương tiện:", color = Color(0xFFCBD5E1), fontSize = 12.sp)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VehicleColor.entries.forEach { vc ->
            val selected = settings.vehicleColor == vc
            val swatch = Color(android.graphics.Color.parseColor(vc.hexColor))
            Row(
                modifier = Modifier
                    .background(if (selected) Color(0xFF1E3A8A) else Color(0xFF1E293B), RoundedCornerShape(10.dp))
                    .border(1.5.dp, if (selected) Color(0xFF38BDF8) else Color(0xFF334155), RoundedCornerShape(10.dp))
                    .clickable { cb.onUpdateSettings(settings.copy(vehicleColor = vc)) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(swatch, CircleShape)
                        .border(1.dp, Color.White, CircleShape)
                )
                Text(vc.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    OptionChipRow(
        title = "Kích thước xe khi định vị:",
        options = VehicleIconSize.entries.map { it to it.label },
        selected = VehicleIconSize.entries.minByOrNull { kotlin.math.abs(it.scale - settings.vehicleFollowScale) } ?: settings.vehicleIconSize
    ) { cb.onUpdateSettings(settings.copy(vehicleIconSize = it, vehicleIconScale = it.scale, vehicleFollowScale = it.scale)) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = String.format("Kéo chỉnh khi định vị: %.2fx", settings.vehicleFollowScale),
            color = Color(0xFFCBD5E1),
            fontSize = 12.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .background(Color(0xFF334155), RoundedCornerShape(8.dp))
                    .clickable {
                        val next = (settings.vehicleFollowScale - 0.1f).coerceIn(0.5f, 2.2f)
                        cb.onUpdateSettings(settings.copy(vehicleFollowScale = next))
                    }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) { Text("−", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            Box(
                modifier = Modifier
                    .background(Color(0xFF334155), RoundedCornerShape(8.dp))
                    .clickable {
                        val next = (settings.vehicleFollowScale + 0.1f).coerceIn(0.5f, 2.2f)
                        cb.onUpdateSettings(settings.copy(vehicleFollowScale = next))
                    }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) { Text("+", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
    }
    Slider(
        value = settings.vehicleFollowScale.coerceIn(0.5f, 2.2f),
        onValueChange = { cb.onUpdateSettings(settings.copy(vehicleFollowScale = it)) },
        valueRange = 0.5f..2.2f,
        steps = 16
    )

    OptionChipRow(
        title = "Kích thước xe khi không định vị:",
        options = VehicleIconSize.entries.map { it to it.label },
        selected = VehicleIconSize.entries.minByOrNull { kotlin.math.abs(it.scale - settings.vehicleFreeScale) } ?: settings.vehicleIconSize
    ) { cb.onUpdateSettings(settings.copy(vehicleFreeScale = it.scale)) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = String.format("Kéo chỉnh khi không định vị: %.2fx", settings.vehicleFreeScale),
            color = Color(0xFFCBD5E1),
            fontSize = 12.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .background(Color(0xFF334155), RoundedCornerShape(8.dp))
                    .clickable {
                        val next = (settings.vehicleFreeScale - 0.1f).coerceIn(0.5f, 2.2f)
                        cb.onUpdateSettings(settings.copy(vehicleFreeScale = next))
                    }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) { Text("−", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            Box(
                modifier = Modifier
                    .background(Color(0xFF334155), RoundedCornerShape(8.dp))
                    .clickable {
                        val next = (settings.vehicleFreeScale + 0.1f).coerceIn(0.5f, 2.2f)
                        cb.onUpdateSettings(settings.copy(vehicleFreeScale = next))
                    }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) { Text("+", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
    }
    Slider(
        value = settings.vehicleFreeScale.coerceIn(0.5f, 2.2f),
        onValueChange = { cb.onUpdateSettings(settings.copy(vehicleFreeScale = it)) },
        valueRange = 0.5f..2.2f,
        steps = 16
    )

    OptionChipRow(
        title = "Đọc ngã rẽ tiếp theo:",
        options = listOf(20 to "20m", 50 to "50m"),
        selected = settings.turnAnnounceMeters
    ) { cb.onUpdateSettings(settings.copy(turnAnnounceMeters = it)) }

    OptionChipRow(
        title = "Độ nhạy tính lại tuyến:",
        options = RerouteSensitivity.entries.map { it to it.label },
        selected = settings.rerouteSensitivity
    ) { cb.onUpdateSettings(settings.copy(rerouteSensitivity = it)) }

    Text("Màu đường dẫn đường:", color = Color(0xFFCBD5E1), fontSize = 12.sp)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RouteLineColorMode.entries.forEach { rc ->
            val selected = settings.routeLineColorMode == rc
            val swatch = Color(android.graphics.Color.parseColor(rc.hexColor))
            Row(
                modifier = Modifier
                    .background(if (selected) Color(0xFF1E3A8A) else Color(0xFF1E293B), RoundedCornerShape(10.dp))
                    .border(1.5.dp, if (selected) Color(0xFF38BDF8) else Color(0xFF334155), RoundedCornerShape(10.dp))
                    .clickable { cb.onUpdateSettings(settings.copy(routeLineColorMode = rc)) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(swatch, CircleShape)
                        .border(1.dp, Color.White, CircleShape)
                )
                Text(rc.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    SettingsSwitchRow("🚗 Giả lập chuyến đi", state.isSimulating, cb.onToggleSimulating)
    SettingsSwitchRow("📝 Lưu lịch sử di chuyển", settings.saveTripHistory) {
        cb.onUpdateSettings(settings.copy(saveTripHistory = !settings.saveTripHistory))
    }
    SettingsSwitchRow("⚡ Trạm sạc EV & Cây xăng", settings.showEvStations) {
        cb.onUpdateSettings(settings.copy(showEvStations = !settings.showEvStations))
    }
    SettingsSwitchRow("🚙 Chế độ đi theo đoàn", settings.isConvoyEnabled) {
        cb.onUpdateSettings(settings.copy(isConvoyEnabled = !settings.isConvoyEnabled))
    }

    SettingsSwitchRow("🎯 Chế độ tập trung dẫn đường", settings.focusNavigationMode) {
        cb.onUpdateSettings(settings.copy(focusNavigationMode = !settings.focusNavigationMode))
    }
    SettingsSwitchRow("🛣️ Tránh trạm thu phí (BOT)", settings.avoidTolls) {
        cb.onUpdateSettings(settings.copy(avoidTolls = !settings.avoidTolls))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("🚧 Nhóm xe tính phí BOT dự kiến (Nhóm 1: <12 chỗ):", color = Color(0xFFFDE68A), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..5).forEach { grp ->
                val sel = settings.vehicleTollGroup == grp
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (sel) Color(0xFFD97706) else Color(0xFF0F172A), RoundedCornerShape(8.dp))
                        .border(1.dp, if (sel) Color(0xFFFBBF24) else Color(0xFF334155), RoundedCornerShape(8.dp))
                        .clickable { cb.onUpdateSettings(settings.copy(vehicleTollGroup = grp)) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Nhóm $grp", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    SettingsSwitchRow("🚫 Tránh đường cao tốc", settings.avoidMotorways) {
        cb.onUpdateSettings(settings.copy(avoidMotorways = !settings.avoidMotorways))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("📍 Goong.io API Key (tùy chọn tìm hẻm/ngõ VN):", color = Color(0xFF93C5FD), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = settings.goongApiKey,
            onValueChange = { cb.onUpdateSettings(settings.copy(goongApiKey = it.trim())) },
            singleLine = true,
            placeholder = { Text("Dán Goong API Key (bỏ trống dùng OSM/Photon)", color = Color(0xFF64748B), fontSize = 11.sp) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF38BDF8),
                unfocusedBorderColor = Color(0xFF475569)
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
    SettingsSwitchRow("🚦 Lớp bản đồ giao thông 3 màu", settings.showTrafficLayer) {
        cb.onUpdateSettings(settings.copy(showTrafficLayer = !settings.showTrafficLayer))
    }
    HorizontalDivider(color = Color(0xFF1E293B))
    Text("📴 Bản đồ Ngoại tuyến (Offline)", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    SettingsSwitchRow("📴 Chế độ Ngoại tuyến (dùng bản đồ đã lưu)", settings.offlineModeEnabled) {
        cb.onUpdateSettings(settings.copy(offlineModeEnabled = !settings.offlineModeEnabled))
    }
    SettingsSwitchRow("💾 Tự động lưu cache tuyến đang đi", settings.autoCacheRouteTiles) {
        cb.onUpdateSettings(settings.copy(autoCacheRouteTiles = !settings.autoCacheRouteTiles))
    }
    Button(
        onClick = cb.onDownloadOfflineMap,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0369A1))
    ) {
        Text("🗺️ Tải bản đồ quanh xe hiện tại (~25 km)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
    if (state.offlineDownloadProgress in 1..99) {
        LinearProgressIndicator(
            progress = { state.offlineDownloadProgress / 100f },
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFF34D399)
        )
    }
    if (!state.offlineCacheStatus.isNullOrBlank()) {
        Text(state.offlineCacheStatus, color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
    val availablePresets = OfflineMapManager.presetRegions.filter { reg ->
        state.downloadedOfflineRegions.none { it.name == reg.name }
    }
    Text("Tải nhanh vùng tỉnh/thành:", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    if (availablePresets.isEmpty()) {
        Text("✅ Đã tải toàn bộ các vùng có sẵn", color = Color(0xFF34D399), fontSize = 11.sp)
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            availablePresets.forEach { reg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(reg.name, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                Text(
                    "Tải xuống",
                    color = Color(0xFF38BDF8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { cb.onDownloadPresetOfflineRegion(reg) }.padding(4.dp)
                )
            }
        }
    }
    }
    if (state.downloadedOfflineRegions.isNotEmpty()) {
        Text("Vùng đã lưu trên máy (${state.downloadedOfflineRegions.size}):", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            state.downloadedOfflineRegions.forEach { dr ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF064E3B), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dr.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            String.format("%.1f MB · %s", dr.completedSizeMb, if (dr.isComplete) "Sẵn sàng Offline" else "Chưa hoàn tất"),
                            color = Color(0xFFA7F3D0),
                            fontSize = 10.sp
                        )
                    }
                    Text(
                        "Xóa",
                        color = Color(0xFFFCA5A5),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { cb.onDeleteOfflineRegion(dr.id) }.padding(4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsUpdateTabContent(
    state: CockpitUiState,
    cb: CockpitCallbacks
) {
    val latestRelease = state.latestRelease
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("📱 Thông tin phiên bản hiện tại", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text("Phiên bản: ${BuildConfig.PACKAGE_VERSION} · APK v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", color = Color.White, fontSize = 12.sp)
        Text("Gói ứng dụng: ${BuildConfig.APPLICATION_ID}", color = Color(0xFF94A3B8), fontSize = 11.sp)
        Text("Nguồn cập nhật: GitHub Releases (OTA qua mạng)", color = Color(0xFF34D399), fontSize = 11.sp)
        Text("Nền bản đồ: MapLibre Native SDK & OpenStreetMap", color = Color(0xFF94A3B8), fontSize = 11.sp)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("✨ Thông tin cập nhật thêm", color = Color(0xFFFBBF24), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        val notes = (latestRelease?.changelog ?: """
            • Nâng cấp bản đồ 3 chế độ (3D Sáng, Ban đêm, Vệ tinh) & nút 2D/3D, Zoom +/-
            • Sửa tìm đường toàn quốc tức thì (hỗ trợ gõ không dấu)
            • Sửa chế độ giả lập di chuyển mượt kèm tuyến dự phòng
            • Tốc độ thực Thông tư 38/2024 & cự ly an toàn 35m–100m
            • Trợ lý AI & tìm đường giọng nói, cập nhật OTA qua GitHub
        """.trimIndent())
            .replace(Regex("vietmap\\s*live", RegexOption.IGNORE_CASE), "Lái Xe Việt")
            .replace(Regex("vietmap", RegexOption.IGNORE_CASE), "Lái Xe Việt")
        Text(notes, color = Color(0xFFCBD5E1), fontSize = 11.sp)
    }

    if (!state.updateStatusText.isNullOrBlank()) {
        Text(state.updateStatusText, color = Color(0xFF93C5FD), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }

    if (state.isDownloadingUpdate) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Đang tải bản cập nhật: ${(state.downloadProgress * 100).toInt()}%", color = Color(0xFF34D399), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(
                progress = { state.downloadProgress },
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF34D399)
            )
        }
    }

    Button(
        onClick = cb.onCheckForUpdate,
        enabled = !state.isCheckingUpdate && !state.isDownloadingUpdate,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
    ) {
        Text(
            if (state.isCheckingUpdate) "⏳ Đang kiểm tra GitHub..." else "🔍 Kiểm tra cập nhật từ GitHub",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }

    if (latestRelease != null && latestRelease.hasUpdate) {
        Button(
            onClick = { cb.onDownloadAndInstallUpdate(latestRelease.downloadUrl) },
            enabled = !state.isDownloadingUpdate,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
        ) {
            Text(
                "⬇️ Tải & Cài đặt ${latestRelease.tagName}",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun <T> OptionChipRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    if (options.size >= 3) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = Color(0xFFCBD5E1), fontSize = 12.sp)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                options.forEach { (value, label) ->
                    Box(
                        modifier = Modifier
                            .background(if (selected == value) Color(0xFF2563EB) else Color(0xFF1E293B), RoundedCornerShape(8.dp))
                            .clickable { onSelect(value) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Color(0xFFCBD5E1), fontSize = 12.sp, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (value, label) ->
                    Box(
                        modifier = Modifier
                            .background(if (selected == value) Color(0xFF2563EB) else Color(0xFF1E293B), RoundedCornerShape(8.dp))
                            .clickable { onSelect(value) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallFloatingButton(label: String, bg: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .background(bg, CircleShape)
            .border(1.dp, Color(0xFF475569), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun SettingsSwitchRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onToggle() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}


@Composable
private fun TrafficManeuverSignIcon(
    turnText: String,
    step: RouteStep? = null,
    modifier: Modifier = Modifier
) {
    val tl = turnText.lowercase()
    val exitMatch = Regex("lối thứ (\\d+)").find(tl)
    val exitNum = step?.roundaboutExit?.takeIf { it > 0 } ?: exitMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    val exitBadge = if (exitNum > 0) "$exitNum" else null
    val isRoundabout = "vòng xuyến" in tl || "bùng binh" in tl ||
        step?.maneuverType in listOf("roundabout", "rotary", "roundabout turn", "exit roundabout", "exit rotary")

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = (minOf(w, h) / 2f) - 1.5.dp.toPx()

            drawCircle(color = Color.White, radius = r + 1.5.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = Color(0xFF0057B8), radius = r - 1.5.dp.toPx(), center = Offset(cx, cy))

            val strokeW = w * 0.135f
            val strokeStyle = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val mutedColor = Color.White.copy(alpha = 0.34f)
            val mutedStyle = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val arrowColor = Color.White

            fun drawFilledTri(tip: Offset, left: Offset, right: Offset) {
                val tri = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(left.x, left.y)
                    lineTo(right.x, right.y)
                    close()
                }
                drawPath(tri, arrowColor)
            }

            fun drawArrowHeadAt(origin: Offset, canvasDeg: Float, dist: Float, headLen: Float, headHalfW: Float) {
                val rad = Math.toRadians(canvasDeg.toDouble()).toFloat()
                val ux = kotlin.math.cos(rad)
                val uy = kotlin.math.sin(rad)
                val px = -uy
                val py = ux
                val tip = Offset(origin.x + ux * dist, origin.y + uy * dist)
                val baseCenter = Offset(tip.x - ux * headLen, tip.y - uy * headLen)
                drawFilledTri(
                    tip = tip,
                    left = Offset(baseCenter.x + px * headHalfW, baseCenter.y + py * headHalfW),
                    right = Offset(baseCenter.x - px * headHalfW, baseCenter.y - py * headHalfW)
                )
            }

            fun angDiff(a: Float, b: Float): Float = kotlin.math.abs((a - b + 540f) % 360f - 180f)

            val rawBranches = step?.relativeBranchesDeg.orEmpty()
            val forwardBranches = rawBranches.filter { angDiff(it, 180f) > 25f }
            val chosenRel = step?.chosenExitDeg

            when {
                "đích" in tl || "tới nơi" in tl -> {
                    drawCircle(color = Color(0xFF10B981), radius = r * 0.52f, center = Offset(cx, cy))
                    drawCircle(color = Color.White, radius = r * 0.24f, center = Offset(cx, cy))
                }
                isRoundabout -> {
                    val ringR = r * 0.36f
                    val ringCenter = Offset(cx, cy)
                    val chosenDeg = chosenRel ?: when (exitNum) {
                        1 -> 90f
                        2 -> 0f
                        3 -> -90f
                        else -> -150f
                    }
                    // Nhánh vào từ phía dưới
                    drawLine(
                        color = arrowColor,
                        start = Offset(cx, cy + r * 0.74f),
                        end = Offset(cx, cy + ringR),
                        strokeWidth = w * 0.11f,
                        cap = StrokeCap.Round
                    )
                    // Vòng tròn bùng binh mờ cho phần không đi qua
                    drawCircle(
                        color = mutedColor,
                        radius = ringR,
                        center = ringCenter,
                        style = Stroke(width = w * 0.095f)
                    )
                    // Các lối ra thực tế (hoặc tối thiểu theo số lối ra) vẽ mờ
                    val exitArms = forwardBranches.toMutableList()
                    val defaults = listOf(90f, 0f, -90f, -150f, 45f)
                    val minExits = exitNum.coerceIn(3, 5)
                    for (d in defaults) {
                        if (exitArms.size >= minExits) break
                        if (exitArms.none { angDiff(it, d) < 28f }) exitArms.add(d)
                    }
                    if (exitArms.none { angDiff(it, chosenDeg) < 22f }) exitArms.add(chosenDeg)
                    exitArms.forEach { armDeg ->
                        if (angDiff(armDeg, chosenDeg) >= 20f) {
                            val cDeg = armDeg - 90f
                            val rad = Math.toRadians(cDeg.toDouble()).toFloat()
                            val ux = kotlin.math.cos(rad)
                            val uy = kotlin.math.sin(rad)
                            drawLine(
                                color = mutedColor,
                                start = Offset(cx + ux * ringR, cy + uy * ringR),
                                end = Offset(cx + ux * (r * 0.74f), cy + uy * (r * 0.74f)),
                                strokeWidth = w * 0.09f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    // Cung đi thực tế ngược chiều kim đồng hồ trên vòng xuyến
                    val exitCanvasDeg = chosenDeg - 90f
                    var sweep = (exitCanvasDeg - 90f) % 360f
                    if (sweep > 0f) sweep -= 360f
                    if (kotlin.math.abs(sweep) < 25f) sweep = -315f
                    drawArc(
                        color = arrowColor,
                        startAngle = 90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(cx - ringR, cy - ringR),
                        size = Size(ringR * 2f, ringR * 2f),
                        style = Stroke(width = w * 0.115f, cap = StrokeCap.Round)
                    )
                    // Lối ra được chọn + mũi tên chỉ hướng thực tế
                    val exRad = Math.toRadians(exitCanvasDeg.toDouble()).toFloat()
                    val exUx = kotlin.math.cos(exRad)
                    val exUy = kotlin.math.sin(exRad)
                    drawLine(
                        color = arrowColor,
                        start = Offset(cx + exUx * ringR, cy + exUy * ringR),
                        end = Offset(cx + exUx * (r * 0.62f), cy + exUy * (r * 0.62f)),
                        strokeWidth = w * 0.115f,
                        cap = StrokeCap.Round
                    )
                    drawArrowHeadAt(
                        origin = ringCenter,
                        canvasDeg = exitCanvasDeg,
                        dist = r * 0.84f,
                        headLen = r * 0.25f,
                        headHalfW = r * 0.19f
                    )
                }
                forwardBranches.size >= 2 && chosenRel != null && !("quay đầu" in tl) -> {
                    // Ngã 3, ngã 4, ngã 5 thực tế: vẽ mờ các nhánh phụ, tô trắng đậm hướng rẽ
                    val pivot = Offset(cx, cy + r * 0.12f)
                    drawLine(
                        color = arrowColor,
                        start = Offset(cx, cy + r * 0.70f),
                        end = pivot,
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                    forwardBranches.forEach { bDeg ->
                        if (angDiff(bDeg, chosenRel) >= 20f) {
                            val cDeg = bDeg - 90f
                            val rad = Math.toRadians(cDeg.toDouble()).toFloat()
                            val ux = kotlin.math.cos(rad)
                            val uy = kotlin.math.sin(rad)
                            drawLine(
                                color = mutedColor,
                                start = pivot,
                                end = Offset(pivot.x + ux * (r * 0.58f), pivot.y + uy * (r * 0.58f)),
                                strokeWidth = w * 0.095f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    val chosenCanvasDeg = chosenRel - 90f
                    val cRad = Math.toRadians(chosenCanvasDeg.toDouble()).toFloat()
                    val cUx = kotlin.math.cos(cRad)
                    val cUy = kotlin.math.sin(cRad)
                    drawLine(
                        color = arrowColor,
                        start = pivot,
                        end = Offset(pivot.x + cUx * (r * 0.46f), pivot.y + cUy * (r * 0.46f)),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                    drawArrowHeadAt(
                        origin = pivot,
                        canvasDeg = chosenCanvasDeg,
                        dist = r * 0.72f,
                        headLen = r * 0.28f,
                        headHalfW = r * 0.22f
                    )
                }
                "quay đầu" in tl -> {
                    val p = Path().apply {
                        moveTo(cx + r * 0.28f, cy + r * 0.52f)
                        lineTo(cx + r * 0.28f, cy - r * 0.08f)
                        quadraticTo(cx + r * 0.28f, cy - r * 0.44f, cx, cy - r * 0.44f)
                        quadraticTo(cx - r * 0.28f, cy - r * 0.44f, cx - r * 0.28f, cy - r * 0.08f)
                        lineTo(cx - r * 0.28f, cy + r * 0.26f)
                    }
                    drawPath(p, arrowColor, style = strokeStyle)
                    drawFilledTri(
                        Offset(cx - r * 0.28f, cy + r * 0.54f),
                        Offset(cx - r * 0.52f, cy + r * 0.18f),
                        Offset(cx - r * 0.04f, cy + r * 0.18f)
                    )
                }
                "chếch" in tl && "trái" in tl -> {
                    val shaft = Path().apply {
                        moveTo(cx + r * 0.24f, cy + r * 0.54f)
                        lineTo(cx + r * 0.24f, cy + r * 0.06f)
                        lineTo(cx - r * 0.24f, cy - r * 0.34f)
                    }
                    drawPath(shaft, arrowColor, style = strokeStyle)
                    drawFilledTri(
                        Offset(cx - r * 0.48f, cy - r * 0.52f),
                        Offset(cx - r * 0.44f, cy - r * 0.12f),
                        Offset(cx - r * 0.06f, cy - r * 0.48f)
                    )
                }
                "chếch" in tl && "phải" in tl -> {
                    val shaft = Path().apply {
                        moveTo(cx - r * 0.24f, cy + r * 0.54f)
                        lineTo(cx - r * 0.24f, cy + r * 0.06f)
                        lineTo(cx + r * 0.24f, cy - r * 0.34f)
                    }
                    drawPath(shaft, arrowColor, style = strokeStyle)
                    drawFilledTri(
                        Offset(cx + r * 0.48f, cy - r * 0.52f),
                        Offset(cx + r * 0.06f, cy - r * 0.48f),
                        Offset(cx + r * 0.44f, cy - r * 0.12f)
                    )
                }
                "trái" in tl -> {
                    // Biển R.301e/c: Rẽ trái vuông góc
                    val shaft = Path().apply {
                        moveTo(cx + r * 0.24f, cy + r * 0.54f)
                        lineTo(cx + r * 0.24f, cy - r * 0.06f)
                        lineTo(cx - r * 0.22f, cy - r * 0.06f)
                    }
                    drawPath(shaft, arrowColor, style = strokeStyle)
                    drawFilledTri(
                        Offset(cx - r * 0.56f, cy - r * 0.06f),
                        Offset(cx - r * 0.18f, cy - r * 0.34f),
                        Offset(cx - r * 0.18f, cy + r * 0.22f)
                    )
                }
                "phải" in tl -> {
                    // Biển R.301d/b: Rẽ phải vuông góc
                    val shaft = Path().apply {
                        moveTo(cx - r * 0.24f, cy + r * 0.54f)
                        lineTo(cx - r * 0.24f, cy - r * 0.06f)
                        lineTo(cx + r * 0.22f, cy - r * 0.06f)
                    }
                    drawPath(shaft, arrowColor, style = strokeStyle)
                    drawFilledTri(
                        Offset(cx + r * 0.56f, cy - r * 0.06f),
                        Offset(cx + r * 0.18f, cy - r * 0.34f),
                        Offset(cx + r * 0.18f, cy + r * 0.22f)
                    )
                }
                else -> {
                    // Biển R.301a: Đi thẳng
                    val shaft = Path().apply {
                        moveTo(cx, cy + r * 0.56f)
                        lineTo(cx, cy - r * 0.22f)
                    }
                    drawPath(shaft, arrowColor, style = strokeStyle)
                    drawFilledTri(
                        Offset(cx, cy - r * 0.58f),
                        Offset(cx - r * 0.28f, cy - r * 0.18f),
                        Offset(cx + r * 0.28f, cy - r * 0.18f)
                    )
                }
            }
        }
        if (exitBadge != null) {
            Text(
                text = exitBadge,
                color = Color(0xFFFDE047),
                fontSize = 13.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}
