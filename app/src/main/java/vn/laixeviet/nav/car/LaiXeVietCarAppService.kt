package vn.laixeviet.nav.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.Distance
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.car.app.validation.HostValidator
import java.time.ZonedDateTime

object CarNavState {
    @Volatile var currentInstruction: String = "Đi thẳng theo tuyến đường"
    @Volatile var distanceMeters: Int = 500
    @Volatile var speedLimitKmh: Int = 60
    @Volatile var remainingKm: Double = 0.0
    @Volatile var remainingDurationSec: Long = 0L
    @Volatile var laneSummary: String = ""
    @Volatile var alertBanner: String = "Lái Xe Việt — Đang theo dõi camera & tốc độ"
    @Volatile var isMuted: Boolean = false
    @Volatile var onStateChanged: (() -> Unit)? = null
    @Volatile var onToggleMute: (() -> Unit)? = null
    @Volatile var onQuickReportTraffic: (() -> Unit)? = null

    fun notifyUpdated() {
        onStateChanged?.invoke()
    }
}

class LaiXeVietCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = LaiXeVietCarScreen(carContext)
    }
}

class LaiXeVietCarScreen(carContext: CarContext) : Screen(carContext) {
    init {
        CarNavState.onStateChanged = {
            runCatching { invalidate() }
        }
    }

    override fun onGetTemplate(): NavigationTemplate {
        val instLower = CarNavState.currentInstruction.lowercase()
        val maneuverType = when {
            instLower.contains("rẽ trái") -> Maneuver.TYPE_TURN_NORMAL_LEFT
            instLower.contains("rẽ phải") -> Maneuver.TYPE_TURN_NORMAL_RIGHT
            instLower.contains("quay đầu") -> Maneuver.TYPE_U_TURN_LEFT
            instLower.contains("vòng xuyến") -> Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CW
            else -> Maneuver.TYPE_STRAIGHT
        }
        val roadInfo = buildString {
            append("Giới hạn ${CarNavState.speedLimitKmh} km/h")
            if (CarNavState.laneSummary.isNotBlank()) {
                append(" · Làn: ${CarNavState.laneSummary}")
            }
        }
        val step = Step.Builder(CarNavState.currentInstruction)
            .setManeuver(Maneuver.Builder(maneuverType).build())
            .setRoad(roadInfo)
            .build()

        val routingInfo = RoutingInfo.Builder()
            .setCurrentStep(
                step,
                Distance.create(CarNavState.distanceMeters.coerceAtLeast(10).toDouble(), Distance.UNIT_METERS)
            )
            .build()

        val remSec = CarNavState.remainingDurationSec.coerceAtLeast(60L)
        val estimate = TravelEstimate.Builder(
            Distance.create(CarNavState.remainingKm.coerceAtLeast(0.1), Distance.UNIT_KILOMETERS),
            ZonedDateTime.now().plusSeconds(remSec)
        )
            .setRemainingTimeSeconds(remSec)
            .setRemainingTimeColor(CarColor.GREEN)
            .build()

        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle(if (CarNavState.isMuted) "Bật âm" else "Tắt âm")
                    .setOnClickListener {
                        CarNavState.onToggleMute?.invoke()
                        invalidate()
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle("Báo kẹt")
                    .setOnClickListener {
                        CarNavState.onQuickReportTraffic?.invoke()
                        invalidate()
                    }
                    .build()
            )
            .build()

        return NavigationTemplate.Builder()
            .setNavigationInfo(routingInfo)
            .setDestinationTravelEstimate(estimate)
            .setActionStrip(actionStrip)
            .setBackgroundColor(CarColor.PRIMARY)
            .build()
    }
}
