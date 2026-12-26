import ActivityKit
import ComposeApp
import Foundation

/// Starts, updates and ends the lock-screen workout card. The shared code calls it through LiveBridge.
@available(iOS 16.2, *)
final class WorkoutLiveHost: NSObject, LiveHost {
    private var current: Activity<WorkoutAttributes>?

    override init() {
        super.init()
        // A card left from before the app was closed is picked up again, or ended by hide().
        current = Activity<WorkoutAttributes>.activities.first
    }

    func show(title: String, startSec: Double, restEndSec: Double, restTotalSec: Double, exName: String, setLine: String, done: Int32, total: Int32) {
        let state = WorkoutAttributes.ContentState(
            title: title,
            start: Date(timeIntervalSince1970: startSec),
            restEnd: restEndSec > 0 ? Date(timeIntervalSince1970: restEndSec) : nil,
            restTotal: restTotalSec,
            exName: exName,
            setLine: setLine,
            done: Int(done),
            total: Int(total)
        )
        let content = ActivityContent(state: state, staleDate: nil)
        if let a = current, a.activityState == .active {
            Task { await a.update(content) }
            return
        }
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        do {
            current = try Activity.request(attributes: WorkoutAttributes(), content: content, pushType: nil)
        } catch {
            NSLog("Lift Log: couldn't start the lock-screen card: \(error)")
        }
    }

    func hide() {
        let all = Activity<WorkoutAttributes>.activities
        current = nil
        Task { for a in all { await a.end(nil, dismissalPolicy: .immediate) } }
    }
}
