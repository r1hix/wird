import Observation
import Shared
import SwiftUI

/// Bridges the shared `QuranViewModel` to SwiftUI. Renders `uiState`; forwards actions.
@MainActor
@Observable
final class QuranStore {
    private(set) var state: QuranUiState

    private let viewModel: QuranViewModel
    private var observation: Task<Void, Never>?

    init() {
        let viewModel = QuranDatabaseFactory_iosKt.createQuranViewModel()
        self.viewModel = viewModel
        self.state = viewModel.uiState.value
        observation = Task { [weak self] in
            for await next in viewModel.uiState {
                self?.state = next
            }
        }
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
