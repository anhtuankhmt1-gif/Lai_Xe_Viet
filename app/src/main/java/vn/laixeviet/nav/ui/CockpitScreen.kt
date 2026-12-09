package vn.laixeviet.nav.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.laixeviet.nav.engine.ConeAlert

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
    locationLabel: String,
    speedKmh: Int,
    speedLimitKmh: Int,
    safetyScore: Int,
    turnText: String,
    alerts: List<ConeAlert>,
    isHudMode: Boolean,
    isConvoyEnabled: Boolean,
    showEvStations: Boolean,
    showTrafficLayer: Boolean,
    isLiveGpsEnabled: Boolean,
    isLaneDrifting: Boolean,
    convoyMembers: List<ConvoyMember>,
    evStations: List<EvStation>,
    onToggleHud: () -> Unit,
    onToggleConvoy: () -> Unit,
    onToggleEv: () -> Unit,
    onToggleTraffic: () -> Unit,
    onToggleLiveGps: () -> Unit,
    onToggleLaneDrift: () -> Unit,
    onAdjustSpeed: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isOver = speedKmh >= speedLimitKmh + 3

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
                Text(
                    "CHẾ ĐỘ KÍNH LÁI HUD (CHẠM ĐỂ THOÁT)",
                    color = Color(0xFF64748B),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                if (isLaneDrifting) {
                    Text(
                        "⚠️ CẢNH BÁO LỆCH LÀN ĐƯỜNG",
                        color = Color(0xFFEF4444),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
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

    Box(modifier = modifier.fillMaxSize().padding(12.dp)) {
        Column(
            modifier = Modifier.align(Alignment.TopStart),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .background(if (isOver) Color(0xFF7F1D1D) else Color(0xE60F172A), RoundedCornerShape(16.dp))
                        .border(2.dp, if (isOver) Color.Red else Color(0xFF334155), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("$speedKmh", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Black)
                    Text("KM/H", color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(Color.White, CircleShape)
                        .border(5.dp, Color.Red, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("$speedLimitKmh", color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Black)
                }
            }

            Row(
                modifier = Modifier
                    .background(Color(0xE60F172A), RoundedCornerShape(12.dp))
                    .border(1.dp, scoreColor, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("An toàn:", color = Color(0xFFCBD5E1), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("$safetyScore/100", color = scoreColor, fontSize = 13.sp, fontWeight = FontWeight.Black)
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .background(Color(0xEE047857), RoundedCornerShape(16.dp))
                .padding(12.dp)
                .widthIn(max = 210.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(locationLabel, color = Color(0xFFA7F3D0), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(turnText, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isLaneDrifting) {
                Row(
                    modifier = Modifier
                        .background(Color(0xF2DC2626), RoundedCornerShape(12.dp))
                        .border(1.5.dp, Color.White, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        "⚠️ CẢNH BÁO LỆCH LÀN ĐƯỜNG (LDWS)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            if (isOver) {
                Row(
                    modifier = Modifier
                        .background(Color(0xF2B91C1C), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        "🚨 VƯỢT TỐC ĐỘ CHO PHÉP ($speedKmh / $speedLimitKmh km/h)",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (isConvoyEnabled) {
                Row(
                    modifier = Modifier
                        .background(Color(0xE61E3A8A), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    convoyMembers.forEach { member ->
                        Text(
                            "${member.name} (-${member.distanceBehindMeters}m)",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (showEvStations && evStations.isNotEmpty()) {
                val nearest = evStations.first()
                Row(
                    modifier = Modifier
                        .background(Color(0xE6065F46), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        "⚡ ${nearest.name} (${nearest.powerLabel})",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            alerts.forEach { alert ->
                Row(
                    modifier = Modifier
                        .background(Color(0xEED97706), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(alert.point.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("${alert.distanceMeters} m", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onToggleLiveGps,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLiveGpsEnabled) Color(0xFF0284C7) else Color(0xFF334155)
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) { Text(if (isLiveGpsEnabled) "GPS: BẬT" else "GPS: TẮT", fontSize = 10.sp, color = Color.White) }

                Button(
                    onClick = onToggleTraffic,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showTrafficLayer) Color(0xFF059669) else Color(0xFF334155)
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) { Text("Giao thông", fontSize = 10.sp, color = Color.White) }

                Button(
                    onClick = onToggleLaneDrift,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLaneDrifting) Color(0xFFDC2626) else Color(0xFF334155)
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) { Text("Lệch làn", fontSize = 10.sp, color = Color.White) }

                Button(
                    onClick = onToggleHud,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) { Text("HUD", fontSize = 10.sp, color = Color.White) }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onToggleConvoy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConvoyEnabled) Color(0xFF2563EB) else Color(0xFF334155)
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) { Text("Đoàn xe", fontSize = 11.sp, color = Color.White) }

                Button(
                    onClick = onToggleEv,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showEvStations) Color(0xFF059669) else Color(0xFF334155)
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) { Text("Trạm EV", fontSize = 11.sp, color = Color.White) }

                Button(
                    onClick = { onAdjustSpeed(-5) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) { Text("-5", fontSize = 11.sp, color = Color.White) }

                Button(
                    onClick = { onAdjustSpeed(5) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) { Text("+5", fontSize = 11.sp, color = Color.White) }
            }
        }
    }
}
