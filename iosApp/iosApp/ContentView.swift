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
                audioStore: audioStore,
                onOpenReciterSheet: { showAudioSheet = true }
            )
            .safeAreaInset(edge: .bottom, spacing: 0) { miniPlayerBar }
            .tabItem { Label("Quran", systemImage: "book") }
            .tag(1)
            .toolbar(hideTabBar ? .hidden : .visible, for: .tabBar)
        }
        .tint(Color("Accent"))
        .sheet(isPresented: $showAudioSheet) {
            AudioSettingsSheet(store: audioStore)
                .presentationDetents([.medium])
                .presentationBackground(Color("Card"))
        }
    }

    @ViewBuilder
    private var miniPlayerBar: some View {
        if audioStore.state.isActive {
            AudioMiniPlayerBar(
                state: audioStore.state,
                onOpenCurrentSurah: {
                    guard let surahId = audioStore.state.currentSurahId?.int32Value else { return }
                    let ayah = audioStore.state.currentAyahNumber?.int32Value ?? 1
                    selectedTab = 1
                    quranStore.openSurah(id: surahId, ayah: ayah)
                },
                onOpenReciterSheet: { showAudioSheet = true },
                onTogglePlayPause: audioStore.togglePlayPause,
                onPrevious: audioStore.skipPrevious,
                onNext: audioStore.skipNext,
                onClose: audioStore.stop
            )
        }
    }
}
