import ActivityKit
import Foundation

/// Shared between the app and the widget extension: what a Sonariq
/// now-playing Live Activity carries. Live Activities need iOS 16.1;
/// on 16.0 the app runs fully without one.
@available(iOS 16.1, *)
struct SonariqActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var title: String
        var artist: String
        var isPlaying: Bool
        var progress: Double
        var duration: Double
        var artworkData: Data?
    }

    var songId: UInt64
}
