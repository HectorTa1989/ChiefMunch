// HomeView.swift
// ChiefMunch — Home screen
// Wires together WeekEnergyStrip, CalorieCard, MacroRingsRow, MealSections, LogFoodSheet

import SwiftUI

struct HomeView: View {
    @Environment(FoodStore.self)    private var foodStore
    @Environment(ProfileStore.self) private var profileStore
    @Environment(StoreManager.self) private var storeManager
    @Environment(HealthKitManager.self)  private var healthKit

    @AppStorage(AppThemeColor.storageKey) private var themeColorRaw = AppThemeColor.defaultColor.rawValue
    @AppStorage("useMetric") private var useMetric = true

    @State private var selectedDate: Date = Calendar.current.startOfDay(for: .now)
    @State private var showLogSheet = false
    @State private var showPaywall = false
    @State private var showCamera = false
    @State private var showBarcode = false
    @State private var showVoice = false
    @State private var showManual = false
    @State private var showRecent = false
    @State private var analyzingResult: FoodAnalysis? = nil
    @State private var capturedImage: UIImage? = nil
    @State private var healthInsight: HealthInsight? = nil
    @State private var healthInsightDismissed = false
    
    @AppStorage("weeklyRollingEnabled") private var weeklyRollingEnabled = false
    @AppStorage("emailSyncToken")       private var emailSyncToken = ""

    private var profile: UserProfile? { profileStore.profile }
    private var dayEntries: [FoodEntry] { foodStore.entries(for: selectedDate) }

    private var calorieGoal: Int  { profile?.effectiveCalories ?? 2000 }
    private var proteinGoal: Int  { profile?.effectiveProtein  ?? 150  }
    private var carbsGoal:   Int  { profile?.effectiveCarbs    ?? 200  }
    private var fatGoal:     Int  { profile?.effectiveFat      ?? 65   }

    private var weeklyRollingState: WeeklyRollingState {
        guard weeklyRollingEnabled else { return WeeklyRollingState() }
        let cal = Calendar.current
        let today = Date()
        
        var comps = cal.dateComponents([.yearForWeekOfYear, .weekOfYear], from: today)
        comps.weekday = 2 // Monday
        let monday = cal.date(from: comps) ?? today
        let startOfMonday = cal.startOfDay(for: monday)
        let endOfToday = cal.date(bySettingHour: 23, minute: 59, second: 59, of: today) ?? today
        
        let weekConsumed = foodStore.entries.filter { entry in
            entry.timestamp >= startOfMonday && entry.timestamp <= endOfToday
        }.reduce(0) { $0 + $1.calories }
        
        let weekday = cal.component(.weekday, from: today)
        let daysElapsed: Int
        switch weekday {
        case 1: daysElapsed = 7
        case 2: daysElapsed = 1
        case 3: daysElapsed = 2
        case 4: daysElapsed = 3
        case 5: daysElapsed = 4
        case 6: daysElapsed = 5
        case 7: daysElapsed = 6
        default: daysElapsed = 1
        }
        
        let remainingDays = max(1, 8 - daysElapsed)
        let weekBudget = calorieGoal * 7
        let adjustedDailyGoal = remainingDays > 0 ? max(0, (weekBudget - weekConsumed) / remainingDays) : 0
        
        return WeeklyRollingState(
            enabled: true,
            adjustedDailyGoal: adjustedDailyGoal,
            remainingDays: remainingDays,
            weekConsumed: weekConsumed,
            weekBudget: weekBudget
        )
    }

    private var displayCalorieGoal: Int {
        if weeklyRollingEnabled && weeklyRollingState.adjustedDailyGoal > 0 {
            return weeklyRollingState.adjustedDailyGoal
        }
        return calorieGoal
    }

