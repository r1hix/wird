import SwiftUI

/// Two-tab root shell: Prayer and a placeholder Quran tab.
struct ContentView: View {
    let store: PrayerStore

    var body: some View {
        TabView {
            PrayerView(store: store)
                .tabItem { Label("Prayer", systemImage: "moon.stars") }
            QuranPlaceholderView()
                .tabItem { Label("Quran", systemImage: "book") }
        }
        .tint(Color("Accent"))
    }
}

private struct QuranPlaceholderView: View {
    var body: some View {
        ZStack {
            Color("Background").ignoresSafeArea()
            Text("Quran")
                .font(.system(size: 28, design: .serif))
                .foregroundStyle(Color("SecondaryText"))
        }
    }
}
