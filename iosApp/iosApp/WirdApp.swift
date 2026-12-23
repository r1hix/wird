import SwiftUI

@main
struct WirdApp: App {
    @State private var prayerStore = PrayerStore()
    @State private var quranStore = QuranStore()

    var body: some Scene {
        WindowGroup {
            ContentView(prayerStore: prayerStore, quranStore: quranStore)
        }
    }
}
