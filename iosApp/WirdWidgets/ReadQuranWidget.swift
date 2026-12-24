import SwiftUI
import WidgetKit

// MARK: - Timeline Entry & Provider

struct ReadQuranEntry: TimelineEntry {
    let date: Date
    let snapshot: WidgetQuranSnapshot
}

struct ReadQuranProvider: TimelineProvider {
    func placeholder(in context: Context) -> ReadQuranEntry {
        ReadQuranEntry(date: .now, snapshot: .fallback)
    }

    func getSnapshot(in context: Context, completion: @escaping (ReadQuranEntry) -> Void) {
        completion(ReadQuranEntry(date: .now, snapshot: WidgetQuranSnapshot.load()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<ReadQuranEntry>) -> Void) {
        let entry = ReadQuranEntry(date: .now, snapshot: WidgetQuranSnapshot.load())
        completion(Timeline(entries: [entry], policy: .never))
    }
}

// MARK: - Views

struct ReadQuranWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: ReadQuranEntry

    private var snapshot: WidgetQuranSnapshot { entry.snapshot }
    private var deepLink: URL {
        WirdAppGroup.quranURL(surahId: snapshot.surahId, ayahNumber: snapshot.ayahNumber)
    }

    var body: some View {
        switch family {
        case .systemSmall:
            smallView
        case .systemMedium:
            mediumView
        case .accessoryRectangular:
            rectangularView
        case .accessoryCircular:
            circularView
        default:
            smallView
        }
    }

    private var smallView: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("READ QURAN")
                    .font(.system(size: 9.5, weight: .semibold))
                    .tracking(1.2)
                    .foregroundStyle(WirdTheme.secondaryText)
                Spacer()
                Image(systemName: "book.closed.fill")
                    .font(.system(size: 12))
                    .foregroundStyle(WirdTheme.accent)
            }

            Spacer(minLength: 6)

            Text(snapshot.surahNameArabic)
                .font(WirdTheme.quranFont(scriptRaw: "uthmani", size: 22))
                .foregroundStyle(WirdTheme.primaryText)
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .trailing)
                .environment(\.layoutDirection, .rightToLeft)

            Text(snapshot.surahName)
                .font(.system(size: 18, weight: .medium, design: .serif))
                .foregroundStyle(WirdTheme.primaryText)
                .lineLimit(1)
                .minimumScaleFactor(0.8)

            Text("Ayah \(snapshot.ayahNumber) · Juz \(snapshot.juz)")
                .font(.system(size: 11.5, weight: .medium))
                .foregroundStyle(WirdTheme.accent)
                .padding(.top, 2)

            Spacer(minLength: 8)

            progressBar
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .widgetURL(deepLink)
        .containerBackground(WirdTheme.background, for: .widget)
    }

    private var mediumView: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .center) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("CONTINUE READING")
                        .font(.system(size: 10, weight: .semibold))
                        .tracking(1.3)
                        .foregroundStyle(WirdTheme.secondaryText)
                    Text(snapshot.surahName)
                        .font(.system(size: 24, weight: .medium, design: .serif))
                        .foregroundStyle(WirdTheme.primaryText)
                        .lineLimit(1)
                    Text("Ayah \(snapshot.ayahNumber) of \(snapshot.ayahCount) · Juz \(snapshot.juz)")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(WirdTheme.accent)
                }
                Spacer(minLength: 8)
                VStack(alignment: .trailing, spacing: 6) {
                    Text(snapshot.surahNameArabic)
                        .font(WirdTheme.quranFont(scriptRaw: "uthmani", size: 24))
                        .foregroundStyle(WirdTheme.primaryText)
                        .lineLimit(1)
                        .environment(\.layoutDirection, .rightToLeft)
                    Text("Resume ›")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(WirdTheme.accent)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(WirdTheme.accent.opacity(0.15), in: Capsule())
                }
            }

            if !snapshot.previewTranslation.isEmpty {
                Text(snapshot.previewTranslation)
                    .font(.system(size: 12))
                    .foregroundStyle(WirdTheme.secondaryText)
                    .lineLimit(2)
            }

            Spacer(minLength: 0)

            progressBar
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .widgetURL(deepLink)
        .containerBackground(WirdTheme.background, for: .widget)
    }

    private var progressBar: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule()
                    .fill(WirdTheme.card)
                    .frame(height: 5)
                Capsule()
                    .fill(WirdTheme.accent)
                    .frame(width: max(6, geo.size.width * snapshot.progress), height: 5)
            }
        }
        .frame(height: 5)
    }

    private var rectangularView: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 4) {
                Image(systemName: "book.closed.fill")
                    .font(.system(size: 10))
                Text("Read Quran")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(.secondary)
            }
            Text(snapshot.surahName)
                .font(.system(size: 16, weight: .medium, design: .serif))
                .lineLimit(1)
            Text("Ayah \(snapshot.ayahNumber) · Juz \(snapshot.juz)")
                .font(.system(size: 12))
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .widgetURL(deepLink)
        .containerBackground(.fill.tertiary, for: .widget)
    }

    private var circularView: some View {
        ZStack {
            AccessoryWidgetBackground()
            VStack(spacing: 1) {
                Image(systemName: "book.closed.fill")
                    .font(.system(size: 11))
                Text("\(snapshot.surahId):\(snapshot.ayahNumber)")
                    .font(.system(size: 10, weight: .semibold, design: .rounded))
                    .monospacedDigit()
                    .minimumScaleFactor(0.7)
                    .lineLimit(1)
            }
        }
        .widgetURL(deepLink)
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

// MARK: - Widget Configuration

struct ReadQuranWidget: Widget {
    let kind: String = WirdAppGroup.readQuranWidgetKind

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: ReadQuranProvider()) { entry in
            ReadQuranWidgetView(entry: entry)
        }
        .configurationDisplayName("Read Quran")
        .description("Quickly resume your last-read Surah and Ayah.")
        .supportedFamilies([
            .systemSmall,
            .systemMedium,
            .accessoryRectangular,
            .accessoryCircular,
        ])
    }
}