    private var totalCalories: Int    { dayEntries.reduce(0) { $0 + $1.calories } }
    private var totalProtein:  Int    { dayEntries.reduce(0.0) { $0 + $1.protein }.toInt() }
    private var totalCarbs:    Int    { dayEntries.reduce(0.0) { $0 + $1.carbs }.toInt() }
    private var totalFat:      Int    { dayEntries.reduce(0.0) { $0 + $1.fat }.toInt() }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            Color(hex: 0x09090B).ignoresSafeArea()

            ScrollView {
                VStack(spacing: 12) {
                    // Title
                    Text("ChiefMunch")
                        .font(.system(size: 28, weight: .black))
                        .foregroundColor(Color(hex: 0xFAFAFA))
                        .frame(maxWidth: .infinity, alignment: .center)
                        .padding(.top, 56)

                    // Week strip
                    WeekEnergyStrip(
                        selectedDate: $selectedDate,
                        caloriesForDate: { foodStore.calories(for: $0) },
                        calorieGoal: displayCalorieGoal
                    )
                    .padding(.horizontal, 4)

                    if let insight = healthInsight, !healthInsightDismissed {
                        HealthInsightBanner(insight: insight) {
                            withAnimation { healthInsightDismissed = true }
                        }
                        .padding(.horizontal, 16)
                    }

                    // Calorie card
                    CalorieCard(
                        consumed: totalCalories,
                        goal: displayCalorieGoal,
                        rebalancedMessage: weeklyRollingState.rebalancedMessage,
                        isRebalanced: weeklyRollingEnabled && weeklyRollingState.adjustedDailyGoal > 0 && weeklyRollingState.adjustedDailyGoal != calorieGoal,
                        isOver: weeklyRollingState.isOver,
                        onTap: nil
                    )
                    .padding(.horizontal, 16)

                    // Macro rings
                    MacroRingsRow(
                        protein: totalProtein, proteinGoal: proteinGoal,
                        carbs: totalCarbs,     carbsGoal: carbsGoal,
                        fat: totalFat,         fatGoal: fatGoal
                    )
                    .padding(.horizontal, 16)

                    // Meal sections
                    ForEach(MealType.allCases) { meal in
                        let entries = dayEntries.filter { $0.mealType == meal }
                        let rows = entries.map { e in
                            FoodLogRow(id: e.id.uuidString, name: e.name,
                                       serving: e.selectedServingUnit ?? "1 serving",
                                       calories: e.calories, protein: Int(e.protein),
                                       carbs: Int(e.carbs), fat: Int(e.fat))
                        }
                        MealSectionView(
                            title: meal.displayName,
                            totalCalories: entries.reduce(0) { $0 + $1.calories },
                            entries: rows,
                            onAdd: { showLogSheet = true },
                            onEntryTap: { _ in }
                        )
                        .padding(.horizontal, 16)
                    }

                    Spacer().frame(height: 120)
                }
            }

