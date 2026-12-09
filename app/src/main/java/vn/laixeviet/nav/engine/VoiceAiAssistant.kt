package vn.laixeviet.nav.engine

sealed class AiCommand {
    data class NavigateTo(val query: String) : AiCommand()
    data class ToggleSimulation(val enable: Boolean) : AiCommand()
    data class ToggleHud(val enable: Boolean) : AiCommand()
    data class SetAvoidTolls(val enable: Boolean) : AiCommand()
    data class SetAvoidMotorways(val enable: Boolean) : AiCommand()
    data object StopNavigation : AiCommand()
    data object Mute : AiCommand()
    data object Unmute : AiCommand()
    data class AnswerText(val reply: String) : AiCommand()
}

object VoiceAiAssistant {
    fun parseAndRespond(
        rawTranscript: String,
        currentSpeedKmh: Int,
        speedLimitKmh: Int,
        safeDistanceMeters: Int,
        nearestCamera: ConeAlert?,
        nearestToll: Pair<TollBooth, Int>?
    ): AiCommand {
        val text = rawTranscript.trim()
        val lower = text.lowercase()

        return when {
            lower.contains("dừng dẫn đường") || lower.contains("hủy dẫn đường") || lower.contains("tắt dẫn đường") ->
                AiCommand.StopNavigation
            lower.contains("bật giả lập") || lower.contains("chạy thử") ->
                AiCommand.ToggleSimulation(true)
            lower.contains("tắt giả lập") || lower.contains("dừng giả lập") ->
                AiCommand.ToggleSimulation(false)
            lower.contains("bật hud") || lower.contains("chiếu kính") ->
                AiCommand.ToggleHud(true)
            lower.contains("tắt hud") ->
                AiCommand.ToggleHud(false)
            lower.contains("tránh trạm thu phí") || lower.contains("né trạm thu phí") || lower.contains("không đi bot") ->
                AiCommand.SetAvoidTolls(true)
            lower.contains("đi trạm thu phí") || lower.contains("bỏ tránh trạm") ->
                AiCommand.SetAvoidTolls(false)
            lower.contains("tránh cao tốc") || lower.contains("không đi cao tốc") ->
                AiCommand.SetAvoidMotorways(true)
            lower.contains("tắt tiếng") || lower.contains("im lặng") ->
                AiCommand.Mute
            lower.contains("bật tiếng") || lower.contains("bật giọng nói") ->
                AiCommand.Unmute

            lower.contains("camera") || lower.contains("phạt nguội") -> {
                val reply = if (nearestCamera != null) {
                    "Phía trước ${nearestCamera.distanceMeters} mét có ${nearestCamera.point.title}."
                } else {
                    "Trong phạm vi 2 ki lô mét phía trước chưa phát hiện camera phạt nguội nào."
                }
                AiCommand.AnswerText(reply)
            }
            lower.contains("trạm thu phí") || lower.contains("giá vé") || lower.contains("bot") -> {
                val reply = if (nearestToll != null) {
                    "Phía trước ${nearestToll.second} mét là ${nearestToll.first.name}, giá vé tham khảo ${nearestToll.first.feeVnd}."
                } else {
                    "Không có trạm thu phí nào trong bán kính 2 ki lô mét."
                }
                AiCommand.AnswerText(reply)
            }
            lower.contains("tốc độ") || lower.contains("bao nhiêu km") || lower.contains("giới hạn") -> {
                AiCommand.AnswerText(
                    "Tốc độ hiện tại là $currentSpeedKmh km/h, giới hạn tuyến đường là $speedLimitKmh km/h. Theo Thông tư 38/2024, cần giữ cự ly tối thiểu $safeDistanceMeters mét."
                )
            }
            lower.contains("cự ly") || lower.contains("khoảng cách an toàn") -> {
                AiCommand.AnswerText(
                    "Ở tốc độ $speedLimitKmh km/h, cự ly an toàn tối thiểu theo Thông tư 38/2024 là $safeDistanceMeters mét."
                )
            }
            lower.contains("vượt đèn đỏ") || lower.contains("mức phạt") -> {
                AiCommand.AnswerText(
                    "Lỗi vượt đèn đỏ đối với ô tô bị phạt nặng và trừ điểm giấy phép lái xe. Hãy giảm tốc khi qua giao lộ có camera."
                )
            }

            else -> {
                val prefixes = listOf(
                    "tìm đường đến ", "tìm đường đi ", "tìm đường tới ", "tìm đường về ",
                    "dẫn đường đến ", "dẫn đường đi ", "dẫn đường tới ", "dẫn đường về ",
                    "chỉ đường đến ", "chỉ đường đi ", "chỉ đường tới ", "chỉ đường về ",
                    "đi đến ", "đi tới ", "tới ", "đến ", "về ", "tìm "
                )
                var dest = text
                for (p in prefixes) {
                    if (lower.startsWith(p)) {
                        dest = text.substring(p.length).trim()
                        break
                    }
                }
                if (dest.isBlank()) {
                    AiCommand.AnswerText("Tôi chưa nghe rõ điểm đến. Bạn hãy nói ví dụ: Tìm đường đi Nha Trang.")
                } else {
                    AiCommand.NavigateTo(dest)
                }
            }
        }
    }
}
