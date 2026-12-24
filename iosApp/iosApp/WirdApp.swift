import Shared
import SwiftUI

@main
struct WirdApp: App {
    @Environment(\.scenePhase) private var scenePhase
    @State private var prayerStore = PrayerStore()
    @State private var quranStore = QuranStore()
    @State private var audioStore = AudioStore()

    var body: some Scene {
        WindowGroup {
            ContentView(prayerStore: prayerStore, quranStore: quranStore, audioStore: audioStore)
        }
        .onChange(of: scenePhase) { _, phase in
            switch phase {
            case .active:
                prayerStore.handleAppDidBecomeActive()
            case .background:
                prayerStore.handleAppEnteredBackground()
            default:
                break
            }
        }
        .backgroundTask(.appRefresh(PrayerNotificationScheduler.backgroundTaskIdentifier)) {
            await PrayerNotificationScheduler.shared.rescheduleFromPersistedSettings()
            await MainActor.run {
                let hasAlerts = PrayerNotificationSettingsRepository().settings.value.hasAnyEnabledAlert()
                PrayerNotificationScheduler.shared.scheduleBackgroundRefreshIfNeeded(
                    hasEnabledAlerts: hasAlerts
                )
            }
        }
    }
}
