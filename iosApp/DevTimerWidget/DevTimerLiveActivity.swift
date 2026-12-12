import ActivityKit
import SwiftUI
import WidgetKit

@main
struct DevTimerWidgetBundle: WidgetBundle {
    var body: some Widget {
        DevTimerLiveActivity()
    }
}

struct DevTimerLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: DevTimerActivityAttributes.self) { context in
            lockScreenBanner(state: context.state)
                .activityBackgroundTint(Color(red: 0x12 / 255.0, green: 0x12 / 255.0, blue: 0x14 / 255.0))
                .activitySystemActionForegroundColor(Color(red: 0x90 / 255.0, green: 0xCA / 255.0, blue: 0xF9 / 255.0))
        } dynamicIsland: { context in
            let accent = Color(red: 0x90 / 255.0, green: 0xCA / 255.0, blue: 0xF9 / 255.0)
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Label(
                        context.state.isC41 ? "C-41" : "B&W",
                        systemImage: context.state.isC41 ? "timer" : "film"
                    )
                    .font(.caption.bold())
                    .foregroundStyle(accent)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    countdownText(state: context.state)
                        .font(.title3.bold().monospacedDigit())
                        .foregroundStyle(.white)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(context.state.title)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.white)
                            .lineLimit(1)
                        if !context.state.subtitle.isEmpty {
                            Text(context.state.subtitle)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            } compactLeading: {
                Image(systemName: context.state.isC41 ? "timer" : "film")
                    .foregroundStyle(accent)
            } compactTrailing: {
                countdownText(state: context.state)
                    .font(.caption2.bold().monospacedDigit())
                    .foregroundStyle(accent)
                    .frame(minWidth: 42)
            } minimal: {
                Image(systemName: context.state.isC41 ? "timer" : "film")
                    .foregroundStyle(accent)
            }
        }
    }

    @ViewBuilder
    private func lockScreenBanner(state: DevTimerActivityAttributes.ContentState) -> some View {
        let accent = Color(red: 0x90 / 255.0, green: 0xCA / 255.0, blue: 0xF9 / 255.0)
        HStack(spacing: 12) {
            Image(systemName: state.isC41 ? "timer" : "film")
                .font(.title2)
                .foregroundStyle(accent)

            VStack(alignment: .leading, spacing: 2) {
                Text(state.title)
                    .font(.headline)
                    .foregroundStyle(.white)
                    .lineLimit(1)
                if !state.subtitle.isEmpty {
                    Text(state.subtitle)
                        .font(.caption)
                        .foregroundStyle(Color(white: 0.78))
                        .lineLimit(1)
                }
            }

            Spacer()

            VStack(alignment: .trailing, spacing: 2) {
                countdownText(state: state)
                    .font(.title.bold().monospacedDigit())
                    .foregroundStyle(accent)
                Text(state.isRunning ? "Running" : "Paused")
                    .font(.caption2)
                    .foregroundStyle(Color(white: 0.7))
            }
        }
        .padding(16)
    }

    @ViewBuilder
    private func countdownText(state: DevTimerActivityAttributes.ContentState) -> some View {
        if state.isRunning, let endDate = state.endDate, endDate > Date() {
            Text(timerInterval: Date.now...endDate, countsDown: true)
        } else {
            let mins = max(0, state.pausedSeconds) / 60
            let secs = max(0, state.pausedSeconds) % 60
            Text(String(format: "%02d:%02d", mins, secs))
        }
    }
}
