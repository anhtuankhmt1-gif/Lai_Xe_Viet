package vn.laixeviet.nav.engine

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.text.Normalizer

data class VietmapBridgeEvent(
    val title: String,
    val speedLimitKmh: Int,
    val category: SafetyCategory,
    val turnInstruction: String,
    val rawText: String,
    val source: String,
    val timestampMs: Long = System.currentTimeMillis()
)

object VietmapBridgeState {
    @Volatile var bridgeEnabled: Boolean = true
    @Volatile var lastSpeedLimitKmh: Int = 0
    @Volatile var lastAlertText: String = ""
    @Volatile var lastTurnText: String = ""
    @Volatile var lastEventAtMs: Long = 0L
    @Volatile var learnedCount: Int = 0
    @Volatile var onEvent: ((VietmapBridgeEvent) -> Unit)? = null

    private val lock = Any()
    private val recentKeys = HashMap<String, Long>()
    private val validLimits = setOf(30, 40, 50, 60, 70, 80, 90, 100, 110, 120)

    private fun normalizeVi(input: String): String {
        val n = Normalizer.normalize(input, Normalizer.Form.NFD)
        return n.replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
            .lowercase()
            .trim()
    }

    fun parseVietmapTexts(texts: List<String>, source: String) {
        if (!bridgeEnabled) return
        val cleanTexts = texts.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanTexts.isEmpty()) return

        val joinedRaw = cleanTexts.joinToString(" | ")
        val joinedNorm = normalizeVi(joinedRaw)

        // 1. Trích xuất giới hạn tốc độ
        var detectedSpeed = 0
        val contextSpeedRegex = Regex("(?:toc do|toi da|gioi han|max|speed|km/h|kmh)\\s*[:\\-]?\\s*(30|40|50|60|70|80|90|100|110|120)\\b")
        val reverseSpeedRegex = Regex("\\b(30|40|50|60|70|80|90|100|110|120)\\s*(?:km/h|kmh)\\b")
        contextSpeedRegex.find(joinedNorm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            if (it in validLimits) detectedSpeed = it
        }
        if (detectedSpeed == 0) {
            reverseSpeedRegex.find(joinedNorm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                if (it in validLimits) detectedSpeed = it
            }
        }
        if (detectedSpeed == 0) {
            for (t in cleanTexts) {
                val exact = t.trim().toIntOrNull()
                if (exact != null && exact in validLimits) {
                    detectedSpeed = exact
                    break
                }
            }
        }

        // 2. Trích xuất cảnh báo giao thông / camera / biển báo
        var detectedCategory: SafetyCategory? = null
        var detectedTitle = ""
        when {
            joinedNorm.contains("phat nguoi") || joinedNorm.contains("camera nguoi") -> {
                detectedCategory = SafetyCategory.CAMERA_PHAT_NGUOI
                detectedTitle = "Camera phạt nguội (Vietmap)"
            }
            joinedNorm.contains("ban toc do") || joinedNorm.contains("camera toc do") || joinedNorm.contains("do toc do") -> {
                detectedCategory = SafetyCategory.CAMERA_TOC_DO
                detectedTitle = "Camera tốc độ (Vietmap)"
            }
            joinedNorm.contains("vuot den do") || joinedNorm.contains("camera den do") || joinedNorm.contains("den do") -> {
                detectedCategory = SafetyCategory.CAMERA_DEN_DO
                detectedTitle = "Camera đèn đỏ (Vietmap)"
            }
            joinedNorm.contains("camera giao thong") || joinedNorm.contains("camera") -> {
                detectedCategory = SafetyCategory.CAMERA_GIAO_THONG
                detectedTitle = "Camera giao thông (Vietmap)"
            }
            joinedNorm.contains("khu dan cu") || joinedNorm.contains("dong dan cu") -> {
                detectedCategory = SafetyCategory.BIEN_BAO
                detectedTitle = "Khu dân cư (Vietmap)"
            }
            joinedNorm.contains("cam vuot") -> {
                detectedCategory = SafetyCategory.BIEN_BAO
                detectedTitle = "Cấm vượt (Vietmap)"
            }
            joinedNorm.contains("tram thu phi") || joinedNorm.contains("thu phi") -> {
                detectedCategory = SafetyCategory.BIEN_BAO
                detectedTitle = "Trạm thu phí (Vietmap)"
            }
            detectedSpeed > 0 -> {
                detectedCategory = SafetyCategory.BIEN_BAO
                detectedTitle = "Giới hạn $detectedSpeed km/h (Vietmap)"
            }
        }

