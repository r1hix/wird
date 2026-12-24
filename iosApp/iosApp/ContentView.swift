import SwiftUI

/// Two-tab root shell: Prayer and Quran.
struct ContentView: View {
    let prayerStore: PrayerStore
    let quranStore: QuranStore
    let audioStore: AudioStore
    @State private var selectedTab = 0
    @State private var showAudioSheet = false

    var body: some View {
        let hideTabBar = selectedTab == 1 && quranStore.state.reader != nil

        TabView(selection: $selectedTab) {
            PrayerView(store: prayerStore)
                .safeAreaInset(edge: .bottom, spacing: 0) { miniPlayerBar }
                .tabItem { Label("Prayer", systemImage: "moon.stars") }
                .tag(0)
            QuranView(
                store: quranStore,
                audioStore: audioStore
            )
            .safeAreaInset(edge: .bottom, spacing: 0) { miniPlayerBar }
            .tabItem { Label("Quran", systemImage: "book") }
            .tag(1)
            .toolbar(hideTabBar ? .hidden : .visible, for: .tabBar)
        }
        .tint(Color("Accent"))
        .sheet(isPresented: $showAudioSheet) {
            AudioSettingsSheet(store: audioStore)
                .presentationDetents([.medium, .large])
                .presentationBackground(Color("Card"))
        }
        .task {
            quranStore.bindAudioIfNeeded(audioStore)
        }
        .onOpenURL { url in
            handleDeepLink(url)
        }
    }

    private func handleDeepLink(_ url: URL) {
        guard url.scheme == "wird" else { return }
        switch url.host {
        case "prayer":
            selectedTab = 0
        case "quran":
            selectedTab = 1
            let components = URLComponents(url: url, resolvingAgainstBaseURL: false)
            let surah = components?.queryItems?.first(where: { $0.name == "surah" })?.value.flatMap(Int32.init)
            let ayah = components?.queryItems?.first(where: { $0.name == "ayah" })?.value.flatMap(Int32.init) ?? 1
            if let surah {
                quranStore.openSurah(id: surah, ayah: ayah)
            } else {
                quranStore.continueReading()
            }
        default:
            break
        }
    }

    @ViewBuilder
    private var miniPlayerBar: some View {
        if audioStore.state.isActive {
            AudioMiniPlayerBar(
                state: audioStore.state,
                onOpenAudioSettings: { showAudioSheet = true },
                onCycleLoop: audioStore.cycleLoopMode,
                onTogglePlayPause: audioStore.togglePlayPause,
                onPrevious: audioStore.skipPrevious,
                onNext: audioStore.skipNext,
                onClose: audioStore.stop
            )
        }
    }
}
