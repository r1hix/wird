import Shared
import SwiftUI

private let uthmaniFontName = "KFGQPCHAFSUthmanicScript-Regula"
private let indopakFontName = "AlQuran-IndoPak-by-QuranWBW"
private let bismillahUthmani = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
private let bismillahIndopak = "بِسۡمِ اللهِ الرَّحۡمٰنِ الرَّحِيۡمِ"

private func quranFont(_ script: QuranScript, size: CGFloat) -> Font {
    let name = script == .indopak ? indopakFontName : uthmaniFontName
    return .custom(name, size: size)
}

private func tajweedColor(_ rule: TajweedRule, dark: Bool, fallback: Color) -> Color {
    switch rule {
    case .none: fallback
    case .silent: dark ? Color(hex: 0x6E6A63) : Color(hex: 0x8E8A82)
    case .ghunnah: dark ? Color(hex: 0x52B788) : Color(hex: 0x1B7A4B)
    case .idghamNoGhunnah: dark ? Color(hex: 0x8B8E94) : Color(hex: 0x7A7D82)
    case .iqlab: dark ? Color(hex: 0x56B4D3) : Color(hex: 0x1D6F8A)
    case .qalqalah: dark ? Color(hex: 0x639BF2) : Color(hex: 0x1E5AA8)
    case .maddahNormal: dark ? Color(hex: 0xE5A44C) : Color(hex: 0xB86B11)
    case .maddahStrong: dark ? Color(hex: 0xE86F7A) : Color(hex: 0xB52B3A)
    }
}

private func tajweedAttributedString(spans: [TajweedSpan], dark: Bool, fallback: Color) -> AttributedString {
    var result = AttributedString()
    for span in spans {
        var part = AttributedString(span.text)
        part.foregroundColor = tajweedColor(span.rule, dark: dark, fallback: fallback)
        result.append(part)
    }
    return result
}

struct QuranView: View {
    let store: QuranStore
    let audioStore: AudioStore
    @Environment(\.colorScheme) private var colorScheme
    @State private var showSearch = false
    @State private var showDisplay = false

    private var isDark: Bool { colorScheme == .dark }

    var body: some View {
        let readerBinding = Binding<Bool>(
            get: { store.state.reader != nil },
            set: { isPresented in
                if !isPresented && store.state.reader != nil {
                    store.closeReader()
                }
            }
        )

        NavigationStack {
            ZStack {
                Color("Background").ignoresSafeArea()
                QuranIndexView(
                    state: store.state,
                    onSelectTab: store.selectTab,
                    onContinue: store.continueReading,
                    onOpenSurah: { id, ayah in store.openSurah(id: id, ayah: ayah) },
                    onRemoveBookmark: { id in store.removeBookmark(ayahId: id) },
                    onOpenSearch: { showSearch = true }
                )
            }
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(isPresented: readerBinding) {
                if let reader = store.state.reader {
                    QuranReaderView(
                        reader: reader,
                        settings: store.state.settings,
                        audioState: audioStore.state,
                        bookmarkedIds: store.state.bookmarkedAyahIds,
                        isDark: isDark,
                        onDisplay: { showDisplay = true },
                        onPlaySurah: {
                            if audioStore.state.isActive && audioStore.state.currentSurahId?.int32Value == reader.surah.id {
                                audioStore.togglePlayPause()
                            } else {
                                audioStore.playSurah(reader.surah, startAyah: 1)
                            }
                        },
                        onToggleBookmark: store.toggleBookmark,
                        onPlayAyah: { ayah in
                            store.markLastRead(surahId: reader.surah.id, ayahNumber: ayah.ayahNumber)
                            if audioStore.state.isActive &&
                                audioStore.state.currentSurahId?.int32Value == reader.surah.id &&
                                audioStore.state.currentAyahNumber?.int32Value == ayah.ayahNumber
                            {
                                audioStore.togglePlayPause()
                            } else {
                                audioStore.playSurah(reader.surah, startAyah: ayah.ayahNumber)
                            }
                        },
                        onAdjacentSurah: store.openAdjacentSurah
                    )
                }
            }
        }
        .sheet(isPresented: $showDisplay) {
            ReadingSheet(
                store: store,
                isDark: isDark,
                onDone: { showDisplay = false }
            )
            .presentationDetents([.medium, .large])
            .presentationBackground(Color("Card"))
        }
        .sheet(isPresented: $showSearch, onDismiss: store.clearSearch) {
            SearchSheet(store: store) { surahId, ayahNumber in
                showSearch = false
                store.clearSearch()
                store.openSurah(id: surahId, ayah: ayahNumber)
            }
            .presentationDetents([.medium, .large])
            .presentationBackground(Color("Card"))
        }
    }
}

