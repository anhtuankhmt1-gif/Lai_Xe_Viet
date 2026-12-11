package vn.laixeviet.nav.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import vn.laixeviet.nav.engine.SafetyCategory
import vn.laixeviet.nav.engine.SafetyPoint

enum class VietnamSignKind {
    SPEED_LIMIT_START,
    SPEED_LIMIT_END,
    RESIDENTIAL_START,
    RESIDENTIAL_END,
    NO_OVERTAKING_START,
    NO_OVERTAKING_END,
    SAFE_DISTANCE,
    SPEED_BUMP,
    RAILWAY_CROSSING,
    TUNNEL,
    TOLL_BOOTH,
    NO_ENTRY,
    CAMERA_PHAT_NGUOI,
    CAMERA_TOC_DO,
    CAMERA_DEN_DO,
    CAMERA_GIAO_THONG,
    GENERAL_WARNING
}

fun resolveVietnamSignKind(point: SafetyPoint): Pair<VietnamSignKind, String> {
    val t = point.title.lowercase()
    return when (point.category) {
        SafetyCategory.CAMERA_PHAT_NGUOI -> VietnamSignKind.CAMERA_PHAT_NGUOI to ""
        SafetyCategory.CAMERA_TOC_DO -> VietnamSignKind.CAMERA_TOC_DO to if (point.speedLimitKmh > 0) "${point.speedLimitKmh}" else ""
        SafetyCategory.CAMERA_DEN_DO -> VietnamSignKind.CAMERA_DEN_DO to ""
        SafetyCategory.CAMERA_GIAO_THONG -> VietnamSignKind.CAMERA_GIAO_THONG to ""
        SafetyCategory.BIEN_BAO -> when {
            ("hết" in t || "kết thúc" in t || "r.421" in t) && ("khu dân cư" in t || "khu đông dân cư" in t || "r.421" in t) ->
                VietnamSignKind.RESIDENTIAL_END to ""
            "khu dân cư" in t || "khu đông dân cư" in t || "r.420" in t ->
                VietnamSignKind.RESIDENTIAL_START to ""
            ("hết" in t || "kết thúc" in t || "dp.133" in t || "p.133" in t) && "cấm vượt" in t ->
                VietnamSignKind.NO_OVERTAKING_END to ""
            "cấm vượt" in t || "p.125" in t || "p.126" in t ->
                VietnamSignKind.NO_OVERTAKING_START to ""
            "đường cấm" in t || "cấm ô tô" in t || "p.102" in t || "p.103" in t ->
                VietnamSignKind.NO_ENTRY to ""
            "khoảng cách" in t || "cự ly" in t || "p.121" in t ->
                VietnamSignKind.SAFE_DISTANCE to if (point.speedLimitKmh > 0) "${point.speedLimitKmh}" else ""
            "gờ giảm tốc" in t || "w.221" in t ->
                VietnamSignKind.SPEED_BUMP to ""
            "đường sắt" in t || "w.210" in t ->
                VietnamSignKind.RAILWAY_CROSSING to ""
            "hầm" in t || "w.240" in t ->
                VietnamSignKind.TUNNEL to if (point.speedLimitKmh > 0) "${point.speedLimitKmh}" else ""
            "thu phí" in t || "bot" in t ->
                VietnamSignKind.TOLL_BOOTH to ""
            ("hết" in t || "kết thúc" in t || "dp.134" in t || "dp.135" in t) && point.speedLimitKmh > 0 ->
                VietnamSignKind.SPEED_LIMIT_END to "${point.speedLimitKmh}"
            point.speedLimitKmh > 0 ->
                VietnamSignKind.SPEED_LIMIT_START to "${point.speedLimitKmh}"
            else -> VietnamSignKind.GENERAL_WARNING to "!"
        }
    }
}

