import AppIntents
import Foundation
#if LIFTLOG_APP
import ComposeApp
#endif

/// A button on the lock-screen card: "minus" / "plus" (15 s), "skip" (end the rest) or "done" (tick the next set).
/// iOS runs it inside the app, which passes it to the shared code.
@available(iOS 17.0, *)
struct CardActionIntent: LiveActivityIntent {
    static let title: LocalizedStringResource = "Workout action"
    static let isDiscoverable: Bool = false

    @Parameter(title: "Action") var action: String

    init() { action = "" }
    init(_ action: String) { self.action = action }

    func perform() async throws -> some IntentResult {
        #if LIFTLOG_APP
        let name = action
        await MainActor.run { LiveBridge.shared.action(name: name) }
        #endif
        return .result()
    }
}
