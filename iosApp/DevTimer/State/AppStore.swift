import Foundation
import Shared
import SwiftUI
import UIKit

@MainActor
final class AppStore: ObservableObject {
    private let bridge = IosBridge.shared
    private let bwAlarm = IosTimerAlarm(identifier: "devtimer_bw_alarm")
    private let c41Alarm = IosTimerAlarm(identifier: "devtimer_c41_alarm")
    private let rollStore = UserDefaultsRollStore()

    private(set) var bw: BwSession!
    private(set) var c41: C41Session!

    @Published var selectedTab: Int = SessionStorage.selectedTab {
        didSet { SessionStorage.selectedTab = selectedTab }
    }
    @Published var safelightMode: Bool = SessionStorage.safelightMode {
        didSet { SessionStorage.safelightMode = safelightMode }
    }
    @Published var geminiApiKey: String = KeychainStore.loadGeminiApiKey() {
        didSet { KeychainStore.saveGeminiApiKey(geminiApiKey) }
    }

    @Published var bwOverlayVisible = false {
        didSet { updateIdleTimer() }
    }
    @Published var c41OverlayVisible = false {
        didSet { updateIdleTimer() }
    }

    private var wasBwRunning = false
    private var wasC41Running = false

    init() {
        self.bw = bridge.createBwSession(
            alarm: bwAlarm,
            onChanged: { [weak self] in
                Task { @MainActor in
                    self?.handleStateChanged()
                }
            },
            onSync: { [weak self] in
                Task { @MainActor in
                    self?.saveSessions()
                }
            }
        )

        self.c41 = bridge.createC41Session(
            store: rollStore,
            alarm: c41Alarm,
            onChanged: { [weak self] in
                Task { @MainActor in
                    self?.handleStateChanged()
                }
            },
            onSync: { [weak self] in
                Task { @MainActor in
                    self?.saveSessions()
                }
            }
        )

        restoreSessions()
        updateIdleTimer()
    }

    private func handleStateChanged() {
        let bwRunningNow = bw.timer.running
        let c41RunningNow = c41.timer.running
        let isForeground = UIApplication.shared.applicationState == .active

        if isForeground && wasBwRunning && !bwRunningNow && bw.timer.remainingSeconds == 0 {
            ForegroundAlarmPlayer.shared.play()
        }
        if isForeground && wasC41Running && !c41RunningNow && c41.timer.remainingSeconds == 0 {
            ForegroundAlarmPlayer.shared.play()
        }

        wasBwRunning = bwRunningNow
        wasC41Running = c41RunningNow

        syncLiveActivities()
        objectWillChange.send()
        updateIdleTimer()
    }

    func syncLiveActivities() {
        let bwSpec = bw.activeSpec
        LiveActivityManager.sync(
            modeId: "bw",
            title: bwSpec.title,
            subtitle: bwSpec.subtitle,
            remainingSeconds: bw.timer.remainingSeconds,
            isRunning: bw.timer.running,
            isC41: false
        )

        let presets = bridge.c41TemperaturePresets()
        let presetIdx = Int(c41.presetIndex)
        let tempLabel = presets.indices.contains(presetIdx)
            ? presets[presetIdx].label.components(separatedBy: " (").first ?? ""
            : ""
        LiveActivityManager.sync(
            modeId: "c41",
            title: c41.stage.title,
            subtitle: "Roll #\(c41.rollsProcessed + 1) • \(tempLabel)",
            remainingSeconds: c41.timer.remainingSeconds,
            isRunning: c41.timer.running,
            isC41: true
        )
    }

    func endBwLiveActivity() {
        LiveActivityManager.sync(
            modeId: "bw",
            title: bw.activeSpec.title,
            subtitle: bw.activeSpec.subtitle,
            remainingSeconds: 0,
            isRunning: false,
            isC41: false,
            forceEnd: true
        )
    }

    func endC41LiveActivity() {
        LiveActivityManager.sync(
            modeId: "c41",
            title: c41.stage.title,
            subtitle: "",
            remainingSeconds: 0,
            isRunning: false,
            isC41: true,
            forceEnd: true
        )
    }

    func updateIdleTimer() {
        let keepAwake = bw.timer.running || c41.timer.running || bwOverlayVisible || c41OverlayVisible
        UIApplication.shared.isIdleTimerDisabled = keepAwake
    }

    func onForeground() {
        wasBwRunning = bw.timer.running
        wasC41Running = c41.timer.running
        bw.timer.tick()
        c41.timer.tick()
        saveSessions()
        syncLiveActivities()
        objectWillChange.send()
        updateIdleTimer()
    }

    func onBackground() {
        saveSessions()
        UIApplication.shared.isIdleTimerDisabled = false
    }

    func saveSessions() {
        SessionStorage.saveBw(bridge.encodeBwSnapshot(session: bw))
        SessionStorage.saveC41(bridge.encodeC41Snapshot(session: c41))
    }

    private func restoreSessions() {
        if let bwJson = SessionStorage.loadBw() {
            _ = bridge.restoreBwSnapshot(session: bw, json: bwJson)
        }
        if let c41Json = SessionStorage.loadC41() {
            _ = bridge.restoreC41Snapshot(session: c41, json: c41Json)
        }
        wasBwRunning = bw.timer.running
        wasC41Running = c41.timer.running
        saveSessions()
    }

    func verifyGeminiKey(completion: @escaping (Bool, String) -> Void) {
        bridge.verifyGeminiKeyAsync(apiKey: geminiApiKey) { ok, message in
            DispatchQueue.main.async {
                completion(ok.boolValue, message)
            }
        }
    }
}
