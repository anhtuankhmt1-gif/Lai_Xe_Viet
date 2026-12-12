package vn.laixeviet.nav.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer

sealed class AiCommand {
    data class NavigateTo(val query: String) : AiCommand()
    data class SearchNearby(val amenityTag: String, val label: String) : AiCommand()
    data class ToggleSimulation(val enable: Boolean) : AiCommand()
    data class ToggleHud(val enable: Boolean) : AiCommand()
    data class Toggle3D(val enable: Boolean) : AiCommand()
    data class SetMapStyle(val mode: MapStyleMode) : AiCommand()
    data class ZoomMap(val delta: Double) : AiCommand()
    data object RecenterMap : AiCommand()
    data object ToggleRouteOverview : AiCommand()
    data object SwitchAlternateRoute : AiCommand()
    data object StartNavigation : AiCommand()
    data object PauseNavigation : AiCommand()
    data object ResumeNavigation : AiCommand()
    data class SetAvoidTolls(val enable: Boolean) : AiCommand()
    data class SetAvoidMotorways(val enable: Boolean) : AiCommand()
    data object StopNavigation : AiCommand()
    data object Mute : AiCommand()
    data object Unmute : AiCommand()
    data class AnswerText(val reply: String) : AiCommand()
}

data class AiNavContext(
    val currentSpeedKmh: Int,
    val speedLimitKmh: Int,
    val safeDistanceMeters: Int,
    val currentRoadName: String = "Đường bộ Việt Nam",
    val remainingDistanceMeters: Int = 0,
    val remainingDurationSec: Int = 0,
    val isNavigating: Boolean = false,
    val nearestCamera: ConeAlert? = null,
    val nearestToll: Pair<TollBooth, Int>? = null
)

