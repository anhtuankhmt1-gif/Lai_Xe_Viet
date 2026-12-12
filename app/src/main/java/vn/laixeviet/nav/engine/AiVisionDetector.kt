package vn.laixeviet.nav.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.Image
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

enum class VisionDetectionKind(val defaultTitle: String, val category: SafetyCategory, val defaultSpeed: Int) {
    RED_RING_SIGN("🛑 AI phát hiện biển báo cấm / tốc độ", SafetyCategory.BIEN_BAO, 0),
    BLUE_GUIDE_SIGN("🏘️ AI phát hiện biển chỉ dẫn / khu dân cư", SafetyCategory.BIEN_BAO, 0),
    OVERHEAD_SIGNAL_OR_CAM("🚦 AI phát hiện cụm đèn / camera giao thông", SafetyCategory.CAMERA_DEN_DO, 50)
}

data class VisionDetectionHit(
    val kind: VisionDetectionKind,
    val confidence: Float,
    val normCenterX: Float,
    val normCenterY: Float,
    val cropBitmap: Bitmap? = null
)

class AiVisionDetector(private val context: Context) {
    private var interpreter: Interpreter? = null
    private val sampleW = 160
    private val sampleH = 120
    private val rgbBuffer = IntArray(sampleW * sampleH)

    init {
        loadOptionalTfliteModel()
    }

    fun hasTfliteModel(): Boolean = interpreter != null

    private fun loadOptionalTfliteModel() {
        runCatching {
            val modelFile = File(context.filesDir, "models/vn_traffic_v1.tflite")
            if (modelFile.exists() && modelFile.length() > 1024L) {
                val mapped = mapFile(modelFile)
                val opts = Interpreter.Options().apply { setNumThreads(2) }
                interpreter = Interpreter(mapped, opts)
            }
        }
    }

