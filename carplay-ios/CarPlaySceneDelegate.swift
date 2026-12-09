import CarPlay
import AVFoundation

class CarPlaySceneDelegate: UIResponder, CPTemplateApplicationSceneDelegate {
    var interfaceController: CPInterfaceController?
    let synthesizer = AVSpeechSynthesizer()

    func templateApplicationScene(
        _ templateApplicationScene: CPTemplateApplicationScene,
        didConnect interfaceController: CPInterfaceController
    ) {
        self.interfaceController = interfaceController
        let mapTemplate = CPMapTemplate()
        mapTemplate.guidanceBackgroundColor = .systemGreen

        let searchButton = CPBarButton(title: "Tìm đường") { _ in
            self.speakVietnamese("Đang lắng nghe điểm đến tại Việt Nam")
        }
        mapTemplate.leadingNavigationBarButtons = [searchButton]
        interfaceController.setRootTemplate(mapTemplate, animated: true, completion: nil)
    }

    func startNavigation(to destinationName: String, distanceKm: Double, durationMin: Int) {
        guard let mapTemplate = interfaceController?.rootTemplate as? CPMapTemplate else { return }
        let dest = MKMapItem()
        dest.name = destinationName
        let estimates = CPTravelEstimates(
            distanceRemaining: Measurement(value: distanceKm, unit: UnitLength.kilometers),
            timeRemaining: TimeInterval(durationMin * 60)
        )
        let routeChoice = CPRouteChoice(
            summaryVariants: ["Tuyến nhanh nhất qua Quốc lộ / Cao tốc"],
            additionalInformationVariants: ["Có cảnh báo camera phạt nguội & tốc độ"],
            selectionSummaryVariants: [destinationName]
        )
        let trip = CPTrip(origin: MKMapItem.forCurrentLocation(), destination: dest, routeChoices: [routeChoice])
        let session = mapTemplate.startNavigationSession(for: trip)
        let maneuver = CPManeuver()
        maneuver.instructionVariants = ["Đi thẳng hướng \(destinationName)"]
        maneuver.initialTravelEstimates = estimates
        session.upcomingManeuvers = [maneuver]
        speakVietnamese("Bắt đầu dẫn đường tới \(destinationName)")
    }

    private func speakVietnamese(_ text: String) {
        let utterance = AVSpeechUtterance(string: text)
        utterance.voice = AVSpeechSynthesisVoice(language: "vi-VN")
        synthesizer.speak(utterance)
    }
}
