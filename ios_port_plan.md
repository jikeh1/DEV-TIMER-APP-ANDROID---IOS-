# iOS & watchOS Compatibility Plan for Dev Timer (`DevTimerA`)

## 1. Current Codebase Audit (`DevTimerA-Share` KMP-Ready)

**Phase 1a, 1b, and 1c are now complete.** `:shared` is a Kotlin Multiplatform module (`commonMain`, `androidMain`, `appleMain`, `commonTest`, `androidHostTest`) targeting Android, iOS (`iosArm64`, `iosSimulatorArm64`), and watchOS (`watchosArm64`, `watchosSimulatorArm64`, `watchosDeviceArm64`).

| Module & File | Current Status | Remaining iOS / KMP Work |
| :--- | :--- | :--- |
| **`:shared` `commonMain`** (`Countdown.kt`, `PureText.kt`, `TimerController.kt`, `TimerSync.kt`) | **Done.** Pure Kotlin text/URL helpers, snapshots, and sync models | Ready to consume from iOS / watchOS |
| **`:shared` `commonMain/domain/`** (`Chart.kt`, `ChartResource.kt`, `Compensation.kt`, `Calculator.kt`, `C41.kt`, `Agitation.kt`, `AiFallbackResult.kt`) + `dev_chart.csv` | **Done.** `readBundledChartCsv()` uses `expect`/`actual` with `androidMain` (`ClassLoader`) and `appleMain` (`NSBundle.mainBundle`) implementations | Bundle `dev_chart.csv` in the Xcode `iosApp` (and `watchApp` if needed) resources |
| **`:shared` `commonMain/data/`** (`GeminiClient.kt`) | **Done.** Rewritten with Ktor Client (`3.2.3`) + `kotlinx.serialization` (`1.9.0`), using `ktor-client-okhttp` on Android and `ktor-client-darwin` on Apple | Ready for iOS |
| **`:shared` `commonMain/timer/`** (`BwSession.kt`, `C41Session.kt`) | **Done.** `BwSnapshot` / `C41Snapshot` + `snapshot()` / `restore()` implemented; `BwSession.lookup` updated for `suspend` Ktor calls | Implement iOS `UserDefaults` persistence for `BwSnapshot` / `C41Snapshot` |
| **`:shared` `androidMain`** (`TimerAlertPlatform.kt`, `res/drawable/ic_*.xml`, `AndroidManifest.xml`) | Android-only alarms, haptics, `KeepScreenOn`, and shared vector drawables | Write iOS equivalents (`UNUserNotificationCenter`, `AVAudioPlayer`, `CoreHaptics`, `isIdleTimerDisabled`) |
| **`:app`** (`MainActivity.kt`, `TimerPlatform.kt`, `timer/SessionPersistence.kt`, `ui/*`) | Android Compose Material 3 app + `SessionPersistence` + Wear OS bridge | Decide Compose Multiplatform (`ui/*` in `commonMain`) vs Native SwiftUI (`iosApp`), and replace `Play Services Wearable` with `WatchConnectivity` |
| **`:wear`** (`WatchTimerSession.kt`, `WearMainActivity.kt`) | Wear OS companion with `DataClient`/`MessageClient` and wrist agitation haptics | Keep for Wear OS; build parallel `watchOS` SwiftUI target via `WatchConnectivity` (`WCSession`) |

---

## 2. Architecture Options

Since `PureText.kt`, `ChartResource.kt`, and `TimerSnapshot` were explicitly written for **Kotlin Multiplatform (KMP)**, Option A or Option B fits seamlessly with the work already done:

### Option A: KMP + Compose Multiplatform *(Minimal UI rewrite)*
- Convert `:shared` into a KMP module (`commonMain`, `androidMain`, `iosMain`, `appleMain`) and move `domain/`, `timer/`, `data/`, and `ui/` into `commonMain`.
- Add an `iosApp` Xcode wrapper hosting `ComposeUIViewController` + a `watchApp` (`watchOS` SwiftUI) target sharing the KMP XCFramework.

### Option B: KMP Shared Core + Native SwiftUI *(Best native Apple UX with shared chemistry/timer core)*
- Move `:shared` (`Countdown`, `TimerController`, `TimerSync`, `PureText`), `domain/`, `timer/`, and `data/` into a KMP `shared` XCFramework.
- Build native SwiftUI views for iOS (`TabView`, searchable pickers, `ActivityKit` Live Activities) and `watchOS` (`WatchConnectivity`).
- *Note:* `TimerController`, `BwSession`, and `C41Session` currently use Compose `mutableStateOf` / `mutableIntStateOf`; if exposing them to SwiftUI without Compose Multiplatform runtime, wrap or migrate observable fields to `StateFlow` / Swift `ObservableObject` bridges (or use `SKIE`).

### Option C: Standalone Native Swift / SwiftUI
- Port the cleaned-up domain/timer/sync code to Swift 6 and maintain iOS/watchOS in a separate Xcode repo.

---

## 3. Critical iOS & watchOS Platform Mapping

