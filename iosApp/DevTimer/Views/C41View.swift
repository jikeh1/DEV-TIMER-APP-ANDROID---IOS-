import Shared
import SwiftUI

struct C41View: View {
    @ObservedObject var store: AppStore
    @State private var resetAlertPresented = false
    @State private var maxRollsPresented = false
    @State private var sheetURL: SheetURL?

    private var bridge: IosBridge { IosBridge.shared }
    private var palette: DarkroomPalette { .current(safelight: store.safelightMode) }

    var body: some View {
        let session = store.c41!
        let presets = bridge.c41TemperaturePresets()
        let stages = bridge.c41Stages(session: session)
        let currentStage = session.stage
        let rollsProcessed = session.rollsProcessed
        let maxRolls = session.maxRolls
        let running = session.timer.running
        let remainingSeconds = session.timer.remainingSeconds

        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                headerRow
                batchTrackerCard(session: session, rollsProcessed: rollsProcessed, maxRolls: maxRolls)
                processSettingsCard(session: session, presets: presets)
                stageCard(session: session, stages: stages, currentStage: currentStage, presets: presets, rollsProcessed: rollsProcessed)
                stageTimerSection(session: session, stages: stages, currentStage: currentStage, running: running, remainingSeconds: remainingSeconds)

                HStack(spacing: 8) {
                    Button {
                        sheetURL = SheetURL(bridge.c41InstructionsUrl())
                    } label: {
                        Label("CS41 PDF", systemImage: "safari")
                            .font(.subheadline.weight(.medium))
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .tint(palette.primary)

                    Button {
                        sheetURL = SheetURL(bridge.c41SumilangUrl())
                    } label: {
                        Label("Sumilang Chart", systemImage: "safari")
                            .font(.subheadline.weight(.medium))
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .tint(palette.primary)
                }
            }
            .padding(16)
        }
        .background(palette.background)
        .alert("Reset Chemical Batch?", isPresented: $resetAlertPresented) {
            Button("Reset to 0", role: .destructive) {
                session.updateRolls(count: 0)
                store.saveSessions()
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This resets the processed rolls counter back to 0. Do this only when mixing a brand-new CS41 powder kit working solution.")
        }
        .alert(
            session.blixNotice?.rollCounted == true ? "Development Cycle Finished!" : "Blix Finished",
            isPresented: Binding(
                get: { session.blixNotice != nil },
                set: { if !$0 { session.blixNotice = nil; store.objectWillChange.send() } }
            )
        ) {
            Button("Continue to Wash") {
                session.blixNotice = nil
                store.objectWillChange.send()
            }
        } message: {
            if let notice = session.blixNotice {
                if notice.rollCounted {
                    Text("Roll counter automatically incremented: Roll #\(notice.rollNumber) has been logged.\n\nProceed to Final Wash (3 min) and Stabilizer (1 min).")
                } else {
                    Text("No roll was counted because the Developer timer did not finish first. Use +1 Roll if this was a real roll.\n\nProceed to Final Wash (3 min) and Stabilizer (1 min).")
                }
            }
        }
        .sheet(isPresented: $maxRollsPresented) {
            MaxRollsSheet(current: maxRolls, palette: palette) { nextMax in
                session.updateMaxRolls(count: nextMax)
                store.saveSessions()
            }
        }
        .sheet(item: $sheetURL) { item in
            SafariView(url: item.url)
                .ignoresSafeArea()
        }
        .fullScreenCover(isPresented: $store.c41OverlayVisible) {
            TimerOverlayView(
                title: currentStage.title,
                subtitle: "Roll #\(rollsProcessed + 1) (\(rollsProcessed) processed)",
                timeLabel: nil,
                remainingSeconds: session.timer.remainingSeconds,
                running: session.timer.running,
                advice: currentStage.agitationAdvice,
                closeLabel: "Minimize",
                palette: palette,
                onDismiss: { store.c41OverlayVisible = false },
                onToggle: {
                    bridge.toggleC41Timer(session: session)
                    store.saveSessions()
                },
                onReset: {
                    bridge.resetC41Timer(session: session)
                    store.endC41LiveActivity()
                    store.saveSessions()
                }
            )
        }
    }

    private var headerRow: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text("CineStill CS41")
                    .font(.largeTitle.bold())
                    .foregroundStyle(palette.textPrimary)
                Text("Color negative 2-bath powder kit timer")
                    .font(.subheadline)
                    .foregroundStyle(palette.textSecondary)
            }
            Spacer()
            Button {
                maxRollsPresented = true
            } label: {
                Image(systemName: "gearshape.fill")
                    .font(.title3)
                    .foregroundStyle(palette.primary)
                    .padding(8)
            }
            .accessibilityLabel("Kit Capacity Settings")
        }
    }

    private func batchTrackerCard(session: C41Session, rollsProcessed: Int32, maxRolls: Int32) -> some View {
        let ratio = min(1.0, max(0.0, Double(rollsProcessed) / Double(max(1, maxRolls))))
        let barColor = capacityColor(rolls: rollsProcessed, maxRolls: maxRolls)

        return DarkroomCard(palette: palette) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Chemical Batch Tracker")
                        .font(.caption.weight(.medium))
                        .foregroundStyle(palette.textSecondary)
                    Text("Next: Roll #\(rollsProcessed + 1)")
                        .font(.title3.bold())
                        .foregroundStyle(palette.textPrimary)
                    Text("\(rollsProcessed) roll(s) previously processed")
                        .font(.caption)
                        .foregroundStyle(palette.textSecondary)
                }
                Spacer()
                Text("\(rollsProcessed) / \(maxRolls) rolls")
                    .font(.headline)
                    .foregroundStyle(barColor)
            }

            ProgressView(value: ratio)
                .tint(barColor)
                .animation(.easeInOut(duration: 0.25), value: ratio)

            Text(bridge.c41CapacityStatus(rollsProcessed: rollsProcessed, maxRolls: maxRolls))
                .font(.caption)
                .foregroundStyle(barColor)

            HStack(spacing: 8) {
                Button {
                    session.updateRolls(count: rollsProcessed - 1)
                    store.saveSessions()
                } label: {
                    Text("-1 Roll").frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .tint(palette.primary)
                .disabled(rollsProcessed <= 0)

                Button {
                    session.updateRolls(count: rollsProcessed + 1)
                    store.saveSessions()
                } label: {
                    Text("+1 Roll").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(palette.primary)
                .foregroundStyle(palette.onPrimary)

                Button {
                    resetAlertPresented = true
                } label: {
                    Text("Reset").frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .tint(palette.primary)
            }
        }
    }

    private func processSettingsCard(session: C41Session, presets: [C41TempPreset]) -> some View {
        let currentIndex = Int(session.presetIndex)
        let selectedLabel = presets.indices.contains(currentIndex) ? presets[currentIndex].label : (presets.first?.label ?? "")
        let stops = session.stops

        return DarkroomCard(palette: palette) {
            Text("Process Temperature")
                .font(.headline)
                .foregroundStyle(palette.textPrimary)

            Menu {
                ForEach(Array(presets.enumerated()), id: \.offset) { index, preset in
                    Button(preset.label) {
                        session.presetIndex = Int32(index)
                        session.syncTimer()
                        store.objectWillChange.send()
                        store.saveSessions()
                    }
                }
            } label: {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Developer Temperature")
                            .font(.caption)
                            .foregroundStyle(palette.textSecondary)
                        Text(selectedLabel)
                            .font(.body.weight(.medium))
                            .foregroundStyle(palette.textPrimary)
                    }
                    Spacer()
                    Image(systemName: "chevron.up.chevron.down")
                        .font(.caption)
                        .foregroundStyle(palette.primary)
                }
                .padding(12)
                .background(palette.surfaceVariant)
                .clipShape(RoundedRectangle(cornerRadius: 10))
            }

            Text("Push / Pull Processing")
                .font(.headline)
                .foregroundStyle(palette.textPrimary)

            Text(pushPullLabel(stops: stops))
                .font(.subheadline)
                .foregroundStyle(palette.textSecondary)

            Slider(
                value: Binding(
                    get: { Double(session.stops) },
                    set: {
                        session.stops = Int32($0.rounded())
                        session.syncTimer()
                        store.objectWillChange.send()
                    }
                ),
                in: -2.0...3.0,
                step: 1.0,
                onEditingChanged: { editing in
                    if !editing { store.saveSessions() }
                }
            )
            .tint(palette.primary)
        }
    }

    private func stageCard(
        session: C41Session,
        stages: [C41Stage],
        currentStage: C41Stage,
        presets: [C41TempPreset],
        rollsProcessed: Int32
    ) -> some View {
        DarkroomCard(palette: palette) {
            Text("C-41 Process Sequence")
                .font(.headline)
                .foregroundStyle(palette.textPrimary)

            Picker("Stage", selection: Binding(
                get: { Int(session.stageIndex) },
                set: { nextIndex in
                    bridge.selectC41Stage(session: session, index: Int32(nextIndex))
                    store.saveSessions()
                }
            )) {
                ForEach(Array(stages.enumerated()), id: \.offset) { index, stage in
                    Text(shortStageLabel(stage)).tag(index)
                }
            }
            .pickerStyle(.segmented)

            Text(currentStage.title)
                .font(.title3.bold())
                .foregroundStyle(palette.textPrimary)

            Text(currentStage.tempAdvice)
                .font(.subheadline)
                .foregroundStyle(palette.textSecondary)

            Text(currentStage.agitationAdvice)
                .font(.caption)
                .foregroundStyle(palette.primary)

            if currentStage == .developer {
                let presetIdx = Int(session.presetIndex)
                let baseSeconds = presets.indices.contains(presetIdx) ? presets[presetIdx].baseDeveloperSeconds : 210
                let pct = Int(((pow(1.02, Double(rollsProcessed)) - 1.0) * 100.0).rounded())
                Text("Calculated for Roll #\(rollsProcessed + 1): \(bridge.formatSecondsText(seconds: session.developerSeconds)) (Base \(bridge.formatSecondsText(seconds: baseSeconds)) + \(pct)% exhaustion compensation per CineStill instructions)")
                    .font(.caption)
                    .foregroundStyle(palette.textSecondary)
            }
        }
    }

    @ViewBuilder
    private func stageTimerSection(
        session: C41Session,
        stages: [C41Stage],
        currentStage: C41Stage,
        running: Bool,
        remainingSeconds: Int32
    ) -> some View {
        Button {
            store.c41OverlayVisible = true
        } label: {
            DarkroomCard(palette: palette) {
                VStack(spacing: 6) {
                    Text("\(currentStage.title) Time")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(palette.textSecondary)
                    Text(bridge.formatSecondsText(seconds: remainingSeconds))
                        .font(.system(size: 56, weight: .bold, design: .rounded))
                        .monospacedDigit()
                        .foregroundStyle(palette.textPrimary)
                    Text("Tap to enlarge for darkroom visibility")
                        .font(.caption)
                        .foregroundStyle(palette.textSecondary)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .buttonStyle(.plain)

        HStack(spacing: 8) {
            Button {
                bridge.toggleC41Timer(session: session)
                if session.timer.running {
                    store.c41OverlayVisible = true
                }
                store.saveSessions()
            } label: {
                Label(
                    running ? "Pause" : "Start \(shortStageLabel(currentStage))",
                    systemImage: running ? "pause.fill" : "play.fill"
                )
                .font(.headline)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
            }
            .buttonStyle(.borderedProminent)
            .tint(palette.primary)
            .foregroundStyle(palette.onPrimary)

            Button {
                bridge.resetC41Timer(session: session)
                store.endC41LiveActivity()
                store.saveSessions()
            } label: {
                Label("Reset", systemImage: "arrow.counterclockwise")
                    .font(.headline)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.bordered)
            .tint(palette.primary)
        }

        HStack(spacing: 8) {
            if session.stageIndex > 0 {
                Button("« Prev Stage") {
                    bridge.selectC41Stage(session: session, index: session.stageIndex - 1)
                    store.saveSessions()
                }
                .buttonStyle(.bordered)
                .tint(palette.primary)
                .frame(maxWidth: .infinity)
            }
            if Int(session.stageIndex) < stages.count - 1 {
                Button("Next Stage »") {
                    bridge.selectC41Stage(session: session, index: session.stageIndex + 1)
                    store.saveSessions()
                }
                .buttonStyle(.bordered)
                .tint(palette.primary)
                .frame(maxWidth: .infinity)
            }
        }
    }

    private func capacityColor(rolls: Int32, maxRolls: Int32) -> Color {
        if store.safelightMode {
            return palette.primary
        }
        let ratio = Double(rolls) / Double(max(1, maxRolls))
        switch ratio {
        case ...0.40: return Color(hex: 0x4CAF50)
        case ...0.70: return Color(hex: 0xFFC107)
        case ..<1.00: return Color(hex: 0xFF9800)
        default: return Color(hex: 0xF44336)
        }
    }

    private func pushPullLabel(stops: Int32) -> String {
        switch stops {
        case 0: return "Normal development (1.00×)"
        case 1: return "Push 1 stop (+30% dev time)"
        case 2: return "Push 2 stops (+70% dev time)"
        case 3: return "Push 3 stops (+100% dev time)"
        case -1: return "Pull 1 stop (-20% dev time)"
        case -2: return "Pull 2 stops (-35% dev time)"
        default: return "Normal"
        }
    }

    private func shortStageLabel(_ stage: C41Stage) -> String {
        switch stage {
        case .developer: return "Dev"
        case .blix: return "Blix"
        case .wash: return "Wash"
        case .stabilizer: return "Stab"
        default: return stage.title
        }
    }
}

private struct MaxRollsSheet: View {
    let current: Int32
    let palette: DarkroomPalette
    let onSave: (Int32) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var input: String = ""

    var body: some View {
        NavigationStack {
            Form {
                Section("Kit Capacity") {
                    Text("CineStill rates the 1-quart kit for up to 24 rolls. You can set a lower target (e.g. 16 or 20) if storing chemicals longer.")
                        .font(.caption)
                        .foregroundStyle(palette.textSecondary)
                    TextField("Max Rolls (Default: 24)", text: $input)
                        .keyboardType(.numberPad)
                }
            }
            .scrollContentBackground(.hidden)
            .background(palette.background)
            .navigationTitle("Kit Settings")
            .navigationBarTitleDisplayMode(.inline)
            .onAppear { input = String(current) }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let parsed = Int32(input) ?? 24
                        onSave(min(50, max(1, parsed)))
                        dismiss()
                    }
                }
            }
        }
    }
}
