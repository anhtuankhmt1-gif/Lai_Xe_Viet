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
    @Volatile var alertBanner: String = "Lái Xe Việt — Đang theo dõi camera & tốc độ"
}

class LaiXeVietCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = LaiXeVietCarScreen(carContext)
    }
}

class LaiXeVietCarScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): NavigationTemplate {
        val instLower = CarNavState.currentInstruction.lowercase()
        val maneuverType = when {
            instLower.contains("rẽ trái") -> Maneuver.TYPE_TURN_NORMAL_LEFT
            instLower.contains("rẽ phải") -> Maneuver.TYPE_TURN_NORMAL_RIGHT
            instLower.contains("quay đầu") -> Maneuver.TYPE_U_TURN_LEFT
            instLower.contains("vòng xuyến") -> Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CW
            else -> Maneuver.TYPE_STRAIGHT
        }
        val step = Step.Builder(CarNavState.currentInstruction)
            .setManeuver(Maneuver.Builder(maneuverType).build())
            .setRoad("Giới hạn ${CarNavState.speedLimitKmh} km/h")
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
                    .setTitle("Làm mới")
                    .setOnClickListener { invalidate() }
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