private struct QuranIndexView: View {
    let state: QuranUiState
    let onSelectTab: (QuranIndexTab) -> Void
    let onContinue: () -> Void
    let onOpenSurah: (Int32, Int32) -> Void
    let onRemoveBookmark: (Int32) -> Void
    let onOpenSearch: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Text("Quran")
                        .font(.system(size: 28, weight: .medium, design: .serif))
                        .foregroundStyle(Color("PrimaryText"))
                    Spacer()
                    Button(action: onOpenSearch) {
                        Text("Search")
                            .font(.system(size: 13))
                            .foregroundStyle(Color("PrimaryText"))
                            .padding(.horizontal, 14)
                            .padding(.vertical, 7)
                            .background(Color("Card"), in: Capsule())
                    }
                    .buttonStyle(.plain)
                }

                if let error = state.errorMessage {
                    Text(error)
                        .font(.system(size: 14))
                        .foregroundStyle(Color("SecondaryText"))
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(20)
                        .background(Color("Card"), in: RoundedRectangle(cornerRadius: 20))
                } else if !state.isReady {
                    ProgressView()
                        .tint(Color("Accent"))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 48)
                } else {
                    if let last = state.lastReadSurah {
                        continueCard(last, ayahNumber: state.settings.lastReadAyahNumber)
                    }

                    segmentedTabs

                    switch state.activeTab {
                    case .surahs:
                        surahsCard
                    case .juz:
                        juzCard
                    case .saved:
                        savedCard
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 16)
        }
    }

    private func continueCard(_ surah: Surah, ayahNumber: Int32) -> some View {
        Button(action: onContinue) {
            HStack {
                VStack(alignment: .leading, spacing: 4) {
                    Text("CONTINUE READING")
                        .font(.system(size: 11))
                        .tracking(1.4)
                        .foregroundStyle(Color("SecondaryText"))
                    Text(surah.nameSimple)
                        .font(.system(size: 24, design: .serif))
                        .foregroundStyle(Color("PrimaryText"))
                    Text("Ayah \(ayahNumber) · Juz \(surah.startJuz)")
                        .font(.system(size: 13))
                        .foregroundStyle(Color("Accent"))
                }
                Spacer()
                Text(surah.nameArabic)
                    .font(quranFont(.uthmani, size: 24))
                    .foregroundStyle(Color("PrimaryText"))
                    .environment(\.layoutDirection, .rightToLeft)
            }
            .padding(.horizontal, 22)
            .padding(.vertical, 20)
            .background(Color("Card"), in: RoundedRectangle(cornerRadius: 24))
        }
        .buttonStyle(.plain)
    }

    private var segmentedTabs: some View {
        let savedLabel = state.bookmarks.isEmpty ? "Saved" : "Saved (\(state.bookmarks.count))"
        let items: [(QuranIndexTab, String)] = [
            (.surahs, "Surahs"),
            (.juz, "Juz"),
            (.saved, savedLabel),
        ]
        return HStack(spacing: 4) {
            ForEach(items, id: \.0) { tab, label in
                let selected = state.activeTab == tab
                Button { onSelectTab(tab) } label: {
                    Text(label)
                        .font(.system(size: 13, weight: selected ? .medium : .regular))
                        .foregroundStyle(selected ? Color("Accent") : Color("SecondaryText"))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(selected ? Color("Accent").opacity(0.15) : .clear, in: Capsule())
                }
                .buttonStyle(.plain)
            }
        }
        .padding(4)
        .background(Color("Card"), in: Capsule())
    }

    private var surahsCard: some View {
        VStack(spacing: 0) {
            ForEach(Array(state.surahs.enumerated()), id: \.element.id) { idx, surah in
                Button { onOpenSurah(surah.id, 1) } label: {
                    HStack(spacing: 14) {
                        Text("\(surah.id)")
                            .font(.system(size: 12))
                            .foregroundStyle(Color("SecondaryText"))
                            .frame(width: 32, height: 32)
                            .background(Color("Background"), in: Circle())
                        VStack(alignment: .leading, spacing: 2) {
                            Text(surah.nameSimple)
                                .font(.system(size: 16))
                                .foregroundStyle(Color("PrimaryText"))
                            Text("\(surah.nameTranslation) · \(surah.ayahCount) ayahs")
                                .font(.system(size: 12))
                                .foregroundStyle(Color("SecondaryText"))
                                .lineLimit(1)
                        }
                        Spacer()
                        Text(surah.nameArabic)
                            .font(quranFont(.uthmani, size: 20))
                            .foregroundStyle(Color("PrimaryText"))
                            .environment(\.layoutDirection, .rightToLeft)
                    }
                    .padding(.horizontal, 18)
                    .padding(.vertical, 14)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                if idx < state.surahs.count - 1 {
                    subtleDivider
                }
            }
        }
        .padding(.vertical, 6)
        .background(Color("Card"), in: RoundedRectangle(cornerRadius: 24))
    }

    private var juzCard: some View {
        VStack(spacing: 0) {
            ForEach(Array(state.juzSummaries.enumerated()), id: \.element.juz) { idx, juz in
                Button { onOpenSurah(juz.startSurahId, juz.startAyahNumber) } label: {
                    HStack(spacing: 14) {
                        Text("\(juz.juz)")
                            .font(.system(size: 12))
                            .foregroundStyle(Color("SecondaryText"))
                            .frame(width: 32, height: 32)
                            .background(Color("Background"), in: Circle())
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Juz \(juz.juz)")
                                .font(.system(size: 16))
                                .foregroundStyle(Color("PrimaryText"))
                            Text("\(juz.startSurahName) · Ayah \(juz.startAyahNumber)")
                                .font(.system(size: 12))
                                .foregroundStyle(Color("SecondaryText"))
                        }
                        Spacer()
                        VStack(alignment: .trailing, spacing: 2) {
                            Text(juz.startSurahArabic)
                                .font(quranFont(.uthmani, size: 18))
                                .foregroundStyle(Color("PrimaryText"))
                                .environment(\.layoutDirection, .rightToLeft)
                            Text("Page \(juz.startPage)")
                                .font(.system(size: 11))
                                .foregroundStyle(Color("SecondaryText"))
                        }
                    }
                    .padding(.horizontal, 18)
                    .padding(.vertical, 14)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                if idx < state.juzSummaries.count - 1 {
                    subtleDivider
                }
            }
        }
        .padding(.vertical, 6)
        .background(Color("Card"), in: RoundedRectangle(cornerRadius: 24))
    }

    @ViewBuilder
    private var savedCard: some View {
        if state.bookmarks.isEmpty {
            VStack(spacing: 6) {
                Text("No saved ayahs")
                    .font(.system(size: 16, design: .serif))
                    .foregroundStyle(Color("PrimaryText"))
                Text("Tap the bookmark icon on any ayah while reading.")
                    .font(.system(size: 13))
                    .foregroundStyle(Color("SecondaryText"))
                    .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 24)
            .padding(.vertical, 32)
            .background(Color("Card"), in: RoundedRectangle(cornerRadius: 24))
        } else {
            VStack(spacing: 0) {
                ForEach(Array(state.bookmarks.enumerated()), id: \.element.ayahId) { idx, bm in
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("\(bm.surahName) · \(bm.ayahNumber)")
                                .font(.system(size: 13, weight: .medium))
                                .foregroundStyle(Color("Accent"))
                            Spacer()
                            Button("Remove") { onRemoveBookmark(bm.ayahId) }
                                .font(.system(size: 12))
                                .foregroundStyle(Color("SecondaryText"))
                                .buttonStyle(.plain)
                        }
                        Text(bm.previewArabic)
                            .font(quranFont(.uthmani, size: 18))
                            .foregroundStyle(Color("PrimaryText"))
                            .lineSpacing(12)
                            .lineLimit(2)
                            .frame(maxWidth: .infinity, alignment: .trailing)
                            .environment(\.layoutDirection, .rightToLeft)
                        Text(bm.previewTranslation)
                            .font(.system(size: 13))
                            .foregroundStyle(Color("SecondaryText"))
                            .lineLimit(2)
                    }
                    .padding(.horizontal, 18)
                    .padding(.vertical, 14)
                    .contentShape(Rectangle())
                    .onTapGesture { onOpenSurah(bm.surahId, bm.ayahNumber) }
                    if idx < state.bookmarks.count - 1 {
                        subtleDivider
                    }
                }
            }
            .padding(.vertical, 6)
            .background(Color("Card"), in: RoundedRectangle(cornerRadius: 24))
        }
    }

    private var subtleDivider: some View {
        Rectangle()
            .fill(Color("PrimaryText").opacity(0.1))
            .frame(height: 0.5)
            .padding(.horizontal, 20)
    }
}

