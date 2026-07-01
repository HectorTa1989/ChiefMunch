// MissingSheets.swift
// ChiefMunch — VoiceInputSheet and ManualFoodEntrySheet

import SwiftUI
import Speech

private let cyan          = Color(hex: 0x00D4D4)
private let bgBase        = Color(hex: 0x09090B)
private let bgSurface     = Color(hex: 0x0C0C0F)
private let bgSurface2    = Color(hex: 0x141418)
private let bgSurface3    = Color(hex: 0x1A1A1F)
private let bgOverlay     = Color(hex: 0x27272A)
private let textPrimary   = Color(hex: 0xFAFAFA)
private let textSecondary = Color(hex: 0xA1A1AA)
private let textMuted     = Color(hex: 0x52525B)

// ─────────────────────────────────────────────────────────────
// MARK: - Voice Input Sheet
// Uses Apple Speech framework — free, no API key
// ─────────────────────────────────────────────────────────────

struct VoiceInputSheet: View {
    let onResult: (String, Bool, Int) -> Void
    let onDismiss: () -> Void

    @State private var isRecording  = false
    @State private var transcript   = ""
    @State private var permissionDenied = false
    @State private var pulse        = false
    @State private var isRecipeMode = false
    @State private var portions     = 4

    private let recognizer = SFSpeechRecognizer(locale: .current)
    @State private var audioEngine    = AVAudioEngine()
    @State private var recognitionReq: SFSpeechAudioBufferRecognitionRequest?
    @State private var recognitionTask: SFSpeechRecognitionTask?

    var body: some View {
        VStack(spacing: 24) {
            // Handle
            Capsule().fill(bgOverlay).frame(width: 40, height: 4).padding(.top, 12)

            Text("Voice Food Entry")
                .font(.system(size: 20, weight: .bold)).foregroundColor(textPrimary)

            // Custom mode toggle
            HStack(spacing: 0) {
                Button {
                    withAnimation { isRecipeMode = false }
                } label: {
                    Text("Single Food")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(isRecipeMode ? textSecondary : bgBase)
                        .padding(.vertical, 8)
                        .frame(maxWidth: .infinity)
                        .background(!isRecipeMode ? cyan : Color.clear)
                        .cornerRadius(8)
                }
                Button {
                    withAnimation { isRecipeMode = true }
                } label: {
                    Text("Batch Recipe")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(!isRecipeMode ? textSecondary : bgBase)
                        .padding(.vertical, 8)
                        .frame(maxWidth: .infinity)
                        .background(isRecipeMode ? cyan : Color.clear)
                        .cornerRadius(8)
                }
            }
            .background(bgSurface2)
            .cornerRadius(8)
            .padding(.horizontal, 24)

            // Portions stepper if recipe mode is active
            if isRecipeMode {
                HStack {
                    Text("Split into Portions:")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(textSecondary)
                    Spacer()
                    HStack(spacing: 16) {
                        Button {
                            if portions > 1 { portions -= 1 }
                        } label: {
                            Image(systemName: "minus.circle.fill")
                                .font(.system(size: 24))
                                .foregroundColor(cyan)
                        }
                        Text("\(portions)")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundColor(textPrimary)
                            .frame(width: 30)
                        Button {
                            portions += 1
                        } label: {
                            Image(systemName: "plus.circle.fill")
                                .font(.system(size: 24))
                                .foregroundColor(cyan)
                        }
                    }
                }
                .padding(.horizontal, 24)
                .transition(.opacity.combined(with: .move(edge: .top)))
            }

            // Mic button
            ZStack {
                Circle()
                    .fill(isRecording ? cyan.opacity(0.15) : bgSurface2)
                    .frame(width: 100, height: 100)
                    .scaleEffect(isRecording && pulse ? 1.15 : 1.0)
                    .animation(isRecording ? .easeInOut(duration: 0.7).repeatForever() : .default, value: pulse)

                Circle()
                    .strokeBorder(isRecording ? cyan : bgOverlay, lineWidth: 2)
                    .frame(width: 100, height: 100)

                Image(systemName: isRecording ? "stop.circle.fill" : "mic.fill")
                    .font(.system(size: 36))
                    .foregroundColor(isRecording ? cyan : textSecondary)
            }
            .onTapGesture {
                if isRecording { stopRecording() } else { startRecording() }
            }

            Text(isRecording ? "Listening…tap to stop" : "Tap to speak your meal")
                .font(.system(size: 14)).foregroundColor(textMuted)

            // Live transcript
            if !transcript.isEmpty {
                Text(transcript)
                    .font(.system(size: 16)).foregroundColor(textPrimary)
                    .padding(14)
                    .background(bgSurface2)
                    .cornerRadius(12)
                    .padding(.horizontal, 24)
            }

            if permissionDenied {
                Text("Speech permission denied. Enable in Settings → Privacy → Speech Recognition.")
                    .font(.system(size: 12)).foregroundColor(Color(hex: 0xEF4444))
                    .multilineTextAlignment(.center).padding(.horizontal, 24)
            }

            // Use transcript / cancel
            HStack(spacing: 12) {
                Button("Cancel") { stopRecording(); onDismiss() }
                    .foregroundColor(textMuted)
                    .padding(.horizontal, 20).padding(.vertical, 12)
                    .background(bgSurface2).cornerRadius(10)

                Button("Analyse Meal") {
                    stopRecording()
                    if !transcript.isEmpty { onResult(transcript, isRecipeMode, portions) }
                }
                .foregroundColor(bgBase)
                .padding(.horizontal, 20).padding(.vertical, 12)
                .background(transcript.isEmpty ? bgSurface3 : cyan).cornerRadius(10).fontWeight(.bold)
                .disabled(transcript.isEmpty)
            }
            .padding(.bottom, 32)
        }
        .background(bgBase)
        .presentationDetents([.medium])
        .onDisappear { stopRecording() }
    }

