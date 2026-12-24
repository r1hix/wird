import ActivityKit
import SwiftUI
import WidgetKit
import Shared

struct WirdActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {}
}

struct WirdLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: WirdActivityAttributes.self) { _ in
            Text(AppInfo.shared.name)
                .padding()
        } dynamicIsland: { _ in
            DynamicIsland {
                DynamicIslandExpandedRegion(.center) {
                    Text(AppInfo.shared.name)
                }
            } compactLeading: {
                Text("W")
            } compactTrailing: {
                EmptyView()
            } minimal: {
                Text("W")
            }
        }
    }
}
