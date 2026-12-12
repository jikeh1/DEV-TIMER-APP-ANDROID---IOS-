import ActivityKit
import Foundation

struct DevTimerActivityAttributes: ActivityAttributes {
    public struct ContentState: Codable, Hashable {
        var title: String
        var subtitle: String
        var endDate: Date?
        var pausedSeconds: Int
        var isRunning: Bool
        var isC41: Bool
    }

    var modeId: String
}
