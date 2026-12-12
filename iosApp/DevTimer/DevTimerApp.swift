import SwiftUI

@main
struct DevTimerApp: App {
    @StateObject private var store = AppStore()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            ContentView(store: store)
                .onChange(of: scenePhase) { _, phase in
                    switch phase {
                    case .active:
                        store.onForeground()
                    case .background, .inactive:
                        store.onBackground()
                    @unknown default:
                        break
                    }
                }
        }
    }
}
