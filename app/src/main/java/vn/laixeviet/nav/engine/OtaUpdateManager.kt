package vn.laixeviet.nav.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import vn.laixeviet.nav.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val title: String,
    val changelog: String,
    val publishedAt: String,
    val downloadUrl: String,
    val remoteVersionCode: Int,
    val hasUpdate: Boolean
)

object OtaUpdateManager {
    private val RELEASE_API_ENDPOINTS = listOf(
        "https://api.github.com/repos/anhtuankhmt1-gif/Lai_Xe_Viet/releases/latest",
        "https://api.github.com/repos/anhtuankhmt1-gif/L-i-xe-vi-t/releases/latest"
    )

    private fun parseSemver(version: String): Triple<Int, Int, Int> {
        val clean = version.trim().removePrefix("v").removePrefix("V")
        val parts = clean.split(".")
        return Triple(
            parts.getOrNull(0)?.toIntOrNull() ?: 0,
            parts.getOrNull(1)?.toIntOrNull() ?: 0,
            parts.getOrNull(2)?.toIntOrNull() ?: 0
        )
    }

    private fun isRemoteNewer(remote: Triple<Int, Int, Int>, local: Triple<Int, Int, Int>): Boolean {
        if (remote.first != local.first) return remote.first > local.first
        if (remote.second != local.second) return remote.second > local.second
        return remote.third > local.third
    }

    suspend fun checkLatestRelease(): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            var lastCode = 0
            var bestRelease: ReleaseInfo? = null
            val localSemver = parseSemver(BuildConfig.VERSION_NAME)

            for (endpoint in RELEASE_API_ENDPOINTS) {
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "LaiXeVietNav/${BuildConfig.VERSION_NAME}")
                    connectTimeout = 6000
                    readTimeout = 6000
                }
                val code = conn.responseCode
                lastCode = code
                if (code !in 200..299) continue
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "v1.0.0")
                val name = json.optString("name", tag)
                val rawChangelog = json.optString("body", "Cải thiện hiệu năng và dữ liệu giao thông.")
                val changelog = rawChangelog
                    .replace(Regex("vietmap\\s*live", RegexOption.IGNORE_CASE), "Lái Xe Việt")
                    .replace(Regex("vietmap", RegexOption.IGNORE_CASE), "Lái Xe Việt")
                val published = json.optString("published_at", "").take(10)

                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val aName = a.optString("name", "")
                        if (aName.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url", "")
                            break
                        }
                    }
                }
                if (apkUrl.isBlank()) continue

                val remoteSemver = parseSemver(tag)
                val remoteCode = remoteSemver.first * 10000 + remoteSemver.second * 100 + remoteSemver.third
                val hasUpdate = isRemoteNewer(remoteSemver, localSemver) || remoteCode > BuildConfig.VERSION_CODE
                val info = ReleaseInfo(
                    tagName = tag,
                    title = name,
                    changelog = changelog.trim(),
                    publishedAt = published,
                    downloadUrl = apkUrl,
                    remoteVersionCode = remoteCode,
                    hasUpdate = hasUpdate
                )
                if (bestRelease == null || isRemoteNewer(remoteSemver, parseSemver(bestRelease.tagName))) {
                    bestRelease = info
                }
            }

            bestRelease ?: throw IllegalStateException("Chưa tìm thấy bản phát hành có tệp .apk trên GitHub (HTTP $lastCode).")
        }
    }

    suspend fun downloadAndInstallApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updateDir, "laixeviet-update.apk")
            if (apkFile.exists()) apkFile.delete()

            var currentUrl = downloadUrl
            var conn: HttpURLConnection
            var redirects = 0
            while (true) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "LaiXeVietNav/${BuildConfig.VERSION_NAME}")
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308) && redirects < 5) {
                    val loc = conn.getHeaderField("Location") ?: break
                    conn.disconnect()
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                } else {
                    break
                }
            }
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Không tải được APK (HTTP ${conn.responseCode}).")
            }
            val totalBytes = conn.contentLengthLong.coerceAtLeast(1L)
            var downloaded = 0L

            conn.inputStream.use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        downloaded += read
                        onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }

            withContext(Dispatchers.Main) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    !context.packageManager.canRequestPackageInstalls()
                ) {
                    val permIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(permIntent)
                } else {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        apkFile
                    )
                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(installIntent)
                }
            }
        }
    }
}