    private func startRecording() {
        SFSpeechRecognizer.requestAuthorization { status in
            DispatchQueue.main.async {
                guard status == .authorized else { permissionDenied = true; return }
                do {
                    let req = SFSpeechAudioBufferRecognitionRequest()
                    req.shouldReportPartialResults = true
                    recognitionReq = req

                    let inputNode = audioEngine.inputNode
                    let format = inputNode.outputFormat(forBus: 0)
                    inputNode.installTap(onBus: 0, bufferSize: 1024, format: format) { buf, _ in
                        req.append(buf)
                    }
                    audioEngine.prepare()
                    try audioEngine.start()

                    recognitionTask = recognizer?.recognitionTask(with: req) { result, error in
                        if let result { transcript = result.bestTranscription.formattedString }
                        if error != nil || result?.isFinal == true { stopRecording() }
                    }
                    isRecording = true; pulse = true
                } catch {
                    transcript = "Couldn't start audio engine: \(error.localizedDescription)"
                }
            }
        }
    }

    private func stopRecording() {
        audioEngine.stop()
        audioEngine.inputNode.removeTap(onBus: 0)
        recognitionReq?.endAudio()
        recognitionTask?.cancel()
        recognitionReq = nil; recognitionTask = nil
        isRecording = false; pulse = false
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Manual Food Entry Sheet
// ─────────────────────────────────────────────────────────────

struct ManualFoodEntrySheet: View {
    let mealType: MealType
    let onSave: (FoodEntry) -> Void
    let onDismiss: () -> Void

    @State private var name      = ""
    @State private var calories  = ""
    @State private var protein   = ""
    @State private var carbs     = ""
    @State private var fat       = ""
    @State private var isAnalyzingText = false
    @State private var errorMsg: String? = nil

    private var canSave: Bool {
        !name.isEmpty && !(calories.isEmpty)
    }

    var body: some View {
        NavigationStack {
            ZStack { bgBase.ignoresSafeArea()
                ScrollView {
                    VStack(spacing: 14) {
                        // Name + AI auto-fill
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Food Name").fieldLabel()
                            HStack {
                                TextField("e.g. Chicken Caesar Salad", text: $name)
                                    .manualField()
                                Button {
                                    guard !name.isEmpty else { return }
                                    autoFill(from: name)
                                } label: {
                                    Image(systemName: "sparkles")
                                        .foregroundColor(name.isEmpty ? textMuted : cyan)
                                        .padding(10)
                                        .background(bgSurface2).cornerRadius(8)
                                }
                            }
                            Text("Tap ✦ to auto-fill macros with AI")
                                .font(.system(size: 11)).foregroundColor(textMuted)
                        }

                        // Macro grid
                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                            ManualField(label: "Calories (kcal)", placeholder: "0",   value: $calories)
                            ManualField(label: "Protein (g)",     placeholder: "0",   value: $protein)
                            ManualField(label: "Carbs (g)",       placeholder: "0",   value: $carbs)
                            ManualField(label: "Fat (g)",         placeholder: "0",   value: $fat)
                        }

                        if isAnalyzingText {
                            HStack(spacing: 8) {
                                ProgressView().tint(cyan)
                                Text("Getting macros from AI…").font(.system(size: 13)).foregroundColor(textSecondary)
                            }
                        }
                        if let err = errorMsg {
                            Text(err).font(.system(size: 12)).foregroundColor(Color(hex: 0xEF4444))
                        }

                        // Save
                        Button {
                            let entry = FoodEntry(
                                name:     name,
                                calories: Int(calories) ?? 0,
                                protein:  Double(protein) ?? 0,
                                carbs:    Double(carbs)   ?? 0,
                                fat:      Double(fat)     ?? 0,
                                source:   .manual,
                                mealType: mealType
                            )
                            onSave(entry)
                        } label: {
                            Text("Add to Log")
                                .font(.system(size: 17, weight: .bold)).foregroundColor(bgBase)
                                .frame(maxWidth: .infinity).frame(height: 52)
                                .background(canSave ? cyan : bgSurface3).clipShape(Capsule())
                        }
                        .disabled(!canSave)
                        .padding(.top, 8)
                    }
                    .padding(20)
                }
            }
            .navigationTitle("Add Food")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(bgSurface, for: .navigationBar)
            .toolbarColorScheme(.dark, for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { onDismiss() }.foregroundColor(textSecondary)
                }
            }
        }
    }

    private func autoFill(from text: String) {
        isAnalyzingText = true; errorMsg = nil
        Task {
            do {
                let result = try await GeminiService.analyzeFood(text: text)
                name     = result.name
                calories = "\(result.calories)"
                protein  = String(format: "%.0f", result.protein)
                carbs    = String(format: "%.0f", result.carbs)
                fat      = String(format: "%.0f", result.fat)
            } catch {
                errorMsg = "AI couldn't fill macros: \(error.localizedDescription)"
            }
            isAnalyzingText = false
        }
    }
}

