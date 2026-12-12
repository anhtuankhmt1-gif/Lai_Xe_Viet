package vn.laixeviet.nav.engine

import android.content.Context
import vn.laixeviet.nav.ui.VoiceProfile

enum class RerouteSensitivity(val label: String, val thresholdMeters: Double) {
    LOW("Thấp", 60.0),
    MEDIUM("Trung bình", 35.0),
    HIGH("Cao", 20.0)
}

enum class RouteLineColorMode(val label: String, val hexColor: String) {
    AUTO("Tự động", "#0EA5E9"),
    BLUE("Xanh dương", "#2563EB"),
    CYAN("Xanh ngọc", "#06B6D4"),
    GREEN("Xanh lá", "#10B981"),
    PURPLE("Tím", "#7C3AED"),
    ORANGE("Cam", "#F97316")
}

enum class VehicleType(val label: String, val speedOffsetKmh: Int) {
    CAR("Ô tô con", 0),
    PICKUP("Xe bán tải", 0),
    BUS_TRUCK_SMALL("Khách / Tải nhỏ", -10),
    TRUCK_HEAVY("Tải nặng / Cont", -20)
}

enum class VehicleIconStyle(val label: String, val drawableName: String) {
    CAR_BLUE("Xe con", "xe_con"),
    SUV_WHITE("Xe SUV", "xe_suv"),
    PICKUP("Bán tải", "xe_ban_tai"),
    TRUCK_LIGHT("Tải nhẹ", "xe_tai_nhe"),
    TRUCK("Xe tải", "xe_tai"),
    TRUCK_CONT("Xe Cont", "xe_cont"),
    MOTORBIKE("Xe máy", "xe_may")
}

enum class VehicleIconSize(val label: String, val scale: Float) {
    XS("Rất nhỏ", 0.55f),
    SMALL("Nhỏ", 0.78f),
    MEDIUM("Vừa", 1.0f),
    LARGE("Lớn", 1.35f),
    XLARGE("Rất lớn", 1.75f)
}

enum class VehicleColor(val label: String, val hexColor: String) {
    YELLOW("Vàng", "#FACC15"),
    BLUE("Xanh", "#2563EB"),
    WHITE("Trắng", "#F8FAFC"),
    BLACK("Đen", "#1E293B"),
    RED("Đỏ", "#DC2626"),
    SILVER("Bạc", "#94A3B8")
}

enum class MapStyleMode(val label: String) {
    LIGHT_3D("3D Sáng"),
    DARK_NIGHT("Ban đêm"),
    SATELLITE("Vệ tinh")
}

data class AppSettings(
    // Cài đặt bản đồ
    val mapStyleMode: MapStyleMode = MapStyleMode.LIGHT_3D,
    val is3dPerspective: Boolean = true,
    val vehicleIconStyle: VehicleIconStyle = VehicleIconStyle.CAR_BLUE,
    val vehicleColor: VehicleColor = VehicleColor.YELLOW,
    val vehicleIconSize: VehicleIconSize = VehicleIconSize.LARGE,
    val vehicleIconScale: Float = 1.25f,
    val vehicleFollowScale: Float = 1.15f,
    val vehicleFreeScale: Float = 1.15f,
    val offlineModeEnabled: Boolean = false,
    val autoCacheRouteTiles: Boolean = true,
    // Cài đặt cảnh báo
    val dingOnAlert: Boolean = false,
    val showCameraLayer: Boolean = true,
    val vehicleType: VehicleType = VehicleType.CAR,
    val peakHourRestrictions: Boolean = true,
    val speedWarningMargin: Int = 0,
    val alertCamPhatNguoi: Boolean = true,
    val alertCamTocDo: Boolean = true,
    val alertCamDenDo: Boolean = true,
    val alertCamGiaoThong: Boolean = true,
    val alertSpeedSigns: Boolean = true,
    val autoSyncCommunitySigns: Boolean = true,
    val askBeforeLearningFromOthers: Boolean = true,
    // Cài đặt dẫn đường
    val turnAnnounceMeters: Int = 50,
    val rerouteSensitivity: RerouteSensitivity = RerouteSensitivity.MEDIUM,
    val focusNavigationMode: Boolean = false,
    val routeLineColorMode: RouteLineColorMode = RouteLineColorMode.AUTO,
    val showTrafficLayer: Boolean = true,
    val showTollAlerts: Boolean = true,
    val showRestStops: Boolean = true,
    val avoidTolls: Boolean = false,
    val avoidMotorways: Boolean = false,
    val defaultNavZoom: Float = 16.0f,
    val vehicleTollGroup: Int = 1,
    // AI & GPS (Cài đặt khác)
    val aiGpsLatencyReduction: Boolean = true,
    val aiGpsDenoise: Boolean = true,
    val gpsSpeedOffsetKmh: Int = 0,
    val saveTripHistory: Boolean = true,
    val showFloatingAiBubble: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val wakeWordPhrase: String = "Chào Lái Xe",
    val geminiApiKey: String = "",
    val goongApiKey: String = "",
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = "",
    // Android Auto & Lớp phụ
    val allowAndroidAuto: Boolean = true,
    val allowAppleCarPlay: Boolean = true,
    val alertSideRight: Boolean = false,
    val showEvStations: Boolean = true,
    val isConvoyEnabled: Boolean = false,
    val cameraAiEnabled: Boolean = false,
    val cameraAiAutoDim: Boolean = true,
    val cameraAiSaveCrops: Boolean = false,
    val googleDriveAccountEmail: String = "",
    val googleDriveBackupUri: String = "",
    val autoSyncGoogleDrive: Boolean = false,
    val vietmapBridgeEnabled: Boolean = true
)

