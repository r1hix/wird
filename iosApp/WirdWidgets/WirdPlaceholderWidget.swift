import SwiftUI
import WidgetKit
import Shared

struct WirdEntry: TimelineEntry {
    let date: Date
}

struct WirdProvider: TimelineProvider {
    func placeholder(in context: Context) -> WirdEntry { WirdEntry(date: .now) }
    func getSnapshot(in context: Context, completion: @escaping (WirdEntry) -> Void) {
        completion(WirdEntry(date: .now))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<WirdEntry>) -> Void) {
        completion(Timeline(entries: [WirdEntry(date: .now)], policy: .never))
    }
}

struct WirdWidgetView: View {
    var entry: WirdEntry

    var body: some View {
        Text(AppInfo.shared.name)
            .font(.system(.title, design: .serif))
            .containerBackground(.fill.tertiary, for: .widget)
    }
}

struct WirdPlaceholderWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "WirdPlaceholderWidget", provider: WirdProvider()) { entry in
            WirdWidgetView(entry: entry)
        }
        .configurationDisplayName("Wird")
        .description("Placeholder widget.")
        .supportedFamilies([.systemSmall, .accessoryRectangular])
    }
}
