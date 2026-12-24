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
    private(set) var notificationAuthState: NotificationAuthState = .notDetermined
    private(set) var alarmAuthState: NotificationAuthState = .notDetermined

    private let viewModel: PrayerViewModel
    private let location = LocationService()
    private let notificationScheduler = PrayerNotificationScheduler.shared
    private var observation: Task<Void, Never>?
    private var timeZoneObserver: NSObjectProtocol?
    private var lastSyncedWidgetSettings: WidgetPrayerSettings?
    private var lastScheduleKey: String?

    init() {
        let viewModel = PrayerViewModel()
        self.viewModel = viewModel
        self.state = viewModel.uiState.value
        syncWidgetSettings(viewModel.uiState.value.settings)
        location.onHeading = { [weak self] value in self?.heading = value }

        timeZoneObserver = NotificationCenter.default.addObserver(
            forName: .NSSystemTimeZoneDidChange,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.rescheduleNotifications(force: true)
            }
        }

        observation = Task { [weak self] in
            for await next in viewModel.uiState {
                self?.state = next
                self?.syncWidgetSettings(next.settings)
                self?.rescheduleNotificationsIfChanged(next)
            }
        }

        Task { [weak self] in
            await self?.refreshNotificationAuth()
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

    private func scheduleKey(for state: PrayerUiState) -> String {
        let alerts = PrayerNotificationModelsKt.OBLIGATORY_PRAYERS.map { prayer -> String in
            let cfg = state.notifications.forPrayer(prayer: prayer)
            return "\(prayer.name):\(cfg.mode.name):\(cfg.ringtoneId):\(cfg.intrusiveAlarm):\(cfg.remindBeforeMinutes):\(cfg.remindBeforeSunriseMinutes)"
        }.joined(separator: ",")
        return "\(state.settings.latitude),\(state.settings.longitude)|\(state.settings.method.name)|\(state.settings.madhab.name)|\(TimeZone.current.identifier)|\(alerts)"
    }

    private func rescheduleNotificationsIfChanged(_ state: PrayerUiState) {
        let key = scheduleKey(for: state)
        guard key != lastScheduleKey else { return }
        lastScheduleKey = key
        Task { [weak self] in
            guard let self else { return }
            await notificationScheduler.reschedule(
                prayerSettings: state.settings,
                notificationSettings: state.notifications,
                force: false
            )
        }
    }

    func rescheduleNotifications(force: Bool = true) {
        lastScheduleKey = scheduleKey(for: state)
        let snapshot = state
        Task { [weak self] in
            guard let self else { return }
            notificationAuthState = await notificationScheduler.authorizationState()
            alarmAuthState = notificationScheduler.alarmAuthorizationState()
            await notificationScheduler.reschedule(
                prayerSettings: snapshot.settings,
                notificationSettings: snapshot.notifications,
                force: force
            )
        }
    }

    func handleAppDidBecomeActive() {
        rescheduleNotifications(force: true)
    }

    func handleAppEnteredBackground() {
        notificationScheduler.scheduleBackgroundRefreshIfNeeded(
            hasEnabledAlerts: state.notifications.hasAnyEnabledAlert()
        )
    }

    func refreshNotificationAuth() async {
        notificationAuthState = await notificationScheduler.authorizationState()
        alarmAuthState = notificationScheduler.alarmAuthorizationState()
    }

    func requestPermissionsIfNeeded(includeAlarm: Bool) {
        Task { [weak self] in
            guard let self else { return }
            let notifStatus = await notificationScheduler.requestAuthorizationIfNeeded()
            notificationAuthState = notifStatus
            if includeAlarm {
                alarmAuthState = await notificationScheduler.requestAlarmAuthorizationIfNeeded()
            }
            rescheduleNotifications(force: true)
        }
    }

    func openNotificationSettings() {
        notificationScheduler.openSettings()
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

    func setAlertMode(for prayer: PrayerName, mode: PrayerAlertMode) {
        let cfg = state.notifications.forPrayer(prayer: prayer)
        viewModel.setPrayerAlertMode(prayer: prayer, mode: mode)
        if mode != .off {
            let needsAlarm = cfg.intrusiveAlarm && (mode == .adhan || mode == .ringtone || mode == .tone)
            requestPermissionsIfNeeded(includeAlarm: needsAlarm)
        }
    }

    func setRingtone(for prayer: PrayerName, id: String, name: String) {
        viewModel.setPrayerRingtone(prayer: prayer, id: id, name: name)
    }

    func setIntrusiveAlarm(for prayer: PrayerName, enabled: Bool) {
        viewModel.setPrayerIntrusiveAlarm(prayer: prayer, enabled: enabled)
        if enabled {
            requestPermissionsIfNeeded(includeAlarm: true)
        }
    }

    func setRemindBefore(for prayer: PrayerName, minutes: Int32) {
        viewModel.setPrayerRemindBefore(prayer: prayer, minutes: minutes)
        if minutes > 0 {
            requestPermissionsIfNeeded(includeAlarm: false)
        }
    }

    func setFajrRemindBeforeSunrise(minutes: Int32) {
        viewModel.setFajrRemindBeforeSunrise(minutes: minutes)
        if minutes > 0 {
            requestPermissionsIfNeeded(includeAlarm: false)
        }
    }

    func applyAlertToAll(from prayer: PrayerName) {
        let cfg = state.notifications.forPrayer(prayer: prayer)
        viewModel.applyAlertToAll(sourcePrayer: prayer)
        if cfg.isEnabledFor(prayer: prayer) {
            requestPermissionsIfNeeded(includeAlarm: cfg.isAlarmActive)
        }
    }

    func markAlertHintSeen() {
        viewModel.markAlertHintSeen()
    }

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
