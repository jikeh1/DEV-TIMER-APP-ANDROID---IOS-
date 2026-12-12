import ActivityKit
import Foundation

@MainActor
enum LiveActivityManager {
    private static var lastRunningByMode: [String: Bool] = [:]

    static func sync(
        modeId: String,
        title: String,
        subtitle: String,
        remainingSeconds: Int32,
        isRunning: Bool,
        isC41: Bool,
        forceEnd: Bool = false
    ) {
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }

        let existing = Activity<DevTimerActivityAttributes>.activities.first {
            $0.attributes.modeId == modeId
        }

        if forceEnd || remainingSeconds <= 0 {
            lastRunningByMode[modeId] = false
            if let existing {
                let endedState = DevTimerActivityAttributes.ContentState(
                    title: title,
                    subtitle: subtitle,
                    endDate: nil,
                    pausedSeconds: 0,
                    isRunning: false,
                    isC41: isC41
                )
                Task {
                    await existing.end(ActivityContent(state: endedState, staleDate: nil), dismissalPolicy: .immediate)
                }
            }
            return
        }

        if !isRunning {
            // Do not create a brand-new Live Activity if the user only changed settings or reset.
            guard let existing else { return }
            if lastRunningByMode[modeId] == false { return }
            lastRunningByMode[modeId] = false
            let pausedState = DevTimerActivityAttributes.ContentState(
                title: title,
                subtitle: subtitle,
                endDate: nil,
                pausedSeconds: Int(remainingSeconds),
                isRunning: false,
                isC41: isC41
            )
            Task {
                await existing.update(ActivityContent(state: pausedState, staleDate: nil))
            }
            return
        }

        // Only start or update when transitioning into running (avoids 1-second spam; Text(timerInterval:) ticks natively).
        if lastRunningByMode[modeId] == true, existing != nil {
            return
        }
        lastRunningByMode[modeId] = true

        let endDate = Date().addingTimeInterval(TimeInterval(remainingSeconds))
        let runningState = DevTimerActivityAttributes.ContentState(
            title: title,
            subtitle: subtitle,
            endDate: endDate,
            pausedSeconds: Int(remainingSeconds),
            isRunning: true,
            isC41: isC41
        )
        let content = ActivityContent(state: runningState, staleDate: endDate.addingTimeInterval(60))

        if let existing {
            Task {
                await existing.update(content)
            }
        } else {
            let attributes = DevTimerActivityAttributes(modeId: modeId)
            _ = try? Activity.request(attributes: attributes, content: content, pushType: nil)
        }
    }
}
