package vn.laixeviet.nav.engine

import android.content.Context
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import org.json.JSONObject

data class OfflinePresetRegion(
    val id: String,
    val name: String,
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double,
    val minZoom: Double = 9.0,
    val maxZoom: Double = 14.0
)

data class DownloadedRegionInfo(
    val id: Long,
    val name: String,
    val completedSizeMb: Double,
    val isComplete: Boolean
)

object OfflineMapManager {
    val presetRegions: List<OfflinePresetRegion> = listOf(
        OfflinePresetRegion("kh_nt_cr", "Khánh Hòa (Phan Rang – Cam Ranh – Nha Trang)", 11.45, 108.85, 12.38, 109.32),
        OfflinePresetRegion("hcm_dnb", "TP. Hồ Chí Minh & Đông Nam Bộ", 10.55, 106.45, 11.15, 107.15),
        OfflinePresetRegion("hn_dbb", "Thủ đô Hà Nội & Lân cận", 20.80, 105.60, 21.30, 106.10),
        OfflinePresetRegion("dn_hue", "Đà Nẵng – Huế – Hội An", 15.80, 107.45, 16.55, 108.40),
        OfflinePresetRegion("dl_tn", "Đà Lạt – Lâm Đồng", 11.75, 108.25, 12.10, 108.65),
        OfflinePresetRegion("ct_mt", "Cần Thơ – Miền Tây", 9.90, 105.55, 10.20, 106.00)
    )

    fun listDownloadedRegions(context: Context, onResult: (List<DownloadedRegionInfo>) -> Unit) {
        runCatching {
            OfflineManager.getInstance(context.applicationContext)
                .listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                    override fun onList(offlineRegions: Array<OfflineRegion>?) {
                        val regions = offlineRegions?.toList().orEmpty()
                        if (regions.isEmpty()) {
                            onResult(emptyList())
                            return
                        }
                        val out = mutableListOf<DownloadedRegionInfo>()
                        var remaining = regions.size
                        regions.forEach { reg ->
                            val title = runCatching {
                                JSONObject(String(reg.metadata, Charsets.UTF_8)).optString("name", "Vùng #${reg.id}")
                            }.getOrDefault("Vùng #${reg.id}")
                            reg.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                                override fun onStatus(status: OfflineRegionStatus?) {
                                    val mb = (status?.completedResourceSize ?: 0L) / (1024.0 * 1024.0)
                                    out.add(DownloadedRegionInfo(reg.id, title, mb, status?.isComplete == true))
                                    remaining--
                                    if (remaining == 0) onResult(out.sortedBy { it.name })
                                }
                                override fun onError(error: String?) {
                                    out.add(DownloadedRegionInfo(reg.id, title, 0.0, false))
                                    remaining--
                                    if (remaining == 0) onResult(out.sortedBy { it.name })
                                }
                            })
                        }
                    }
                    override fun onError(error: String) {
                        onResult(emptyList())
                    }
                })
        }.onFailure { onResult(emptyList()) }
    }

    fun downloadRegion(
        context: Context,
        name: String,
        styleUrl: String,
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
        minZoom: Double,
        maxZoom: Double,
        density: Float,
        onProgress: (Int, String) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        runCatching {
            val mgr = OfflineManager.getInstance(context.applicationContext)
            val bounds = LatLngBounds.Builder()
                .include(LatLng(maxLat, maxLon))
                .include(LatLng(minLat, minLon))
                .build()
            val def = OfflineTilePyramidRegionDefinition(styleUrl, bounds, minZoom, maxZoom, density)
            val meta = JSONObject().put("name", name).toString().toByteArray(Charsets.UTF_8)
            mgr.createOfflineRegion(def, meta, object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                    offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                        override fun onStatusChanged(status: OfflineRegionStatus) {
                            val pct = if (status.requiredResourceCount > 0) {
                                (status.completedResourceCount * 100 / status.requiredResourceCount).toInt().coerceIn(0, 100)
                            } else 0
                            val mb = status.completedResourceSize / (1024.0 * 1024.0)
                            if (status.isComplete) {
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                onProgress(100, String.format("✅ %s (%.1f MB)", name, mb))
                                onComplete()
                            } else {
                                onProgress(pct, String.format("⏳ %s: %d%% (%.1f MB)", name, pct, mb))
                            }
                        }
                        override fun onError(error: OfflineRegionError) {
                            onError(error.message)
                        }
                        override fun mapboxTileCountLimitExceeded(limit: Long) {
                            onError("Vượt giới hạn $limit tile ngoại tuyến")
                        }
                    })
                }
                override fun onError(error: String) {
                    onError(error)
                }
            })
        }.onFailure {
            onError(it.localizedMessage ?: "Lỗi khởi tạo tải bản đồ ngoại tuyến")
        }
    }

    fun deleteRegion(context: Context, regionId: Long, onDone: () -> Unit) {
        runCatching {
            OfflineManager.getInstance(context.applicationContext)
                .listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                    override fun onList(offlineRegions: Array<OfflineRegion>?) {
                        val target = offlineRegions?.firstOrNull { it.id == regionId }
                        if (target == null) {
                            onDone()
                            return
                        }
                        target.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                            override fun onDelete() { onDone() }
                            override fun onError(error: String) { onDone() }
                        })
                    }
                    override fun onError(error: String) { onDone() }
                })
        }.onFailure { onDone() }
    }

    @Volatile private var lastCachedCorridorKey: String = ""

    fun autoCacheRouteCorridor(
        context: Context,
        styleUrl: String,
        coords: List<Pair<Double, Double>>,
        density: Float,
        onStatus: (String) -> Unit
    ) {
        if (coords.size < 2) return
        val minLat = coords.minOf { it.first } - 0.135
        val maxLat = coords.maxOf { it.first } + 0.135
        val minLon = coords.minOf { it.second } - 0.135
        val maxLon = coords.maxOf { it.second } + 0.135
        val key = String.format("%.2f,%.2f-%.2f,%.2f", minLat, minLon, maxLat, maxLon)
        if (key == lastCachedCorridorKey) return
        lastCachedCorridorKey = key
        onStatus("Đang tự lưu đệm hành lang 15km ngoại tuyến...")
        downloadRegion(
            context = context,
            name = "Hành lang tuyến (15km)",
            styleUrl = styleUrl,
            minLat = minLat.coerceIn(8.0, 23.5),
            minLon = minLon.coerceIn(102.0, 114.5),
            maxLat = maxLat.coerceIn(8.0, 23.5),
            maxLon = maxLon.coerceIn(102.0, 114.5),
            minZoom = 10.0,
            maxZoom = 13.0,
            density = density,
            onProgress = { _, msg -> onStatus(msg) },
            onComplete = { onStatus("Đã lưu đệm hành lang 15km dọc tuyến.") },
            onError = { /* silent fallback */ }
        )
    }
}
