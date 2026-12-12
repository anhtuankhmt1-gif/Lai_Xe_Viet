package vn.laixeviet.nav.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class AiLearningPhase {
    OFF,
    STANDBY,
    LEARNING,
    LEARNED
}

data class AiCameraUiStatus(
    val phase: AiLearningPhase = AiLearningPhase.OFF,
    val statusLabel: String = "",
    val learnedSessionCount: Int = 0
)

class AiCameraEngine(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onStatusChanged: (AiCameraUiStatus) -> Unit,
    private val onLearnedSign: (title: String, speedLimitKmh: Int, category: SafetyCategory) -> Unit,
    private val onDetectedRoadName: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val visionDetector = AiVisionDetector(context)
    private val isRunning = AtomicBoolean(false)
    private var cameraProvider: ProcessCameraProvider? = null
    private var previewSurfaceProvider: Preview.SurfaceProvider? = null
    private var boundPreview: Preview? = null

    fun attachPreviewSurfaceProvider(provider: Preview.SurfaceProvider?) {
        previewSurfaceProvider = provider
        mainHandler.post {
            runCatching {
                boundPreview?.setSurfaceProvider(provider)
            }
        }
    }

    @Volatile
    var currentSpeedKmh: Int = 0

    @Volatile
    var saveCropThumbnails: Boolean = false

    private var lastFrameAnalyzedMs: Long = 0L
    private var learnedSessionCount: Int = 0
    private val speedCandidates = mutableMapOf<Int, MutableList<Long>>()
    private val learnedSpeedCooldown = mutableMapOf<Int, Long>()
    private val roadCandidates = mutableMapOf<String, MutableList<Long>>()
    private val learnedRoadCooldown = mutableMapOf<String, Long>()
    private val visionCandidates = mutableMapOf<VisionDetectionKind, MutableList<Long>>()
    private val learnedVisionCooldown = mutableMapOf<VisionDetectionKind, Long>()

    private val validSpeedLimits = setOf(30, 40, 50, 60, 70, 80, 90, 100, 120)
    private val speedRegex = Regex("""\b(30|40|50|60|70|80|90|100|120)\b""")
    private val roadPrefixRegex = Regex(
        """\b(QL\s*\d+[A-Z]?|ĐT\s*\d+[A-Z]?|TL\s*\d+[A-Z]?|Đường\s+[\p{L}\d\s]{2,28}|Đại\s+lộ\s+[\p{L}\d\s]{2,28}|Cao\s+tốc\s+[\p{L}\d\s\-]{3,32})""",
        RegexOption.IGNORE_CASE
    )

    fun start() {
        if (!isRunning.compareAndSet(false, true)) return
        val modeTag = if (visionDetector.hasTfliteModel()) "TFLite+OCR" else "CV+OCR"
        emitStatus(AiLearningPhase.STANDBY, "AI ($modeTag) · 0 MB video")

        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!isRunning.get()) return@addListener
            runCatching {
                val provider: ProcessCameraProvider = future.get()
                cameraProvider = provider

                val preview = Preview.Builder().build().apply {
                    setSurfaceProvider(previewSurfaceProvider)
                }
                boundPreview = preview

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    analyzeFrame(imageProxy)
                }

                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
            }.onFailure {
                emitStatus(AiLearningPhase.OFF, "Không mở được camera sau")
                isRunning.set(false)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun stop() {
        if (!isRunning.compareAndSet(true, false)) return
        mainHandler.post {
            runCatching { boundPreview?.setSurfaceProvider(null) }
            boundPreview = null
            runCatching { cameraProvider?.unbindAll() }
            cameraProvider = null
        }
        runCatching { visionDetector.close() }
        runCatching { recognizer.close() }
        runCatching {
            if (!analysisExecutor.isShutdown) analysisExecutor.shutdown()
        }
        emitStatus(AiLearningPhase.OFF, "")
    }

    @OptIn(ExperimentalGetImage::class)
    private fun analyzeFrame(imageProxy: ImageProxy) {
        if (!isRunning.get()) {
            imageProxy.close()
            return
        }
        val now = System.currentTimeMillis()
        val intervalMs = if (currentSpeedKmh <= 3) 1200L else 320L
        if (now - lastFrameAnalyzedMs < intervalMs) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        lastFrameAnalyzedMs = now

        // Giai đoạn 2: Quét hình khối & màu sắc đồng bộ trên RAM trước khi đóng MediaImage
        val visionHits = runCatching {
            visionDetector.detectFromYuvImage(mediaImage, createCrop = saveCropThumbnails)
        }.getOrDefault(emptyList())

        // Giai đoạn 3: ML Kit OCR đọc chữ trên cùng khung hình
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        recognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                if (!isRunning.get()) return@addOnSuccessListener
                processFusedResults(visionHits, visionText.text, System.currentTimeMillis())
            }
            .addOnFailureListener {
                if (isRunning.get() && visionHits.isNotEmpty()) {
                    processFusedResults(visionHits, "", System.currentTimeMillis())
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun processFusedResults(
        visionHits: List<VisionDetectionHit>,
        rawText: String,
        now: Long
    ) {
        val hasRedRing = visionHits.any { it.kind == VisionDetectionKind.RED_RING_SIGN }
        val hasBlueGuide = visionHits.any { it.kind == VisionDetectionKind.BLUE_GUIDE_SIGN }
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }

        // 1. Kết hợp hình khối biển tròn đỏ + OCR tốc độ (chỉ cần 2 khung hình nếu khớp cả 2)
        val requiredSpeedHits = if (hasRedRing) 2 else 3
        var matchedSpeedOcr = false
        for (line in lines) {
            val lower = line.lowercase()
            val hasSpeedContext = "km" in lower || "tốc" in lower || "tối đa" in lower || (hasRedRing && line.length <= 4)
            if (!hasSpeedContext) continue
            val match = speedRegex.find(line) ?: continue
            val speed = match.groupValues[1].toIntOrNull() ?: continue
            if (speed !in validSpeedLimits) continue

            matchedSpeedOcr = true
            val lastLearned = learnedSpeedCooldown[speed] ?: 0L
            if (now - lastLearned < 45_000L) break

            val hits = speedCandidates.getOrPut(speed) { mutableListOf() }
            hits.removeAll { now - it > 6_000L }
            hits.add(now)

            if (hits.size < requiredSpeedHits) {
                emitStatus(AiLearningPhase.LEARNING, "Đang học: Biển $speed km/h (${hits.size}/$requiredSpeedHits)")
            } else {
                hits.clear()
                learnedSpeedCooldown[speed] = now
                learnedSessionCount += 1
                val title = "🤖 AI học: Biển giới hạn $speed km/h"
                val redCrop = visionHits.firstOrNull { it.kind == VisionDetectionKind.RED_RING_SIGN }?.cropBitmap
                if (saveCropThumbnails && redCrop != null) {
                    AiCropCache.saveCrop(context, "speed_${speed}_$now", redCrop)
                }
                mainHandler.post { onLearnedSign(title, speed, SafetyCategory.BIEN_BAO) }
                scheduleLearnedReset("Đã học: Biển $speed km/h (+$learnedSessionCount)")
            }
            break
        }

        // 2. Biển khu dân cư qua nhận diện biển xanh + chữ OCR
        val fullLower = rawText.lowercase()
        if (hasBlueGuide && ("khu dân cư" in fullLower || "dan cu" in fullLower)) {
            val isEnd = "hết" in fullLower || "het" in fullLower
            val spd = if (isEnd) 80 else 50
            val lastLearned = learnedSpeedCooldown[spd] ?: 0L
            if (now - lastLearned >= 45_000L) {
                learnedSpeedCooldown[spd] = now
                learnedSessionCount += 1
                val title = if (isEnd) "🛣️ AI học: Hết khu dân cư ($spd km/h)" else "🏘️ AI học: Khu dân cư ($spd km/h)"
                mainHandler.post { onLearnedSign(title, spd, SafetyCategory.BIEN_BAO) }
                scheduleLearnedReset("Đã học: ${if (isEnd) "Hết KDC" else "Khu dân cư"} (+$learnedSessionCount)")
            }
        }

        // 3. Phát hiện cụm đèn / camera giao thông trên cao (4 khung hình xác nhận)
        val camHit = visionHits.firstOrNull { it.kind == VisionDetectionKind.OVERHEAD_SIGNAL_OR_CAM }
        if (camHit != null) {
            val lastCam = learnedVisionCooldown[camHit.kind] ?: 0L
            if (now - lastCam >= 60_000L) {
                val hits = visionCandidates.getOrPut(camHit.kind) { mutableListOf() }
                hits.removeAll { now - it > 7_000L }
                hits.add(now)
                if (hits.size < 4) {
                    emitStatus(AiLearningPhase.LEARNING, "Đang học: Cụm đèn/camera (${hits.size}/4)")
                } else {
                    hits.clear()
                    learnedVisionCooldown[camHit.kind] = now
                    learnedSessionCount += 1
                    if (saveCropThumbnails && camHit.cropBitmap != null) {
                        AiCropCache.saveCrop(context, "cam_$now", camHit.cropBitmap)
                    }
                    mainHandler.post {
                        onLearnedSign(camHit.kind.defaultTitle, camHit.kind.defaultSpeed, camHit.kind.category)
                    }
                    scheduleLearnedReset("Đã học: Đèn/Camera (+$learnedSessionCount)")
                }
            }
        } else if (!matchedSpeedOcr && hasRedRing) {
            // Biển tròn đỏ không đọc được số (VD: biển cấm vượt / cấm quay đầu) -> xác nhận 4 khung hình
            val redHit = visionHits.first { it.kind == VisionDetectionKind.RED_RING_SIGN }
            val lastRed = learnedVisionCooldown[redHit.kind] ?: 0L
            if (now - lastRed >= 50_000L) {
                val hits = visionCandidates.getOrPut(redHit.kind) { mutableListOf() }
                hits.removeAll { now - it > 6_000L }
                hits.add(now)
                if (hits.size < 4) {
                    emitStatus(AiLearningPhase.LEARNING, "Đang học: Biển cấm (${hits.size}/4)")
                } else {
                    hits.clear()
                    learnedVisionCooldown[redHit.kind] = now
                    learnedSessionCount += 1
                    if (saveCropThumbnails && redHit.cropBitmap != null) {
                        AiCropCache.saveCrop(context, "sign_$now", redHit.cropBitmap)
                    }
                    mainHandler.post {
                        onLearnedSign(redHit.kind.defaultTitle, 0, SafetyCategory.BIEN_BAO)
                    }
                    scheduleLearnedReset("Đã học: Biển cấm (+$learnedSessionCount)")
                }
            }
        }

        // 4. Nhận diện tên đường / quốc lộ / cao tốc qua OCR
        for (line in lines) {
            val m = roadPrefixRegex.find(line) ?: continue
            val road = m.value.replace(Regex("\\s+"), " ").trim()
            if (road.length < 4) continue
            val lastRoad = learnedRoadCooldown[road] ?: 0L
            if (now - lastRoad < 60_000L) continue

            val hits = roadCandidates.getOrPut(road) { mutableListOf() }
            hits.removeAll { now - it > 6_000L }
            hits.add(now)

            if (hits.size < 2) {
                emitStatus(AiLearningPhase.LEARNING, "Đang học đường: $road")
            } else {
                hits.clear()
                learnedRoadCooldown[road] = now
                mainHandler.post { onDetectedRoadName(road) }
                scheduleLearnedReset("Đã học đường: $road")
            }
            break
        }
    }

    private fun scheduleLearnedReset(label: String) {
        emitStatus(AiLearningPhase.LEARNED, label)
        mainHandler.postDelayed({
            if (isRunning.get()) {
                emitStatus(AiLearningPhase.STANDBY, "AI đang học · 0 MB video · +$learnedSessionCount")
            }
        }, 3_800L)
    }

    private fun emitStatus(phase: AiLearningPhase, label: String) {
        val snapshot = AiCameraUiStatus(
            phase = phase,
            statusLabel = label,
            learnedSessionCount = learnedSessionCount
        )
        mainHandler.post { onStatusChanged(snapshot) }
    }
}