private struct ManualField: View {
    let label: String; let placeholder: String; @Binding var value: String
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label).fieldLabel()
            TextField(placeholder, text: $value)
                .keyboardType(.decimalPad)
                .manualField()
        }
    }
}

private extension Text {
    func fieldLabel() -> some View {
        self.font(.system(size: 12, weight: .medium)).foregroundColor(Color(hex: 0xA1A1AA))
    }
}

private extension View {
    func manualField() -> some View {
        self.padding(12)
            .background(Color(hex: 0x141418))
            .cornerRadius(10)
            .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(Color(hex: 0x27272A)))
            .foregroundColor(Color(hex: 0xFAFAFA))
            .tint(Color(hex: 0x00D4D4))
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Quick Add Sheet
// ─────────────────────────────────────────────────────────────

struct QuickAddSheet: View {
    let onSave: (FoodEntry) -> Void
    let onDismiss: () -> Void

    @State private var name      = ""
    @State private var calories  = ""
    @State private var protein   = ""
    @State private var carbs     = ""
    @State private var fat       = ""
    @State private var mealType  = MealType.currentMeal

    var body: some View {
        NavigationStack {
            ZStack { bgBase.ignoresSafeArea()
                ScrollView {
                    VStack(spacing: 16) {
                        Text("Add custom macros directly to your daily log.")
                            .font(.system(size: 14)).foregroundColor(textSecondary)
                            .multilineTextAlignment(.center)
                            .padding(.bottom, 8)

                        VStack(alignment: .leading, spacing: 6) {
                            Text("Name (Optional)").fieldLabel()
                            TextField("Quick Add", text: $name)
                                .manualField()
                        }

                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                            ManualField(label: "Calories (kcal)", placeholder: "0", value: $calories)
                            ManualField(label: "Protein (g)",     placeholder: "0", value: $protein)
                            ManualField(label: "Carbs (g)",       placeholder: "0", value: $carbs)
                            ManualField(label: "Fat (g)",         placeholder: "0", value: $fat)
                        }

                        VStack(alignment: .leading, spacing: 6) {
                            Text("Meal Category").fieldLabel()
                            Picker("Meal Category", selection: $mealType) {
                                ForEach(MealType.allCases) { type in
                                    Text(type.displayName).tag(type)
                                }
                            }
                            .pickerStyle(.segmented)
                            .padding(6)
                            .background(bgSurface2)
                            .cornerRadius(10)
                        }
                        .padding(.top, 4)

                        Button {
                            let entry = FoodEntry(
                                name: name.isEmpty ? "Quick Add" : name,
                                calories: Int(calories) ?? 0,
                                protein: Double(protein) ?? 0.0,
                                carbs: Double(carbs) ?? 0.0,
                                fat: Double(fat) ?? 0.0,
                                source: .manual,
                                mealType: mealType
                            )
                            onSave(entry)
                        } label: {
                            Text("Add to Log")
                                .font(.system(size: 17, weight: .bold)).foregroundColor(bgBase)
                                .frame(maxWidth: .infinity).frame(height: 52)
                                .background(cyan).clipShape(Capsule())
                        }
                        .padding(.top, 16)
                    }
                    .padding(20)
                }
            }
            .navigationTitle("Quick Add")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Cancel", action: onDismiss)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Recents and Custom Foods Sheet
// ─────────────────────────────────────────────────────────────

struct RecentsAndCustomFoodsSheet: View {
    @Environment(FoodStore.self) private var foodStore
    @Environment(CustomFoodStore.self) private var customFoodStore
    let onDismiss: () -> Void

    @State private var activeTab = 0 // 0 = Recents, 1 = Custom
    @State private var showCreateCustom = false

    private var recentEntries: [FoodEntry] {
        var seen = Set<String>()
        var unique: [FoodEntry] = []
        let sorted = foodStore.logs.values.flatMap { $0 }.sorted { $0.timestamp > $1.timestamp }
        for entry in sorted {
            let key = "\(entry.name.lowercased())|\(entry.calories)"
            if !seen.contains(key) {
                seen.insert(key)
                unique.append(entry)
            }
            if unique.count >= 30 { break }
        }
        return unique
    }

    var body: some View {
        NavigationStack {
            ZStack { bgBase.ignoresSafeArea()
                VStack(spacing: 0) {
                    Picker("Segment", selection: $activeTab) {
                        Text("Recent Meals").tag(0)
                        Text("Custom Foods").tag(1)
                    }
                    .pickerStyle(.segmented)
                    .padding(.horizontal, 20)
                    .padding(.top, 10)
                    .padding(.bottom, 15)

                    if activeTab == 0 {
                        let recents = recentEntries
                        if recents.isEmpty {
                            VStack {
                                Spacer()
                                Text("No meals logged yet").foregroundColor(textMuted)
                                Spacer()
                            }
                        } else {
                            List {
                                ForEach(recents) { entry in
                                    RecentMealRow(entry: entry) {
                                        var logged = entry
                                        logged.id = UUID()
                                        logged.timestamp = Date()
                                        foodStore.add(logged)
                                        onDismiss()
                                    }
                                    .listRowBackground(bgSurface)
                                }
                            }
                            .listStyle(.plain)
                            .scrollContentBackground(.hidden)
                        }
                    } else {
                        let customs = customFoodStore.customFoods
                        if customs.isEmpty {
                            VStack {
                                Spacer()
                                Text("No custom foods created yet").foregroundColor(textMuted)
                                Spacer()
                            }
                        } else {
                            List {
                                ForEach(customs) { entry in
                                    CustomFoodRow(entry: entry, onLog: {
                                        var logged = entry
                                        logged.id = UUID()
                                        logged.timestamp = Date()
                                        foodStore.add(logged)
                                        onDismiss()
                                    }, onDelete: {
                                        customFoodStore.delete(id: entry.id)
                                    })
                                    .listRowBackground(bgSurface)
                                }
                            }
                            .listStyle(.plain)
                            .scrollContentBackground(.hidden)
                        }
                    }
                }
            }
            .navigationTitle("My Food Library")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Close", action: onDismiss)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    if activeTab == 1 {
                        Button {
                            showCreateCustom = true
                        } label: {
                            Image(systemName: "plus")
                        }
                    }
                }
            }
            .sheet(isPresented: $showCreateCustom) {
                CreateCustomFoodSheet(onSave: { entry in
                    customFoodStore.add(entry)
                    showCreateCustom = false
                }, onDismiss: {
                    showCreateCustom = false
                })
            }
        }
    }
}

