package vn.laixeviet.nav.engine

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream

object AiCropCache {
    private const val DIR_NAME = "ai_crops"
    private const val MAX_BYTES = 50L * 1024L * 1024L // Giới hạn cứng 50 MB (LRU)

    fun saveCrop(context: Context, id: String, bitmap: Bitmap): File? {
        return runCatching {
            val dir = File(context.cacheDir, DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            val safeId = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(dir, "$safeId.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
            }
            trimToMaxBytes(dir)
            file
        }.getOrNull()
    }

    fun getTotalBytes(context: Context): Long {
        val dir = File(context.cacheDir, DIR_NAME)
        if (!dir.exists()) return 0L
        return dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearAll(context: Context) {
        val dir = File(context.cacheDir, DIR_NAME)
        if (dir.exists()) {
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun trimToMaxBytes(dir: File) {
        val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= MAX_BYTES) break
            val len = f.length()
            if (f.delete()) {
                total -= len
            }
        }
    }
}
