import Shared
import SwiftUI

struct BwView: View {
    @ObservedObject var store: AppStore
    @State private var filmPickerPresented = false
    @State private var settingsPresented = false
    @State private var washGuidePresented = false
    @State private var sheetURL: SheetURL?

    private var bridge: IosBridge { IosBridge.shared }
    private var palette: DarkroomPalette { .current(safelight: store.safelightMode) }

    var body: some View {
        let session = store.bw!
        let film = session.selectedFilm
        let developer = session.selectedDeveloper
        let availableDilutions = bridge.dilutionOptionsFor(film: film, developer: developer)
        let dilution = availableDilutions.contains(session.selectedDilution)
            ? session.selectedDilution
            : (availableDilutions.first ?? "1:1")

        let unit = session.unit
        let stops = session.stops
        let isRotary = session.isRotary
        let temperatureC = bridge.celsiusFromValue(value: session.temperature, unit: unit)
        let selectionKey = bridge.bwSelectionKey(
            film: film,
            developer: developer,
            dilution: dilution,
            temperatureC: temperatureC,
            stops: stops,
            isRotary: isRotary
        )
        let entry = bridge.findChartEntry(film: film, developer: developer, dilution: dilution)
        let aiResult = bridge.bwLatestAiResultForKey(session: session, key: selectionKey)
        let aiError = bridge.bwAiErrorForKey(session: session, key: selectionKey)
        let askingGemini = bridge.isBwAskingGeminiForKey(session: session, key: selectionKey)

        let minutes: Double = {
            if let entry {
                return bridge.computeAdjustedMinutes(entry: entry, temperatureC: temperatureC, stops: stops, isRotary: isRotary)
            }
            if let aiResult, aiResult.found {
                return aiResult.developmentMinutes
            }
            return 0.0
        }()
        let hasDevelopmentTime = entry != nil || (aiResult?.found ?? false)
        let timerSeconds = hasDevelopmentTime ? Int32((minutes * 60.0).rounded()) : 0
        let remainingSeconds = session.timer.remainingSeconds
        let running = session.timer.running

        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                headerRow
                selectorsCard(film: film, developer: developer, dilution: dilution, availableDilutions: availableDilutions, session: session, temperatureC: temperatureC)
                temperatureCard(session: session, temperatureC: temperatureC)
                agitationCard(session: session, developer: developer, dilution: dilution)
                pushPullCard(session: session)
                lookupCard(
                    askingGemini: askingGemini,
                    inChart: entry != nil,
                    hasApiKey: !store.geminiApiKey.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
                    result: aiResult,
                    error: aiError
                ) {
                    syncBwSpec(session: session, key: selectionKey, film: film, developer: developer, dilution: dilution, temperatureC: temperatureC, unit: unit, isRotary: isRotary, timerSeconds: timerSeconds)
                    bridge.startBwLookup(
                        session: session,
                        apiKey: store.geminiApiKey,
                        key: selectionKey,
                        film: film,
                        developer: developer,
                        dilution: dilution,
                        temperatureC: temperatureC,
                        stops: stops,
                        isRotary: isRotary
                    )
                }

                estimatedTimeCard(entry: entry, aiResult: aiResult, minutes: minutes, hasTime: hasDevelopmentTime, isRotary: isRotary, unit: unit)

                timerControls(
                    running: running,
                    canStart: hasDevelopmentTime,
                    remainingSeconds: remainingSeconds,
                    isCurrent: bridge.isBwTimerForKey(session: session, key: selectionKey),
                    onToggle: {
                        syncBwSpec(session: session, key: selectionKey, film: film, developer: developer, dilution: dilution, temperatureC: temperatureC, unit: unit, isRotary: isRotary, timerSeconds: timerSeconds)
                        bridge.toggleBwTimer(session: session, key: selectionKey, seconds: timerSeconds)
                        if session.timer.running {
                            store.bwOverlayVisible = true
                        }
                        store.saveSessions()
                    },
                    onReset: {
                        syncBwSpec(session: session, key: selectionKey, film: film, developer: developer, dilution: dilution, temperatureC: temperatureC, unit: unit, isRotary: isRotary, timerSeconds: timerSeconds)
                        bridge.resetBwTimer(session: session, key: selectionKey, seconds: timerSeconds)
                        store.endBwLiveActivity()
                        store.saveSessions()
                    },
                    onEnlarge: {
                        store.bwOverlayVisible = true
                    }
                )

                HStack(spacing: 8) {
                    Button {
                        sheetURL = SheetURL(entry?.sourceUrl ?? bridge.devChartSourceUrl())
                    } label: {
                        Label(entry != nil ? "Primary Datasheet" : "Massive Dev Chart", systemImage: "safari")
                            .font(.subheadline.weight(.medium))
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .tint(palette.primary)

                    Button {
                        washGuidePresented = true
                    } label: {
                        Label("Archival Wash", systemImage: "info.circle")
                            .font(.subheadline.weight(.medium))
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .tint(palette.primary)
                }

                Text("Sources: Official Kodak, Ilford, Foma, Fujifilm, Rollei, Adox & CineStill datasheets, Covington HC-110, RH Designs ProcessMaster II, Belinda Jiao, and Digitaltruth.")
                    .font(.caption)
                    .foregroundStyle(palette.textSecondary)
            }
            .padding(16)
        }
        .background(palette.background)
        .sheet(isPresented: $filmPickerPresented) {
            FilmPickerSheet(
                films: bridge.availableFilmOptions(),
                selectedFilm: film,
                palette: palette
            ) { chosen in
                session.selectedFilm = chosen
                let nextDilutions = bridge.dilutionOptionsFor(film: chosen, developer: developer)
                if !nextDilutions.contains(session.selectedDilution) {
                    session.selectedDilution = nextDilutions.first ?? "1:1"
                }
                store.objectWillChange.send()
                store.saveSessions()
            }
        }
        .sheet(isPresented: $settingsPresented) {
            AiSettingsSheet(store: store, palette: palette)
        }
        .sheet(isPresented: $washGuidePresented) {
            WashGuideSheet(steps: bridge.archivalWashSteps(), palette: palette)
        }
        .sheet(item: $sheetURL) { item in
            SafariView(url: item.url)
                .ignoresSafeArea()
        }
        .fullScreenCover(isPresented: $store.bwOverlayVisible) {
            TimerOverlayView(
                title: film,
                subtitle: "\(developer) (\(dilution)) • \(bridge.displayTemperatureText(celsius: temperatureC, unit: unit))",
                timeLabel: "Remaining time",
                remainingSeconds: session.timer.remainingSeconds,
                running: session.timer.running,
                advice: bridge.agitationRegimenText(developer: developer, dilution: dilution, isRotary: isRotary),
                closeLabel: "Close",
                palette: palette,
                onDismiss: { store.bwOverlayVisible = false },
                onToggle: {
                    syncBwSpec(session: session, key: selectionKey, film: film, developer: developer, dilution: dilution, temperatureC: temperatureC, unit: unit, isRotary: isRotary, timerSeconds: timerSeconds)
                    bridge.toggleBwTimer(session: session, key: selectionKey, seconds: timerSeconds)
                    store.saveSessions()
                },
                onReset: {
                    syncBwSpec(session: session, key: selectionKey, film: film, developer: developer, dilution: dilution, temperatureC: temperatureC, unit: unit, isRotary: isRotary, timerSeconds: timerSeconds)
                    bridge.resetBwTimer(session: session, key: selectionKey, seconds: timerSeconds)
                    store.endBwLiveActivity()
                    store.saveSessions()
                }
            )
        }
    }