private struct QuranReaderView: View {
    let reader: QuranReaderState
    let settings: QuranSettings
    let audioState: AudioPlaybackState
    let bookmarkedIds: Set<KotlinInt>
    let isDark: Bool
    let onDisplay: () -> Void
    let onPlaySurah: () -> Void
    let onToggleBookmark: (Ayah) -> Void
    let onPlayAyah: (Ayah) -> Void
    let onAdjacentSurah: (Int32) -> Void

    var body: some View {
        let surah = reader.surah
        let isThisSurahActive = audioState.isActive && audioState.currentSurahId?.int32Value == surah.id

        ZStack {
            Color("Background").ignoresSafeArea()
            VStack(spacing: 0) {
                Rectangle()
                    .fill(Color("PrimaryText").opacity(0.1))
                    .frame(height: 0.5)

                if reader.isLoading {
                    Spacer()
                    ProgressView().tint(Color("Accent"))
                    Spacer()
                } else {
                    ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 0) {
                            if surah.bismillahPre {
                                BismillahBanner(
                                    text: settings.script == .indopak ? bismillahIndopak : bismillahUthmani,
                                    script: settings.script,
                                    fontSize: CGFloat(settings.fontSizeSp),
                                    isDark: isDark
                                )
                                divider
                            }

                            ForEach(Array(reader.ayahs.enumerated()), id: \.element.id) { idx, ayah in
                                let isBookmarked = bookmarkedIds.contains(KotlinInt(int: ayah.id))
                                let isLastRead = settings.lastReadSurahId == surah.id && settings.lastReadAyahNumber == ayah.ayahNumber
                                let isAudioActive = isThisSurahActive && audioState.currentAyahNumber?.int32Value == ayah.ayahNumber
                                ayahRow(
                                    ayah,
                                    isBookmarked: isBookmarked,
                                    isLastRead: isLastRead,
                                    isAudioActive: isAudioActive,
                                    isAudioPlaying: isAudioActive && audioState.isPlaying
                                )
                                .id(ayah.ayahNumber)
                                if idx < reader.ayahs.count - 1 {
                                    divider
                                }
                            }

                            HStack {
                                if surah.id > 1 {
                                    navPill("‹ Previous") { onAdjacentSurah(-1) }
                                }
                                Spacer()
                                if surah.id < 114 {
                                    navPill("Next Surah ›") { onAdjacentSurah(1) }
                                }
                            }
                            .padding(.horizontal, 20)
                            .padding(.vertical, 24)
                        }
                        .padding(.bottom, 24)
                    }
                    .onChange(of: reader.ayahs.count) { _, _ in
                        if reader.initialAyahNumber > 1 {
                            proxy.scrollTo(reader.initialAyahNumber, anchor: .top)
                        }
                    }
                    .onChange(of: audioState.currentAyahNumber) { _, newAyah in
                        guard let ayahNum = newAyah?.int32Value,
                              audioState.isActive,
                              audioState.currentSurahId?.int32Value == surah.id else { return }
                        withAnimation(.easeInOut(duration: 0.25)) {
                            proxy.scrollTo(ayahNum, anchor: .center)
                        }
                    }
                    .onAppear {
                        if reader.initialAyahNumber > 1 && !reader.ayahs.isEmpty {
                            proxy.scrollTo(reader.initialAyahNumber, anchor: .top)
                        }
                    }
                    }
                }
            }
        }
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(Color("Background"), for: .navigationBar)
        .toolbarBackground(.visible, for: .navigationBar)
        .toolbar {
            ToolbarItem(placement: .principal) {
                VStack(spacing: 1) {
                    Text(surah.nameSimple)
                        .font(.system(size: 17, design: .serif))
                        .foregroundStyle(Color("PrimaryText"))
                        .lineLimit(1)
                    Text("\(surah.revelationPlace.lowercased() == "makkah" ? "Meccan" : "Medinan") · \(surah.ayahCount) ayahs")
                        .font(.system(size: 11))
                        .foregroundStyle(Color("SecondaryText"))
                }
            }
            ToolbarItem(placement: .topBarTrailing) {
                HStack(spacing: 8) {
                    Button(action: onPlaySurah) {
                        Image(systemName: (isThisSurahActive && audioState.isPlaying) ? "pause.fill" : "play.fill")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(isThisSurahActive ? Color("Background") : Color("Accent"))
                            .frame(width: 30, height: 30)
                            .background(isThisSurahActive ? Color("Accent") : Color("Card"), in: Circle())
                    }
                    Button(action: onDisplay) {
                        Text("Aa")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(settings.tajweedEnabled ? Color("Accent") : Color("PrimaryText"))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(
                                settings.tajweedEnabled ? Color("Accent").opacity(0.15) : Color("Card"),
                                in: Capsule()
                            )
                    }
                }
            }
        }
    }

    private func ayahRow(
        _ ayah: Ayah,
        isBookmarked: Bool,
        isLastRead: Bool,
        isAudioActive: Bool,
        isAudioPlaying: Bool
    ) -> some View {
        let size = CGFloat(settings.fontSizeSp)
        let useTajweed = settings.tajweedEnabled && settings.script == .uthmani

        return VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 8) {
                Text("\(ayah.ayahNumber)")
                    .font(.system(size: 12, weight: (isLastRead || isAudioActive) ? .semibold : .regular))
                    .foregroundStyle((isLastRead || isAudioActive) ? Color("Accent") : Color("SecondaryText"))
                    .padding(.horizontal, 9)
                    .padding(.vertical, 3)
                    .background((isLastRead || isAudioActive) ? Color("Accent").opacity(0.15) : Color("Card"), in: Capsule())
                if ayah.sajdah {
                    Text("Sajdah")
                        .font(.system(size: 11))
                        .foregroundStyle(Color("Accent"))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(Color("Accent").opacity(0.15), in: Capsule())
                }
                Spacer()
                Button { onPlayAyah(ayah) } label: {
                    ZStack {
                        Circle()
                            .fill(isAudioActive ? Color("Accent") : Color("Card"))
                            .frame(width: 30, height: 30)
                        Image(systemName: isAudioPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 10))
                            .foregroundStyle(isAudioActive ? Color("Background") : Color("SecondaryText"))
                    }
                }
                .buttonStyle(.plain)
                .accessibilityLabel(isAudioPlaying ? "Pause ayah" : "Play ayah")

                Button { onToggleBookmark(ayah) } label: {
                    ZStack {
                        Circle()
                            .fill(isBookmarked ? Color("Accent").opacity(0.15) : .clear)
                            .frame(width: 30, height: 30)
                        Image(systemName: isBookmarked ? "bookmark.fill" : "bookmark")
                            .font(.system(size: 14, weight: .medium))
                            .foregroundStyle(isBookmarked ? Color("Accent") : Color("SecondaryText").opacity(0.8))
                    }
                }
                .buttonStyle(.plain)
                .accessibilityLabel(isBookmarked ? "Remove bookmark" : "Bookmark ayah")
            }

            Group {
                if useTajweed {
                    Text(tajweedAttributedString(spans: ayah.tajweedSpans, dark: isDark, fallback: Color("PrimaryText")))
                } else {
                    Text(ayah.textFor(script: settings.script))
                        .foregroundStyle(Color("PrimaryText"))
                }
            }
            .font(quranFont(settings.script, size: size))
            .lineSpacing(size)
            // Inside .rightToLeft layoutDirection, .leading maps to the physical RIGHT edge.
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .environment(\.layoutDirection, .rightToLeft)

            if settings.showTranslation {
                Text(ayah.translationEn)
                    .font(.system(size: 15))
                    .lineSpacing(5)
                    .foregroundStyle(Color("SecondaryText"))
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 18)
        .background(isAudioActive ? Color("Accent").opacity(0.08) : .clear)
        .contentShape(Rectangle())
        .onTapGesture { onPlayAyah(ayah) }
    }

    private func navPill(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 14))
                .foregroundStyle(Color("Accent"))
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(Color("Card"), in: Capsule())
        }
        .buttonStyle(.plain)
    }

    private var divider: some View {
        Rectangle()
            .fill(Color("PrimaryText").opacity(0.1))
            .frame(height: 0.5)
            .padding(.horizontal, 20)
    }
}