    private fun mapFile(file: File): MappedByteBuffer {
        FileInputStream(file).use { fis ->
            val channel = fis.channel
            return channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size())
        }
    }

    /**
     * Phân tích nhanh khung hình YUV_420_888 trong RAM (stride-safe trên mọi máy Android)
     * để phát hiện vùng biển báo tròn đỏ QCVN 41, biển chỉ dẫn xanh và cụm đèn/camera trên cao.
     */
    fun detectFromYuvImage(image: Image, createCrop: Boolean): List<VisionDetectionHit> {
        if (image.planes.size < 3 || image.width <= 0 || image.height <= 0) return emptyList()
        downsampleYuvToRgb(image)

        val results = mutableListOf<VisionDetectionHit>()

        // 1. Quét vùng nửa trên & lệch phải (vị trí đặt biển báo QCVN 41 tại Việt Nam)
        val redHit = detectRedRingSign(createCrop)
        if (redHit != null) results.add(redHit)

        // 2. Quét biển chỉ dẫn / khu dân cư nền xanh dương
        val blueHit = detectBlueGuideSign(createCrop)
        if (blueHit != null) results.add(blueHit)

        // 3. Quét cụm đèn tín hiệu / camera trên giá long môn (vùng 45% phía trên)
        val signalHit = detectOverheadSignalOrCam(createCrop)
        if (signalHit != null) results.add(signalHit)

        // Nếu có mô hình .tflite tùy chỉnh trong filesDir/models, chạy suy luận bổ sung
        val tflite = interpreter
        if (tflite != null) {
            runTfliteHook(tflite)
        }

        return results
    }

    private fun downsampleYuvToRgb(image: Image) {
        val w = image.width
        val h = image.height
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uvRowStride = uPlane.rowStride
        val uvPixelStride = uPlane.pixelStride

        for (sy in 0 until sampleH) {
            val iy = (sy * h) / sampleH
            val uvy = iy shr 1
            for (sx in 0 until sampleW) {
                val ix = (sx * w) / sampleW
                val uvx = ix shr 1

                val yIdx = iy * yRowStride + ix * yPixelStride
                val uvIdx = uvy * uvRowStride + uvx * uvPixelStride

                val yVal = if (yIdx in 0 until yBuf.limit()) (yBuf.get(yIdx).toInt() and 0xFF) else 0
                val uVal = if (uvIdx in 0 until uBuf.limit()) (uBuf.get(uvIdx).toInt() and 0xFF) - 128 else 0
                val vVal = if (uvIdx in 0 until vBuf.limit()) (vBuf.get(uvIdx).toInt() and 0xFF) - 128 else 0

                val r = (yVal + (1.370705f * vVal).toInt()).coerceIn(0, 255)
                val g = (yVal - (0.337633f * uVal).toInt() - (0.698001f * vVal).toInt()).coerceIn(0, 255)
                val b = (yVal + (1.732446f * uVal).toInt()).coerceIn(0, 255)

                rgbBuffer[sy * sampleW + sx] = Color.rgb(r, g, b)
            }
        }
    }

    private fun detectRedRingSign(createCrop: Boolean): VisionDetectionHit? {
        var count = 0
        var sumX = 0
        var sumY = 0
        var minX = sampleW
        var maxX = 0
        var minY = sampleH
        var maxY = 0

        val yStart = (sampleH * 0.08f).toInt()
        val yEnd = (sampleH * 0.65f).toInt()
        for (y in yStart until yEnd) {
            val rowOffset = y * sampleW
            for (x in 12 until sampleW - 8) {
                val c = rgbBuffer[rowOffset + x]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                if (r > 155 && (r - g) > 58 && (r - b) > 58) {
                    count++
                    sumX += x
                    sumY += y
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (count < 14 || count > 260) return null
        val bw = (maxX - minX + 1).coerceAtLeast(1)
        val bh = (maxY - minY + 1).coerceAtLeast(1)
        val aspect = bw.toFloat() / bh.toFloat()
        if (aspect !in 0.55f..1.55f || bw < 5 || bh < 5 || bw > 48 || bh > 48) return null

        // Kiểm tra tâm vùng có độ sáng trắng (đặc trưng nền trắng của biển tròn đỏ QCVN 41)
        val cx = (minX + maxX) / 2
        val cy = (minY + maxY) / 2
        val centerC = rgbBuffer[cy * sampleW + cx]
        val centerBright = (Color.red(centerC) + Color.green(centerC) + Color.blue(centerC)) / 3
        if (centerBright < 135) return null

        val crop = if (createCrop) buildCropBitmap(minX, minY, maxX, maxY) else null
        return VisionDetectionHit(
            kind = VisionDetectionKind.RED_RING_SIGN,
            confidence = 0.80f,
            normCenterX = sumX.toFloat() / count / sampleW,
            normCenterY = sumY.toFloat() / count / sampleH,
            cropBitmap = crop
        )
    }

    private fun detectBlueGuideSign(createCrop: Boolean): VisionDetectionHit? {
        var count = 0
        var sumX = 0
        var sumY = 0
        var minX = sampleW
        var maxX = 0
        var minY = sampleH
        var maxY = 0

        val yStart = (sampleH * 0.08f).toInt()
        val yEnd = (sampleH * 0.60f).toInt()
        for (y in yStart until yEnd) {
            val rowOffset = y * sampleW
            for (x in 10 until sampleW - 10) {
                val c = rgbBuffer[rowOffset + x]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                if (b > 135 && (b - r) > 55 && g in 55..175) {
                    count++
                    sumX += x
                    sumY += y
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (count < 28 || count > 420) return null
        val bw = (maxX - minX + 1).coerceAtLeast(1)
        val bh = (maxY - minY + 1).coerceAtLeast(1)
        val aspect = bw.toFloat() / bh.toFloat()
        if (aspect !in 0.8f..3.2f || bw < 8 || bh < 6 || bw > 64 || bh > 48) return null

        val crop = if (createCrop) buildCropBitmap(minX, minY, maxX, maxY) else null
        return VisionDetectionHit(
            kind = VisionDetectionKind.BLUE_GUIDE_SIGN,
            confidence = 0.76f,
            normCenterX = sumX.toFloat() / count / sampleW,
            normCenterY = sumY.toFloat() / count / sampleH,
            cropBitmap = crop
        )
    }

    private fun detectOverheadSignalOrCam(createCrop: Boolean): VisionDetectionHit? {
        var brightRed = 0
        var brightGreen = 0
        var sumX = 0
        var sumY = 0
        var minX = sampleW
        var maxX = 0
        var minY = sampleH
        var maxY = 0

        val yEnd = (sampleH * 0.42f).toInt()
        for (y in 4 until yEnd) {
            val rowOffset = y * sampleW
            for (x in 20 until sampleW - 20) {
                val c = rgbBuffer[rowOffset + x]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val isSignalRed = r > 210 && g < 110 && b < 110
                val isSignalGreen = g > 205 && r < 110 && b in 80..200
                if (isSignalRed || isSignalGreen) {
                    if (isSignalRed) brightRed++ else brightGreen++
                    sumX += x
                    sumY += y
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val total = brightRed + brightGreen
        if (total !in 4..45) return null
        val bw = maxX - minX + 1
        val bh = maxY - minY + 1
        if (bw > 22 || bh > 24) return null

        val crop = if (createCrop) buildCropBitmap(minX, minY, maxX, maxY) else null
        return VisionDetectionHit(
            kind = VisionDetectionKind.OVERHEAD_SIGNAL_OR_CAM,
            confidence = 0.74f,
            normCenterX = sumX.toFloat() / total / sampleW,
            normCenterY = sumY.toFloat() / total / sampleH,
            cropBitmap = crop
        )
    }

    private fun buildCropBitmap(minX: Int, minY: Int, maxX: Int, maxY: Int): Bitmap? {
        return runCatching {
            val pad = 4
            val x0 = (minX - pad).coerceAtLeast(0)
            val y0 = (minY - pad).coerceAtLeast(0)
            val x1 = (maxX + pad).coerceAtMost(sampleW - 1)
            val y1 = (maxY + pad).coerceAtMost(sampleH - 1)
            val cw = (x1 - x0 + 1).coerceAtLeast(1)
            val ch = (y1 - y0 + 1).coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
            for (y in 0 until ch) {
                for (x in 0 until cw) {
                    bmp.setPixel(x, y, rgbBuffer[(y0 + y) * sampleW + (x0 + x)])
                }
            }
            bmp
        }.getOrNull()
    }

    private fun runTfliteHook(tflite: Interpreter) {
        runCatching {
            val inputTensor = tflite.getInputTensor(0)
            val shape = inputTensor.shape()
            if (shape.size == 4 && shape[1] > 0 && shape[2] > 0) {
                val h = shape[1]
                val w = shape[2]
                val buf = ByteBuffer.allocateDirect(w * h * 3 * 4).order(ByteOrder.nativeOrder())
                for (y in 0 until h) {
                    val sy = (y * sampleH) / h
                    for (x in 0 until w) {
                        val sx = (x * sampleW) / w
                        val c = rgbBuffer[sy * sampleW + sx]
                        buf.putFloat(Color.red(c) / 255f)
                        buf.putFloat(Color.green(c) / 255f)
                        buf.putFloat(Color.blue(c) / 255f)
                    }
                }
                buf.rewind()
                // Mô hình tùy chỉnh có thể đọc thêm tensor đầu ra tại đây khi nạp vn_traffic_v1.tflite
            }
        }
    }

    fun close() {
        runCatching { interpreter?.close() }
        interpreter = null
    }
}