    private func syncBwSpec(
        session: BwSession,
        key: [Any],
        film: String,
        developer: String,
        dilution: String,
        temperatureC: Double,
        unit: TemperatureUnit,
        isRotary: Bool,
        timerSeconds: Int32
    ) {
        bridge.updateBwTimerSpec(
            session: session,
            key: key,
            film: film,
            developer: developer,
            dilution: dilution,
            temperatureC: temperatureC,
            unit: unit,
            isRotary: isRotary,
            timerSeconds: timerSeconds
        )
    }

    private var headerRow: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text("B&W Dev Timer")
                    .font(.largeTitle.bold())
                    .foregroundStyle(palette.textPrimary)
                Text("Black & white film chemistry calculator")
                    .font(.subheadline)
                    .foregroundStyle(palette.textSecondary)
            }
            Spacer()
            Button {
                settingsPresented = true
            } label: {
                Image(systemName: "gearshape.fill")
                    .font(.title3)
                    .foregroundStyle(palette.primary)
                    .padding(8)
            }
            .accessibilityLabel("Settings")
        }
    }

    private func selectorsCard(
        film: String,
        developer: String,
        dilution: String,
        availableDilutions: [String],
        session: BwSession,
        temperatureC: Double
    ) -> some View {
        DarkroomCard(palette: palette) {
            Button {
                filmPickerPresented = true
            } label: {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Film stock")
                            .font(.caption)
                            .foregroundStyle(palette.textSecondary)
                        Text(film)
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

            Menu {
                ForEach(bridge.availableDeveloperOptions(), id: \.self) { dev in
                    Button(dev) {
                        session.selectedDeveloper = dev
                        let nextDilutions = bridge.dilutionOptionsFor(film: film, developer: dev)
                        session.selectedDilution = nextDilutions.first ?? "1:1"
                        store.objectWillChange.send()
                        store.saveSessions()
                    }
                }
            } label: {
                pickerRow(label: "Developer", value: developer)
            }

            Menu {
                ForEach(availableDilutions, id: \.self) { dil in
                    Button(dil) {
                        session.selectedDilution = dil
                        store.objectWillChange.send()
                        store.saveSessions()
                    }
                }
            } label: {
                pickerRow(label: "Dilution", value: dilution)
            }
        }
    }

    private func pickerRow(label: String, value: String) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(label)
                    .font(.caption)
                    .foregroundStyle(palette.textSecondary)
                Text(value)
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

    private func temperatureCard(session: BwSession, temperatureC: Double) -> some View {
        let isCelsius = session.unit == TemperatureUnit.celsius
        return DarkroomCard(palette: palette) {
            HStack {
                Text("Temperature")
                    .font(.headline)
                    .foregroundStyle(palette.textPrimary)
                Spacer()
                Picker("Unit", selection: Binding(
                    get: { session.unit },
                    set: { nextUnit in
                        if nextUnit == .celsius && session.unit != .celsius {
                            session.temperature = (session.temperature - 32.0) / 1.8
                        } else if nextUnit == .fahrenheit && session.unit != .fahrenheit {
                            session.temperature = session.temperature * 1.8 + 32.0
                        }
                        session.unit = nextUnit
                        store.objectWillChange.send()
                        store.saveSessions()
                    }
                )) {
                    Text("°C").tag(TemperatureUnit.celsius)
                    Text("°F").tag(TemperatureUnit.fahrenheit)
                }
                .pickerStyle(.segmented)
                .frame(width: 110)
            }

            Text(bridge.displayTemperatureText(celsius: temperatureC, unit: session.unit))
                .font(.title2.bold())
                .foregroundStyle(palette.textPrimary)

            Slider(
                value: Binding(
                    get: { Double(session.temperature) },
                    set: {
                        session.temperature = Float($0)
                        store.objectWillChange.send()
                    }
                ),
                in: isCelsius ? 10.0...30.0 : 50.0...86.0,
                onEditingChanged: { editing in
                    if !editing { store.saveSessions() }
                }
            )
            .tint(palette.primary)
        }
    }

    private func agitationCard(session: BwSession, developer: String, dilution: String) -> some View {
        DarkroomCard(palette: palette) {
            Toggle(isOn: Binding(
                get: { session.isRotary },
                set: {
                    session.isRotary = $0
                    store.objectWillChange.send()
                    store.saveSessions()
                }
            )) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Continuous Rotary Agitation (Jobo)")
                        .font(.headline)
                        .foregroundStyle(palette.textPrimary)
                    Text("Applies 15% time reduction (0.85×) per Kodak XTOL J-109 & Rollei specs")
                        .font(.caption)
                        .foregroundStyle(palette.textSecondary)
                }
            }
            .tint(palette.primary)

            Text(bridge.agitationRegimenText(developer: developer, dilution: dilution, isRotary: session.isRotary))
                .font(.caption)
                .foregroundStyle(palette.primary)
        }
    }

    private func pushPullCard(session: BwSession) -> some View {
        let stops = session.stops
        return DarkroomCard(palette: palette) {
            Text("Push / pull")
                .font(.headline)
                .foregroundStyle(palette.textPrimary)
            Text(stops == 0 ? "Normal development" : "\(stops > 0 ? "Push" : "Pull") \(abs(Int(stops))) stop(s)")
                .font(.subheadline)
                .foregroundStyle(palette.textSecondary)
            Slider(
                value: Binding(
                    get: { Double(session.stops) },
                    set: {
                        session.stops = Int32($0.rounded())
                        store.objectWillChange.send()
                    }
                ),
                in: -2.0...2.0,
                step: 1.0,
                onEditingChanged: { editing in
                    if !editing { store.saveSessions() }
                }
            )
            .tint(palette.primary)
        }
    }

    @ViewBuilder
    private func lookupCard(
        askingGemini: Bool,
        inChart: Bool,
        hasApiKey: Bool,
        result: AiFallbackResult?,
        error: String?,
        onLookup: @escaping () -> Void
    ) -> some View {
        let buttonTitle: String = {
            if askingGemini { return "Offline answer shown, asking Gemini…" }
            if inChart { return "Compare with the calculator" + (hasApiKey ? " and Gemini" : "") }
            return hasApiKey ? "Calculate development time with Gemini" : "Calculate development time"
        }()

        Button(action: onLookup) {
            Text(buttonTitle)
                .font(.subheadline.weight(.semibold))
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
        }
        .buttonStyle(.bordered)
        .tint(palette.primary)
        .disabled(askingGemini)

        if let result {
            DarkroomCard(palette: palette) {
                Text(result.found ? "\(result.engine) result: \(bridge.formatDurationText(minutes: result.developmentMinutes))" : "No reliable time found")
                    .font(.headline)
                    .foregroundStyle(palette.textPrimary)
                Text("Confidence: \(result.confidence)")
                    .font(.subheadline)
                    .foregroundStyle(palette.secondary)
                Text(result.notes)
                    .font(.subheadline)
                    .foregroundStyle(palette.textSecondary)
                if !result.sourceUrl.isEmpty {
                    Button {
                        sheetURL = SheetURL(result.sourceUrl)
                    } label: {
                        Label("View Datasheet / Source", systemImage: "safari")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .tint(palette.primary)
                }
            }
        }

        if let error {
            Text(error)
                .font(.caption)
                .foregroundStyle(palette.danger)
        }
    }

    private func estimatedTimeCard(
        entry: ChartEntry?,
        aiResult: AiFallbackResult?,
        minutes: Double,
        hasTime: Bool,
        isRotary: Bool,
        unit: TemperatureUnit
    ) -> some View {
        DarkroomCard(palette: palette) {
            VStack(spacing: 6) {
                Text("Estimated development time")
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(palette.textSecondary)
                Text(hasTime ? bridge.formatDurationText(minutes: minutes) : "--:--")
                    .font(.system(size: 52, weight: .bold, design: .rounded))
                    .monospacedDigit()
                    .foregroundStyle(palette.textPrimary)
                if let entry {
                    Text("Base: \(String(format: "%.2g", entry.baseMinutes)) min at \(Int(entry.baseTemperatureC)) °C (Starter chart)")
                        .font(.caption)
                        .foregroundStyle(palette.textSecondary)
                    if isRotary {
                        Text("Continuous rotary -15% applied")
                            .font(.caption)
                            .foregroundStyle(palette.primary)
                    }
                } else if let aiResult, aiResult.found {
                    Text("\(aiResult.engine) (\(aiResult.confidence) confidence) for \(bridge.displayTemperatureText(celsius: aiResult.temperatureC, unit: unit))")
                        .font(.caption)
                        .foregroundStyle(palette.textSecondary)
                } else {
                    Text("Not in the chart. Tap Calculate above.")
                        .font(.caption)
                        .foregroundStyle(palette.textSecondary)
                }
            }
            .frame(maxWidth: .infinity)
        }
    }

    @ViewBuilder
    private func timerControls(
        running: Bool,
        canStart: Bool,
        remainingSeconds: Int32,
        isCurrent: Bool,
        onToggle: @escaping () -> Void,
        onReset: @escaping () -> Void,
        onEnlarge: @escaping () -> Void
    ) -> some View {
        HStack(spacing: 8) {
            Button(action: onToggle) {
                Label(running ? "Pause" : "Start", systemImage: running ? "pause.fill" : "play.fill")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.borderedProminent)
            .tint(palette.primary)
            .foregroundStyle(palette.onPrimary)
            .disabled(!(running || canStart))

            Button(action: onReset) {
                Label("Reset", systemImage: "arrow.counterclockwise")
                    .font(.headline)
                    .padding(.vertical, 10)
            }
            .buttonStyle(.bordered)
            .tint(palette.primary)
        }

        if remainingSeconds > 0 {
            Button(action: onEnlarge) {
                DarkroomCard(palette: palette) {
                    VStack(spacing: 4) {
                        Text(isCurrent ? "Timer (tap to enlarge)" : "Timer (earlier settings)")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(palette.textSecondary)
                        Text(bridge.formatSecondsText(seconds: remainingSeconds))
                            .font(.title.bold().monospacedDigit())
                            .foregroundStyle(palette.textPrimary)
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .buttonStyle(.plain)
        }
    }
}

private struct FilmPickerSheet: View {
    let films: [String]
    let selectedFilm: String
    let palette: DarkroomPalette
    let onSelect: (String) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var query = ""

    private var filtered: [String] {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return films }
        return films.filter { $0.localizedCaseInsensitiveContains(trimmed) }
    }

    var body: some View {
        NavigationStack {
            List(filtered, id: \.self) { film in
                Button {
                    onSelect(film)
                    dismiss()
                } label: {
                    HStack {
                        Text(film)
                            .foregroundStyle(palette.textPrimary)
                        Spacer()
                        if film == selectedFilm {
                            Image(systemName: "checkmark")
                                .foregroundStyle(palette.primary)
                        }
                    }
                }
                .listRowBackground(palette.surface)
            }
            .scrollContentBackground(.hidden)
            .background(palette.background)
            .searchable(text: $query, prompt: "Search film stocks")
            .navigationTitle("Select Film Stock")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
            }
        }
    }
}

private struct AiSettingsSheet: View {
    @ObservedObject var store: AppStore
    let palette: DarkroomPalette
    @Environment(\.dismiss) private var dismiss
    @State private var testStatus: (ok: Bool, message: String)?
    @State private var testing = false

    var body: some View {
        NavigationStack {
            Form {
                Section("Gemini AI Fallback (Optional)") {
                    Text("DevTimer works offline using its built-in chart and calculator. You can add a Gemini API key (stored in iOS Keychain) to ask Google's AI as well.")
                        .font(.caption)
                        .foregroundStyle(palette.textSecondary)

                    SecureField("Paste key from Google AI Studio", text: $store.geminiApiKey)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()

                    if !store.geminiApiKey.isEmpty {
                        let key = store.geminiApiKey
                        let preview = key.count > 12 ? "\(key.prefix(6))...\(key.suffix(6))" : key
                        Text("Key saved in Keychain: \(preview) (\(key.count) chars)")
                            .font(.caption)
                            .foregroundStyle(palette.textSecondary)
                    }

                    if let testStatus {
                        Text(testStatus.message)
                            .font(.caption)
                            .foregroundStyle(testStatus.ok ? palette.primary : palette.danger)
                    }

                    Button {
                        testing = true
                        testStatus = (true, "Verifying Gemini key with Google...")
                        store.verifyGeminiKey { ok, message in
                            testing = false
                            testStatus = (ok, message)
                        }
                    } label: {
                        Text(testing ? "Verifying..." : "Test key")
                    }
                    .disabled(testing || store.geminiApiKey.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }

                Section("Darkroom Display") {
                    Toggle("Red Safelight Mode (OLED)", isOn: $store.safelightMode)
                }
            }
            .scrollContentBackground(.hidden)
            .background(palette.background)
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}

private struct WashGuideSheet: View {
    let steps: [String]
    let palette: DarkroomPalette
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text("This 3-stage inversion sequence achieves archival permanence while conserving water:")
                        .font(.subheadline)
                        .foregroundStyle(palette.textSecondary)
                    ForEach(steps, id: \.self) { step in
                        Text("• \(step)")
                            .font(.body)
                            .foregroundStyle(palette.textPrimary)
                    }
                }
                .padding(20)
            }
            .background(palette.background)
            .navigationTitle("Ilford Archival Wash")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Close") { dismiss() }
                }
            }
        }
    }
}