object VoiceAiAssistant {
    private fun normalizeVi(input: String): String {
        val n = Normalizer.normalize(input, Normalizer.Form.NFD)
        return n.replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
            .lowercase()
            .replace(Regex("[,.?!;:\"'()\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun fixCommonSttTypos(norm: String): String {
        return norm
            .replace("phat nguon", "phat nguoi")
            .replace("phat nguoi", "phat nguoi")
            .replace("hat u de", "hud")
            .replace("h u d", "hud")
            .replace("tram bot", "tram thu phi")
            .replace("cay sang", "cay xang")
            .replace("do sang", "do xang")
            .replace("tram xac", "tram sac")
            .replace("sac dien", "tram sac")
            .replace("vi text co", "bitexco")
            .replace("bi tech co", "bitexco")
            .replace("bi tet co", "bitexco")
            .replace("bao an", "bao an")
            .replace("phan rang thap cham", "phan rang")
            .replace("cam ranh", "cam ranh")
            .replace("gan nhat", "gan day")
            .replace("quanh day", "gan day")
            .replace("cho nao", "gan day")
            .replace("o dau", "gan day")
    }

    fun parseCandidatesAndRespond(
        candidates: List<String>,
        ctx: AiNavContext
    ): AiCommand {
        val cleaned = candidates.map { it.trim() }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) {
            return AiCommand.AnswerText("Tôi chưa nghe rõ. Bạn hãy nói lại lệnh hoặc điểm đến nhé.")
        }
        // Check if any candidate matches a clear non-navigation command first
        for (c in cleaned) {
            val cmd = parseSingle(c, ctx, allowFallbackNav = false)
            if (cmd != null) return cmd
        }
        // Otherwise use best candidate for navigation / fallback
        return parseSingle(cleaned.first(), ctx, allowFallbackNav = true)
            ?: AiCommand.AnswerText("Tôi chưa nghe rõ điểm đến. Bạn hãy nói ví dụ: Tìm đường đi Nha Trang.")
    }

    fun parseAndRespond(
        rawTranscript: String,
        currentSpeedKmh: Int,
        speedLimitKmh: Int,
        safeDistanceMeters: Int,
        nearestCamera: ConeAlert?,
        nearestToll: Pair<TollBooth, Int>?
    ): AiCommand {
        return parseCandidatesAndRespond(
            listOf(rawTranscript),
            AiNavContext(
                currentSpeedKmh = currentSpeedKmh,
                speedLimitKmh = speedLimitKmh,
                safeDistanceMeters = safeDistanceMeters,
                nearestCamera = nearestCamera,
                nearestToll = nearestToll
            )
        )
    }

    private fun parseSingle(
        rawTranscript: String,
        ctx: AiNavContext,
        allowFallbackNav: Boolean
    ): AiCommand? {
        val text = rawTranscript.trim()
        val norm = fixCommonSttTypos(normalizeVi(text))
        if (norm.isBlank()) return null

        fun hasAny(vararg keys: String): Boolean = keys.any { norm.contains(it) }

        return when {
            // Navigation lifecycle
            hasAny("dung dan duong", "huy dan duong", "tat dan duong", "ket thuc dan duong", "thoat dan duong") ->
                AiCommand.StopNavigation
            hasAny("bat dau dan duong", "bat dan duong", "di thoi", "xuat phat") ->
                AiCommand.StartNavigation
            hasAny("tam dung dan duong", "tam dung", "dung tam") ->
                AiCommand.PauseNavigation
            hasAny("tiep tuc dan duong", "tiep tuc") ->
                AiCommand.ResumeNavigation
            hasAny("doi tuyen", "tuyen khac", "duong khac", "chon tuyen khac") ->
                AiCommand.SwitchAlternateRoute

            // Simulation
            hasAny("bat gia lap", "chay gia lap", "chay thu", "mo gia lap") ->
                AiCommand.ToggleSimulation(true)
            hasAny("tat gia lap", "dung gia lap", "ngung gia lap") ->
                AiCommand.ToggleSimulation(false)

            // Display / Map controls
            hasAny("bat hud", "chieu kinh", "mo hud") ->
                AiCommand.ToggleHud(true)
            hasAny("tat hud", "dong hud") ->
                AiCommand.ToggleHud(false)
            hasAny("bat 3d", "che do 3d", "nghieng ban do") ->
                AiCommand.Toggle3D(true)
            hasAny("tat 3d", "che do 2d", "ban do 2d") ->
                AiCommand.Toggle3D(false)
            hasAny("ve tinh", "ban do ve tinh") ->
                AiCommand.SetMapStyle(MapStyleMode.SATELLITE)
            hasAny("ban dem", "che do toi", "giao dien toi") ->
                AiCommand.SetMapStyle(MapStyleMode.DARK_NIGHT)
            hasAny("ban ngay", "che do sang", "giao dien sang") ->
                AiCommand.SetMapStyle(MapStyleMode.LIGHT_3D)
            hasAny("phong to", "zoom to", "nhin gan") ->
                AiCommand.ZoomMap(1.5)
            hasAny("thu nho", "zoom nho", "nhin xa") ->
                AiCommand.ZoomMap(-1.5)
            hasAny("ve vi tri", "theo xe", "dinh vi lai", "giua ban do") ->
                AiCommand.RecenterMap
            hasAny("toan tuyen", "xem toan tuyen", "xem ca tuyen") ->
                AiCommand.ToggleRouteOverview

            // Routing preferences
            hasAny("tranh tram thu phi", "ne tram thu phi", "khong di bot", "tranh bot") ->
                AiCommand.SetAvoidTolls(true)
            hasAny("di tram thu phi", "bo tranh tram", "cho di bot") ->
                AiCommand.SetAvoidTolls(false)
            hasAny("tranh cao toc", "khong di cao toc", "ne cao toc") ->
                AiCommand.SetAvoidMotorways(true)
            hasAny("di cao toc", "bo tranh cao toc") ->
                AiCommand.SetAvoidMotorways(false)

            // Audio
            hasAny("tat tieng", "im lang", "tat am thanh", "tat giong noi") ->
                AiCommand.Mute
            hasAny("bat tieng", "bat am thanh", "bat giong noi", "mo tieng") ->
                AiCommand.Unmute

            // Nearby POI search
            hasAny("cay xang", "tram xang", "do xang", "het xang", "do dau") ->
                AiCommand.SearchNearby("fuel", "Cây xăng")
            hasAny("tram sac", "sac dien", "sac xe", "vinfast", "sac pin") ->
                AiCommand.SearchNearby("charging_station", "Trạm sạc EV")
            hasAny("benh vien", "cap cuu", "phong kham", "tram y te") ->
                AiCommand.SearchNearby("hospital", "Bệnh viện")
            hasAny("nha thuoc", "hieu thuoc", "mua thuoc") ->
                AiCommand.SearchNearby("pharmacy", "Nhà thuốc")
            hasAny("bai do xe", "gui xe", "bai xe", "dau xe") ->
                AiCommand.SearchNearby("parking", "Bãi đỗ xe")
            hasAny("sua xe", "gara", "va lop", "bao duong", "rua xe") ->
                AiCommand.SearchNearby("car_repair", "Gara sửa xe")
            hasAny("quan an", "nha hang", "an uong", "quan com", "quan pho", "doi bung", "di an") ->
                AiCommand.SearchNearby("restaurant", "Quán ăn / Nhà hàng")
            hasAny("ca phe", "cafe", "quan nuoc", "uong nuoc", "tra sua") ->
                AiCommand.SearchNearby("cafe", "Quán cà phê")
            hasAny("atm", "ngan hang", "rut tien") ->
                AiCommand.SearchNearby("atm", "ATM / Ngân hàng")
            hasAny("khach san", "nha nghi", "cho ngu", "nghi ngoi") ->
                AiCommand.SearchNearby("hotel", "Khách sạn / Nhà nghỉ")
            hasAny("sieu thi", "bach hoa", "cua hang tien loi", "tap hoa") ->
                AiCommand.SearchNearby("supermarket", "Siêu thị / Cửa hàng")

            // Smart Contextual Q&A
            hasAny("con bao xa", "bao nhieu km nua", "may gio toi", "bao lau nua", "khi nao toi") -> {
                val reply = if (ctx.isNavigating && ctx.remainingDistanceMeters > 0) {
                    val km = ctx.remainingDistanceMeters / 1000.0
                    val mins = (ctx.remainingDurationSec / 60).coerceAtLeast(1)
                    String.format("Còn %.1f ki lô mét nữa sẽ tới nơi, dự kiến khoảng %d phút.", km, mins)
                } else {
                    "Hiện tại bạn chưa chọn tuyến đường dẫn đường nào."
                }
                AiCommand.AnswerText(reply)
            }
            hasAny("duong nao", "ten duong", "dang o dau") -> {
                AiCommand.AnswerText("Bạn đang đi trên ${ctx.currentRoadName}, tốc độ cho phép là ${ctx.speedLimitKmh} ki lô mét trên giờ.")
            }
            hasAny("phia truoc co gi", "co canh bao", "canh bao phia truoc", "camera", "phat nguoi", "ban toc do") -> {
                val reply = if (ctx.nearestCamera != null) {
                    "Phía trước ${ctx.nearestCamera.distanceMeters} mét có ${ctx.nearestCamera.point.title}."
                } else {
                    "Trong phạm vi phía trước chưa phát hiện camera phạt nguội nào."
                }
                AiCommand.AnswerText(reply)
            }
            hasAny("tram thu phi", "gia ve", "phi bot") -> {
                val reply = if (ctx.nearestToll != null) {
                    "Phía trước ${ctx.nearestToll.second} mét là ${ctx.nearestToll.first.name}, giá vé tham khảo ${ctx.nearestToll.first.feeVnd}."
                } else {
                    "Không có trạm thu phí nào trong bán kính 2 ki lô mét phía trước."
                }
                AiCommand.AnswerText(reply)
            }
            hasAny("toc do", "bao nhieu km", "gioi han", "chay duoc bao nhieu") -> {
                AiCommand.AnswerText(
                    "Tốc độ hiện tại là ${ctx.currentSpeedKmh} ki lô mét trên giờ, giới hạn tuyến đường là ${ctx.speedLimitKmh}. Cần giữ cự ly tối thiểu ${ctx.safeDistanceMeters} mét."
                )
            }
            hasAny("cu ly", "khoang cach an toan") -> {
                AiCommand.AnswerText(
                    "Ở tốc độ ${ctx.speedLimitKmh} ki lô mét trên giờ, khoảng cách an toàn tối thiểu theo Thông tư 38/2024 là ${ctx.safeDistanceMeters} mét."
                )
            }
            hasAny("vuot den do", "muc phat", "nong do con") -> {
                AiCommand.AnswerText(
                    "Theo Nghị định 168, vượt đèn đỏ ô tô bị phạt từ 18 đến 20 triệu đồng và trừ điểm giấy phép lái xe. Hãy luôn tuân thủ tín hiệu giao thông."
                )
            }
            hasAny("chao", "xin chao", "ban la ai", "ten gi") -> {
                AiCommand.AnswerText("Chào bạn, tôi là trợ lý AI Lái Xe Việt. Bạn có thể yêu cầu tìm đường, tìm cây xăng, hỏi tốc độ hoặc camera phía trước.")
            }

            else -> {
                if (!allowFallbackNav) return null
                val dest = extractDestination(text)
                if (dest.length < 2) {
                    AiCommand.AnswerText("Tôi chưa nghe rõ yêu cầu. Bạn có thể nói: Tìm đường đi Nha Trang, hoặc Tìm cây xăng gần đây.")
                } else {
                    AiCommand.NavigateTo(dest)
                }
            }
        }
    }

    private fun extractDestination(raw: String): String {
        var cleaned = raw.trim()
        val politeFillers = listOf(
            "alo ", "làm ơn ", "giúp tôi ", "giúp mình ", "cho tôi ", "cho mình ",
            "cho anh ", "cho chị ", "cho em ", "tôi muốn ", "mình muốn ", "anh muốn ",
            "bạn ơi ", "em ơi ", "trợ lý ơi ", "lái xe việt ơi ", "hãy ",
            "chỉ giúp ", "tìm giúp ", "mở bản đồ ", "lộ trình ", "đưa tôi ", "đưa mình "
        )
        var changed = true
        while (changed) {
            changed = false
            for (f in politeFillers) {
                if (cleaned.lowercase().startsWith(f)) {
                    cleaned = cleaned.substring(f.length).trim()
                    changed = true
                }
            }
        }
        val prefixes = listOf(
            "tìm đường đến ", "tìm đường đi ", "tìm đường tới ", "tìm đường về ", "tìm đường qua ",
            "dẫn đường đến ", "dẫn đường đi ", "dẫn đường tới ", "dẫn đường về ", "dẫn đường qua ",
            "chỉ đường đến ", "chỉ đường đi ", "chỉ đường tới ", "chỉ đường về ", "chỉ đường qua ",
            "mở đường đến ", "mở đường tới ", "đưa đến ", "đưa tới ", "bản đồ tới ", "bản đồ đến ",
            "đường đi ", "đường tới ", "đường đến ", "tìm địa chỉ ", "tìm địa điểm ",
            "đi đến ", "đi tới ", "đi về ", "chạy đến ", "chạy tới ", "chạy về ", "qua ",
            "địa chỉ ", "địa điểm ", "tới ", "đến ", "về ", "đi ", "tìm "
        )
        val lower = cleaned.lowercase()
        for (p in prefixes) {
            if (lower.startsWith(p)) {
                cleaned = cleaned.substring(p.length).trim()
                break
            }
        }
        val trailingFillers = listOf(" nhé", " nha", " ạ", " được không", " giúp tôi", " giúp mình", " giùm", " với", " đi", " gần đây nhất", " gần nhất", " gần đây", " quanh đây", " ngay")
        for (t in trailingFillers) {
            if (cleaned.lowercase().endsWith(t)) {
                cleaned = cleaned.substring(0, cleaned.length - t.length).trim()
            }
        }
        return when (normalizeVi(cleaned)) {
            "sai gon", "tphcm", "tp hcm", "ho chi minh" -> "TP. Hồ Chí Minh"
            "ha noi" -> "Hà Nội"
            "da nang" -> "Đà Nẵng"
            "nha trang" -> "TP. Nha Trang"
            "da lat" -> "TP. Đà Lạt"
            "phan rang" -> "Phan Rang"
            else -> cleaned
        }
    }

    suspend fun parseWithOptionalGemini(
        candidates: List<String>,
        ctx: AiNavContext,
        apiKey: String
    ): AiCommand = withContext(Dispatchers.IO) {
        val local = parseCandidatesAndRespond(candidates, ctx)
        val trimmedKey = apiKey.trim()
        val bestTranscript = candidates.firstOrNull { it.isNotBlank() }?.trim()
        if (trimmedKey.isBlank() || bestTranscript.isNullOrBlank()) {
            return@withContext local
        }
        // Fast-path for unambiguous local commands (stop/pause/hud/speed)
        if (local !is AiCommand.NavigateTo && local !is AiCommand.AnswerText) {
            return@withContext local
        }
        runCatching {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$trimmedKey")
            val prompt = """
                Bạn là trợ lý dẫn đường ô tô tại Việt Nam. Hãy phân tích câu lệnh của tài xế và trả về DUY NHẤT 1 JSON object hợp lệ (không markdown):
                {"intent":"NAVIGATE|SEARCH_NEARBY|AVOID_TOLL|ALLOW_TOLL|STOP|PAUSE|RESUME|SWITCH_ROUTE|HUD_ON|HUD_OFF|ANSWER","query":"tên địa điểm nếu NAVIGATE","amenity":"fuel|charging_station|restaurant|cafe|hospital|atm nếu SEARCH_NEARBY","label":"tên tiếng Việt loại địa điểm","reply":"câu trả lời ngắn dưới 25 từ nếu ANSWER"}
                Ngữ cảnh: đường hiện tại=${ctx.currentRoadName}, tốc độ=${ctx.currentSpeedKmh}/${ctx.speedLimitKmh} km/h, đang dẫn đường=${ctx.isNavigating}.
                Câu lệnh: "$bestTranscript"
            """.trimIndent()
            val payload = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                }))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.1)
                    put("maxOutputTokens", 180)
                    put("responseMimeType", "application/json")
                })
            }
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                connectTimeout = 2200
                readTimeout = 2500
                doOutput = true
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return@withContext local
            val resp = conn.inputStream.bufferedReader().use { it.readText() }
            val textOut = JSONObject(resp)
                .optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)
                ?.optString("text", "") ?: ""
            val cleanJson = textOut.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val obj = JSONObject(cleanJson)
            when (obj.optString("intent").uppercase()) {
                "NAVIGATE" -> {
                    val q = obj.optString("query").trim()
                    if (q.isNotBlank()) AiCommand.NavigateTo(q) else local
                }
                "SEARCH_NEARBY" -> {
                    val am = obj.optString("amenity", "fuel").ifBlank { "fuel" }
                    val lb = obj.optString("label", "địa điểm").ifBlank { "địa điểm" }
                    AiCommand.SearchNearby(am, lb)
                }
                "AVOID_TOLL" -> AiCommand.SetAvoidTolls(true)
                "ALLOW_TOLL" -> AiCommand.SetAvoidTolls(false)
                "STOP" -> AiCommand.StopNavigation
                "PAUSE" -> AiCommand.PauseNavigation
                "RESUME" -> AiCommand.ResumeNavigation
                "SWITCH_ROUTE" -> AiCommand.SwitchAlternateRoute
                "HUD_ON" -> AiCommand.ToggleHud(true)
                "HUD_OFF" -> AiCommand.ToggleHud(false)
                "ANSWER" -> {
                    val r = obj.optString("reply").trim()
                    if (r.isNotBlank()) AiCommand.AnswerText(r) else local
                }
                else -> local
            }
        }.getOrDefault(local)
    }
}