            // FAB
            Button {
                showLogSheet = true
            } label: {
                Image(systemName: "plus")
                    .font(.system(size: 22, weight: .bold))
                    .foregroundColor(Color(hex: 0x09090B))
                    .frame(width: 56, height: 56)
                    .background(Color(hex: 0x00D4D4))
                    .clipShape(Circle())
                    .shadow(color: Color(hex: 0x00FFFF).opacity(0.4), radius: 8)
            }
            .padding(.trailing, 20)
            .padding(.bottom, 96)
        }
        .sheet(isPresented: $showLogSheet) {
            LogFoodSheet(
                onDismiss: { showLogSheet = false },
                onPhotoScan: { showLogSheet = false; checkQuotaAndOpen { showCamera = true } },
                onBarcode:   { showLogSheet = false; showBarcode = true },
                onVoice:     { showLogSheet = false; checkQuotaAndOpen { showVoice = true } },
                onManual:    { showLogSheet = false; showManual = true },
                onRecent:    { showLogSheet = false; showRecent = true }
            )
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showCamera) {
            CameraCaptureSheet(
                mealType: MealType.currentMeal,
                onResult: { result in
                    showCamera = false
                    // Navigate to review sheet — push result into a state var
                    analyzingResult = result
                },
                onDismiss: { showCamera = false }
            )
            .environment(foodStore)
            .environment(storeManager)
            .ignoresSafeArea()
        }
        .sheet(isPresented: $showBarcode) {
            // Barcode scanner uses camera + MLKit on Android; iOS uses AVFoundation
            // Minimal implementation: open photo library for barcode image
            ImagePickerView(sourceType: .photoLibrary,
                isReferenceMode: .constant(false),
                onImagePicked: { _ in showBarcode = false },
                onCancel: { showBarcode = false })
                .ignoresSafeArea()
        }
        .sheet(isPresented: $showVoice) {
            VoiceInputSheet(onResult: { text, isRecipe, portions in
                showVoice = false
                Task {
                    let result: FoodAnalysis?
                    if isRecipe {
                        result = try? await GeminiService.analyzeRecipe(ingredients: text, portions: portions)
                    } else {
                        result = try? await GeminiService.analyzeFood(text: text)
                    }
                    if let result { analyzingResult = result }
                }
            }, onDismiss: { showVoice = false })
        }
        .sheet(isPresented: $showManual) {
            ManualFoodEntrySheet(mealType: MealType.currentMeal, onSave: { entry in
                foodStore.add(entry); showManual = false
            }, onDismiss: { showManual = false })
            .environment(foodStore)
        }
        .sheet(item: $analyzingResult) { result in
            ReviewAndLogFoodView(
                result: result,
                mealType: MealType.currentMeal,
                onLog: { finalResult, multiplier in
                    let entry = finalResult.toFoodEntry(multiplier: multiplier, mealType: MealType.currentMeal)
                    foodStore.add(entry)
                    storeManager.recordScan()
                    analyzingResult = nil
                }
            )
            .environment(foodStore)
            .environment(storeManager)
        }
        .sheet(isPresented: $showPaywall) { PaywallView() }
        .task {
            await loadHealthInsight()
            if emailSyncToken.isEmpty {
                emailSyncToken = UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased()
            }
            _ = await foodStore.syncEmailIngestedEntries(token: emailSyncToken)
        }
    }

    private func loadHealthInsight() async {
        guard healthKit.isAuthorized else { return }
        
        let sleepHours = await healthKit.readSleepDurationHours()
        let steps      = await healthKit.readStepsToday()
        let activeCals = await healthKit.readActiveCaloriesToday()
        
        if let sleep = sleepHours, sleep < 6.5 {
            healthInsight = HealthInsight(
                emoji: "😴",
                message: String(format: "You slept %.1fh last night", sleep),
                suggestion: "Try magnesium-rich foods: spinach, pumpkin seeds, dark chocolate"
            )
        } else if let active = activeCals, active > 500 {
            healthInsight = HealthInsight(
                emoji: "🔥",
                message: String(format: "You burned %.0f active kcal today", active),
                suggestion: "Consider extra carbs to refuel — oats, banana, or sweet potato"
            )
        } else if let st = steps, st > 12000 {
            let formatter = NumberFormatter()
            formatter.numberStyle = .decimal
            let stepStr = formatter.string(from: NSNumber(value: Int(st))) ?? "\(Int(st))"
            healthInsight = HealthInsight(
                emoji: "🚶",
                message: "\(stepStr) steps logged",
                suggestion: "Great movement! Prioritise protein to support muscle recovery"
            )
        } else if let sleep = sleepHours, sleep > 9 {
            healthInsight = HealthInsight(
                emoji: "💤",
                message: String(format: "You slept %.1fh — well rested!", sleep),
                suggestion: "Your body is primed. Hit your protein goal today for best results"
            )
        } else {
            healthInsight = nil
        }
    }

    private func checkQuotaAndOpen(_ action: () -> Void) {
        if storeManager.canScan { action() }
        else { showPaywall = true }
    }
}

