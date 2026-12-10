package vn.laixeviet.nav.engine

enum class RerouteSensitivity(val label: String, val thresholdMeters: Double) {
    LOW("Thấp", 60.0),
    MEDIUM("Trung bình", 35.0),
    HIGH("Cao", 20.0)
}

enum class RouteLineColorMode(val label: String, val hexColor: String) {
    AUTO("Tự động", "#06B6D4"),
    BLUE("Xanh dương", "#1D4ED8")
}

enum class VehicleType(val label: String, val speedOffsetKmh: Int) {
    CAR("Ô tô con", 0),
    PICKUP("Xe bán tải", 0),
    BUS_TRUCK_SMALL("Khách / Tải nhỏ", -10),
    TRUCK_HEAVY("Tải nặng / Cont", -20)
}

enum class VehicleIconStyle(val label: String, val emoji: String) {
    CAR_BLUE("Sedan", "🚗"),
    SUV_WHITE("SUV", "🚙"),
    PICKUP("Bán tải", "🛻"),
    TRUCK("Xe tải", "🚚"),
    MOTORBIKE("Xe máy", "🏍️"),
    NAV_ARROW("Mũi tên", "➤")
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
    val offlineModeEnabled: Boolean = false,
    val autoCacheRouteTiles: Boolean = true,
    // Cài đặt cảnh báo
    val dingOnAlert: Boolean = true,
    val showCameraLayer: Boolean = true,
    val vehicleType: VehicleType = VehicleType.CAR,
    val peakHourRestrictions: Boolean = true,
    val speedWarningMargin: Int = 0,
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
    // AI & GPS (Cài đặt khác)
    val aiGpsLatencyReduction: Boolean = true,
    val aiGpsDenoise: Boolean = true,
    val gpsSpeedOffsetKmh: Int = 0,
    val saveTripHistory: Boolean = true,
    val showFloatingAiBubble: Boolean = true,
    // Android Auto & Lớp phụ
    val allowAndroidAuto: Boolean = true,
    val alertSideRight: Boolean = false,
    val showEvStations: Boolean = true,
    val isConvoyEnabled: Boolean = false
)