private struct RecentMealRow: View {
    let entry: FoodEntry
    let onAdd: () -> Void

    var body: some View {
        Button(action: onAdd) {
            HStack {
                VStack(alignment: .leading, spacing: 4) {
                    Text(entry.name)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(textPrimary)
                    Text(String(format: "%d kcal · P: %.1fg · C: %.1fg · F: %.1fg", entry.calories, entry.protein, entry.carbs, entry.fat))
                        .font(.system(size: 12))
                        .foregroundColor(textSecondary)
                }
                Spacer()
                Text("+")
                    .font(.system(size: 20, weight: .bold))
                    .foregroundColor(cyan)
            }
            .padding(.vertical, 4)
        }
    }
}

private struct CustomFoodRow: View {
    let entry: FoodEntry
    let onLog: () -> Void
    let onDelete: () -> Void

    var body: some View {
        HStack {
            Button(action: onLog) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(entry.name)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(textPrimary)
                    Text(String(format: "%d kcal · P: %.1fg · C: %.1fg · F: %.1fg", entry.calories, entry.protein, entry.carbs, entry.fat))
                        .font(.system(size: 12))
                        .foregroundColor(textSecondary)
                }
            }
            Spacer()
            Button(action: onDelete) {
                Image(systemName: "trash")
                    .foregroundColor(textMuted)
                    .padding(8)
            }
            Spacer().frame(width: 8)
            Button(action: onLog) {
                Text("+")
                    .font(.system(size: 20, weight: .bold))
                    .foregroundColor(cyan)
            }
        }
        .padding(.vertical, 4)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Create Custom Food Sheet
