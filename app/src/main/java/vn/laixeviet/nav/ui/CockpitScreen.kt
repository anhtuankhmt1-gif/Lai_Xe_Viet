package vn.laixeviet.nav.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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

@Composable
fun CockpitOverlay(
    speedKmh: Int,
    speedLimitKmh: Int,
    safeDistanceMeters: Int,
    turnText: String,
    nextStepDistText: String,
    routes: List<NavRoute>,
    selectedRouteIndex: Int,
    cameraAlerts: List<ConeAlert>,
    nearestToll: Pair<TollBooth, Int>?,
    pinnedLocation: Pair<Double, Double>?,
    aiReplyBanner: String?,
    settings: AppSettings,
    latestRelease: ReleaseInfo?,
    updateStatusText: String?,
    isCheckingUpdate: Boolean,
    isDownloadingUpdate: Boolean,
    downloadProgress: Float,
    isHudMode: Boolean,
    isNavigating: Boolean,
    isSimulating: Boolean,
    simSpeedKmh: Int,
    isFollowGps: Boolean,
    isRerouting: Boolean,
    isOffRoute: Boolean,
    audioMode: AudioMode,
    voiceProfile: VoiceProfile,
    searchResults: List<SearchPlace>,
    recentSearches: List<SearchPlace>,
    isSearching: Boolean,
    onSearchQuery: (String) -> Unit,
    onSearchCategory: (String, String) -> Unit,
    onSelectDestination: (SearchPlace) -> Unit,
    onSelectRouteIndex: (Int) -> Unit,
    onRouteToPin: () -> Unit,
    onClearPin: () -> Unit,
    onStartNavigationMode: () -> Unit,
    onStopNavigationMode: () -> Unit,
    onStartVoiceCommand: () -> Unit,
    onSubmitAiCommand: (String) -> Unit,
    onDismissAiBanner: () -> Unit,
    onToggleSimulating: () -> Unit,
    onChangeSimSpeed: (Int) -> Unit,
    onToggleHud: () -> Unit,
    onToggleFollowGps: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onCycleMapStyle: () -> Unit,
    onToggle3dPerspective: () -> Unit,
    onCycleAudioMode: () -> Unit,
    onSelectVoiceProfile: (VoiceProfile) -> Unit,
    onTestVoice: () -> Unit,
    onUpdateSettings: (AppSettings) -> Unit,
    onCheckForUpdate: () -> Unit,
    onDownloadAndInstallUpdate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeRoute = routes.getOrNull(selectedRouteIndex)
    val isOver = speedKmh > speedLimitKmh + settings.speedWarningMargin
    var showSearchSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var activeSettingsTab by remember { mutableStateOf(SettingsTab.ALERTS) }
    var showRouteDetailsSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var aiInputText by remember { mutableStateOf("") }

    LaunchedEffect(searchText, showSearchSheet) {
        if (showSearchSheet && searchText.trim().length >= 2) {
            delay(250L)
            onSearchQuery(searchText)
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
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF047857), RoundedCornerShape(10.dp))
                            .clickable { showSearchSheet = true }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("🔍 Tìm", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                }

                Box(
                    modifier = Modifier
                        .background(Color(0xE60F172A), RoundedCornerShape(12.dp))
                        .border(1.dp, if (audioMode != AudioMode.MUTE) Color(0xFF38BDF8) else Color(0xFF475569), RoundedCornerShape(12.dp))
                        .clickable { onCycleAudioMode() }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(audioMode.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                        .background(Color(0xEED97706), RoundedCornerShape(12.dp))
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

        // LEFT FLOATING MAP UPGRADE CONTROLS (2D/3D, Style, Zoom +/-)
        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmallFloatingButton(if (settings.is3dPerspective) "3D" else "2D", Color(0xE60F172A)) { onToggle3dPerspective() }
            SmallFloatingButton("🗺️", Color(0xE60F172A)) { onCycleMapStyle() }
            SmallFloatingButton("+", Color(0xE60F172A)) { onZoomIn() }
            SmallFloatingButton("-", Color(0xE60F172A)) { onZoomOut() }
        }

        // RIGHT FLOATING CONTROLS
        Column(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (settings.showFloatingAiBubble) {
                SmallFloatingButton("🤖", Color(0xFF4F46E5)) { showAiSheet = true }
            }
            SmallFloatingButton("📍", if (isFollowGps) Color(0xFF2563EB) else Color(0xE60F172A)) { onToggleFollowGps() }
            SmallFloatingButton("HUD", Color(0xE60F172A)) { onToggleHud() }
            SmallFloatingButton(
                if (latestRelease?.hasUpdate == true) "⚙️•" else "⚙️",
                if (latestRelease?.hasUpdate == true) Color(0xFF0369A1) else Color(0xE60F172A)
            ) { showSettingsSheet = true }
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
                                showSearchSheet = false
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xF20F172A), RoundedCornerShape(18.dp))
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(18.dp))
                    .clickable(enabled = activeRoute != null) { showRouteDetailsSheet = true }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val destTitle = activeRoute?.destinationName ?: "Chạm 🔍 Tìm đường hoặc 🎙️"
                    val kmText = if (activeRoute != null) {
                        val km = activeRoute.totalDistanceMeters / 1000.0
                        val mins = (activeRoute.totalDurationSec / 60).coerceAtLeast(1)
                        val statusTag = if (isNavigating) "Đang dẫn đường" else "Xem trước"
                        val altTag = if (routes.size > 1) " · ${routes.size} tuyến" else ""
                        String.format("%.1f km · %d phút (%s%s)", km, mins, statusTag, altTag)
                    } else {
                        "Bản đồ: ${settings.mapStyleMode.label}"
                    }
                    Text(destTitle, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(kmText, color = Color(0xFF34D399), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (isNavigating) {
                            onStopNavigationMode()
                        } else {
                            showSearchSheet = false
                            showRouteDetailsSheet = false
                            showSettingsSheet = false
                            showAiSheet = false
                            onStartNavigationMode()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isNavigating) Color(0xFFDC2626) else Color(0xFF2563EB)
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(if (isNavigating) "Dừng" else "Dẫn đường", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // AI ASSISTANT MODAL
        if (showAiSheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .align(Alignment.Center)
                    .background(Color(0xFA0F172A), RoundedCornerShape(20.dp))
                    .border(1.dp, Color(0xFF818CF8), RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🤖 Trợ lý AI Lái Xe Việt", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Đóng", color = Color(0xFF94A3B8), fontSize = 13.sp, modifier = Modifier.clickable { showAiSheet = false }.padding(4.dp))
                }
                Button(
                    onClick = {
                        showAiSheet = false
                        onStartVoiceCommand()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
                ) {
                    Text("🎙️ Nói lệnh tìm đường hoặc hỏi AI", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = aiInputText,
                        onValueChange = { aiInputText = it },
                        placeholder = { Text("Hoặc nhập lệnh: Tìm đường đi Đà Lạt...", fontSize = 12.sp) },
                        singleLine = true,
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
                            if (aiInputText.isNotBlank()) {
                                onSubmitAiCommand(aiInputText)
                                aiInputText = ""
                                showAiSheet = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) { Text("Gửi", color = Color.White, fontSize = 12.sp) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Tìm đường đi Nha Trang",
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

        // NATIONWIDE SEARCH MODAL (WITH IME PADDING & INSTANT LOCAL + ONLINE SEARCH)
        if (showSearchSheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .align(Alignment.TopCenter)
                    .background(Color(0xFA0F172A), RoundedCornerShape(18.dp))
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tìm đường toàn quốc (63 tỉnh/thành)", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Đóng", color = Color(0xFF94A3B8), fontSize = 13.sp, modifier = Modifier.clickable { showSearchSheet = false }.padding(4.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        placeholder = { Text("Nhập địa danh, đường, tỉnh...", fontSize = 13.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchQuery(searchText) }),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF3B82F6),
                            unfocusedBorderColor = Color(0xFF475569)
                        )
                    )
                    Button(
                        onClick = {
                            showSearchSheet = false
                            onStartVoiceCommand()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) { Text("🎙️", color = Color.White, fontSize = 14.sp) }
                    Button(
                        onClick = { onSearchQuery(searchText) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) { Text(if (isSearching) "..." else "Tìm", color = Color.White, fontSize = 12.sp) }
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
                        SearchPlace("Cần Thơ", 10.0370, 105.7880, "Miền Tây"),
                        SearchPlace("Hải Phòng", 20.8650, 106.6830, "Miền Bắc")
                    ).forEach { preset ->
                        Box(
                            modifier = Modifier
                                .background(Color(0xFF1E293B), RoundedCornerShape(8.dp))
                                .clickable {
                                    onSelectDestination(preset)
                                    showSearchSheet = false
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text(preset.name, color = Color(0xFF93C5FD), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }

                // Danh mục tìm kiếm nhanh quanh xe (học hỏi Google Maps & Vietmap Live)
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

                if (searchText.isBlank() && searchResults.isEmpty() && recentSearches.isNotEmpty()) {
                    Text("Tìm gần đây:", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    LazyColumn(modifier = Modifier.heightIn(max = 150.dp)) {
                        items(recentSearches) { place ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectDestination(place)
                                        showSearchSheet = false
                                    }
                                    .padding(vertical = 7.dp, horizontal = 6.dp)
                            ) {
                                Text("🕒 ${place.name}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                if (place.subtitle.isNotBlank()) Text(place.subtitle, color = Color(0xFF94A3B8), fontSize = 11.sp)
                            }
                            HorizontalDivider(color = Color(0xFF1E293B))
                        }
                    }
                }

                if (isSearching && searchResults.isEmpty()) {
                    Text("⏳ Đang tìm kiếm địa điểm toàn quốc...", color = Color(0xFF93C5FD), fontSize = 12.sp)
                } else if (searchText.trim().length >= 2 && !isSearching && searchResults.isEmpty()) {
                    Text("Không tìm thấy địa điểm khớp. Hãy thử tên tỉnh/thành hoặc bấm gợi ý phía trên.", color = Color(0xFFFBBF24), fontSize = 12.sp)
                }

                if (searchResults.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(searchResults) { place ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectDestination(place)
                                        showSearchSheet = false
                                    }
                                    .padding(vertical = 8.dp, horizontal = 6.dp)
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
                                .clickable { activeSettingsTab = tab }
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