private struct BismillahBanner: View {
    let text: String
    let script: QuranScript
    let fontSize: CGFloat
    let isDark: Bool

    var body: some View {
        let ornament = isDark
            ? Color(hex: 0xC4AB75).opacity(0.62)
            : Color(hex: 0xA68B56).opacity(0.72)
        let ornamentSoft = ornament.opacity(0.35)
        let textColor = isDark ? Color(hex: 0xE3CFA3) : Color(hex: 0x7D632E)

        ZStack {
            Canvas { context, size in
                let w = size.width
                let h = size.height
                let cy = h / 2
                let sideInset: CGFloat = 34
                let frameLeft = sideInset
                let frameRight = w - sideInset
                let frameW = max(frameRight - frameLeft, 1)
                let stroke = StrokeStyle(lineWidth: 1)

                let leftEnd = max(frameLeft - 14, 0)
                if leftEnd > 0 {
                    var line = Path()
                    line.move(to: CGPoint(x: 0, y: cy))
                    line.addLine(to: CGPoint(x: leftEnd, y: cy))
                    context.stroke(
                        line,
                        with: .linearGradient(
                            Gradient(colors: [.clear, ornament]),
                            startPoint: CGPoint(x: 0, y: cy),
                            endPoint: CGPoint(x: leftEnd, y: cy)
                        ),
                        style: stroke
                    )
                }

                let rightStart = min(frameRight + 14, w)
                if w > rightStart {
                    var line = Path()
                    line.move(to: CGPoint(x: rightStart, y: cy))
                    line.addLine(to: CGPoint(x: w, y: cy))
                    context.stroke(
                        line,
                        with: .linearGradient(
                            Gradient(colors: [ornament, .clear]),
                            startPoint: CGPoint(x: rightStart, y: cy),
                            endPoint: CGPoint(x: w, y: cy)
                        ),
                        style: stroke
                    )
                }

                func drawFinial(xEdge: CGFloat, dir: CGFloat) {
                    var outer = Path()
                    outer.move(to: CGPoint(x: xEdge, y: cy - 18))
                    outer.addCurve(
                        to: CGPoint(x: xEdge + dir * 15, y: cy),
                        control1: CGPoint(x: xEdge + dir * 7, y: cy - 17),
                        control2: CGPoint(x: xEdge + dir * 9, y: cy - 6)
                    )
                    outer.addCurve(
                        to: CGPoint(x: xEdge, y: cy + 18),
                        control1: CGPoint(x: xEdge + dir * 9, y: cy + 6),
                        control2: CGPoint(x: xEdge + dir * 7, y: cy + 17)
                    )

                    var inner = Path()
                    inner.move(to: CGPoint(x: xEdge + dir * 1.5, y: cy - 11))
                    inner.addCurve(
                        to: CGPoint(x: xEdge + dir * 9.5, y: cy),
                        control1: CGPoint(x: xEdge + dir * 5, y: cy - 10),
                        control2: CGPoint(x: xEdge + dir * 6, y: cy - 4)
                    )
                    inner.addCurve(
                        to: CGPoint(x: xEdge + dir * 1.5, y: cy + 11),
                        control1: CGPoint(x: xEdge + dir * 6, y: cy + 4),
                        control2: CGPoint(x: xEdge + dir * 5, y: cy + 10)
                    )
                    inner.closeSubpath()

                    context.fill(outer, with: .color(ornamentSoft))
                    context.stroke(outer, with: .color(ornament), style: stroke)
                    context.fill(inner, with: .color(ornament.opacity(0.6)))
                }

                drawFinial(xEdge: frameLeft, dir: -1)
                drawFinial(xEdge: frameRight, dir: 1)

                let rect = CGRect(x: frameLeft, y: 0, width: frameW, height: h)
                let framePath = Path(roundedRect: rect, cornerRadius: 12, style: .continuous)
                context.fill(framePath, with: .color(ornamentSoft.opacity(0.08)))
                context.stroke(framePath, with: .color(ornament), style: stroke)
            }

            Text(text)
                .font(quranFont(script, size: fontSize * 0.88))
                .foregroundStyle(textColor)
                .lineSpacing(fontSize)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 46)
                .padding(.vertical, 10)
                .environment(\.layoutDirection, .rightToLeft)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 18)
    }
}