// ─────────────────────────────────────────────────────────────

struct CreateCustomFoodSheet: View {
    let onSave: (FoodEntry) -> Void
    let onDismiss: () -> Void

    @State private var name      = ""
    @State private var calories  = ""
    @State private var protein   = ""
    @State private var carbs     = ""
    @State private var fat       = ""

    private var canSave: Bool {
        !name.isEmpty
    }

    var body: some View {
        NavigationStack {
            ZStack { bgBase.ignoresSafeArea()
                ScrollView {
                    VStack(spacing: 16) {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Food Name").fieldLabel()
                            TextField("e.g. Grandma's Apple Pie", text: $name)
                                .manualField()
                        }

                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                            ManualField(label: "Calories (kcal)", placeholder: "0", value: $calories)
                            ManualField(label: "Protein (g)",     placeholder: "0", value: $protein)
                            ManualField(label: "Carbs (g)",       placeholder: "0", value: $carbs)
                            ManualField(label: "Fat (g)",         placeholder: "0", value: $fat)
                        }

                        Button {
                            let entry = FoodEntry(
                                name: name,
                                calories: Int(calories) ?? 0,
                                protein: Double(protein) ?? 0.0,
                                carbs: Double(carbs) ?? 0.0,
                                fat: Double(fat) ?? 0.0,
                                source: .manual
                            )
                            onSave(entry)
                        } label: {
                            Text("Save Food Template")
                                .font(.system(size: 17, weight: .bold)).foregroundColor(bgBase)
                                .frame(maxWidth: .infinity).frame(height: 52)
                                .background(canSave ? cyan : bgSurface3).clipShape(Capsule())
                        }
                        .disabled(!canSave)
                        .padding(.top, 16)
                    }
                    .padding(20)
                }
            }
            .navigationTitle("Create Custom Food")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Cancel", action: onDismiss)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Exercise Sheet
// Manual workout logger — MET-based calorie estimation
// ─────────────────────────────────────────────────────────────

private struct ActivityOption: Identifiable {
    let id = UUID()
    let name: String
    let met: Double
    func calories(minutes: Int, weightKg: Double, multiplier: Double) -> Int {
        Int(met * multiplier * weightKg * (Double(minutes) / 60.0))
    }
}

private let activities: [ActivityOption] = [
    .init(name: "Running",     met: 9.8),
    .init(name: "Walking",     met: 3.5),
    .init(name: "Cycling",     met: 7.5),
    .init(name: "Gym",         met: 5.0),
    .init(name: "Swimming",    met: 7.0),
    .init(name: "HIIT",        met: 10.0),
    .init(name: "Yoga",        met: 2.5),
    .init(name: "Other",       met: 4.0)
]

private let intensities: [(String, Double)] = [
    ("Light", 0.75), ("Moderate", 1.0), ("Intense", 1.35)
]

struct ExerciseSheet: View {
    @AppStorage("exerciseLogsJson") private var exerciseLogsJson: String = "[]"
    @State private var selectedActivity: ActivityOption = activities[0]
    @State private var durationMinutes: Double = 30
    @State private var intensityIdx: Int = 1
    @State private var weightKg: Double = 70

