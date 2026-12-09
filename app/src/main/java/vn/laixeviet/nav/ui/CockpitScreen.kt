package vn.laixeviet.nav.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.laixeviet.nav.engine.ConeAlert
import vn.laixeviet.nav.engine.NavRoute
import vn.laixeviet.nav.engine.SearchPlace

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

@Composable
fun CockpitOverlay(
    speedKmh: Int,
    speedLimitKmh: Int,
    safetyScore: Int,
    turnText: String,
    nextStepDistText: String,
    activeRoute: NavRoute?,
    alerts: List<ConeAlert>,
    isHudMode: Boolean,
    isSimulating: Boolean,
    isConvoyEnabled: Boolean,
    showEvStations: Boolean,
    showTrafficLayer: Boolean,
    isLaneDrifting: Boolean,
    searchResults: List<SearchPlace>,
    isSearching: Boolean,
    onSearchQuery: (String) -> Unit,
    onSelectDestination: (SearchPlace) -> Unit,
    onToggleSimulation: () -> Unit,
    onToggleHud: () -> Unit,
    onToggleConvoy: () -> Unit,
    onToggleEv: () -> Unit,
    onToggleTraffic: () -> Unit,
    onRecenterGps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOver = speedKmh >= speedLimitKmh + 3
    var showSearchSheet by remember { mutableStateOf(false) }
    var showLayersMenu by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }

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
                if (isLaneDrifting) {
                    Text("⚠️ CẢNH BÁO LỆCH LÀN / LỆCH TUYẾN", color = Color(0xFFEF4444), fontSize = 18.sp, fontWeight = FontWeight.Black)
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
                        Text("KM/H", color = Color(0xFF94A3B8), fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
                Text("Điểm an toàn: $safetyScore/100", color = Color(0xFFFBBF24), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    val scoreColor = when {
        safetyScore >= 85 -> Color(0xFF10B981)
        safetyScore >= 60 -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // TOP: Turn-by-turn Banner + Speed & Limit cleanly stacked (zero overlap!)
        Column(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Turn-by-turn banner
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
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(Color(0xFF047857), RoundedCornerShape(10.dp))
                        .clickable { showSearchSheet = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("🔍 Tìm đường", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Speedometer + Speed Limit + Safety Score row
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
                }

                Column(
                    modifier = Modifier
                        .background(Color(0xE60F172A), RoundedCornerShape(12.dp))
                        .border(1.dp, scoreColor, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text("Điểm an toàn", color = Color(0xFF94A3B8), fontSize = 10.sp)
                    Text("$safetyScore / 100", color = scoreColor, fontSize = 13.sp, fontWeight = FontWeight.Black)
                }
            }

            // Automatic alerts (Speeding, Lane/Route Drift, Forward Cone Camera)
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

            if (isLaneDrifting) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xF2DC2626), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        "⚠️ CẢNH BÁO LỆCH LÀN / LỆCH TUYẾN ĐƯỜNG",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            alerts.forEach { alert ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xEED97706), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(alert.point.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("${alert.distanceMeters} m", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }
            }
        }

        // RIGHT FLOATING QUICK CONTROLS: Recenter GPS, HUD, Layers
        Column(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmallFloatingButton("📍", Color(0xE60F172A)) { onRecenterGps() }
            SmallFloatingButton("HUD", Color(0xE60F172A)) { onToggleHud() }
            SmallFloatingButton("Lớp", if (showLayersMenu) Color(0xFF2563EB) else Color(0xE60F172A)) {
                showLayersMenu = !showLayersMenu
            }
        }

        if (showLayersMenu) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 56.dp)
                    .background(Color(0xF50F172A), RoundedCornerShape(14.dp))
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LayerToggleRow("🚦 Giao thông", showTrafficLayer, onToggleTraffic)
                LayerToggleRow("⚡ Trạm EV / Xăng", showEvStations, onToggleEv)
                LayerToggleRow("🚙 Đi theo đoàn", isConvoyEnabled, onToggleConvoy)
            }
        }

        // BOTTOM NAVIGATION TRIP BAR
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xF20F172A), RoundedCornerShape(18.dp))
                .border(1.dp, Color(0xFF334155), RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val destTitle = activeRoute?.destinationName ?: "Chưa chọn điểm đến"
                val kmText = if (activeRoute != null) {
                    val km = activeRoute.totalDistanceMeters / 1000.0
                    val mins = (activeRoute.totalDurationSec / 60).coerceAtLeast(1)
                    String.format("%.1f km · %d phút", km, mins)
                } else {
                    "Chạm 'Tìm đường' để dẫn đường"
                }
                Text(destTitle, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(kmText, color = Color(0xFF34D399), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onToggleSimulation,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSimulating) Color(0xFFDC2626) else Color(0xFF2563EB)
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(if (isSimulating) "Dừng" else "Dẫn đường", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // DESTINATION SEARCH MODAL
        if (showSearchSheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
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
                    Text("Tìm điểm đến tại Việt Nam", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Đóng",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { showSearchSheet = false }.padding(4.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        placeholder = { Text("VD: Nha Trang, Cam Ranh, Đà Lạt...", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF3B82F6),
                            unfocusedBorderColor = Color(0xFF475569)
                        )
                    )
                    Button(
                        onClick = { onSearchQuery(searchText) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) {
                        Text(if (isSearching) "..." else "Tìm", color = Color.White, fontSize = 12.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        SearchPlace("Nha Trang, Khánh Hòa", 12.2450, 109.1917),
                        SearchPlace("Cam Ranh, Khánh Hòa", 11.9980, 109.2150),
                        SearchPlace("Đà Lạt, Lâm Đồng", 11.9400, 108.4375)
                    ).forEach { preset ->
                        Box(
                            modifier = Modifier
                                .background(Color(0xFF1E293B), RoundedCornerShape(8.dp))
                                .clickable {
                                    onSelectDestination(preset)
                                    showSearchSheet = false
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(preset.name.substringBefore(","), color = Color(0xFF93C5FD), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (searchResults.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                        items(searchResults) { place ->
                            Text(
                                "📍 ${place.name}",
                                color = Color.White,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectDestination(place)
                                        showSearchSheet = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 6.dp)
                            )
                            HorizontalDivider(color = Color(0xFF1E293B))
                        }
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
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LayerToggleRow(label: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 12.sp)
        Text(
            if (enabled) "BẬT" else "TẮT",
            color = if (enabled) Color(0xFF34D399) else Color(0xFF64748B),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
