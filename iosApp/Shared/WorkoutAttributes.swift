import ActivityKit
import Foundation

/// What the lock-screen workout card shows. Shared by the app (which starts and updates it)
/// and the LiftLogLive extension (which draws it).
@available(iOS 16.1, *)
struct WorkoutAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var title: String
        var start: Date
        /// When the rest timer ends; nil when no rest is running.
        var restEnd: Date?
        /// Length of the running rest, for the progress bar.
        var restTotal: Double
        /// The next set: "Bench Press (Barbell)" and "Set 2 of 4 · 60 kg × 8". Empty when every set is ticked.
        var exName: String
        var setLine: String
        var done: Int
        var total: Int
    }
}
