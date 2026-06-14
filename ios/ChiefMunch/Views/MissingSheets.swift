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