@Composable
fun VietnamTrafficSignIcon(
    kind: VietnamSignKind,
    valueText: String = "",
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) / 2f

        fun drawTextCentered(text: String, textColor: Int, textSizePx: Float, yOffset: Float = 0f) {
            drawContext.canvas.nativeCanvas.apply {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = textColor
                    textAlign = Paint.Align.CENTER
                    textSize = textSizePx
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val fm = p.fontMetrics
                val base = cy + yOffset - (fm.ascent + fm.descent) / 2f
                drawText(text, cx, base, p)
            }
        }

        fun drawDiagonalSlashes(color: Color = Color(0xFF334155)) {
            val sw = (w * 0.055f).coerceAtLeast(1.5f)
            val offsets = listOf(-0.24f, -0.08f, 0.08f, 0.24f)
            offsets.forEach { off ->
                val d = off * r
                drawLine(
                    color = color,
                    start = Offset(cx - r * 0.56f + d, cy + r * 0.56f + d * 0.4f),
                    end = Offset(cx + r * 0.56f + d, cy - r * 0.56f + d * 0.4f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
            }
        }

        fun drawWarningTriangle(): Path {
            val tri = Path().apply {
                moveTo(cx, cy - r * 0.85f)
                lineTo(cx + r * 0.84f, cy + r * 0.72f)
                lineTo(cx - r * 0.84f, cy + r * 0.72f)
                close()
            }
            drawPath(tri, Color(0xFFFACC15))
            drawPath(tri, Color(0xFFDC2626), style = Stroke(width = r * 0.16f, join = StrokeJoin.Round))
            return tri
        }

        when (kind) {
            VietnamSignKind.SPEED_LIMIT_START -> {
                drawCircle(Color.White, radius = r * 0.96f, center = Offset(cx, cy))
                drawCircle(
                    color = Color(0xFFDC2626),
                    radius = r * 0.84f,
                    center = Offset(cx, cy),
                    style = Stroke(width = r * 0.22f)
                )
                drawTextCentered(valueText.ifBlank { "50" }, android.graphics.Color.parseColor("#0F172A"), r * 0.78f)
            }

            VietnamSignKind.SPEED_LIMIT_END -> {
                drawCircle(Color.White, radius = r * 0.96f, center = Offset(cx, cy))
                drawCircle(
                    color = Color(0xFF334155),
                    radius = r * 0.90f,
                    center = Offset(cx, cy),
                    style = Stroke(width = r * 0.09f)
                )
                drawTextCentered(valueText.ifBlank { "50" }, android.graphics.Color.parseColor("#64748B"), r * 0.72f)
                drawDiagonalSlashes(Color(0xFF1E293B))
            }

            VietnamSignKind.RESIDENTIAL_START, VietnamSignKind.RESIDENTIAL_END -> {
                val rectW = w * 0.94f
                val rectH = h * 0.68f
                val left = (w - rectW) / 2f
                val top = (h - rectH) / 2f
                drawRoundRect(
                    color = Color(0xFF1D4ED8),
                    topLeft = Offset(left, top),
                    size = Size(rectW, rectH),
                    cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(left + w * 0.03f, top + w * 0.03f),
                    size = Size(rectW - w * 0.06f, rectH - w * 0.06f),
                    cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
                    style = Stroke(width = w * 0.04f)
                )
                val baseY = top + rectH * 0.78f
                drawRect(Color.White, Offset(left + rectW * 0.18f, baseY - rectH * 0.34f), Size(rectW * 0.18f, rectH * 0.34f))
                drawRect(Color.White, Offset(left + rectW * 0.42f, baseY - rectH * 0.48f), Size(rectW * 0.18f, rectH * 0.48f))
                val roof = Path().apply {
                    moveTo(left + rectW * 0.62f, baseY - rectH * 0.25f)
                    lineTo(left + rectW * 0.74f, baseY - rectH * 0.44f)
                    lineTo(left + rectW * 0.86f, baseY - rectH * 0.25f)
                    close()
                }
                drawPath(roof, Color.White)
                drawRect(Color.White, Offset(left + rectW * 0.64f, baseY - rectH * 0.26f), Size(rectW * 0.20f, rectH * 0.26f))

                if (kind == VietnamSignKind.RESIDENTIAL_END) {
                    drawLine(
                        color = Color(0xFFEF4444),
                        start = Offset(left + w * 0.07f, top + rectH - w * 0.07f),
                        end = Offset(left + rectW - w * 0.07f, top + w * 0.07f),
                        strokeWidth = w * 0.11f,
                        cap = StrokeCap.Round
                    )
                }
            }

            VietnamSignKind.NO_OVERTAKING_START -> {
                drawCircle(Color.White, radius = r * 0.96f, center = Offset(cx, cy))
                drawCircle(Color(0xFFDC2626), radius = r * 0.84f, center = Offset(cx, cy), style = Stroke(width = r * 0.20f))
                drawRoundRect(Color(0xFFDC2626), Offset(cx - r * 0.48f, cy - r * 0.22f), Size(r * 0.38f, r * 0.44f), CornerRadius(4f, 4f))
                drawRoundRect(Color(0xFF0F172A), Offset(cx + r * 0.10f, cy - r * 0.22f), Size(r * 0.38f, r * 0.44f), CornerRadius(4f, 4f))
            }

            VietnamSignKind.NO_OVERTAKING_END -> {
                drawCircle(Color.White, radius = r * 0.96f, center = Offset(cx, cy))
                drawCircle(Color(0xFF334155), radius = r * 0.90f, center = Offset(cx, cy), style = Stroke(width = r * 0.09f))
                drawRoundRect(Color(0xFF64748B), Offset(cx - r * 0.48f, cy - r * 0.22f), Size(r * 0.38f, r * 0.44f), CornerRadius(4f, 4f))
                drawRoundRect(Color(0xFF64748B), Offset(cx + r * 0.10f, cy - r * 0.22f), Size(r * 0.38f, r * 0.44f), CornerRadius(4f, 4f))
                drawDiagonalSlashes(Color(0xFF1E293B))
            }

            VietnamSignKind.SAFE_DISTANCE -> {
                drawCircle(Color.White, radius = r * 0.96f, center = Offset(cx, cy))
                drawCircle(Color(0xFFDC2626), radius = r * 0.84f, center = Offset(cx, cy), style = Stroke(width = r * 0.20f))
                drawRoundRect(Color(0xFF0F172A), Offset(cx - r * 0.50f, cy - r * 0.32f), Size(r * 0.32f, r * 0.26f), CornerRadius(3f, 3f))
                drawRoundRect(Color(0xFF0F172A), Offset(cx + r * 0.18f, cy - r * 0.32f), Size(r * 0.32f, r * 0.26f), CornerRadius(3f, 3f))
                drawLine(Color(0xFFDC2626), Offset(cx - r * 0.32f, cy + r * 0.08f), Offset(cx + r * 0.32f, cy + r * 0.08f), strokeWidth = r * 0.09f, cap = StrokeCap.Round)
                val distLabel = if (valueText.isNotBlank()) "${valueText}m" else "50m"
                drawTextCentered(distLabel, android.graphics.Color.parseColor("#0F172A"), r * 0.40f, yOffset = r * 0.38f)
            }

            VietnamSignKind.SPEED_BUMP -> {
                drawWarningTriangle()
                val bump = Path().apply {
                    moveTo(cx - r * 0.46f, cy + r * 0.46f)
                    quadraticTo(cx - r * 0.24f, cy + r * 0.08f, cx, cy + r * 0.46f)
                    quadraticTo(cx + r * 0.24f, cy + r * 0.08f, cx + r * 0.46f, cy + r * 0.46f)
                    close()
                }
                drawPath(bump, Color(0xFF0F172A))
            }

            VietnamSignKind.RAILWAY_CROSSING -> {
                drawWarningTriangle()
                val sw = r * 0.09f
                drawLine(Color(0xFF0F172A), Offset(cx - r * 0.36f, cy + r * 0.08f), Offset(cx + r * 0.36f, cy + r * 0.08f), strokeWidth = sw)
                drawLine(Color(0xFF0F172A), Offset(cx - r * 0.40f, cy + r * 0.42f), Offset(cx + r * 0.40f, cy + r * 0.42f), strokeWidth = sw)
                listOf(-0.26f, 0f, 0.26f).forEach { ox ->
                    drawLine(Color(0xFF0F172A), Offset(cx + r * ox, cy - r * 0.02f), Offset(cx + r * ox, cy + r * 0.50f), strokeWidth = sw * 0.9f)
                }
            }

            VietnamSignKind.TUNNEL -> {
                drawWarningTriangle()
                val arch = Path().apply {
                    moveTo(cx - r * 0.32f, cy + r * 0.50f)
                    lineTo(cx - r * 0.32f, cy + r * 0.14f)
                    quadraticTo(cx, cy - r * 0.24f, cx + r * 0.32f, cy + r * 0.14f)
                    lineTo(cx + r * 0.32f, cy + r * 0.50f)
                    close()
                }
                drawPath(arch, Color(0xFF0F172A))
            }

            VietnamSignKind.TOLL_BOOTH -> {
                val rectW = w * 0.92f
                val rectH = h * 0.72f
                val left = (w - rectW) / 2f
                val top = (h - rectH) / 2f
                drawRoundRect(Color(0xFF1D4ED8), Offset(left, top), Size(rectW, rectH), CornerRadius(w * 0.12f, w * 0.12f))
                drawRoundRect(Color.White, Offset(left + w * 0.03f, top + w * 0.03f), Size(rectW - w * 0.06f, rectH - w * 0.06f), CornerRadius(w * 0.09f, w * 0.09f), style = Stroke(width = w * 0.04f))
                drawTextCentered("BOT", android.graphics.Color.WHITE, r * 0.56f)
            }

            VietnamSignKind.NO_ENTRY -> {
                drawCircle(Color.White, radius = r * 0.96f, center = Offset(cx, cy))
                drawCircle(Color(0xFFDC2626), radius = r * 0.88f, center = Offset(cx, cy))
                drawRoundRect(Color.White, Offset(cx - r * 0.58f, cy - r * 0.14f), Size(r * 1.16f, r * 0.28f), CornerRadius(3f, 3f))
            }

            VietnamSignKind.CAMERA_PHAT_NGUOI, VietnamSignKind.CAMERA_TOC_DO, VietnamSignKind.CAMERA_GIAO_THONG -> {
                val bg = when (kind) {
                    VietnamSignKind.CAMERA_PHAT_NGUOI -> Color(0xFFDC2626)
                    VietnamSignKind.CAMERA_TOC_DO -> Color(0xFFEA580C)
                    else -> Color(0xFF7C3AED)
                }
                drawCircle(Color.White, radius = r * 0.96f, center = Offset(cx, cy))
                drawCircle(bg, radius = r * 0.84f, center = Offset(cx, cy))
                drawRoundRect(Color.White, Offset(cx - r * 0.42f, cy - r * 0.24f), Size(r * 0.58f, r * 0.48f), CornerRadius(4f, 4f))
                val lens = Path().apply {
                    moveTo(cx + r * 0.16f, cy - r * 0.12f)
                    lineTo(cx + r * 0.44f, cy - r * 0.26f)
                    lineTo(cx + r * 0.44f, cy + r * 0.26f)
                    lineTo(cx + r * 0.16f, cy + r * 0.12f)
                    close()
                }
                drawPath(lens, Color.White)
                drawCircle(bg, radius = r * 0.12f, center = Offset(cx - r * 0.12f, cy))
            }

            VietnamSignKind.CAMERA_DEN_DO -> {
                drawCircle(Color.White, radius = r * 0.96f, center = Offset(cx, cy))
                drawCircle(Color(0xFFE11D48), radius = r * 0.84f, center = Offset(cx, cy))
                drawRoundRect(Color(0xFF0F172A), Offset(cx - r * 0.24f, cy - r * 0.54f), Size(r * 0.48f, r * 1.08f), CornerRadius(6f, 6f))
                drawCircle(Color(0xFFEF4444), radius = r * 0.12f, center = Offset(cx, cy - r * 0.30f))
                drawCircle(Color(0xFFFACC15), radius = r * 0.12f, center = Offset(cx, cy))
                drawCircle(Color(0xFF22C55E), radius = r * 0.12f, center = Offset(cx, cy + r * 0.30f))
            }

            VietnamSignKind.GENERAL_WARNING -> {
                drawWarningTriangle()
                drawTextCentered(valueText.ifBlank { "!" }, android.graphics.Color.parseColor("#0F172A"), r * 0.72f, yOffset = r * 0.16f)
            }
        }
    }
}
