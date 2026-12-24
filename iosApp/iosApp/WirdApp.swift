import SwiftUI

@main
struct WirdApp: App {
    @State private var store = PrayerStore()

    var body: some Scene {
        WindowGroup {
            ContentView(store: store)
        }
    }
}