private extension Double {
    func toInt() -> Int { Int(self) }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Camera capture sheet (AI Photo Scanner)
// ─────────────────────────────────────────────────────────────

struct CameraCaptureSheet: View {
    @Environment(FoodStore.self)    private var foodStore
    @Environment(StoreManager.self) private var storeManager
    let mealType: MealType
    let onResult: (FoodAnalysis) -> Void
    let onDismiss: () -> Void

    @State private var isAnalyzing = false
    @State private var errorMessage: String? = nil
    @State private var capturedImage: UIImage? = nil
    @State private var isReferenceMode = false

    var body: some View {
        ZStack {
            Color(hex: 0x09090B).ignoresSafeArea()

            if isAnalyzing {
                AnalyzingOverlay()
            } else {
                VStack(spacing: 0) {
                    // Native UIImagePickerController wrapper
                    ImagePickerView(
                        sourceType: .camera,
                        isReferenceMode: $isReferenceMode,
                        onImagePicked: { img in
                            capturedImage = img
                            analyze(img)
                        },
                        onCancel: onDismiss
                    )
                }
            }

            if let err = errorMessage {
                VStack {
                    Spacer()
                    Text(err)
                        .font(.system(size: 13)).foregroundColor(Color(hex: 0xEF4444))
                        .padding(16)
                        .background(Color(hex: 0x141418))
                        .cornerRadius(12)
                        .padding(.horizontal, 20)
                        .padding(.bottom, 40)
                }
            }
        }
    }

