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
    @Volatile var currentInstruction: String = "Đi thẳng theo Quốc lộ 1"
    @Volatile var distanceMeters: Int = 500
    @Volatile var speedLimitKmh: Int = 60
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
        val step = Step.Builder(CarNavState.currentInstruction)
            .setManeuver(Maneuver.Builder(Maneuver.TYPE_STRAIGHT).build())
            .setRoad("Giới hạn ${CarNavState.speedLimitKmh} km/h")
            .build()

        val routingInfo = RoutingInfo.Builder()
            .setCurrentStep(
                step,
                Distance.create(CarNavState.distanceMeters.toDouble(), Distance.UNIT_METERS)
            )
            .build()

        val estimate = TravelEstimate.Builder(
            Distance.create(12.5, Distance.UNIT_KILOMETERS),
            ZonedDateTime.now().plusMinutes(15)
        )
            .setRemainingTimeSeconds(900)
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
