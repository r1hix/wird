import ActivityKit
import AlarmKit
import BackgroundTasks
import CryptoKit
import Foundation
import Shared
import SwiftUI
import UIKit
import UserNotifications

enum NotificationAuthState: Equatable {
    case notDetermined
    case denied
    case authorized
}

/// Manages local prayer notifications (`UNUserNotificationCenter`, 64-pending cap) and,
/// on iOS 26+, full-screen intrusive alarms via `AlarmKit`.
///
/// Custom short sounds (< 30s) can be added to the `iosApp` bundle as:
/// - `adhan_short.caf`, `fajr_adhan_short.caf`
/// - `dawn.caf`, `chimes.caf`, `soft_bells.caf`
/// When absent, alerts gracefully fall back to the system default sound.
@MainActor
final class PrayerNotificationScheduler {
    static let shared = PrayerNotificationScheduler()
    static let backgroundTaskIdentifier = "app.wird.ios.prayer-refresh"

    private let center = UNUserNotificationCenter.current()
    private let defaultsKeyLastFingerprint = "wird.prayer.notifications.lastFingerprint"
    private let defaultsKeyAlarmIDs = "wird.prayer.alarmkit.scheduledIDs"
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

    func alarmAuthorizationState() -> NotificationAuthState {
        if #available(iOS 26.0, *) {
            switch AlarmManager.shared.authorizationState {
            case .notDetermined:
                return .notDetermined
            case .denied:
                return .denied
            case .authorized:
                return .authorized
            @unknown default:
                return .denied
            }
        }
        return .notDetermined
    }

    func requestAuthorizationIfNeeded() async -> NotificationAuthState {
        let current = await authorizationState()
        guard current == .notDetermined else { return current }
        _ = try? await center.requestAuthorization(options: [.alert, .sound, .badge])
        return await authorizationState()
    }

    func requestAlarmAuthorizationIfNeeded() async -> NotificationAuthState {
        if #available(iOS 26.0, *) {
            let current = alarmAuthorizationState()
            guard current == .notDetermined else { return current }
            _ = try? await AlarmManager.shared.requestAuthorization()
            return alarmAuthorizationState()
        }
        return .notDetermined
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
        let alarmAuth = alarmAuthorizationState()
        let fingerprint = makeFingerprint(
            prayerSettings: prayerSettings,
            notificationSettings: notificationSettings,
            timeZoneId: timeZoneId,
            auth: auth,
            alarmAuth: alarmAuth
        )
        if !force && fingerprint == lastFingerprint {
            return
        }

        await removePendingPrayerRequests()
        cancelScheduledAlarms()
        lastFingerprint = fingerprint
        UserDefaults.standard.set(fingerprint, forKey: defaultsKeyLastFingerprint)

        guard notificationSettings.hasAnyEnabledAlert() else {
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

        let useAlarmKit = {
            if #available(iOS 26.0, *) { return alarmAuth == .authorized }
            return false
        }()

        let calendar = Calendar.current
        var scheduledAlarmIDs: [String] = []
        var pendingNotificationsCount = 0

        for item in plan {
            let fireDate = Date(timeIntervalSince1970: Double(item.triggerAtEpochMillis) / 1000.0)

            if item.useIntrusiveAlarm && useAlarmKit, #available(iOS 26.0, *) {
                guard scheduledAlarmIDs.count < Int(PrayerNotificationPlanner.shared.IOS_MAX_ALARMS) else {
                    continue
                }
                let alarmID = deterministicUUID(for: item.id)
                let didSchedule = await scheduleAlarmKitAlarm(id: alarmID, item: item, fireDate: fireDate)
                if didSchedule {
                    scheduledAlarmIDs.append(alarmID.uuidString)
                    continue
                }
            }

            guard auth == .authorized,
                  pendingNotificationsCount < Int(PrayerNotificationPlanner.shared.IOS_MAX_PENDING) else {
                continue
            }

            let content = UNMutableNotificationContent()
            content.title = item.title
            content.body = item.body
            content.sound = notificationSound(for: item)
            content.interruptionLevel = item.useIntrusiveAlarm
                ? .timeSensitive
                : (item.mode == .silent || item.mode == .off ? .passive : .active)
            content.categoryIdentifier = item.useIntrusiveAlarm ? "wird.prayer.alarm" : "wird.prayer.alert"
            content.userInfo = ["tab": "prayer"]

            let comps = calendar.dateComponents([.year, .month, .day, .hour, .minute, .second], from: fireDate)
            let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
            let request = UNNotificationRequest(identifier: item.id, content: content, trigger: trigger)
            if (try? await center.add(request)) != nil {
                pendingNotificationsCount += 1
            }
        }

        UserDefaults.standard.set(scheduledAlarmIDs, forKey: defaultsKeyAlarmIDs)
    }

    @available(iOS 26.0, *)
    private func scheduleAlarmKitAlarm(
        id: UUID,
        item: ScheduledPrayerNotification,
        fireDate: Date
    ) async -> Bool {
        let alertContent: AlarmPresentation.Alert
        if #available(iOS 26.1, *) {
            alertContent = AlarmPresentation.Alert(
                title: LocalizedStringResource(stringLiteral: item.title)
            )
        } else {
            alertContent = AlarmPresentation.Alert(
                title: LocalizedStringResource(stringLiteral: item.title),
                stopButton: AlarmButton(
                    text: "Stop",
                    textColor: .white,
                    systemImageName: "stop.circle"
                )
            )
        }
        let presentation = AlarmPresentation(alert: alertContent)
        let attributes = AlarmAttributes(
            presentation: presentation,
            metadata: PrayerAlarmMetadata(prayerName: item.prayer.name),
            tintColor: Color("Accent")
        )
        let configuration = AlarmManager.AlarmConfiguration.alarm(
            schedule: .fixed(fireDate),
            attributes: attributes,
            sound: alarmSound(for: item)
        )
        do {
            _ = try await AlarmManager.shared.schedule(id: id, configuration: configuration)
            return true
        } catch {
            return false
        }
    }

    private func cancelScheduledAlarms() {
        let rawIDs = UserDefaults.standard.stringArray(forKey: defaultsKeyAlarmIDs) ?? []
        if #available(iOS 26.0, *) {
            for raw in rawIDs {
                if let uuid = UUID(uuidString: raw) {
                    try? AlarmManager.shared.cancel(id: uuid)
                }
            }
        }
        UserDefaults.standard.removeObject(forKey: defaultsKeyAlarmIDs)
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

    private func notificationSound(for item: ScheduledPrayerNotification) -> UNNotificationSound? {
        switch item.mode {
        case .silent, .off:
            return nil
        case .tone:
            return bundledNotificationSound("tone") ?? .default
        case .adhan:
            if item.prayer == .fajr, let fajr = bundledNotificationSound("fajr_adhan_short") {
                return fajr
            }
            return bundledNotificationSound("adhan_short") ?? .default
        case .ringtone:
            return bundledNotificationSound(item.ringtoneId) ?? .default
        }
    }

    @available(iOS 26.0, *)
    private func alarmSound(for item: ScheduledPrayerNotification) -> AlertConfiguration.AlertSound {
        switch item.mode {
        case .adhan:
            if item.prayer == .fajr, hasBundledCaf("fajr_adhan_short") {
                return .named("fajr_adhan_short.caf")
            }
            if hasBundledCaf("adhan_short") {
                return .named("adhan_short.caf")
            }
            return .default
        case .ringtone:
            if hasBundledCaf(item.ringtoneId) {
                return .named("\(item.ringtoneId).caf")
            }
            return .default
        case .tone, .silent, .off:
            return .default
        }
    }

    private func hasBundledCaf(_ baseName: String) -> Bool {
        Bundle.main.url(forResource: baseName, withExtension: "caf") != nil
    }

    private func bundledNotificationSound(_ baseName: String) -> UNNotificationSound? {
        guard hasBundledCaf(baseName) else { return nil }
        return UNNotificationSound(named: UNNotificationSoundName("\(baseName).caf"))
    }

    private func deterministicUUID(for id: String) -> UUID {
        let digest = SHA256.hash(data: Data(id.utf8))
        let bytes = Array(digest.prefix(16))
        return UUID(uuid: (
            bytes[0], bytes[1], bytes[2], bytes[3],
            bytes[4], bytes[5],
            (bytes[6] & 0x0F) | 0x50, bytes[7],
            (bytes[8] & 0x3F) | 0x80, bytes[9],
            bytes[10], bytes[11], bytes[12], bytes[13], bytes[14], bytes[15]
        ))
    }

    private func makeFingerprint(
        prayerSettings: PrayerSettings,
        notificationSettings: PrayerNotificationSettings,
        timeZoneId: String,
        auth: NotificationAuthState,
        alarmAuth: NotificationAuthState
    ) -> String {
        let alertsSummary = PrayerNotificationModelsKt.OBLIGATORY_PRAYERS.map { prayer -> String in
            let cfg = notificationSettings.forPrayer(prayer: prayer)
            return "\(prayer.name):\(cfg.mode.name):\(cfg.ringtoneId):\(cfg.intrusiveAlarm):\(cfg.remindBeforeMinutes):\(cfg.remindBeforeSunriseMinutes)"
        }.joined(separator: ",")
        return "\(prayerSettings.latitude),\(prayerSettings.longitude)|\(prayerSettings.method.name)|\(prayerSettings.madhab.name)|\(timeZoneId)|\(auth)|\(alarmAuth)|\(alertsSummary)"
    }
}

@available(iOS 26.0, *)
struct PrayerAlarmMetadata: AlarmMetadata {
    let prayerName: String
}
