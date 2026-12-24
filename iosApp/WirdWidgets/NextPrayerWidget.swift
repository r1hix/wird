import Shared
import SwiftUI
import WidgetKit

// MARK: - Timeline Entry

struct PrayerScheduleRowItem: Hashable, Sendable {
    let title: String
    let shortTitle: String
    let date: Date
    let isNext: Bool
    let isSunrise: Bool
}

struct NextPrayerEntry: TimelineEntry {
    let date: Date
    let cityName: String
    let nextTitle: String
    let nextShortTitle: String
    let nextSymbol: String
    let nextDate: Date
    let isTomorrow: Bool
    let isSunrise: Bool
    let scheduleRows: [PrayerScheduleRowItem]
}

// MARK: - Timeline Provider

struct NextPrayerProvider: TimelineProvider {
    func placeholder(in context: Context) -> NextPrayerEntry {
        makeEntry(at: .now, settings: .fallback)
    }

    func getSnapshot(in context: Context, completion: @escaping (NextPrayerEntry) -> Void) {
        completion(makeEntry(at: .now, settings: WidgetPrayerSettings.load()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<NextPrayerEntry>) -> Void) {
        let settings = WidgetPrayerSettings.load()
        let now = Date.now
        let nowMillis = Int64(now.timeIntervalSince1970 * 1000)
        let zoneId = TimeZone.current.identifier

        let firstEvent = PrayerCalculator.shared.nextScheduleEvent(
            latitude: settings.latitude,
            longitude: settings.longitude,
            method: settings.method,
            madhab: settings.madhab,
            nowEpochMillis: nowMillis,
            timeZoneId: zoneId
        )

        var entries: [NextPrayerEntry] = [makeEntry(at: now, settings: settings)]

        // Pre-populate entries at every remaining transition today so WidgetKit
        // flips instantaneously across Fajr -> Sunrise -> Dhuhr -> Asr -> Maghrib -> Isha.
        let transitions = firstEvent.schedule.times
            .map { Date(timeIntervalSince1970: Double($0.epochMillis) / 1000.0) }
            .filter { $0 > now }

        for transition in transitions {
            entries.append(makeEntry(at: transition.addingTimeInterval(1), settings: settings))
        }

        // Schedule reload just after the last entry's next transition.
        let refreshDate: Date
        if let lastTransition = transitions.last {
            refreshDate = lastTransition.addingTimeInterval(2)
        } else {
            refreshDate = Date(timeIntervalSince1970: Double(firstEvent.epochMillis) / 1000.0)
                .addingTimeInterval(2)
        }

        completion(Timeline(entries: entries, policy: .after(refreshDate)))
    }

    private func makeEntry(at date: Date, settings: WidgetPrayerSettings) -> NextPrayerEntry {
        let millis = Int64(date.timeIntervalSince1970 * 1000)
        let event = PrayerCalculator.shared.nextScheduleEvent(
            latitude: settings.latitude,
            longitude: settings.longitude,
            method: settings.method,
            madhab: settings.madhab,
            nowEpochMillis: millis,
            timeZoneId: TimeZone.current.identifier
        )

        let nextDate = Date(timeIntervalSince1970: Double(event.epochMillis) / 1000.0)
        let rows = event.schedule.times.map { item in
            PrayerScheduleRowItem(
                title: item.name.widgetTitle,
                shortTitle: item.name.widgetShortTitle,
                date: Date(timeIntervalSince1970: Double(item.epochMillis) / 1000.0),
                isNext: item.name == event.name,
                isSunrise: item.name == .sunrise
            )
        }

        return NextPrayerEntry(
            date: date,
            cityName: settings.cityName,
            nextTitle: event.name.widgetTitle,
            nextShortTitle: event.name.widgetShortTitle,
            nextSymbol: event.name.widgetSymbol,
            nextDate: nextDate,
            isTomorrow: event.isTomorrow,
            isSunrise: event.name == .sunrise,
            scheduleRows: rows
        )
    }
}

// MARK: - Views

struct NextPrayerWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: NextPrayerEntry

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
        case .accessoryInline:
            inlineView
        default:
            smallView
        }
    }

    private var smallView: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .center) {
                Text(entry.isTomorrow ? "TOMORROW" : "NEXT")
                    .font(.system(size: 10, weight: .semibold))
                    .tracking(1.3)
                    .foregroundStyle(WirdTheme.secondaryText)
                Spacer()
                Image(systemName: entry.nextSymbol)
                    .font(.system(size: 13))
                    .foregroundStyle(WirdTheme.accent)
            }

            Spacer(minLength: 6)

            Text(entry.nextTitle)
                .font(.system(size: 26, weight: .medium, design: .serif))
                .foregroundStyle(WirdTheme.primaryText)
                .lineLimit(1)
                .minimumScaleFactor(0.75)

            Text(entry.nextDate, style: .time)
                .font(.system(size: 17, weight: .medium, design: .rounded))
                .foregroundStyle(WirdTheme.accent)
                .padding(.top, 1)

            Spacer(minLength: 6)

            HStack(spacing: 4) {
                Text("in")
                    .foregroundStyle(WirdTheme.secondaryText)
                Text(entry.nextDate, style: .timer)
                    .foregroundStyle(WirdTheme.primaryText)
                    .monospacedDigit()
            }
            .font(.system(size: 11, weight: .medium))
            .lineLimit(1)

            Text(entry.cityName)
                .font(.system(size: 10))
                .foregroundStyle(WirdTheme.secondaryText)
                .lineLimit(1)
                .padding(.top, 2)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .widgetURL(WirdAppGroup.prayerURL)
        .containerBackground(WirdTheme.background, for: .widget)
    }

    private var mediumView: some View {
        HStack(spacing: 14) {
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 5) {
                    Image(systemName: entry.nextSymbol)
                        .font(.system(size: 11))
                        .foregroundStyle(WirdTheme.accent)
                    Text(entry.isTomorrow ? "TOMORROW" : "NEXT")
                        .font(.system(size: 10, weight: .semibold))
                        .tracking(1.2)
                        .foregroundStyle(WirdTheme.secondaryText)
                }

                Spacer(minLength: 4)

                Text(entry.nextTitle)
                    .font(.system(size: 28, weight: .medium, design: .serif))
                    .foregroundStyle(WirdTheme.primaryText)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)

                Text(entry.nextDate, style: .time)
                    .font(.system(size: 16, weight: .medium, design: .rounded))
                    .foregroundStyle(WirdTheme.accent)

                Spacer(minLength: 4)

                Text(entry.nextDate, style: .timer)
                    .font(.system(size: 15, weight: .light, design: .monospaced))
                    .foregroundStyle(WirdTheme.primaryText)
                    .monospacedDigit()

                Text(entry.cityName)
                    .font(.system(size: 10))
                    .foregroundStyle(WirdTheme.secondaryText)
                    .lineLimit(1)
                    .padding(.top, 2)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)

            VStack(spacing: 3) {
                ForEach(entry.scheduleRows, id: \.title) { row in
                    HStack(spacing: 6) {
                        Text(row.title)
                            .font(.system(size: 11, weight: row.isNext ? .semibold : .regular))
                            .foregroundStyle(rowColor(row))
                        Spacer(minLength: 4)
                        Text(row.date, style: .time)
                            .font(.system(size: 11, weight: row.isNext ? .semibold : .regular))
                            .monospacedDigit()
                            .foregroundStyle(rowColor(row))
                    }
                    .padding(.horizontal, 8)
                    .padding(.vertical, 2.5)
                    .background(
                        row.isNext ? WirdTheme.accent.opacity(0.16) : .clear,
                        in: RoundedRectangle(cornerRadius: 6)
                    )
                }
            }
            .padding(.vertical, 6)
            .padding(.horizontal, 4)
            .frame(maxWidth: .infinity)
            .background(WirdTheme.card, in: RoundedRectangle(cornerRadius: 14))
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .widgetURL(WirdAppGroup.prayerURL)
        .containerBackground(WirdTheme.background, for: .widget)
    }

    private func rowColor(_ row: PrayerScheduleRowItem) -> Color {
        if row.isNext { return WirdTheme.accent }
        return row.isSunrise ? WirdTheme.secondaryText : WirdTheme.primaryText
    }

    private var rectangularView: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 4) {
                Image(systemName: entry.nextSymbol)
                    .font(.system(size: 11))
                Text(entry.isTomorrow ? "\(entry.nextTitle) · Tomorrow" : entry.nextTitle)
                    .font(.system(size: 13, weight: .semibold))
                    .lineLimit(1)
            }
            Text(entry.nextDate, style: .time)
                .font(.system(size: 18, weight: .medium, design: .serif))
                .monospacedDigit()
            HStack(spacing: 4) {
                Text("in")
                    .foregroundStyle(.secondary)
                Text(entry.nextDate, style: .timer)
                    .monospacedDigit()
            }
            .font(.system(size: 11))
            .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .widgetURL(WirdAppGroup.prayerURL)
        .containerBackground(.fill.tertiary, for: .widget)
    }

    private var circularView: some View {
        ZStack {
            AccessoryWidgetBackground()
            VStack(spacing: 1) {
                Image(systemName: entry.nextSymbol)
                    .font(.system(size: 11))
                Text(entry.nextShortTitle)
                    .font(.system(size: 9, weight: .bold))
                Text(entry.nextDate, format: .dateTime.hour(.defaultDigits(amPM: .omitted)).minute())
                    .font(.system(size: 11, weight: .medium, design: .rounded))
                    .monospacedDigit()
            }
        }
        .widgetURL(WirdAppGroup.prayerURL)
        .containerBackground(.fill.tertiary, for: .widget)
    }

    private var inlineView: some View {
        HStack(spacing: 4) {
            Image(systemName: entry.nextSymbol)
            Text("\(entry.nextTitle) \(entry.nextDate, style: .time)")
        }
        .widgetURL(WirdAppGroup.prayerURL)
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

// MARK: - Widget Configuration

struct NextPrayerWidget: Widget {
    let kind: String = WirdAppGroup.nextPrayerWidgetKind

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: NextPrayerProvider()) { entry in
            NextPrayerWidgetView(entry: entry)
        }
        .configurationDisplayName("Next Prayer")
        .description("Shows the next prayer or sunrise time with a live countdown.")
        .supportedFamilies([
            .systemSmall,
            .systemMedium,
            .accessoryRectangular,
            .accessoryCircular,
            .accessoryInline,
        ])
    }
}
