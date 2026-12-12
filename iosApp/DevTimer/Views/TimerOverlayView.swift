import Shared
import SwiftUI

struct TimerOverlayView: View {
    let title: String
    let subtitle: String?
    let timeLabel: String?
    let remainingSeconds: Int32
    let running: Bool
    let advice: String?
    let closeLabel: String
    let palette: DarkroomPalette
    let onDismiss: () -> Void
    let onToggle: () -> Void
    let onReset: () -> Void

    var body: some View {
        ZStack {
            palette.background.ignoresSafeArea()

            VStack(spacing: 24) {
                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(title)
                            .font(.title3.weight(.semibold))
                            .foregroundStyle(palette.textPrimary)
                        if let subtitle, !subtitle.isEmpty {
                            Text(subtitle)
                                .font(.subheadline)
                                .foregroundStyle(palette.textSecondary)
                        }
                    }
                    Spacer()
                    Button(closeLabel, action: onDismiss)
                        .buttonStyle(.bordered)
                        .tint(palette.primary)
                }

                Spacer()

                VStack(spacing: 16) {
                    if let timeLabel {
                        Text(timeLabel)
                            .font(.headline)
                            .foregroundStyle(palette.textSecondary)
                    }

                    Text(IosBridge.shared.formatSecondsText(seconds: remainingSeconds))
                        .font(.system(size: 76, weight: .bold, design: .rounded))
                        .monospacedDigit()
                        .foregroundStyle(palette.textPrimary)
                        .minimumScaleFactor(0.6)
                        .lineLimit(1)

                    if let advice, !advice.isEmpty {
                        Text(advice)
                            .font(.subheadline)
                            .foregroundStyle(palette.primary)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 8)
                    }
                }

                Spacer()

                HStack(spacing: 12) {
                    Button(action: onToggle) {
                        Label(running ? "Pause" : "Resume", systemImage: running ? "pause.fill" : "play.fill")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(palette.primary)
                    .foregroundStyle(palette.onPrimary)

                    Button(action: onReset) {
                        Label("Reset", systemImage: "arrow.counterclockwise")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                    }
                    .buttonStyle(.bordered)
                    .tint(palette.primary)
                }
            }
            .padding(24)
        }
    }
}
