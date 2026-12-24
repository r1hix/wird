import SwiftUI

/// Two-tab root shell: Prayer and Quran.
struct ContentView: View {
    let prayerStore: PrayerStore
    let quranStore: QuranStore

    var body: some View {
        TabView {
            PrayerView(store: prayerStore)
                .tabItem { Label("Prayer", systemImage: "moon.stars") }
            QuranView(store: quranStore)
                .tabItem { Label("Quran", systemImage: "book") }
                .toolbar(quranStore.state.reader == nil ? .visible : .hidden, for: .tabBar)
        }
        .tint(Color("Accent"))
    }
}
