import CoreLocation
import Observation
import Shared
import SwiftUI
import WidgetKit

/// Bridges the shared `PrayerViewModel` to SwiftUI. Renders `uiState`; forwards actions.
@MainActor
@Observable
final class PrayerStore {
    private(set) var state: PrayerUiState
    private(set) var isLocating = false
    private(set) var heading: Double?

    private let viewModel: PrayerViewModel
    private let location = LocationService()
    private var observation: Task<Void, Never>?
    private var lastSyncedWidgetSettings: WidgetPrayerSettings?

    init() {
        let viewModel = PrayerViewModel()
        self.viewModel = viewModel
        self.state = viewModel.uiState.value
        syncWidgetSettings(viewModel.uiState.value.settings)
        location.onHeading = { [weak self] value in self?.heading = value }
        observation = Task { [weak self] in
            for await next in viewModel.uiState {
                self?.state = next
                self?.syncWidgetSettings(next.settings)
            }
        }
    }

    private func syncWidgetSettings(_ settings: PrayerSettings) {
        let payload = WidgetPrayerSettings(
            latitude: settings.latitude,
            longitude: settings.longitude,
            cityName: settings.cityName,
            methodName: settings.method.name,
            madhabName: settings.madhab.name
        )
        guard payload != lastSyncedWidgetSettings else { return }
        lastSyncedWidgetSettings = payload
        payload.save()
        WidgetCenter.shared.reloadTimelines(ofKind: WirdAppGroup.nextPrayerWidgetKind)
    }

    func refreshLocation() {
        guard !isLocating else { return }
        isLocating = true
        Task {
            if let fix = await location.requestFix() {
                viewModel.updateLocation(lat: fix.latitude, lon: fix.longitude, city: fix.city)
            }
            isLocating = false
        }
    }

    func setMethod(_ method: PrayerMethod) { viewModel.setMethod(method: method) }
    func setMadhab(_ madhab: AsrMadhab) { viewModel.setMadhab(madhab: madhab) }

    func startHeading() { location.startHeading() }
    func stopHeading() {
        location.stopHeading()
        heading = nil
    }
}

struct LocationFix {
    let latitude: Double
    let longitude: Double
    let city: String
}

/// `CLLocationManager` wrapper: one-shot fix reverse-geocoded by `CLGeocoder`, plus live heading.
@MainActor
final class LocationService: NSObject, @preconcurrency CLLocationManagerDelegate {
    var onHeading: ((Double) -> Void)?

    private let manager = CLLocationManager()
    private var fixContinuation: CheckedContinuation<CLLocation?, Never>?

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
    }

    func requestFix() async -> LocationFix? {
        guard fixContinuation == nil else { return nil }
        let location: CLLocation? = await withCheckedContinuation { continuation in
            fixContinuation = continuation
            switch manager.authorizationStatus {
            case .denied, .restricted: finishFix(nil)
            case .notDetermined: manager.requestWhenInUseAuthorization()
            default: manager.requestLocation()
            }
        }
        guard let location else { return nil }
        let city = await Self.cityName(for: location)
        return LocationFix(latitude: location.coordinate.latitude, longitude: location.coordinate.longitude, city: city)
    }

    private static func cityName(for location: CLLocation) async -> String {
        let marks = try? await CLGeocoder().reverseGeocodeLocation(location)
        let mark = marks?.first
        return mark?.locality ?? mark?.subAdministrativeArea ?? mark?.administrativeArea ?? "Current location"
    }

    func startHeading() {
        guard CLLocationManager.headingAvailable() else { return }
        if manager.authorizationStatus == .notDetermined { manager.requestWhenInUseAuthorization() }
        manager.startUpdatingHeading()
    }

    func stopHeading() { manager.stopUpdatingHeading() }

    private func finishFix(_ location: CLLocation?) {
        fixContinuation?.resume(returning: location)
        fixContinuation = nil
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        guard fixContinuation != nil else { return }
        switch manager.authorizationStatus {
        case .authorizedAlways, .authorizedWhenInUse: manager.requestLocation()
        case .denied, .restricted: finishFix(nil)
        default: break
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        finishFix(locations.last)
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        finishFix(nil)
    }

    func locationManager(_ manager: CLLocationManager, didUpdateHeading newHeading: CLHeading) {
        let value = newHeading.trueHeading >= 0 ? newHeading.trueHeading : newHeading.magneticHeading
        onHeading?(value)
    }
}