private struct ReadingSheet: View {
    let store: QuranStore
    let isDark: Bool
    let onDone: () -> Void

    var body: some View {
        let settings = store.state.settings
        let size = CGFloat(settings.fontSizeSp)
        let useTajweed = settings.tajweedEnabled && settings.script == .uthmani

        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack {
                    Text("Reading")
                        .font(.system(size: 20, design: .serif))
                        .foregroundStyle(Color("PrimaryText"))
                    Spacer()
                    Button("Done", action: onDone)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(Color("Accent"))
                        .padding(.horizontal, 16)
                        .frame(minHeight: 36)
                        .background(Color("Accent").opacity(0.15), in: Capsule())
                        .buttonStyle(.plain)
                }

                Group {
                    if useTajweed {
                        Text(
                            tajweedAttributedString(
                                spans: TajweedParser.shared.bismillahSpans,
                                dark: isDark,
                                fallback: Color("PrimaryText")
                            )
                        )
                    } else {
                        Text(settings.script == .indopak ? bismillahIndopak : bismillahUthmani)
                            .foregroundStyle(Color("PrimaryText"))
                    }
                }
                .font(quranFont(settings.script, size: size * 0.9))
                .lineSpacing(size)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .background(Color("Background"), in: RoundedRectangle(cornerRadius: 18))
                .environment(\.layoutDirection, .rightToLeft)

                VStack(alignment: .leading, spacing: 8) {
                    Text("SCRIPT")
                        .font(.system(size: 11))
                        .tracking(0.8)
                        .foregroundStyle(Color("SecondaryText"))
                    HStack(spacing: 4) {
                        ForEach([(QuranScript.uthmani, "Uthmani"), (QuranScript.indopak, "IndoPak")], id: \.0) { script, label in
                            let selected = settings.script == script
                            Button { store.setScript(script) } label: {
                                Text(label)
                                    .font(.system(size: 14, weight: selected ? .medium : .regular))
                                    .foregroundStyle(selected ? Color("Accent") : Color("SecondaryText"))
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 8)
                                    .background(selected ? Color("Accent").opacity(0.15) : .clear, in: Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(4)
                    .background(Color("Background"), in: Capsule())
                }

                Toggle(isOn: Binding(
                    get: { settings.showTranslation },
                    set: { store.setShowTranslation($0) }
                )) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("English translation")
                            .font(.system(size: 16))
                            .foregroundStyle(Color("PrimaryText"))
                        Text("Saheeh International")
                            .font(.system(size: 12))
                            .foregroundStyle(Color("SecondaryText"))
                    }
                }
                .tint(Color("Accent"))

                Toggle(isOn: Binding(
                    get: { settings.tajweedEnabled },
                    set: { store.setTajweedEnabled($0) }
                )) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Tajweed colors")
                            .font(.system(size: 16))
                            .foregroundStyle(Color("PrimaryText"))
                        Text(settings.script == .indopak ? "Switches to Uthmani script" : "Color-coded pronunciation rules")
                            .font(.system(size: 12))
                            .foregroundStyle(Color("SecondaryText"))
                    }
                }
                .tint(Color("Accent"))

