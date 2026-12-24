import BackgroundTasks
import Foundation
import Shared
import UIKit
import UserNotifications

enum NotificationAuthState: Equatable {
    case notDetermined
    case denied
    case authorized
}

/// Manages local prayer notifications on iOS within the 64-pending-notification limit.
///
/// Custom short adhan recordings (< 30s) can be added to the `iosApp` bundle as
/// `adhan_short.caf` and `fajr_adhan_short.caf` (and optional `alarm_short.caf`).
/// When absent, alerts gracefully fall back to the default notification sound.
@MainActor
final class PrayerNotificationScheduler {
    static let shared = PrayerNotificationScheduler()
    static let backgroundTaskIdentifier = "app.wird.ios.prayer-refresh"

    private let center = UNUserNotificationCenter.current()
    private let defaultsKeyLastFingerprint = "wird.prayer.notifications.lastFingerprint"
    private var lastFingerprint: String?

    private init() {
        lastFingerprint = UserDefaults.standard.string(forKey: defaultsKeyLastFingerprint)
    }

    func authorizationState() async -> NotificationAuthState {
        let settings = await center.notificationSettings()
        switch settings.authorizationStatus {
        case .notDetermined:
            return .notDetermined
        case .denied:
            return .denied
        case .authorized, .provisional, .ephemeral:
            return .authorized
        @unknown default:
            return .denied
        }
    }

    func requestAuthorizationIfNeeded() async -> NotificationAuthState {
        let current = await authorizationState()
        guard current == .notDetermined else { return current }
        _ = try? await center.requestAuthorization(options: [.alert, .sound, .badge])
        return await authorizationState()
    }

    func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    func reschedule(
        prayerSettings: PrayerSettings,
        notificationSettings: PrayerNotificationSettings,
        force: Bool = false
    ) async {
        let timeZoneId = TimeZone.current.identifier
        let auth = await authorizationState()
        let fingerprint = makeFingerprint(
            prayerSettings: prayerSettings,
            notificationSettings: notificationSettings,
            timeZoneId: timeZoneId,
            auth: auth
        )
        if !force && fingerprint == lastFingerprint {
            return
        }

        await removePendingPrayerRequests()
        lastFingerprint = fingerprint
        UserDefaults.standard.set(fingerprint, forKey: defaultsKeyLastFingerprint)

        guard notificationSettings.hasAnyEnabledAlert(), auth == .authorized else {
            return
        }

        let nowMillis = Int64(Date().timeIntervalSince1970 * 1000)
        let plan = PrayerNotificationPlanner.shared.buildPlan(
            prayerSettings: prayerSettings,
            notificationSettings: notificationSettings,
            nowEpochMillis: nowMillis,
            timeZoneId: timeZoneId,
            maxNotifications: PrayerNotificationPlanner.shared.IOS_MAX_PENDING,
            maxDaysAhead: PrayerNotificationPlanner.shared.DEFAULT_DAYS_AHEAD
        )

        let calendar = Calendar.current
        for item in plan {
            let content = UNMutableNotificationContent()
            content.title = item.title
            content.body = item.body
            content.sound = sound(for: item.mode)
            content.interruptionLevel = interruptionLevel(for: item.mode)
            content.categoryIdentifier = item.mode == .alarm ? "wird.prayer.alarm" : "wird.prayer.alert"
            content.userInfo = ["tab": "prayer"]

            let fireDate = Date(timeIntervalSince1970: Double(item.triggerAtEpochMillis) / 1000.0)
            let comps = calendar.dateComponents([.year, .month, .day, .hour, .minute, .second], from: fireDate)
            let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
            let request = UNNotificationRequest(identifier: item.id, content: content, trigger: trigger)
            try? await center.add(request)
        }
    }

    func rescheduleFromPersistedSettings() async {
        let prayerSettings = PrayerSettingsRepository().settings.value
        let notificationSettings = PrayerNotificationSettingsRepository().settings.value
        await reschedule(
            prayerSettings: prayerSettings,
            notificationSettings: notificationSettings,
            force: true
        )
    }

    func scheduleBackgroundRefreshIfNeeded(hasEnabledAlerts: Bool) {
        BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: Self.backgroundTaskIdentifier)
        guard hasEnabledAlerts else { return }
        let request = BGAppRefreshTaskRequest(identifier: Self.backgroundTaskIdentifier)
        // Ask iOS to refresh roughly once a day to keep the 64-notification queue topped up.
        request.earliestBeginDate = Date(timeIntervalSinceNow: 12 * 60 * 60)
        try? BGTaskScheduler.shared.submit(request)
    }

    private func removePendingPrayerRequests() async {
        let prefix = PrayerNotificationPlanner.shared.NOTIFICATION_ID_PREFIX
        let existing = await center.pendingNotificationRequests()
        let ids = existing.map(\.identifier).filter { $0.hasPrefix(prefix) }
        if !ids.isEmpty {
            center.removePendingNotificationRequests(withIdentifiers: ids)
        }
    }

    private func sound(for mode: PrayerAlertMode) -> UNNotificationSound? {
        switch mode {
        case .silent, .off:
            return nil
        case .sound:
            return .default
        case .adhan:
            return bundledSound("adhan_short") ?? .default
        case .fajrAdhan:
            return bundledSound("fajr_adhan_short") ?? bundledSound("adhan_short") ?? .default
        case .alarm:
            return bundledSound("alarm_short") ?? bundledSound("adhan_short") ?? .default
        }
    }

    private func interruptionLevel(for mode: PrayerAlertMode) -> UNNotificationInterruptionLevel {
        switch mode {
        case .silent, .off:
            return .passive
        case .alarm:
            return .timeSensitive
        case .sound, .adhan, .fajrAdhan:
            return .active
        }
    }

    private func bundledSound(_ baseName: String) -> UNNotificationSound? {
        guard Bundle.main.url(forResource: baseName, withExtension: "caf") != nil else {
            return nil
        }
        return UNNotificationSound(named: UNNotificationSoundName("\(baseName).caf"))
    }

    private func makeFingerprint(
        prayerSettings: PrayerSettings,
        notificationSettings: PrayerNotificationSettings,
        timeZoneId: String,
        auth: NotificationAuthState
    ) -> String {
        let alertsSummary = PrayerNotificationModelsKt.OBLIGATORY_PRAYERS.map { prayer -> String in
            let cfg = notificationSettings.forPrayer(prayer: prayer)
            return "\(prayer.name):\(cfg.mode.name):\(cfg.remindBeforeMinutes):\(cfg.remindBeforeSunriseMinutes)"
        }.joined(separator: ",")
        return "\(prayerSettings.latitude),\(prayerSettings.longitude)|\(prayerSettings.method.name)|\(prayerSettings.madhab.name)|\(timeZoneId)|\(auth)|\(alertsSummary)"
    }
}
