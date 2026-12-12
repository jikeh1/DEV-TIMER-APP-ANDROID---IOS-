import AudioToolbox
import AVFoundation
import Foundation
import Shared
import UIKit
import UserNotifications

final class NotificationDelegate: NSObject, UNUserNotificationCenterDelegate {
    static let shared = NotificationDelegate()

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        // Foreground alarm audio is handled by AVAudioPlayer; keep the banner visible.
        completionHandler([.banner, .list])
    }
}

final class ForegroundAlarmPlayer {
    static let shared = ForegroundAlarmPlayer()
    private var player: AVAudioPlayer?

    func play() {
        DispatchQueue.main.async {
            let haptic = UINotificationFeedbackGenerator()
            haptic.prepare()
            haptic.notificationOccurred(.success)

            guard let url = Bundle.main.url(forResource: "alarm", withExtension: "wav") else {
                AudioServicesPlaySystemSound(1005)
                return
            }
            do {
                let session = AVAudioSession.sharedInstance()
                try session.setCategory(.playback, mode: .default, options: [.duckOthers])
                try session.setActive(true)
                let audioPlayer = try AVAudioPlayer(contentsOf: url)
                audioPlayer.prepareToPlay()
                audioPlayer.play()
                self.player = audioPlayer
            } catch {
                AudioServicesPlaySystemSound(1005)
            }
        }
    }

    func stop() {
        player?.stop()
        player = nil
    }
}

final class IosTimerAlarm: NSObject, TimerAlarm {
    private let identifier: String

    init(identifier: String) {
        self.identifier = identifier
        super.init()
        UNUserNotificationCenter.current().delegate = NotificationDelegate.shared
    }

    func requestAuthorizationIfNeeded() {
        let center = UNUserNotificationCenter.current()
        center.getNotificationSettings { settings in
            guard settings.authorizationStatus == .notDetermined else { return }
            center.requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
        }
    }

    func schedule(delayMs: Int64, message: String) {
        requestAuthorizationIfNeeded()
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [identifier])
        center.removeDeliveredNotifications(withIdentifiers: [identifier])

        let seconds = max(1.0, Double(delayMs) / 1000.0)
        let content = UNMutableNotificationContent()
        content.title = "Time is up"
        content.body = message
        content.sound = UNNotificationSound(named: UNNotificationSoundName("alarm.wav"))
        content.interruptionLevel = .timeSensitive

        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: seconds, repeats: false)
        let request = UNNotificationRequest(identifier: identifier, content: content, trigger: trigger)
        center.add(request)
    }

    func cancel() {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [identifier])
        center.removeDeliveredNotifications(withIdentifiers: [identifier])
        ForegroundAlarmPlayer.shared.stop()
    }
}