### 3.1 Phone Alarms, Background Timers & Recovery
- **Foreground Alarm:** Keep screen awake (`UIApplication.shared.isIdleTimerDisabled = true` while a timer or overlay is active). Play bundled audio (`AVAudioPlayer` with `AVAudioSession.Category.playback`) + `CoreHaptics` when remaining time reaches `0`.
- **Background / Screen Off:** Schedule `UNNotificationRequest` (`UNTimeIntervalNotificationTrigger`) with a bundled sound (`alarm.caf`, ≤ 30s) and `interruptionLevel = .timeSensitive` (requires **Time Sensitive Notifications** capability in Xcode).
- **Live Activities (iOS 16.2+):** Use `ActivityKit` (`Text(timerInterval: now...endDate, countsDown: true)`) for Lock Screen and Dynamic Island countdowns.
- **Sleep-Safe Clock & Lifecycle Sync:**
  - Use wall-clock `Date()` / `CFAbsoluteTimeGetCurrent()` (not `systemUptime`, which pauses during iOS sleep) for `endsAtEpochMs`.
  - On `scenePhase == .active` / `willEnterForeground`, call `timer.tick()` so any timer that elapsed while backgrounded advances immediately.
  - Persist `BwSnapshot` / `C41Snapshot` in `UserDefaults` on timer changes and `scenePhase == .background` (mirroring `MainActivity.onStop()`), and re-save immediately after `restore()` so a finished Blix stage is never double-counted.

### 3.2 Apple Watch (`watchOS` + `WatchConnectivity`)
- Replace Google Wearable Data Layer (`DataClient` / `MessageClient` / `NodeClient`) with `WCSession`:
  - `updateApplicationContext(_:)` for `TimerSyncPayload` (using `PureText` encoding or JSON).
  - `sendMessage(_:)` (with `transferUserInfo` fallback) for `TimerSyncCommand` (`START`, `PAUSE`, `RESET`).
  - `isPaired && isWatchAppInstalled` for `watchConnected`.
- **Wrist Agitation Haptics:** watchOS suspends apps when the wrist drops. Reuse `AgitationVibrationTracker` when the watch screen is active, and pre-schedule local `UNNotificationRequest`s for upcoming agitation marks (within Apple's 64-pending-notification limit) and cancel them on Pause/Reset so 30s/60s cues still fire with the wrist down.

### 3.3 Storage & Security
- `RollStore` (`rolls_processed`, `max_rolls`), `selected_tab`, watch agitation presets, and `BwSnapshot`/`C41Snapshot` → `UserDefaults.standard`.
- `gemini_api_key` → **iOS Keychain** (`Security` framework).

---

## 4. What Is Next (Remaining Roadmap)

> [!IMPORTANT]
> **macOS / Xcode Prerequisite:** All Kotlin KMP cleanup (Phase 1c) and JVM unit tests can be completed on Windows, while compiling and testing iOS / `watchOS` targets requires **macOS with Xcode**.

### Step 1 & Step 2: Phase 1a, 1b, and 1c *(Completed & Verified)*
- `:shared` is converted to `kotlin("multiplatform")` + `com.android.kotlin.multiplatform.library` with `domain/`, `timer/`, `data/` (`GeminiClient` via Ktor + `kotlinx.serialization`), and `dev_chart.csv` in `commonMain`.
- All 44 unit tests (`DevelopmentTest`, `GeminiClientTest`, `PureTextTest`, `TimerSyncTest`, `TimerTest`) and `:app:assembleDebug` / `:wear:assembleDebug` pass.

### Step 3: Phase 2 — Xcode Scaffolding & iOS Platform Implementations *(Next — Requires macOS)*
1. On macOS with Xcode, export the `:shared` XCFramework and create `iosApp` (plus `watchApp` if shipping Apple Watch support in v1).
2. Add `dev_chart.csv` and custom alarm audio (`alarm.caf`, ≤ 30s) to the Xcode bundle resources.
3. Implement `IosTimerAlarm` (`UNUserNotificationCenter` + `AVAudioPlayer` + `CoreHaptics`), `IosSessionPersistence` (`UserDefaults`), `IosKeychainStore`, `IosKeepScreenOn` (`isIdleTimerDisabled`), and `IosWatchBridge` (`WCSession`).
4. Hook up foreground `timer.tick()` and background `saveSessions()`.

### Step 4: Phase 3 & 4 — iOS & watchOS UI
1. Build/wire the 2-tab iOS interface (`BwScreen`, `C41Screen`, `TimerOverlay`, searchable film picker, Safari datasheet sheet, optional Red Safelight OLED mode).
2. Build the 2-page Apple Watch companion (`MinimalTimerFace` with circular progress ring + `TimerDetailsPage` with buzz preset/steppers).

### Step 5: Phase 5 — Physical Device & Darkroom Testing
- Test lock-screen countdowns, Time Sensitive alarms with Silent/Focus modes, process-kill recovery (`BwSnapshot`/`C41Snapshot` restore without double-counting Blix rolls), Gemini API lookup + offline Airplane Mode fallback, and Apple Watch wrist haptics via TestFlight.