                if settings.tajweedEnabled {
                    tajweedLegend
                }

                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text("ARABIC SIZE")
                            .font(.system(size: 11))
                            .tracking(0.8)
                            .foregroundStyle(Color("SecondaryText"))
                        Spacer()
                        Text("\(Int(settings.fontSizeSp)) pt")
                            .font(.system(size: 12))
                            .foregroundStyle(Color("PrimaryText"))
                    }
                    Slider(
                        value: Binding(
                            get: { Double(settings.fontSizeSp) },
                            set: { store.setFontSize(Float($0)) }
                        ),
                        in: Double(QuranSettingsRepository.companion.MIN_FONT_SIZE)...Double(QuranSettingsRepository.companion.MAX_FONT_SIZE)
                    )
                    .tint(Color("Accent"))
                }
            }
            .padding(24)
        }
    }

    private var tajweedLegend: some View {
        let entries: [(TajweedRule, String)] = [
            (.ghunnah, "Ghunnah / Ikhfa"),
            (.iqlab, "Iqlab"),
            (.qalqalah, "Qalqalah"),
            (.maddahNormal, "Madd (2–4)"),
            (.maddahStrong, "Madd (long)"),
            (.silent, "Silent / Wasl"),
        ]
        return LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], alignment: .leading, spacing: 8) {
            ForEach(entries, id: \.1) { rule, label in
                HStack(spacing: 8) {
                    Circle()
                        .fill(tajweedColor(rule, dark: isDark, fallback: Color("PrimaryText")))
                        .frame(width: 9, height: 9)
                    Text(label)
                        .font(.system(size: 12))
                        .foregroundStyle(Color("SecondaryText"))
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .background(Color("Background"), in: RoundedRectangle(cornerRadius: 16))
    }
}

private struct SearchSheet: View {
    let store: QuranStore
    let onOpenResult: (Int32, Int32) -> Void

    var body: some View {
        let state = store.state
        VStack(alignment: .leading, spacing: 14) {
            Text("Search Quran")
                .font(.system(size: 20, design: .serif))
                .foregroundStyle(Color("PrimaryText"))

            TextField(
                "Search translation or Arabic…",
                text: Binding(
                    get: { state.searchQuery },
                    set: { store.updateSearchQuery($0) }
                )
            )
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .background(Color("Background"), in: RoundedRectangle(cornerRadius: 16))

            if state.isSearching {
                ProgressView()
                    .tint(Color("Accent"))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 24)
            } else if state.searchQuery.trimmingCharacters(in: .whitespaces).count >= 2 && state.searchResults.isEmpty {
                Text("No matches found.")
                    .font(.system(size: 14))
                    .foregroundStyle(Color("SecondaryText"))
                    .padding(.vertical, 16)
            } else {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 0) {
                        ForEach(Array(state.searchResults.enumerated()), id: \.element.ayahId) { idx, result in
                            Button { onOpenResult(result.surahId, result.ayahNumber) } label: {
                                VStack(alignment: .leading, spacing: 6) {
                                    Text("\(result.surahName) · \(result.ayahNumber)")
                                        .font(.system(size: 12, weight: .medium))
                                        .foregroundStyle(Color("Accent"))
                                    Text(result.textUthmani)
                                        .font(quranFont(.uthmani, size: 17))
                                        .foregroundStyle(Color("PrimaryText"))
                                        .lineLimit(1)
                                        .frame(maxWidth: .infinity, alignment: .trailing)
                                        .environment(\.layoutDirection, .rightToLeft)
                                    Text(result.translationEn)
                                        .font(.system(size: 13))
                                        .foregroundStyle(Color("SecondaryText"))
                                        .lineLimit(2)
                                }
                                .padding(.vertical, 12)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            if idx < state.searchResults.count - 1 {
                                Rectangle()
                                    .fill(Color("PrimaryText").opacity(0.1))
                                    .frame(height: 0.5)
                            }
                        }
                    }
                }
            }
            Spacer(minLength: 0)
        }
        .padding(20)
    }
}
