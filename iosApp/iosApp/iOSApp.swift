import SwiftUI
import ComposeApp

@main
struct iOSApp: App {
    init() {
        // The lock-screen workout card (Live Activity) needs iOS 16.2.
        if #available(iOS 16.2, *) { LiveBridge.shared.host = WorkoutLiveHost() }
    }

    var body: some Scene {
        WindowGroup { ContentView().ignoresSafeArea(.keyboard) }
    }
}