    private var estimatedCals: Int {
        selectedActivity.calories(
            minutes: Int(durationMinutes),
            weightKg: weightKg,
            multiplier: intensities[intensityIdx].1
        )
    }

    private var logs: [[String: Any]] {
        (try? JSONSerialization.jsonObject(with: Data(exerciseLogsJson.utf8))) as? [[String: Any]] ?? []
    }

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(spacing: 20) {
                    // Today's burn
                    let todayBurned = todayBurnedCalories()
                    HStack {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Today's Burn").font(.system(size: 13)).foregroundColor(Color(hex: 0xA1A1AA))
                            Text("\(todayBurned) kcal")
                                .font(.system(size: 28, weight: .black))
                                .foregroundColor(Color(hex: 0x00D4D4))
                        }
                        Spacer()
                        Image(systemName: "dumbbell.fill")
                            .font(.system(size: 28))
                            .foregroundColor(Color(hex: 0x00D4D4))
                            .padding(14)
                            .background(Color(hex: 0x00D4D4).opacity(0.1))
                            .clipShape(Circle())
                    }
                    .padding(20)
                    .background(Color(hex: 0x0C0C0F))
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(Color(hex: 0x27272A), lineWidth: 1))

                    // Activity grid
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Activity").font(.system(size: 13, weight: .medium)).foregroundColor(Color(hex: 0xA1A1AA))
                        LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 4), spacing: 8) {
                            ForEach(activities) { act in
                                Button { selectedActivity = act } label: {
                                    Text(act.name)
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(selectedActivity.id == act.id ? Color(hex: 0x09090B) : Color(hex: 0xA1A1AA))
                                        .multilineTextAlignment(.center)
                                        .padding(.vertical, 10)
                                        .frame(maxWidth: .infinity)
                                        .background(selectedActivity.id == act.id ? Color(hex: 0x00D4D4) : Color(hex: 0x27272A))
                                        .cornerRadius(10)
                                }
                            }
                        }
                    }
                    .padding(20)
                    .background(Color(hex: 0x0C0C0F))
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(Color(hex: 0x27272A), lineWidth: 1))

                    // Duration
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Duration: \(Int(durationMinutes)) min")
                            .font(.system(size: 13, weight: .medium)).foregroundColor(Color(hex: 0xA1A1AA))
                        Slider(value: $durationMinutes, in: 5...120, step: 5)
                            .accentColor(Color(hex: 0x00D4D4))
                    }
                    .padding(20)
                    .background(Color(hex: 0x0C0C0F))
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(Color(hex: 0x27272A), lineWidth: 1))

                    // Intensity
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Intensity").font(.system(size: 13, weight: .medium)).foregroundColor(Color(hex: 0xA1A1AA))
                        HStack(spacing: 8) {
                            ForEach(0..<intensities.count, id: \.self) { i in
                                Button { intensityIdx = i } label: {
                                    Text(intensities[i].0)
                                        .font(.system(size: 13, weight: .bold))
                                        .foregroundColor(intensityIdx == i ? Color(hex: 0x09090B) : Color(hex: 0xA1A1AA))
                                        .frame(maxWidth: .infinity).padding(.vertical, 10)
                                        .background(intensityIdx == i ? Color(hex: 0x00D4D4) : Color(hex: 0x27272A))
                                        .cornerRadius(10)
                                }
                            }
                        }
                    }
                    .padding(20)
                    .background(Color(hex: 0x0C0C0F))
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(Color(hex: 0x27272A), lineWidth: 1))

                    // Estimated calories
                    HStack {
                        Text("Estimated Burn").foregroundColor(Color(hex: 0xA1A1AA))
                        Spacer()
                        Text("~\(estimatedCals) kcal")
                            .font(.system(size: 17, weight: .black))
                            .foregroundColor(Color(hex: 0x00D4D4))
                    }
                    .padding(16)
                    .background(Color(hex: 0x00D4D4).opacity(0.08))
                    .cornerRadius(12)

                    // Log button
                    Button { logExercise() } label: {
                        Text("Add to Today's Log")
                            .font(.system(size: 17, weight: .bold))
                            .foregroundColor(Color(hex: 0x09090B))
                            .frame(maxWidth: .infinity).frame(height: 52)
                            .background(Color(hex: 0x00D4D4))
                            .cornerRadius(14)
                    }
                }
                .padding(16)
            }
            .background(Color(hex: 0x09090B).ignoresSafeArea())
            .navigationTitle("Exercise Log")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private func todayBurnedCalories() -> Int {
        let todayStart = Calendar.current.startOfDay(for: Date())
        return logs.compactMap { dict -> Int? in
            guard let ts = dict["timestamp"] as? Double,
                  let cals = dict["caloriesBurned"] as? Int else { return nil }
            let date = Calendar.current.startOfDay(for: Date(timeIntervalSince1970: ts))
            return date == todayStart ? cals : nil
        }.reduce(0, +)
    }

    private func logExercise() {
        var existing = logs
        let entry: [String: Any] = [
            "id": UUID().uuidString,
            "timestamp": Date().timeIntervalSince1970,
            "activityType": selectedActivity.name,
            "durationMinutes": Int(durationMinutes),
            "caloriesBurned": estimatedCals,
            "intensity": intensities[intensityIdx].0
        ]
        existing.insert(entry, at: 0)
        if let data = try? JSONSerialization.data(withJSONObject: existing),
           let str = String(data: data, encoding: .utf8) {
            exerciseLogsJson = str
            UserDefaults.standard.set(existing, forKey: "exerciseLogs")
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Gallery Photo Analysis Sheet
// PhotosUI image picker → AI food analysis
// ─────────────────────────────────────────────────────────────

import PhotosUI

struct GalleryPhotoAnalysisSheet: View {
    @Environment(FoodStore.self) private var foodStore
    @Environment(StoreManager.self) private var storeManager
    let onResult: ([FoodAnalysisResult], UIImage) -> Void
    let onDismiss: () -> Void

    @State private var selectedItem: PhotosPickerItem? = nil
    @State private var isAnalyzing = false
    @State private var errorMsg: String? = nil

    var body: some View {
        NavigationView {
            VStack(spacing: 24) {
                Spacer()
                if isAnalyzing {
                    VStack(spacing: 16) {
                        ProgressView().tint(Color(hex: 0x00D4D4)).scaleEffect(2)
                        Text("Analyzing your food…")
                            .foregroundColor(Color(hex: 0xA1A1AA))
                            .font(.system(size: 16))
                    }
                } else {
                    Image(systemName: "photo.on.rectangle.angled")
                        .font(.system(size: 64))
                        .foregroundColor(Color(hex: 0x00D4D4))
                    Text("Select a photo from your gallery\nto analyze with AI")
                        .multilineTextAlignment(.center)
                        .foregroundColor(Color(hex: 0xA1A1AA))

                    PhotosPicker(selection: $selectedItem, matching: .images) {
                        Text("Choose Photo")
                            .font(.system(size: 17, weight: .bold))
                            .foregroundColor(Color(hex: 0x09090B))
                            .frame(maxWidth: .infinity).frame(height: 52)
                            .background(Color(hex: 0x00D4D4))
                            .cornerRadius(14)
                            .padding(.horizontal, 32)
                    }
                    if let err = errorMsg {
                        Text(err).foregroundColor(.red).font(.system(size: 14))
                    }
                }
                Spacer()
            }
            .background(Color(hex: 0x09090B).ignoresSafeArea())
            .navigationTitle("Gallery Scan")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Cancel", action: onDismiss)
                }
            }
            .onChange(of: selectedItem) { _, newItem in
                guard let newItem else { return }
                isAnalyzing = true
                errorMsg = nil
                Task {
                    do {
                        guard let data = try await newItem.loadTransferable(type: Data.self),
                              let image = UIImage(data: data) else {
                            errorMsg = "Could not load image"
                            isAnalyzing = false
                            return
                        }
                        let service = FoodAnalysisService()
                        let results = try await service.analyzeImage(image, mealType: .currentMeal)
                        isAnalyzing = false
                        onResult(results, image)
                    } catch {
                        errorMsg = error.localizedDescription
                        isAnalyzing = false
                    }
                }
            }
        }
    }
}
