import SwiftUI

struct ContentView: View {
    @ObservedObject var store: AppStore

    private var palette: DarkroomPalette { .current(safelight: store.safelightMode) }

    var body: some View {
        TabView(selection: $store.selectedTab) {
            BwView(store: store)
                .tabItem {
                    Label("B&W Developer", systemImage: "film")
                }
                .tag(0)

            C41View(store: store)
                .tabItem {
                    Label("Color C-41 (CS41)", systemImage: "timer")
                }
                .tag(1)
        }
        .tint(palette.primary)
        .preferredColorScheme(.dark)
    }
}