    private func analyze(_ image: UIImage) {
        isAnalyzing = true
        errorMessage = nil
        Task {
            do {
                var widthCm: Double? = nil
                var heightCm: Double? = nil
                
                if isReferenceMode {
                    if let dims = await PortionSizingService.estimateFoodDimensions(image: image) {
                        widthCm = dims.widthCm
                        heightCm = dims.heightCm
                    }
                }
                
                var result = try await GeminiService.analyzeFood(
                    image: image,
                    widthCm: widthCm,
                    heightCm: heightCm
                )
                result.capturedImage = image
                result.widthCm = widthCm
                result.heightCm = heightCm
                storeManager.recordScan()
                onResult(result)
            } catch {
                errorMessage = error.localizedDescription
                isAnalyzing = false
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Analyzing overlay
// ─────────────────────────────────────────────────────────────

struct AnalyzingOverlay: View {
    @State private var rotation = 0.0
    var body: some View {
        VStack(spacing: 20) {
            ZStack {
                Circle()
                    .strokeBorder(Color(hex: 0x00D4D4).opacity(0.25), lineWidth: 4)
                    .frame(width: 72, height: 72)
                Circle()
                    .trim(from: 0, to: 0.7)
                    .stroke(Color(hex: 0x00D4D4), style: StrokeStyle(lineWidth: 4, lineCap: .round))
                    .frame(width: 72, height: 72)
                    .rotationEffect(.degrees(rotation))
                    .animation(.linear(duration: 0.9).repeatForever(autoreverses: false), value: rotation)
                    .onAppear { rotation = 360 }
            }
            Text("AI is analyzing your meal…")
                .font(.system(size: 15, weight: .medium))
                .foregroundColor(Color(hex: 0xA1A1AA))
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color(hex: 0x09090B).opacity(0.95))
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - UIImagePickerController bridge
// ─────────────────────────────────────────────────────────────

import UIKit

struct ImagePickerView: UIViewControllerRepresentable {
    let sourceType: UIImagePickerController.SourceType
    @Binding var isReferenceMode: Bool
    let onImagePicked: (UIImage) -> Void
    let onCancel: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = UIImagePickerController.isSourceTypeAvailable(sourceType) ? sourceType : .photoLibrary
        picker.delegate = context.coordinator
        
        if sourceType == .camera {
            // Create a custom overlay view for the camera preview
            let overlay = UIView(frame: UIScreen.main.bounds)
            overlay.backgroundColor = .clear
            
            // Reference Mode button styling matching Android design
            let button = UIButton(type: .custom)
            button.frame = CGRect(x: UIScreen.main.bounds.width - 160, y: 60, width: 140, height: 36)
            button.layer.cornerRadius = 18
            button.titleLabel?.font = .systemFont(ofSize: 11, weight: .bold)
            
            updateButton(button, isReferenceMode: isReferenceMode)
            
            let action = UIAction { _ in
                isReferenceMode.toggle()
                updateButton(button, isReferenceMode: isReferenceMode)
            }
            button.addAction(action, for: .touchUpInside)
            overlay.addSubview(button)
            
            // Instruction banner overlay (matching Android layout and style)
            let label = UILabel()
            label.frame = CGRect(x: 20, y: 110, width: UIScreen.main.bounds.width - 40, height: 44)
            label.numberOfLines = 0
            label.textAlignment = .center
            label.textColor = UIColor(red: 0.0, green: 0.83, blue: 0.83, alpha: 1.0) // CyanAccent #00D4D4
            label.font = .systemFont(ofSize: 11, weight: .medium)
            label.text = "💡 Place a credit card/standard card next to your food. We will auto-detect it to calculate real size in cm."
            label.backgroundColor = UIColor.black.withAlphaComponent(0.75)
            label.layer.cornerRadius = 10
            label.layer.masksToBounds = true
            label.isHidden = !isReferenceMode
            overlay.addSubview(label)
            
            context.coordinator.instructionLabel = label
            context.coordinator.referenceButton = button
            
            picker.cameraOverlayView = overlay
        }
        
        return picker
    }

    func updateUIViewController(_ vc: UIImagePickerController, context: Context) {
        if let label = context.coordinator.instructionLabel, let button = context.coordinator.referenceButton {
            label.isHidden = !isReferenceMode
            updateButton(button, isReferenceMode: isReferenceMode)
        }
    }
    
    private func updateButton(_ button: UIButton, isReferenceMode: Bool) {
        if isReferenceMode {
            button.backgroundColor = UIColor(red: 0.0, green: 0.83, blue: 0.83, alpha: 1.0) // CyanAccent
            button.setTitleColor(UIColor.black, for: .normal)
            button.setTitle("📏 Calibrating", for: .normal)
        } else {
            button.backgroundColor = UIColor(red: 0.08, green: 0.08, blue: 0.1, alpha: 1.0) // BgSurface2
            button.setTitleColor(UIColor(red: 0.63, green: 0.63, blue: 0.67, alpha: 1.0), for: .normal) // TextSecondary
            button.setTitle("📏 Reference Mode", for: .normal)
        }
    }

    class Coordinator: NSObject, UINavigationControllerDelegate, UIImagePickerControllerDelegate {
        let parent: ImagePickerView
        weak var instructionLabel: UILabel?
        weak var referenceButton: UIButton?
        
        init(_ parent: ImagePickerView) { self.parent = parent }

        func imagePickerController(_ picker: UIImagePickerController,
                                   didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            let img = (info[.editedImage] ?? info[.originalImage]) as? UIImage
            if let img { parent.onImagePicked(img) }
        }
        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            parent.onCancel()
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Health Insight Banner
// ─────────────────────────────────────────────────────────────

struct HealthInsightBanner: View {
    let insight: HealthInsight
    let onDismiss: () -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            Text(insight.emoji)
                .font(.system(size: 24))
                .padding(8)
                .background(Color(hex: 0x1A1A1F))
                .cornerRadius(10)

            VStack(alignment: .leading, spacing: 4) {
                Text(insight.message)
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(Color(hex: 0xFAFAFA))
                Text(insight.suggestion)
                    .font(.system(size: 12))
                    .foregroundColor(Color(hex: 0xA1A1AA))
                    .lineLimit(2)
            }
            Spacer()
            
            Button(action: onDismiss) {
                Image(systemName: "xmark")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(Color(hex: 0x52525B))
            }
        }
        .padding(14)
        .background(Color(hex: 0x141418))
        .cornerRadius(12)
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .strokeBorder(Color(hex: 0x27272A), lineWidth: 1)
        )
    }
}