object SettingsStore {
    private const val PREFS_NAME = "laixeviet_settings_prefs"

    fun load(context: Context): Pair<AppSettings, VoiceProfile> {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val def = AppSettings()
        val settings = AppSettings(
            mapStyleMode = enumValueOrDefault(p.getString("mapStyleMode", null), def.mapStyleMode),
            is3dPerspective = p.getBoolean("is3dPerspective", def.is3dPerspective),
            vehicleIconStyle = enumValueOrDefault(p.getString("vehicleIconStyle", null), def.vehicleIconStyle),
            vehicleColor = enumValueOrDefault(p.getString("vehicleColor", null), def.vehicleColor),
            vehicleIconSize = enumValueOrDefault(p.getString("vehicleIconSize", null), def.vehicleIconSize),
            vehicleIconScale = p.getFloat("vehicleIconScale", def.vehicleIconScale),
            vehicleFollowScale = p.getFloat("vehicleFollowScale", p.getFloat("vehicleIconScale", def.vehicleFollowScale)),
            vehicleFreeScale = p.getFloat("vehicleFreeScale", p.getFloat("vehicleIconScale", def.vehicleFreeScale)),
            offlineModeEnabled = p.getBoolean("offlineModeEnabled", def.offlineModeEnabled),
            autoCacheRouteTiles = p.getBoolean("autoCacheRouteTiles", def.autoCacheRouteTiles),
            dingOnAlert = p.getBoolean("dingOnAlert", def.dingOnAlert),
            showCameraLayer = p.getBoolean("showCameraLayer", def.showCameraLayer),
            vehicleType = enumValueOrDefault(p.getString("vehicleType", null), def.vehicleType),
            peakHourRestrictions = p.getBoolean("peakHourRestrictions", def.peakHourRestrictions),
            speedWarningMargin = p.getInt("speedWarningMargin", def.speedWarningMargin),
            alertCamPhatNguoi = p.getBoolean("alertCamPhatNguoi", def.alertCamPhatNguoi),
            alertCamTocDo = p.getBoolean("alertCamTocDo", def.alertCamTocDo),
            alertCamDenDo = p.getBoolean("alertCamDenDo", def.alertCamDenDo),
            alertCamGiaoThong = p.getBoolean("alertCamGiaoThong", def.alertCamGiaoThong),
            alertSpeedSigns = p.getBoolean("alertSpeedSigns", def.alertSpeedSigns),
            autoSyncCommunitySigns = p.getBoolean("autoSyncCommunitySigns", def.autoSyncCommunitySigns),
            askBeforeLearningFromOthers = p.getBoolean("askBeforeLearningFromOthers", def.askBeforeLearningFromOthers),
            turnAnnounceMeters = p.getInt("turnAnnounceMeters", def.turnAnnounceMeters),
            rerouteSensitivity = enumValueOrDefault(p.getString("rerouteSensitivity", null), def.rerouteSensitivity),
            focusNavigationMode = p.getBoolean("focusNavigationMode", def.focusNavigationMode),
            routeLineColorMode = enumValueOrDefault(p.getString("routeLineColorMode", null), def.routeLineColorMode),
            showTrafficLayer = p.getBoolean("showTrafficLayer", def.showTrafficLayer),
            showTollAlerts = p.getBoolean("showTollAlerts", def.showTollAlerts),
            showRestStops = p.getBoolean("showRestStops", def.showRestStops),
            avoidTolls = p.getBoolean("avoidTolls", def.avoidTolls),
            avoidMotorways = p.getBoolean("avoidMotorways", def.avoidMotorways),
            defaultNavZoom = p.getFloat("defaultNavZoom", def.defaultNavZoom),
            vehicleTollGroup = p.getInt("vehicleTollGroup", def.vehicleTollGroup).coerceIn(1, 5),
            aiGpsLatencyReduction = p.getBoolean("aiGpsLatencyReduction", def.aiGpsLatencyReduction),
            aiGpsDenoise = p.getBoolean("aiGpsDenoise", def.aiGpsDenoise),
            gpsSpeedOffsetKmh = p.getInt("gpsSpeedOffsetKmh", def.gpsSpeedOffsetKmh),
            saveTripHistory = p.getBoolean("saveTripHistory", def.saveTripHistory),
            showFloatingAiBubble = p.getBoolean("showFloatingAiBubble", def.showFloatingAiBubble),
            wakeWordEnabled = false,
            wakeWordPhrase = p.getString("wakeWordPhrase", def.wakeWordPhrase) ?: def.wakeWordPhrase,
            geminiApiKey = p.getString("geminiApiKey", def.geminiApiKey) ?: def.geminiApiKey,
            goongApiKey = p.getString("goongApiKey", def.goongApiKey) ?: def.goongApiKey,
            supabaseUrl = p.getString("supabaseUrl", def.supabaseUrl) ?: def.supabaseUrl,
            supabaseAnonKey = p.getString("supabaseAnonKey", def.supabaseAnonKey) ?: def.supabaseAnonKey,
            allowAndroidAuto = true,
            allowAppleCarPlay = p.getBoolean("allowAppleCarPlay", def.allowAppleCarPlay),
            alertSideRight = p.getBoolean("alertSideRight", def.alertSideRight),
            showEvStations = p.getBoolean("showEvStations", def.showEvStations),
            isConvoyEnabled = p.getBoolean("isConvoyEnabled", def.isConvoyEnabled),
            cameraAiEnabled = p.getBoolean("cameraAiEnabled", def.cameraAiEnabled),
            cameraAiAutoDim = p.getBoolean("cameraAiAutoDim", def.cameraAiAutoDim),
            cameraAiSaveCrops = p.getBoolean("cameraAiSaveCrops", def.cameraAiSaveCrops),
            googleDriveAccountEmail = p.getString("googleDriveAccountEmail", def.googleDriveAccountEmail) ?: def.googleDriveAccountEmail,
            googleDriveBackupUri = p.getString("googleDriveBackupUri", def.googleDriveBackupUri) ?: def.googleDriveBackupUri,
            autoSyncGoogleDrive = p.getBoolean("autoSyncGoogleDrive", def.autoSyncGoogleDrive),
            vietmapBridgeEnabled = p.getBoolean("vietmapBridgeEnabled", def.vietmapBridgeEnabled)
        )
        val voice = enumValueOrDefault(p.getString("voiceProfile", null), VoiceProfile.NU_CHUAN)
        return settings to voice
    }