        // 3. Trích xuất chỉ dẫn rẽ nếu có
        var turnText = ""
        for (t in cleanTexts) {
            val n = normalizeVi(t)
            if (n.contains("re trai") || n.contains("re phai") || n.contains("quay dau") ||
                n.contains("di thang") || n.contains("vong xuyen") || n.contains("loi ra")
            ) {
                turnText = t.take(80)
                break
            }
        }
        if (turnText.isNotBlank()) {
            lastTurnText = turnText
        }

        if (detectedCategory == null && detectedSpeed == 0) return
        val finalCat = detectedCategory ?: SafetyCategory.BIEN_BAO
        val finalTitle = detectedTitle.ifBlank { "Cảnh báo Vietmap" }

        val now = System.currentTimeMillis()
        val dedupKey = "${finalCat.name}_${detectedSpeed}_$finalTitle"
        synchronized(lock) {
            val prev = recentKeys[dedupKey] ?: 0L
            if (now - prev < 20_000L) return
            recentKeys[dedupKey] = now
            if (recentKeys.size > 60) {
                val cutoff = now - 60_000L
                recentKeys.entries.removeAll { it.value < cutoff }
            }
        }

        if (detectedSpeed > 0) lastSpeedLimitKmh = detectedSpeed
        lastAlertText = finalTitle
        lastEventAtMs = now

        onEvent?.invoke(
            VietmapBridgeEvent(
                title = finalTitle,
                speedLimitKmh = detectedSpeed,
                category = finalCat,
                turnInstruction = turnText,
                rawText = joinedRaw.take(180),
                source = source,
                timestampMs = now
            )
        )
    }

    fun isNotificationAccessEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val cn = ComponentName(context, VietmapNotificationListener::class.java)
        return enabled.contains(cn.flattenToString()) || enabled.contains(cn.flattenToShortString())
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val cn = ComponentName(context, VietmapAccessibilityService::class.java)
        return enabled.contains(cn.flattenToString()) || enabled.contains(cn.flattenToShortString())
    }

    fun openNotificationAccessSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openAccessibilitySettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}

class VietmapNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (!VietmapBridgeState.bridgeEnabled) return
        val pkg = sbn?.packageName ?: return
        if (!pkg.contains("vietmap", ignoreCase = true)) return
        val extras = sbn.notification?.extras ?: return
        val texts = mutableListOf<String>()
        extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString()?.let { texts.add(it) }
        extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()?.let { texts.add(it) }
        extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT)?.toString()?.let { texts.add(it) }
        extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)?.toString()?.let { texts.add(it) }
        sbn.notification?.tickerText?.toString()?.let { texts.add(it) }
        VietmapBridgeState.parseVietmapTexts(texts, "VIETMAP_NOTIF")
    }
}

class VietmapAccessibilityService : AccessibilityService() {
    private var lastScanMs = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!VietmapBridgeState.bridgeEnabled) return
        val pkg = event?.packageName?.toString() ?: return
        if (!pkg.contains("vietmap", ignoreCase = true)) return

        val now = System.currentTimeMillis()
        if (now - lastScanMs < 900L) return
        lastScanMs = now

        val texts = ArrayList<String>(24)
        event.text?.forEach { cs ->
            cs?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { texts.add(it) }
        }
        val root = runCatching { rootInActiveWindow }.getOrNull()
        if (root != null) {
            collectNodeTexts(root, texts, 0)
            runCatching { root.recycle() }
        }
        VietmapBridgeState.parseVietmapTexts(texts, "VIETMAP_SCREEN")
    }

    private fun collectNodeTexts(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 10 || out.size >= 80) return
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        val count = node.childCount
        for (i in 0 until count) {
            if (out.size >= 80) break
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            collectNodeTexts(child, out, depth + 1)
            runCatching { child.recycle() }
        }
    }

    override fun onInterrupt() {}
}
