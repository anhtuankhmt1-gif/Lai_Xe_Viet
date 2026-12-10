package vn.laixeviet.nav.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import vn.laixeviet.nav.BuildConfig
import vn.laixeviet.nav.engine.*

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

enum class VoiceProfile(val label: String, val pitch: Float, val rate: Float) {
    NU_CHUAN("Nữ chuẩn", 1.12f, 1.0f),
    NAM_TRAM("Nam trầm", 0.82f, 0.96f),
    NHANH_GON("Nhanh gọn", 1.05f, 1.18f)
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
    AUTO_OTHER("Auto & Khác"),
    UPDATE("Cập nhật")
}

data class CockpitUiState(
    val speedKmh: Int,
    val speedLimitKmh: Int,
    val carBearing: Double,
    val upcomingSpeedSign: ConeAlert?,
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
    val isSearching: Boolean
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
    val onDownloadAndInstallUpdate: (String) -> Unit
)

@Composable
fun CockpitOverlay(
    state: CockpitUiState,
    cb: CockpitCallbacks,
    modifier: Modifier = Modifier
) {
    val speedKmh = state.speedKmh
    val speedLimitKmh = state.speedLimitKmh
    val carBearing = state.carBearing
    val upcomingSpeedSign = state.upcomingSpeedSign
    val currentLanes = state.currentLanes
    val nearbyIncident = state.nearbyIncident
    val isPeakHourActive = state.isPeakHourActive
    val isFloatingBubbleActive = state.isFloatingBubbleActive
    val currentRoadName = state.currentRoadName
    val offlineCacheStatus = state.offlineCacheStatus
    val downloadedOfflineRegions = state.downloadedOfflineRegions
    val offlineDownloadProgress = state.offlineDownloadProgress
    val safeDistanceMeters = state.safeDistanceMeters
    val turnText = state.turnText
    val nextStepDistText = state.nextStepDistText
    val routes = state.routes
    val selectedRouteIndex = state.selectedRouteIndex
    val cameraAlerts = state.cameraAlerts
    val nearestToll = state.nearestToll
    val pinnedLocation = state.pinnedLocation
    val aiReplyBanner = state.aiReplyBanner
    val settings = state.settings
    val latestRelease = state.latestRelease
    val updateStatusText = state.updateStatusText
    val isCheckingUpdate = state.isCheckingUpdate
    val isDownloadingUpdate = state.isDownloadingUpdate
    val downloadProgress = state.downloadProgress
    val isHudMode = state.isHudMode
    val isNavigating = state.isNavigating
    val isSimulating = state.isSimulating
    val simSpeedKmh = state.simSpeedKmh
    val isFollowGps = state.isFollowGps
    val isRerouting = state.isRerouting
    val isOffRoute = state.isOffRoute
    val audioMode = state.audioMode
    val voiceProfile = state.voiceProfile
    val searchResults = state.searchResults
    val recentSearches = state.recentSearches
    val isSearching = state.isSearching
    val onSearchQuery = cb.onSearchQuery
    val onSearchCategory = cb.onSearchCategory
    val onSelectDestination = cb.onSelectDestination
    val onSelectRouteIndex = cb.onSelectRouteIndex
    val onRouteToPin = cb.onRouteToPin
    val onClearPin = cb.onClearPin
    val onStartNavigationMode = cb.onStartNavigationMode
    val onPreviewRouteOverview = cb.onPreviewRouteOverview
    val onStopNavigationMode = cb.onStopNavigationMode
    val onStartVoiceCommand = cb.onStartVoiceCommand
    val onSubmitAiCommand = cb.onSubmitAiCommand
    val onDismissAiBanner = cb.onDismissAiBanner
    val onToggleSimulating = cb.onToggleSimulating
    val onChangeSimSpeed = cb.onChangeSimSpeed
    val onToggleHud = cb.onToggleHud
    val onToggleFollowGps = cb.onToggleFollowGps
    val onResetNorth = cb.onResetNorth
    val onZoomIn = cb.onZoomIn
    val onZoomOut = cb.onZoomOut
    val onCycleMapStyle = cb.onCycleMapStyle
    val onToggle3dPerspective = cb.onToggle3dPerspective
    val onCycleAudioMode = cb.onCycleAudioMode
    val onSelectVoiceProfile = cb.onSelectVoiceProfile
    val onTestVoice = cb.onTestVoice
    val onUpdateSettings = cb.onUpdateSettings
    val onCheckForUpdate = cb.onCheckForUpdate
    val onReportIncident = cb.onReportIncident
    val onConfirmIncident = cb.onConfirmIncident
    val onDismissIncident = cb.onDismissIncident
    val onToggleFloatingBubble = cb.onToggleFloatingBubble
    val onDownloadOfflineMap = cb.onDownloadOfflineMap
    val onDownloadPresetOfflineRegion = cb.onDownloadPresetOfflineRegion
    val onDeleteOfflineRegion = cb.onDeleteOfflineRegion
    val onRefreshOfflineRegions = cb.onRefreshOfflineRegions
    val onDownloadAndInstallUpdate = cb.onDownloadAndInstallUpdate

    val activeRoute = routes.getOrNull(selectedRouteIndex)
    val isOver = speedKmh > speedLimitKmh + settings.speedWarningMargin
    var showSettingsSheet by remember { mutableStateOf(false) }
    var activeSettingsTab by remember { mutableStateOf(SettingsTab.ALERTS) }
    var showRouteDetailsSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var showReportSheet by remember { mutableStateOf(false) }
    var aiInputText by remember { mutableStateOf("") }

    LaunchedEffect(aiInputText, showAiSheet) {
        val q = aiInputText.trim()
        if (showAiSheet && q.length >= 2 && !q.endsWith("?")) {
            delay(250L)
            onSearchQuery(q)
        }
    }

    if (isHudMode) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { onToggleHud() }
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.graphicsLayer { scaleX = -1f },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("CHẾ ĐỘ KÍNH LÁI HUD (CHẠM ĐỂ THOÁT)", color = Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (isOffRoute) {
                    Text("🔄 ĐANG TÍNH LẠI ĐƯỜNG ĐI", color = Color(0xFFEF4444), fontSize = 18.sp, fontWeight = FontWeight.Black)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "$speedKmh",
                            color = if (isOver) Color(0xFFEF4444) else Color(0xFF38BDF8),
                            fontSize = 72.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text("KM/H · Cự ly ≥ ${safeDistanceMeters}m", color = Color(0xFF94A3B8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .background(Color.Black, CircleShape)
                            .border(6.dp, Color.Red, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$speedLimitKmh", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    }
                }
                Text("↑ $turnText", color = Color(0xFF34D399), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // TOP HUD
        Column(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xF0065F46), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(nextStepDistText, color = Color(0xFFA7F3D0), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        turnText,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF1D4ED8), RoundedCornerShape(10.dp))
                            .clickable { onStartVoiceCommand() }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("🎙️", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }

                }
            }

            if (currentLanes.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .background(Color(0xEE0F172A), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFF10B981), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Làn đường:", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    currentLanes.forEach { lane ->
                        val ind = lane.indications.firstOrNull() ?: "straight"
                        val arrow = when {
                            ind.contains("uturn") -> "↺"
                            ind.contains("slight left") -> "↖"
                            ind.contains("left") -> "↰"
                            ind.contains("slight right") -> "↗"
                            ind.contains("right") -> "↱"
                            else -> "↑"
                        }
                        Box(
                            modifier = Modifier
                                .background(
                                    if (lane.valid) Color(0xFF059669) else Color(0xFF1E293B),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                arrow,
                                color = if (lane.valid) Color.White else Color(0xFF64748B),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }

            // Speedometer + Speed Limit + Safe Following Distance
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .background(if (isOver) Color(0xFF7F1D1D) else Color(0xE60F172A), RoundedCornerShape(14.dp))
                            .border(2.dp, if (isOver) Color.Red else Color(0xFF334155), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("$speedKmh", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                        Text("KM/H", color = Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .background(Color.White, CircleShape)
                            .border(5.dp, Color.Red, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$speedLimitKmh", color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    }
                    Column(
                        modifier = Modifier
                            .background(Color(0xE60F172A), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("≥ ${safeDistanceMeters}m", color = Color(0xFF38BDF8), fontSize = 14.sp, fontWeight = FontWeight.Black)
                        Text("Cự ly", color = Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    if (upcomingSpeedSign != null && upcomingSpeedSign.point.speedLimitKmh > 0) {
                        val d = upcomingSpeedSign.distanceMeters
                        val dStr = if (d >= 1000) String.format("%.1fkm", d / 1000.0) else "${d}m"
                        Column(
                            modifier = Modifier
                                .background(Color(0xE678350F), RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFFFACC15), RoundedCornerShape(12.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("🛑 ${upcomingSpeedSign.point.speedLimitKmh}", color = Color(0xFFFACC15), fontSize = 14.sp, fontWeight = FontWeight.Black)
                            Text(dStr, color = Color(0xFFFDE68A), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xE60F172A), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                            .clickable { onToggle3dPerspective() }
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                    ) { Text(if (settings.is3dPerspective) "3D" else "2D", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    Box(
                        modifier = Modifier
                            .background(Color(0xE60F172A), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                            .clickable { onCycleMapStyle() }
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                    ) { Text("🗺️", fontSize = 12.sp) }
                    Box(
                        modifier = Modifier
                            .background(if (isFloatingBubbleActive) Color(0xFF0284C7) else Color(0xE60F172A), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                            .clickable { onToggleFloatingBubble() }
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                    ) { Text("🫧", fontSize = 12.sp) }
                    Box(
                        modifier = Modifier
                            .background(Color(0xE60F172A), RoundedCornerShape(10.dp))
                            .border(1.dp, if (audioMode != AudioMode.MUTE) Color(0xFF38BDF8) else Color(0xFF475569), RoundedCornerShape(10.dp))
                            .clickable { onCycleAudioMode() }
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                    ) { Text(if (audioMode == AudioMode.MUTE) "🔇" else "🔊", fontSize = 12.sp) }
                }
            }

            if (latestRelease?.hasUpdate == true) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xF20369A1), RoundedCornerShape(12.dp))
                        .clickable {
                            activeSettingsTab = SettingsTab.UPDATE
                            showSettingsSheet = true
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔄 Có bản cập nhật mới ${latestRelease.tagName} trên GitHub", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Cập nhật", color = Color(0xFFBAE6FD), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            if (!aiReplyBanner.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xF21E1B4B), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFF818CF8), RoundedCornerShape(12.dp))
                        .clickable { onDismissAiBanner() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🤖 $aiReplyBanner", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("✕", color = Color(0xFFA5B4FC), fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
                }
            }

            if (isOver) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xF2B91C1C), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        "🚨 VƯỢT TỐC ĐỘ CHO PHÉP ($speedKmh / $speedLimitKmh km/h)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (isOffRoute || isRerouting) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xF2DC2626), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        if (isRerouting) "🔄 Đi sai đường — Đang tính toán lại lộ trình..." else "⚠️ Đang đi lệch tuyến đường dẫn",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            cameraAlerts.forEach { alert ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (alert.point.category == SafetyCategory.BIEN_BAO) Color(0xEEB45309) else Color(0xEED97706), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(alert.point.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(
                        if (alert.distanceMeters >= 1000) String.format("%.1f km", alert.distanceMeters / 1000.0) else "${alert.distanceMeters} m",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }
            }

            if (isPeakHourActive && settings.peakHourRestrictions && settings.vehicleType != VehicleType.CAR) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xEE7C2D12), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        "⏰ Giờ cao điểm (${settings.vehicleType.label}): Chú ý tuyến cấm xe tải/khách",
                        color = Color(0xFFFED7AA),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (nearbyIncident != null) {
                val (inc, dist) = nearbyIncident
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xEE4C1D95), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFA78BFA), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${inc.emoji} ${inc.type} (${dist}m)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("${inc.confirmCount} người xác nhận", color = Color(0xFFDDD6FE), fontSize = 10.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .background(Color(0xFF059669), RoundedCornerShape(8.dp))
                                .clickable { onConfirmIncident(inc.id) }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) { Text("👍 Vẫn còn", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        Box(
                            modifier = Modifier
                                .background(Color(0xFFDC2626), RoundedCornerShape(8.dp))
                                .clickable { onDismissIncident(inc.id) }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) { Text("👎 Đã hết", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            if (settings.showTollAlerts && nearestToll != null) {
                val (toll, dist) = nearestToll
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xEE1E40AF), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("🚧 ${toll.name} (${toll.feeVnd})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(
                        if (dist >= 1000) String.format("%.1f km", dist / 1000.0) else "$dist m",
                        color = Color(0xFF93C5FD),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // COMPACT RIGHT-SIDE ZOOM + COMPASS + LOCATE (LEAVES CENTER MAP 100% OPEN)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = if (activeRoute != null || isSimulating) 130.dp else 72.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SmallFloatingButton("+", Color(0xE60F172A)) { onZoomIn() }
            SmallFloatingButton("-", Color(0xE60F172A)) { onZoomOut() }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(Color(0xE60F172A), CircleShape)
                    .border(1.dp, Color(0xFFF59E0B), CircleShape)
                    .clickable { onResetNorth() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "🧭",
                    fontSize = 17.sp,
                    modifier = Modifier.graphicsLayer { rotationZ = -carBearing.toFloat() }
                )
            }
            SmallFloatingButton("📍", if (isFollowGps) Color(0xFF2563EB) else Color(0xE60F172A)) { onToggleFollowGps() }
        }

        // BOTTOM AREA
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (pinnedLocation != null) {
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
                        Text("📌 Đã ghim vị trí trên bản đồ", color = Color(0xFFFBBF24), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(String.format("%.4f, %.4f", pinnedLocation.first, pinnedLocation.second), color = Color.White, fontSize = 11.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = onClearPin,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text("Xóa", color = Color.White, fontSize = 11.sp) }
                        Button(
                            onClick = {
                                showRouteDetailsSheet = false
                                showSettingsSheet = false
                                showAiSheet = false
                                onRouteToPin()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text("Dẫn đường", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            if (isSimulating) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xF00F172A), RoundedCornerShape(14.dp))
                        .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("🚗 Giả lập: $simSpeedKmh km/h", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Dừng giả lập", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onToggleSimulating() })
                    }
                    Slider(
                        value = simSpeedKmh.toFloat(),
                        onValueChange = { onChangeSimSpeed(it.toInt()) },
                        valueRange = 20f..130f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = Color(0xFF38BDF8))
                    )
                }
            }

            if (activeRoute != null) {
                val km = activeRoute.totalDistanceMeters / 1000.0
                val mins = (activeRoute.totalDurationSec / 60).coerceAtLeast(1)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xF20F172A), RoundedCornerShape(16.dp))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                activeRoute.destinationName,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                String.format("%.1f km · %d phút (%s)", km, mins, if (isNavigating) "Đang dẫn đường" else "Sẵn sàng"),
                                color = Color(0xFF34D399),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                                    .clickable { onPreviewRouteOverview() }
                                    .padding(horizontal = 9.dp, vertical = 7.dp)
                            ) { Text("🗺️ Tổng quan", color = Color(0xFF93C5FD), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            Box(
                                modifier = Modifier
                                    .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                                    .clickable { showRouteDetailsSheet = true }
                                    .padding(horizontal = 9.dp, vertical = 7.dp)
                            ) { Text("Chi tiết", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            Box(
                                modifier = Modifier
                                    .background(if (isNavigating) Color(0xFFDC2626) else Color(0xFF2563EB), RoundedCornerShape(10.dp))
                                    .clickable { if (isNavigating) onStopNavigationMode() else onStartNavigationMode() }
                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                            ) { Text(if (isNavigating) "Dừng" else "Bắt đầu", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            // COMPACT VIETMAP-STYLE BOTTOM DOCK (TÌM & AI · TÊN ĐƯỜNG · HUD · BÁO CÁO)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xF04F46E5), RoundedCornerShape(14.dp))
                            .clickable { showAiSheet = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) { Text("🤖 Tìm & AI", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    Box(
                        modifier = Modifier
                            .background(if (latestRelease?.hasUpdate == true) Color(0xFF0369A1) else Color(0xF00F172A), RoundedCornerShape(14.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
                            .clickable { showSettingsSheet = true }
                            .padding(horizontal = 11.dp, vertical = 10.dp)
                    ) { Text(if (latestRelease?.hasUpdate == true) "⚙️•" else "☰", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                        .background(Color(0xE60F172A), RoundedCornerShape(14.dp))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        currentRoadName,
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xF00F172A), RoundedCornerShape(14.dp))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
                            .clickable { onToggleHud() }
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) { Text("HUD", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    Box(
                        modifier = Modifier
                            .background(Color(0xF0B45309), RoundedCornerShape(14.dp))
                            .clickable { showReportSheet = true }
                            .padding(horizontal = 11.dp, vertical = 10.dp)
                    ) { Text("⚠️", fontSize = 13.sp) }
                }
            }
        }

        // UNIFIED AI ASSISTANT + NATIONWIDE SEARCH (TAP OUTSIDE TO MINIMIZE)
        if (showAiSheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showAiSheet = false }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .align(Alignment.TopCenter)
                        .background(Color(0xFA0F172A), RoundedCornerShape(20.dp))
                        .border(1.dp, Color(0xFF818CF8), RoundedCornerShape(20.dp))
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
                        Text("🤖 Trợ lý AI & Tìm đường toàn quốc", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Thu nhỏ", color = Color(0xFF94A3B8), fontSize = 12.sp,
                            modifier = Modifier.clickable { showAiSheet = false }.padding(4.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = aiInputText,
                            onValueChange = { aiInputText = it },
                            placeholder = { Text("Nhập địa điểm, tọa độ, hoặc hỏi AI...", fontSize = 12.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                if (aiInputText.isNotBlank()) {
                                    onSubmitAiCommand(aiInputText)
                                    aiInputText = ""
                                    showAiSheet = false
                                }
                            }),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF818CF8),
                                unfocusedBorderColor = Color(0xFF475569)
                            )
                        )
                        Button(
                            onClick = {
                                showAiSheet = false
                                onStartVoiceCommand()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) { Text("🎙️", color = Color.White, fontSize = 14.sp) }
                        Button(
                            onClick = {
                                if (aiInputText.isNotBlank()) {
                                    onSubmitAiCommand(aiInputText)
                                    aiInputText = ""
                                    showAiSheet = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) { Text(if (isSearching) "..." else "Đi", color = Color.White, fontSize = 12.sp) }
                    }

                    // Lệnh AI nhanh
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Phía trước có camera không?",
                            "Giới hạn tốc độ hiện tại?",
                            "Trạm thu phí phía trước?",
                            "Tránh trạm thu phí"
                        ).forEach { prompt ->
                            Box(
                                modifier = Modifier
                                    .background(Color(0xFF1E1B4B), RoundedCornerShape(8.dp))
                                    .border(1.dp, Color(0xFF4F46E5), RoundedCornerShape(8.dp))
                                    .clickable {
                                        onSubmitAiCommand(prompt)
                                        showAiSheet = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(prompt, color = Color(0xFFC7D2FE), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Danh mục tìm kiếm nhanh quanh xe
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
                                    .clickable { onSearchCategory(tag, lbl) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text(chipText, color = Color(0xFFA7F3D0), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }

                    // Điểm đến nhanh toàn quốc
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
                                        onSelectDestination(preset)
                                        showAiSheet = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text(preset.name, color = Color(0xFF93C5FD), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }

                    if (aiInputText.isBlank() && searchResults.isEmpty() && recentSearches.isNotEmpty()) {
                        Text("Tìm gần đây:", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        LazyColumn(modifier = Modifier.heightIn(max = 140.dp)) {
                            items(recentSearches) { place ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectDestination(place)
                                            showAiSheet = false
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
                        LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                            items(searchResults) { place ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectDestination(place)
                                            showAiSheet = false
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

        // COMMUNITY INCIDENT REPORT MODAL
        if (showReportSheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showReportSheet = false }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                        .background(Color(0xFA0F172A), RoundedCornerShape(20.dp))
                        .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(20.dp))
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
                        Text("⚠️ Báo cáo sự cố giao thông", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Đóng", color = Color(0xFF94A3B8), fontSize = 13.sp,
                            modifier = Modifier.clickable { showReportSheet = false }.padding(4.dp))
                    }
                    listOf(
                        listOf("🚗" to "Kẹt xe", "💥" to "Tai nạn", "🚧" to "Thi công"),
                        listOf("⚠️" to "Vật cản", "🌊" to "Đường ngập", "👮" to "CSGT / Cam")
                    ).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { (emoji, label) ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                                        .clickable {
                                            onReportIncident(label, emoji)
                                            showReportSheet = false
                                        }
                                        .padding(vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(emoji, fontSize = 22.sp)
                                    Spacer(Modifier.height(4.dp))
                                    Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // ROUTE DETAILS & ALTERNATIVE ROUTES SHEET
        if (showRouteDetailsSheet && activeRoute != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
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
                    Text("🗺️ Tuyến đường & Chi tiết lộ trình", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Đóng", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { showRouteDetailsSheet = false }.padding(4.dp))
                }

                routes.forEachIndexed { idx, r ->
                    val isSel = idx == selectedRouteIndex
                    val km = r.totalDistanceMeters / 1000.0
                    val mins = (r.totalDurationSec / 60).coerceAtLeast(1)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSel) Color(0xFF1E3A8A) else Color(0xFF1E293B), RoundedCornerShape(12.dp))
                            .border(1.dp, if (isSel) Color(0xFF60A5FA) else Color(0xFF334155), RoundedCornerShape(12.dp))
                            .clickable { onSelectRouteIndex(idx) }
                            .padding(10.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(r.routeLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(String.format("%.1f km · %d phút", km, mins), color = Color(0xFF34D399), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("Qua: ${r.summaryRoads}", color = Color(0xFFCBD5E1), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Text("Chi tiết từng chặng rẽ (${activeRoute.steps.size} chặng):", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                    itemsIndexed(activeRoute.steps) { idx, st ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${idx + 1}. ${st.instruction}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text("Tốc độ thực: ${st.speedLimitKmh} km/h", color = Color(0xFFFBBF24), fontSize = 10.sp)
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

                Button(
                    onClick = {
                        showRouteDetailsSheet = false
                        onStartNavigationMode()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text("🧭 Bắt đầu dẫn đường tuyến này", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 5-TAB SETTINGS MODAL
        if (showSettingsSheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 580.dp)
                    .align(Alignment.Center)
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
                        modifier = Modifier.clickable { showSettingsSheet = false }.padding(4.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SettingsTab.entries.forEach { tab ->
                        Box(
                            modifier = Modifier
                                .background(if (activeSettingsTab == tab) Color(0xFF2563EB) else Color(0xFF1E293B), RoundedCornerShape(10.dp))
                                .clickable {
                                    activeSettingsTab = tab
                                    if (tab == SettingsTab.NAV) onRefreshOfflineRegions()
                                }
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
                            SettingsSwitchRow("🔔 Âm ding khi đến camera", settings.dingOnAlert) {
                                onUpdateSettings(settings.copy(dingOnAlert = !settings.dingOnAlert))
                            }
                            SettingsSwitchRow("📷 Chỉ hiển thị & báo Camera toàn quốc", settings.showCameraLayer) {
                                onUpdateSettings(settings.copy(showCameraLayer = !settings.showCameraLayer))
                            }
                            SettingsSwitchRow("🚧 Thông báo trạm thu phí & giá vé", settings.showTollAlerts) {
                                onUpdateSettings(settings.copy(showTollAlerts = !settings.showTollAlerts))
                            }
                            OptionChipRow(
                                title = "Ngưỡng báo quá tốc độ:",
                                options = listOf(0 to "+0", 3 to "+3", 5 to "+5"),
                                selected = settings.speedWarningMargin
                            ) { onUpdateSettings(settings.copy(speedWarningMargin = it)) }

                            OptionChipRow(
                                title = "Loại xe (Thông tư 38/2024):",
                                options = VehicleType.entries.map { it to it.label },
                                selected = settings.vehicleType
                            ) { onUpdateSettings(settings.copy(vehicleType = it)) }

                            SettingsSwitchRow("⏰ Cảnh báo cấm theo giờ cao điểm", settings.peakHourRestrictions) {
                                onUpdateSettings(settings.copy(peakHourRestrictions = !settings.peakHourRestrictions))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Giọng đọc trợ lý:", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                                Text("▶ Nghe thử", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { onTestVoice() }.padding(4.dp))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                VoiceProfile.entries.forEach { vp ->
                                    Box(
                                        modifier = Modifier
                                            .background(if (voiceProfile == vp) Color(0xFF2563EB) else Color(0xFF1E293B), RoundedCornerShape(8.dp))
                                            .clickable { onSelectVoiceProfile(vp) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) { Text(vp.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                }
                            }
                        }

                        SettingsTab.NAV -> {
                            OptionChipRow(
                                title = "Chế độ bản đồ:",
                                options = MapStyleMode.entries.map { it to it.label },
                                selected = settings.mapStyleMode
                            ) { onUpdateSettings(settings.copy(mapStyleMode = it)) }

                            SettingsSwitchRow("🏙️ Góc nhìn 3D nghiêng khi lái xe", settings.is3dPerspective) {
                                onUpdateSettings(settings.copy(is3dPerspective = !settings.is3dPerspective))
                            }

                            OptionChipRow(
                                title = "Đọc ngã rẽ tiếp theo:",
                                options = listOf(20 to "20m", 50 to "50m"),
                                selected = settings.turnAnnounceMeters
                            ) { onUpdateSettings(settings.copy(turnAnnounceMeters = it)) }

                            OptionChipRow(
                                title = "Độ nhạy tính lại tuyến:",
                                options = RerouteSensitivity.entries.map { it to it.label },
                                selected = settings.rerouteSensitivity
                            ) { onUpdateSettings(settings.copy(rerouteSensitivity = it)) }

                            OptionChipRow(
                                title = "Màu đường dẫn đường:",
                                options = RouteLineColorMode.entries.map { it to it.label },
                                selected = settings.routeLineColorMode
                            ) { onUpdateSettings(settings.copy(routeLineColorMode = it)) }

                            SettingsSwitchRow("🎯 Chế độ tập trung dẫn đường", settings.focusNavigationMode) {
                                onUpdateSettings(settings.copy(focusNavigationMode = !settings.focusNavigationMode))
                            }
                            SettingsSwitchRow("🛣️ Tránh trạm thu phí (BOT)", settings.avoidTolls) {
                                onUpdateSettings(settings.copy(avoidTolls = !settings.avoidTolls))
                            }
                            SettingsSwitchRow("🚫 Tránh đường cao tốc", settings.avoidMotorways) {
                                onUpdateSettings(settings.copy(avoidMotorways = !settings.avoidMotorways))
                            }
                            SettingsSwitchRow("🚦 Lớp bản đồ giao thông 3 màu", settings.showTrafficLayer) {
                                onUpdateSettings(settings.copy(showTrafficLayer = !settings.showTrafficLayer))
                            }
                            HorizontalDivider(color = Color(0xFF1E293B))
                            Text("📴 Bản đồ Ngoại tuyến (Offline)", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            SettingsSwitchRow("📴 Chế độ Ngoại tuyến (dùng bản đồ đã lưu)", settings.offlineModeEnabled) {
                                onUpdateSettings(settings.copy(offlineModeEnabled = !settings.offlineModeEnabled))
                            }
                            SettingsSwitchRow("💾 Tự động lưu cache tuyến đang đi", settings.autoCacheRouteTiles) {
                                onUpdateSettings(settings.copy(autoCacheRouteTiles = !settings.autoCacheRouteTiles))
                            }
                            Button(
                                onClick = onDownloadOfflineMap,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0369A1))
                            ) {
                                Text("🗺️ Tải bản đồ quanh xe hiện tại (~25 km)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            if (offlineDownloadProgress in 1..99) {
                                LinearProgressIndicator(
                                    progress = { offlineDownloadProgress / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color(0xFF34D399)
                                )
                            }
                            if (!offlineCacheStatus.isNullOrBlank()) {
                                Text(offlineCacheStatus, color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text("Tải nhanh vùng tỉnh/thành:", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OfflineMapManager.presetRegions.forEach { reg ->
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
                                            modifier = Modifier.clickable { onDownloadPresetOfflineRegion(reg) }.padding(4.dp)
                                        )
                                    }
                                }
                            }
                            if (downloadedOfflineRegions.isNotEmpty()) {
                                Text("Vùng đã lưu trên máy (${downloadedOfflineRegions.size}):", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    downloadedOfflineRegions.forEach { dr ->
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
                                                modifier = Modifier.clickable { onDeleteOfflineRegion(dr.id) }.padding(4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        SettingsTab.AI_GPS -> {
                            SettingsSwitchRow("🛰️ Giảm độ trễ GPS bằng AI", settings.aiGpsLatencyReduction) {
                                onUpdateSettings(settings.copy(aiGpsLatencyReduction = !settings.aiGpsLatencyReduction))
                            }
                            SettingsSwitchRow("🧠 Khử nhiễu GPS bằng AI (Kalman)", settings.aiGpsDenoise) {
                                onUpdateSettings(settings.copy(aiGpsDenoise = !settings.aiGpsDenoise))
                            }
                            Column {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Hiệu chỉnh tốc độ GPS:", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                                    Text("+${settings.gpsSpeedOffsetKmh} km/h", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Slider(
                                    value = settings.gpsSpeedOffsetKmh.toFloat(),
                                    onValueChange = { onUpdateSettings(settings.copy(gpsSpeedOffsetKmh = it.toInt())) },
                                    valueRange = 0f..10f,
                                    steps = 9,
                                    colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = Color(0xFF38BDF8))
                                )
                            }
                            SettingsSwitchRow("🤖 Hiển thị bong bóng AI nổi", settings.showFloatingAiBubble) {
                                onUpdateSettings(settings.copy(showFloatingAiBubble = !settings.showFloatingAiBubble))
                            }
                            SettingsSwitchRow("🚗 Giả lập di chuyển (Kiểm tra)", isSimulating, onToggleSimulating)
                            SettingsSwitchRow("📝 Lưu lịch sử di chuyển", settings.saveTripHistory) {
                                onUpdateSettings(settings.copy(saveTripHistory = !settings.saveTripHistory))
                            }
                        }

                        SettingsTab.AUTO_OTHER -> {
                            SettingsSwitchRow("🫧 Bong bóng tốc độ nổi (đè lên Google Maps)", isFloatingBubbleActive) {
                                onToggleFloatingBubble()
                            }
                            SettingsSwitchRow("🚘 Cho phép kết nối Android Auto", settings.allowAndroidAuto) {
                                onUpdateSettings(settings.copy(allowAndroidAuto = !settings.allowAndroidAuto))
                            }
                            OptionChipRow(
                                title = "Vị trí cảnh báo Auto:",
                                options = listOf(false to "Bên trái", true to "Bên phải"),
                                selected = settings.alertSideRight
                            ) { onUpdateSettings(settings.copy(alertSideRight = it)) }
                            SettingsSwitchRow("⚡ Trạm sạc EV & Cây xăng", settings.showEvStations) {
                                onUpdateSettings(settings.copy(showEvStations = !settings.showEvStations))
                            }
                            SettingsSwitchRow("🚙 Chế độ đi theo đoàn", settings.isConvoyEnabled) {
                                onUpdateSettings(settings.copy(isConvoyEnabled = !settings.isConvoyEnabled))
                            }
                            Button(
                                onClick = { onUpdateSettings(AppSettings()) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155))
                            ) {
                                Text("↺ Đặt lại mặc định", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        SettingsTab.UPDATE -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("📱 Thông tin phiên bản hiện tại", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("Phiên bản: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", color = Color.White, fontSize = 12.sp)
                                Text("Gói ứng dụng: ${BuildConfig.APPLICATION_ID}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                Text("Nguồn cập nhật: GitHub Releases (OTA qua mạng)", color = Color(0xFF34D399), fontSize = 11.sp)
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF1E293B), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("✨ Thông tin cập nhật thêm", color = Color(0xFFFBBF24), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                val notes = latestRelease?.changelog ?: """
                                    • Nâng cấp bản đồ 3 chế độ (3D Sáng, Ban đêm, Vệ tinh) & nút 2D/3D, Zoom +/-
                                    • Sửa tìm đường toàn quốc tức thì (hỗ trợ gõ không dấu)
                                    • Sửa chế độ giả lập di chuyển mượt kèm tuyến dự phòng
                                    • Tốc độ thực Thông tư 38/2024 & cự ly an toàn 35m–100m
                                    • Trợ lý AI & tìm đường giọng nói, cập nhật OTA qua GitHub
                                """.trimIndent()
                                Text(notes, color = Color(0xFFCBD5E1), fontSize = 11.sp)
                            }

                            if (!updateStatusText.isNullOrBlank()) {
                                Text(updateStatusText, color = Color(0xFF93C5FD), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }

                            if (isDownloadingUpdate) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Đang tải bản cập nhật: ${(downloadProgress * 100).toInt()}%", color = Color(0xFF34D399), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    LinearProgressIndicator(
                                        progress = { downloadProgress },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = Color(0xFF34D399)
                                    )
                                }
                            }

                            Button(
                                onClick = onCheckForUpdate,
                                enabled = !isCheckingUpdate && !isDownloadingUpdate,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                            ) {
                                Text(
                                    if (isCheckingUpdate) "⏳ Đang kiểm tra GitHub..." else "🔍 Kiểm tra cập nhật từ GitHub",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (latestRelease != null && latestRelease.hasUpdate) {
                                Button(
                                    onClick = { onDownloadAndInstallUpdate(latestRelease.downloadUrl) },
                                    enabled = !isDownloadingUpdate,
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
                    }
                }
            }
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