    fun save(context: Context, settings: AppSettings, voiceProfile: VoiceProfile) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            putString("mapStyleMode", settings.mapStyleMode.name)
            putBoolean("is3dPerspective", settings.is3dPerspective)
            putString("vehicleIconStyle", settings.vehicleIconStyle.name)
            putString("vehicleColor", settings.vehicleColor.name)
            putString("vehicleIconSize", settings.vehicleIconSize.name)
            putFloat("vehicleIconScale", settings.vehicleIconScale)
            putFloat("vehicleFollowScale", settings.vehicleFollowScale)
            putFloat("vehicleFreeScale", settings.vehicleFreeScale)
            putBoolean("offlineModeEnabled", settings.offlineModeEnabled)
            putBoolean("autoCacheRouteTiles", settings.autoCacheRouteTiles)
            putBoolean("dingOnAlert", settings.dingOnAlert)
            putBoolean("showCameraLayer", settings.showCameraLayer)
            putString("vehicleType", settings.vehicleType.name)
            putBoolean("peakHourRestrictions", settings.peakHourRestrictions)
            putInt("speedWarningMargin", settings.speedWarningMargin)
            putBoolean("alertCamPhatNguoi", settings.alertCamPhatNguoi)
            putBoolean("alertCamTocDo", settings.alertCamTocDo)
            putBoolean("alertCamDenDo", settings.alertCamDenDo)
            putBoolean("alertCamGiaoThong", settings.alertCamGiaoThong)
            putBoolean("alertSpeedSigns", settings.alertSpeedSigns)
            putBoolean("autoSyncCommunitySigns", settings.autoSyncCommunitySigns)
            putBoolean("askBeforeLearningFromOthers", settings.askBeforeLearningFromOthers)
            putInt("turnAnnounceMeters", settings.turnAnnounceMeters)
            putString("rerouteSensitivity", settings.rerouteSensitivity.name)
            putBoolean("focusNavigationMode", settings.focusNavigationMode)
            putString("routeLineColorMode", settings.routeLineColorMode.name)
            putBoolean("showTrafficLayer", settings.showTrafficLayer)
            putBoolean("showTollAlerts", settings.showTollAlerts)
            putBoolean("showRestStops", settings.showRestStops)
            putBoolean("avoidTolls", settings.avoidTolls)
            putBoolean("avoidMotorways", settings.avoidMotorways)
            putFloat("defaultNavZoom", settings.defaultNavZoom)
            putInt("vehicleTollGroup", settings.vehicleTollGroup.coerceIn(1, 5))
            putBoolean("aiGpsLatencyReduction", settings.aiGpsLatencyReduction)
            putBoolean("aiGpsDenoise", settings.aiGpsDenoise)
            putInt("gpsSpeedOffsetKmh", settings.gpsSpeedOffsetKmh)
            putBoolean("saveTripHistory", settings.saveTripHistory)
            putBoolean("showFloatingAiBubble", settings.showFloatingAiBubble)
            putBoolean("wakeWordEnabled", settings.wakeWordEnabled)
            putString("wakeWordPhrase", settings.wakeWordPhrase)
            putString("geminiApiKey", settings.geminiApiKey)
            putString("goongApiKey", settings.goongApiKey)
            putString("supabaseUrl", settings.supabaseUrl)
            putString("supabaseAnonKey", settings.supabaseAnonKey)
            putBoolean("allowAndroidAuto", settings.allowAndroidAuto)
            putBoolean("allowAppleCarPlay", settings.allowAppleCarPlay)
            putBoolean("alertSideRight", settings.alertSideRight)
            putBoolean("showEvStations", settings.showEvStations)
            putBoolean("isConvoyEnabled", settings.isConvoyEnabled)
            putBoolean("cameraAiEnabled", settings.cameraAiEnabled)
            putBoolean("cameraAiAutoDim", settings.cameraAiAutoDim)
            putBoolean("cameraAiSaveCrops", settings.cameraAiSaveCrops)
            putString("googleDriveAccountEmail", settings.googleDriveAccountEmail)
            putString("googleDriveBackupUri", settings.googleDriveBackupUri)
            putBoolean("autoSyncGoogleDrive", settings.autoSyncGoogleDrive)
            putBoolean("vietmapBridgeEnabled", settings.vietmapBridgeEnabled)
            putString("voiceProfile", voiceProfile.name)
            apply()
        }
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(name: String?, default: T): T {
        if (name.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }
}
