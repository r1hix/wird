import Observation
import Shared
import SwiftUI
import WidgetKit

/// Bridges the shared `QuranViewModel` to SwiftUI. Renders `uiState`; forwards actions.
@MainActor
@Observable
final class QuranStore {
    private(set) var state: QuranUiState

    private let viewModel: QuranViewModel
    private var observation: Task<Void, Never>?
    private var lastSyncedWidgetSnapshot: WidgetQuranSnapshot?
    private var audioBound = false

    init() {
        let viewModel = QuranDatabaseFactory_iosKt.createQuranViewModel()
        self.viewModel = viewModel
        self.state = viewModel.uiState.value
        observation = Task { [weak self] in
            for await next in viewModel.uiState {
                self?.state = next
                self?.syncWidgetSnapshot(next)
            }
        }
    }

    func bindAudioIfNeeded(_ audioStore: AudioStore) {
        guard !audioBound else { return }
        audioBound = true
        viewModel.bindAudioPlayback(audioState: audioStore.sharedStateFlow)
    }

    private func syncWidgetSnapshot(_ uiState: QuranUiState) {
        guard uiState.isReady, let surah = uiState.lastReadSurah else { return }
        let ayahNumber = Int(uiState.settings.lastReadAyahNumber)
        let matchingAyah: Ayah? = {
            guard let reader = uiState.reader, reader.surah.id == surah.id else { return nil }
            return reader.ayahs.first { $0.ayahNumber == uiState.settings.lastReadAyahNumber }
        }()

        let existingPreview: String = {
            if let last = lastSyncedWidgetSnapshot, last.surahId == Int(surah.id), last.ayahNumber == ayahNumber {
                return last.previewTranslation
            }
            return "\(surah.nameTranslation) · \(surah.ayahCount) ayahs"
        }()

        let snapshot = WidgetQuranSnapshot(
            surahId: Int(surah.id),
            surahName: surah.nameSimple,
            surahNameArabic: surah.nameArabic,
            ayahNumber: ayahNumber,
            ayahCount: Int(surah.ayahCount),
            juz: Int(matchingAyah?.juz ?? surah.startJuz),
            scriptRaw: uiState.settings.script == .indopak ? "indopak" : "uthmani",
            previewTranslation: matchingAyah?.translationEn ?? existingPreview
        )
        guard snapshot != lastSyncedWidgetSnapshot else { return }
        lastSyncedWidgetSnapshot = snapshot
        snapshot.save()
        WidgetCenter.shared.reloadTimelines(ofKind: WirdAppGroup.readQuranWidgetKind)
    }

    func selectTab(_ tab: QuranIndexTab) { viewModel.selectTab(tab: tab) }
    func openSurah(id: Int32, ayah: Int32 = 1) { viewModel.openSurah(surahId: id, ayahNumber: ayah) }
    func continueReading() { viewModel.continueReading() }
    func closeReader() { viewModel.closeReader() }
    func markLastRead(surahId: Int32, ayahNumber: Int32) {
        viewModel.markLastRead(surahId: surahId, ayahNumber: ayahNumber)
    }
    func openAdjacentSurah(delta: Int32) { viewModel.openAdjacentSurah(delta: delta) }
    func setScript(_ script: QuranScript) { viewModel.setScript(script: script) }
    func setTajweedEnabled(_ enabled: Bool) { viewModel.setTajweedEnabled(enabled: enabled) }
    func setShowTranslation(_ show: Bool) { viewModel.setShowTranslation(show: show) }
    func setFontSize(_ size: Float) { viewModel.setFontSizeSp(sizeSp: size) }
    func toggleBookmark(_ ayah: Ayah) { viewModel.toggleBookmark(ayah: ayah) }
    func removeBookmark(ayahId: Int32) { viewModel.removeBookmark(ayahId: ayahId) }
    func updateSearchQuery(_ query: String) { viewModel.updateSearchQuery(query: query) }
    func clearSearch() { viewModel.clearSearch() }
}
