// HomeView.swift
// ChiefMunch — Home screen
// Wires together WeekEnergyStrip, CalorieCard, MacroRingsRow, MealSections, LogFoodSheet

import SwiftUI
import PhotosUI

struct HomeView: View {
    @Environment(FoodStore.self)    private var foodStore
    @Environment(ProfileStore.self) private var profileStore
    @Environment(StoreManager.self) private var storeManager
    @Environment(HealthKitManager.self)  private var healthKit
    @Environment(WeightStore.self)  private var weightStore
    @Environment(WaterStore.self)   private var waterStore
    @Environment(CustomFoodStore.self) private var customFoodStore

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
    @State private var showQuickAdd = false
    @State private var showExercise = false
    @State private var showGalleryAnalysis = false
    @State private var showRecipeParser = false
    @State private var analyzingResultGroup: FoodAnalysisResultGroup? = nil
    @State private var showWeightSlider = false
    @State private var healthKitActiveCalories = 0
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
    private var totalFiber:    Double { dayEntries.compactMap { $0.fiber }.reduce(0, +) }

    private var exerciseCalsBurned: Int {
        let logs = (UserDefaults.standard.array(forKey: "exerciseLogs") as? [[String: Any]]) ?? []
        let selectedDay = Calendar.current.startOfDay(for: selectedDate)
        let manualCals = logs.compactMap { dict -> Int? in
            guard let ts = dict["timestamp"] as? Double,
                  let cals = dict["caloriesBurned"] as? Int else { return nil }
            let date = Calendar.current.startOfDay(for: Date(timeIntervalSince1970: ts))
            return date == selectedDay ? cals : nil
        }.reduce(0, +)
        
        let hkCals = Calendar.current.isDateInToday(selectedDate) ? healthKitActiveCalories : 0
        return manualCals + hkCals
    }

    private var logStreak: Int {
        let cal = Calendar.current
        var count = 0
        var checkDay = cal.date(byAdding: .day, value: -1, to: cal.startOfDay(for: Date()))!
        while true {
            let hasLog = foodStore.entries.contains { cal.isDate($0.timestamp, inSameDayAs: checkDay) }
            if !hasLog { break }
            count += 1
            checkDay = cal.date(byAdding: .day, value: -1, to: checkDay)!
        }
        let todayHasLog = dayEntries.isEmpty == false
        return todayHasLog ? count + 1 : count
    }

    private var healthScore: Int {
        var score = 0
        let calRatio = calorieGoal > 0 ? Float(totalCalories) / Float(calorieGoal) : 0
        if calRatio >= 0.85 && calRatio <= 1.15 { score += 30 } else if calRatio >= 0.70 && calRatio <= 1.30 { score += 15 }
        let protRatio = proteinGoal > 0 ? min(1.0, Float(totalProtein) / Float(proteinGoal)) : 0
        score += Int(protRatio * 25)
        let waterRatio = min(1.0, Float(waterStore.todayIntake()) / 1500.0)
        score += Int(waterRatio * 20)
        if logStreak >= 3 { score += 15 } else if logStreak >= 1 { score += 8 }
        if exerciseCalsBurned > 0 { score += 10 }
        return min(100, max(0, score))
    }
    private var healthGrade: String {
        switch healthScore {
        case 90...: return "A"
        case 75...: return "B"
        case 55...: return "C"
        case 35...: return "D"
        default:    return "F"
        }
    }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            Color(hex: 0x09090B).ignoresSafeArea()

            ScrollView {
                VStack(spacing: 12) {
            // Title + streak badge
                    HStack(spacing: 10) {
                        Spacer()
                        Text("ChiefMunch")
                            .font(.system(size: 28, weight: .black))
                            .foregroundColor(Color(hex: 0xFAFAFA))
                        let hasStreak = logStreak >= 1
                        HStack(spacing: 4) {
                            Text("🔥")
                                .opacity(hasStreak ? 1.0 : 0.4)
                            Text("\(logStreak)d")
                                .font(.system(size: 13, weight: .black))
                                .foregroundColor(hasStreak ? Color(hex: 0xFF6B35) : Color(hex: 0x52525B))
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(hasStreak ? Color(hex: 0xFF6B35).opacity(0.15) : Color(hex: 0x27272A))
                        .cornerRadius(20)
                        Spacer()
                    }
                    .padding(.top, 56)
                    .onAppear {
                        Task {
                            if let active = await healthKit.readActiveCaloriesToday() {
                                self.healthKitActiveCalories = Int(active)
                            }
                        }
                    }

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
                        exercise: exerciseCalsBurned,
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
                        fat: totalFat,         fatGoal: fatGoal,
                        fiber: totalFiber,     fiberGoal: 28
                    )
                    .padding(.horizontal, 16)

                    // Health Score
                    HealthScoreCard(score: healthScore, grade: healthGrade)
                        .padding(.horizontal, 16)

                    // Quick Track Section
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Quick Track")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundColor(Color(hex: 0xFAFAFA))
                            .padding(.horizontal, 16)
                            .padding(.top, 8)
                        
                        HStack(spacing: 12) {
                            WaterTrackCard(
                                todayMl: waterStore.todayIntake(),
                                onAdd: { ml in
                                    waterStore.addWater(ml: ml)
                                }
                            )
                            .frame(maxWidth: .infinity)
                            
                            WeightTrackCard(
                                latestWeight: weightStore.latest?.weightKg,
                                useMetric: useMetric,
                                onLogClick: {
                                    showWeightSlider = true
                                }
                            )
                            .frame(maxWidth: .infinity)
                        }
                        .padding(.horizontal, 16)

                        // Exercise quick card
                        ExerciseQuickCard(
                            caloriesBurned: exerciseCalsBurned,
                            onTap: { showExercise = true }
                        )
                        .padding(.horizontal, 16)
                    }

                    // Meal sections
                    ForEach(MealType.allCases) { meal in
                        let entries = dayEntries.filter { $0.mealType == meal }
                        let rows = entries.map { e in
                            FoodLogRow(id: e.id.uuidString, name: e.name,
                                       serving: e.selectedServingUnit ?? "1 serving",
                                       calories: e.calories, protein: Int(e.protein),
                                       carbs: Int(e.carbs), fat: Int(e.fat), fiber: e.fiber)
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
                onGallery:   { showLogSheet = false; showGalleryAnalysis = true },
                onBarcode:   { showLogSheet = false; showBarcode = true },
                onVoice:     { showLogSheet = false; checkQuotaAndOpen { showVoice = true } },
                onManual:    { showLogSheet = false; showManual = true },
                onRecent:    { showLogSheet = false; showRecent = true },
                onQuickAdd:  { showLogSheet = false; showQuickAdd = true },
                onRecipe:    { showLogSheet = false; showRecipeParser = true }
            )
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showExercise) {
            ExerciseSheet()
                .presentationDetents([.large])
        }
        .sheet(isPresented: $showGalleryAnalysis) {
            GalleryPhotoAnalysisSheet(
                onResult: { results, image in
                    showGalleryAnalysis = false
                    analyzingResultGroup = FoodAnalysisResultGroup(
                        items: results,
                        capturedImage: image,
                        widthCm: nil,
                        heightCm: nil
                    )
                },
                onDismiss: { showGalleryAnalysis = false }
            )
            .environment(foodStore)
            .environment(storeManager)
        }
        .sheet(isPresented: $showRecipeParser) {
            RecipeParserView()
                .environment(foodStore)
        }
        .sheet(isPresented: $showCamera) {
            CameraCaptureSheet(
                mealType: MealType.currentMeal,
                onResult: { results, image, width, height, source in
                    showCamera = false
                    analyzingResultGroup = FoodAnalysisResultGroup(
                        items: results,
                        capturedImage: image,
                        widthCm: width,
                        heightCm: height,
                        source: source
                    )
                },
                onDismiss: { showCamera = false }
            )
            .environment(foodStore)
            .environment(storeManager)
            .ignoresSafeArea()
        }
        .sheet(isPresented: $showBarcode) {
            BarcodeScannerView(
                onScan: { barcode in
                    showBarcode = false
                    Task {
                        do {
                            if let entry = try await OpenFoodFactsService.lookup(barcode: barcode) {
                                let analysis = FoodAnalysis(
                                    name: entry.name,
                                    calories: entry.calories,
                                    protein: entry.protein,
                                    carbs: entry.carbs,
                                    fat: entry.fat,
                                    emoji: entry.emoji ?? "🍱",
                                    sugar: entry.sugar,
                                    fiber: entry.fiber,
                                    sodium: entry.sodium,
                                    servingSizeGrams: entry.servingSizeGrams,
                                    confidence: 1.0
                                )
                                await MainActor.run {
                                    self.analyzingResultGroup = FoodAnalysisResultGroup(
                                        items: [analysis],
                                        capturedImage: nil,
                                        widthCm: nil,
                                        heightCm: nil
                                    )
                                }
                            } else {
                                await MainActor.run {
                                    let fallback = FoodAnalysis(
                                        name: "Scanned Barcode: \(barcode)",
                                        calories: 0,
                                        protein: 0,
                                        carbs: 0,
                                        fat: 0,
                                        emoji: "🔍",
                                        sugar: nil,
                                        fiber: nil,
                                        sodium: nil,
                                        servingSizeGrams: 100,
                                        confidence: 1.0
                                    )
                                    self.analyzingResultGroup = FoodAnalysisResultGroup(
                                        items: [fallback],
                                        capturedImage: nil,
                                        widthCm: nil,
                                        heightCm: nil
                                    )
                                }
                            }
                        } catch {
                            print("Barcode lookup error: \(error)")
                        }
                    }
                },
                onDismiss: {
                    showBarcode = false
                }
            )
            .ignoresSafeArea()
        }
        .sheet(isPresented: $showVoice) {
            VoiceInputSheet(onResult: { text, isRecipe, portions in
                showVoice = false
                Task {
                    do {
                        let results: [FoodAnalysis]?
                        if isRecipe {
                            results = try await GeminiService.analyzeRecipe(ingredients: text, portions: portions)
                        } else {
                            results = try await GeminiService.analyzeFood(text: text)
                        }
                        if let results, !results.isEmpty {
                            await MainActor.run {
                                analyzingResultGroup = FoodAnalysisResultGroup(
                                    items: results,
                                    capturedImage: nil,
                                    widthCm: nil,
                                    heightCm: nil
                                )
                            }
                        }
                    } catch {
                        let nsError = error as NSError
                        let isOffline = nsError.domain == NSURLErrorDomain && (nsError.code == NSURLErrorNotConnectedToInternet || nsError.code == NSURLErrorCannotFindHost || nsError.code == NSURLErrorTimedOut)
                        if isOffline {
                            SyncQueueStore.shared.enqueue(type: "text", text: text, mealType: MealType.currentMeal)
                        }
                    }
                }
            }, onDismiss: { showVoice = false })
        }
        .sheet(isPresented: $showManual) {
            ManualFoodEntrySheet(mealType: MealType.currentMeal, onSave: { entry in
                foodStore.add(entry); showManual = false
            }, onDismiss: { showManual = false })
            .environment(foodStore)
        }
        .sheet(item: $analyzingResultGroup) { group in
            ReviewAndLogFoodView(
                resultGroup: group,
                mealType: MealType.currentMeal,
                onLog: { finalEntries in
                    for entry in finalEntries {
                        foodStore.add(entry)
                    }
                    storeManager.recordScan()
                    analyzingResultGroup = nil
                }
            )
            .environment(foodStore)
            .environment(storeManager)
        }
        .sheet(isPresented: $showWeightSlider) {
            WeightSliderDialog(
                currentWeight: weightStore.latest?.weightKg ?? 70.0,
                useMetric: useMetric,
                onSave: { weightKg in
                    weightStore.add(WeightEntry(weightKg: weightKg))
                    showWeightSlider = false
                },
                onDismiss: {
                    showWeightSlider = false
                }
            )
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showQuickAdd) {
            QuickAddSheet(onSave: { entry in
                foodStore.add(entry)
                showQuickAdd = false
            }, onDismiss: {
                showQuickAdd = false
            })
        }
        .sheet(isPresented: $showRecent) {
            RecentsAndCustomFoodsSheet(onDismiss: {
                showRecent = false
            })
            .environment(foodStore)
            .environment(customFoodStore)
        }
        .sheet(isPresented: $showPaywall) { PaywallView() }
        .task {
            await loadHealthInsight()
            if emailSyncToken.isEmpty {
                emailSyncToken = UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased()
            }
            _ = await foodStore.syncEmailIngestedEntries(token: emailSyncToken)
            if let active = await healthKit.readActiveCaloriesToday() {
                self.healthKitActiveCalories = Int(active)
            }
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
// MARK: - Camera capture sheet (AI Photo Scanner with Unified Background Barcode)
// ─────────────────────────────────────────────────────────────

struct FoodAnalysisResultGroup: Identifiable {
    let id = UUID()
    var items: [FoodAnalysis]
    var capturedImage: UIImage?
    var widthCm: Double?
    var heightCm: Double?
    var source: FoodSource = .snapFood
}

struct CameraCaptureSheet: View {
    @Environment(FoodStore.self)    private var foodStore
    @Environment(StoreManager.self) private var storeManager
    let mealType: MealType
    let onResult: ([FoodAnalysis], UIImage, Double?, Double?, FoodSource) -> Void
    let onDismiss: () -> Void

    @State private var isAnalyzing = false
    @State private var analysisProgressText = "Analyzing..."
    @State private var errorMessage: String? = nil
    @State private var isReferenceMode = false
    @State private var isNutritionLabelMode = false

    // Barcode Unified Scanner States
    @State private var scannedBarcodeEntry: FoodEntry? = nil
    @State private var isBarcodeLoading = false

    var body: some View {
        ZStack {
            Color(hex: 0x09090B).ignoresSafeArea()

            if isAnalyzing {
                AnalyzingOverlay(progressText: analysisProgressText)
            } else if isBarcodeLoading {
                VStack(spacing: 20) {
                    ProgressView().tint(Color(hex: 0x00D4D4))
                    Text("Looking up barcode...")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(Color(hex: 0x00D4D4))
                }
            } else {
                UnifiedCameraPreviewRepresentable(
                    isReferenceMode: $isReferenceMode,
                    isNutritionLabelMode: $isNutritionLabelMode,
                    onCapture: { img in
                        analyze(img)
                    },
                    onBarcodeScanned: { barcode in
                        lookupBarcode(barcode)
                    },
                    onCancel: onDismiss
                )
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
        .sheet(item: $scannedBarcodeEntry) { entry in
            BarcodeResultDialog(
                entry: entry,
                onSave: {
                    var copy = entry
                    copy.source = .barcode
                    foodStore.add(copy)
                    onDismiss()
                },
                onDismiss: {
                    scannedBarcodeEntry = nil
                }
            )
            .presentationDetents([.medium])
        }
    }

    private func lookupBarcode(_ barcode: String) {
        isBarcodeLoading = true
        Task {
            do {
                if let entry = try await OpenFoodFactsService.lookup(barcode: barcode) {
                    await MainActor.run {
                        self.scannedBarcodeEntry = entry
                        self.isBarcodeLoading = false
                    }
                } else {
                    await MainActor.run {
                        let fallback = FoodEntry(
                            name: "Scanned Barcode: \(barcode)",
                            calories: 0,
                            protein: 0,
                            carbs: 0,
                            fat: 0,
                            source: .barcode,
                            mealType: mealType,
                            servingSizeGrams: 100
                        )
                        self.scannedBarcodeEntry = fallback
                        self.isBarcodeLoading = false
                    }
                }
            } catch {
                print("Barcode lookup error: \(error)")
                await MainActor.run {
                    self.isBarcodeLoading = false
                }
            }
        }
    }

    private func analyze(_ image: UIImage) {
        isAnalyzing = true
        analysisProgressText = "Starting..."
        errorMessage = nil
        Task {
            do {
                var widthCm: Double? = nil
                var heightCm: Double? = nil
                
                if isReferenceMode {
                    analysisProgressText = "Calibrating..."
                    if let dims = await PortionSizingService.estimateFoodDimensions(image: image) {
                        widthCm = dims.widthCm
                        heightCm = dims.heightCm
                    }
                }
                
                let result: [FoodAnalysis]
                if isNutritionLabelMode {
                    let labelAnalysis = try await GeminiService.analyzeNutritionLabel(
                        image: image,
                        onProgress: { stage in
                            Task { @MainActor in
                                self.analysisProgressText = stage
                            }
                        }
                    )
                    result = [labelAnalysis]
                } else {
                    result = try await GeminiService.analyzeFood(
                        image: image,
                        widthCm: widthCm,
                        heightCm: heightCm,
                        onProgress: { stage in
                            Task { @MainActor in
                                self.analysisProgressText = stage
                            }
                        }
                    )
                }
                
                await MainActor.run {
                    storeManager.recordScan()
                    onResult(result, image, widthCm, heightCm, isNutritionLabelMode ? .nutritionLabel : .snapFood)
                }
            } catch {
                let nsError = error as NSError
                let isOffline = nsError.domain == NSURLErrorDomain && (nsError.code == NSURLErrorNotConnectedToInternet || nsError.code == NSURLErrorCannotFindHost || nsError.code == NSURLErrorTimedOut)
                
                await MainActor.run {
                    if isOffline {
                        let fileURL = FileManager.default.temporaryDirectory.appendingPathComponent("offline_photo_\(Date().timeIntervalSince1970).jpg")
                        if let data = image.jpegData(compressionQuality: 0.7) {
                            try? data.write(to: fileURL)
                            SyncQueueStore.shared.enqueue(type: "photo", filePath: fileURL.path, mealType: MealType.currentMeal)
                            errorMessage = "Offline mode: Saved request to pending sync queue"
                        } else {
                            errorMessage = error.localizedDescription
                        }
                    } else {
                        errorMessage = error.localizedDescription
                    }
                    isAnalyzing = false
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Analyzing overlay
// ─────────────────────────────────────────────────────────────

struct AnalyzingOverlay: View {
    let progressText: String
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
            Text(progressText)
                .font(.system(size: 15, weight: .medium))
                .foregroundColor(Color(hex: 0xA1A1AA))
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color(hex: 0x09090B).opacity(0.95))
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - BarcodeResultDialog
// ─────────────────────────────────────────────────────────────

struct BarcodeResultDialog: View {
    let entry: FoodEntry
    let onSave: () -> Void
    let onDismiss: () -> Void

    // Use global dynamic colors defined in Theme.swift

    var body: some View {
        VStack(spacing: 20) {
            Text("🔍 Barcode Found")
                .font(.system(size: 20, weight: .bold))
                .foregroundColor(textPrimary)
                .padding(.top, 24)

            VStack(spacing: 8) {
                Text(entry.emoji ?? "🍱")
                    .font(.system(size: 48))
                
                Text(entry.name)
                    .font(.system(size: 18, weight: .bold))
                    .foregroundColor(textPrimary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 16)
                
                Text("\(entry.calories) kcal · P: \(Int(entry.protein))g · C: \(Int(entry.carbs))g · F: \(Int(entry.fat))g")
                    .font(.system(size: 14))
                    .foregroundColor(textSecondary)
            }
            .padding(16)
            .frame(maxWidth: .infinity)
            .background(bgSurface)
            .cornerRadius(16)
            .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
            .padding(.horizontal, 24)

            VStack(spacing: 12) {
                Button(action: onSave) {
                    Text("Log Item")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(bgBase)
                        .frame(maxWidth: .infinity)
                        .frame(height: 48)
                        .background(cyanAccent)
                        .cornerRadius(12)
                }
                
                Button(action: onDismiss) {
                    Text("Cancel")
                        .font(.system(size: 15))
                        .foregroundColor(textSecondary)
                }
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 24)
        }
        .background(bgBase)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - AVCaptureSession Camera Preview Bridge
// ─────────────────────────────────────────────────────────────

import AVFoundation

struct UnifiedCameraPreviewRepresentable: UIViewControllerRepresentable {
    @Binding var isReferenceMode: Bool
    @Binding var isNutritionLabelMode: Bool
    let onCapture: (UIImage) -> Void
    let onBarcodeScanned: (String) -> Void
    let onCancel: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIViewController(context: Context) -> UnifiedCameraController {
        let controller = UnifiedCameraController()
        controller.onCapture = onCapture
        controller.onBarcodeScanned = onBarcodeScanned
        controller.onCancel = onCancel
        controller.isReferenceMode = isReferenceMode
        controller.isNutritionLabelMode = isNutritionLabelMode
        controller.onModeChanged = { isLabelMode in
            context.coordinator.updateMode(isLabelMode: isLabelMode)
        }
        return controller
    }

    func updateUIViewController(_ uiViewController: UnifiedCameraController, context: Context) {
        uiViewController.isReferenceMode = isReferenceMode
        uiViewController.isNutritionLabelMode = isNutritionLabelMode
        uiViewController.updateOverlay()
    }

    class Coordinator: NSObject {
        var parent: UnifiedCameraPreviewRepresentable
        init(_ parent: UnifiedCameraPreviewRepresentable) { self.parent = parent }
        
        func updateMode(isLabelMode: Bool) {
            parent.isNutritionLabelMode = isLabelMode
            if isLabelMode {
                parent.isReferenceMode = false
            }
        }
    }
}

class UnifiedCameraController: UIViewController, AVCaptureMetadataOutputObjectsDelegate, AVCapturePhotoCaptureDelegate, PHPickerViewControllerDelegate {
    var onCapture: ((UIImage) -> Void)?
    var onBarcodeScanned: ((String) -> Void)?
    var onCancel: (() -> Void)?
    var onModeChanged: ((Bool) -> Void)?
    
    var isReferenceMode: Bool = false
    var isNutritionLabelMode: Bool = false
    
    var captureSession: AVCaptureSession?
    var previewLayer: AVCaptureVideoPreviewLayer?
    var photoOutput: AVCapturePhotoOutput?
    var metadataOutput: AVCaptureMetadataOutput?
    
    var instructionLabel: UILabel?
    var referenceButton: UIButton?
    var modeSegmentedControl: UISegmentedControl?
    
    var hasScannedBarcode = false
    
    override func viewDidLoad() {
        super.viewDidLoad()
        setupSession()
        setupUI()
    }
    
    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        hasScannedBarcode = false
        if let session = captureSession, !session.isRunning {
            DispatchQueue.global(qos: .userInitiated).async {
                session.startRunning()
            }
        }
    }
    
    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        if let session = captureSession, session.isRunning {
            session.stopRunning()
        }
    }
    
    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer?.frame = view.bounds
    }
    
    private func setupSession() {
        let session = AVCaptureSession()
        session.sessionPreset = .photo
        self.captureSession = session
        
        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
              let input = try? AVCaptureDeviceInput(device: device) else { return }
              
        if session.canAddInput(input) {
            session.addInput(input)
        }
        
        let photoOut = AVCapturePhotoOutput()
        if session.canAddOutput(photoOut) {
            session.addOutput(photoOut)
            self.photoOutput = photoOut
        }
        
        let metaOut = AVCaptureMetadataOutput()
        if session.canAddOutput(metaOut) {
            session.addOutput(metaOut)
            metaOut.setMetadataObjectsDelegate(self, queue: DispatchQueue.main)
            metaOut.metadataObjectTypes = [.ean8, .ean13, .pdf417, .qr, .upce, .code128]
            self.metadataOutput = metaOut
        }
        
        let preview = AVCaptureVideoPreviewLayer(session: session)
        preview.videoGravity = .resizeAspectFill
        preview.frame = view.bounds
        view.layer.addSublayer(preview)
        self.previewLayer = preview
        
        DispatchQueue.global(qos: .userInitiated).async {
            session.startRunning()
        }
    }
    
    private func setupUI() {
        let overlay = UIView(frame: view.bounds)
        overlay.backgroundColor = .clear
        overlay.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(overlay)
        
        let shutterContainer = UIView()
        shutterContainer.translatesAutoresizingMaskIntoConstraints = false
        overlay.addSubview(shutterContainer)
        
        let shutterBtn = UIButton(type: .custom)
        shutterBtn.translatesAutoresizingMaskIntoConstraints = false
        shutterBtn.backgroundColor = UIColor(red: 0.0, green: 0.83, blue: 0.83, alpha: 1.0)
        shutterBtn.layer.cornerRadius = 36
        shutterBtn.setImage(UIImage(systemName: "camera.fill"), for: .normal)
        shutterBtn.tintColor = UIColor(red: 0.04, green: 0.04, blue: 0.04, alpha: 1.0)
        shutterBtn.addTarget(self, action: #selector(capturePhoto), for: .touchUpInside)
        shutterContainer.addSubview(shutterBtn)
        
        let cancelBtn = UIButton(type: .system)
        cancelBtn.translatesAutoresizingMaskIntoConstraints = false
        cancelBtn.setTitle("Cancel", for: .normal)
        cancelBtn.titleLabel?.font = .systemFont(ofSize: 16, weight: .bold)
        cancelBtn.tintColor = .white
        cancelBtn.addTarget(self, action: #selector(cancelTapped), for: .touchUpInside)
        overlay.addSubview(cancelBtn)
        
        let galleryBtn = UIButton(type: .custom)
        galleryBtn.translatesAutoresizingMaskIntoConstraints = false
        galleryBtn.setImage(UIImage(systemName: "photo.on.rectangle.angled"), for: .normal)
        galleryBtn.tintColor = .white
        galleryBtn.addTarget(self, action: #selector(galleryTapped), for: .touchUpInside)
        overlay.addSubview(galleryBtn)
        
        let refBtn = UIButton(type: .custom)
        refBtn.translatesAutoresizingMaskIntoConstraints = false
        refBtn.layer.cornerRadius = 18
        refBtn.titleLabel?.font = .systemFont(ofSize: 11, weight: .bold)
        refBtn.addTarget(self, action: #selector(toggleReferenceMode), for: .touchUpInside)
        overlay.addSubview(refBtn)
        self.referenceButton = refBtn
        
        let label = UILabel()
        label.translatesAutoresizingMaskIntoConstraints = false
        label.numberOfLines = 0
        label.textAlignment = .center
        label.textColor = UIColor(red: 0.0, green: 0.83, blue: 0.83, alpha: 1.0)
        label.font = .systemFont(ofSize: 11, weight: .medium)
        label.text = "💡 Place a credit card/standard card next to your food. We will auto-detect it to calculate real size in cm."
        label.backgroundColor = UIColor.black.withAlphaComponent(0.75)
        label.layer.cornerRadius = 10
        label.layer.masksToBounds = true
        label.isHidden = !isReferenceMode
        overlay.addSubview(label)
        self.instructionLabel = label
        
        let items = ["AI Snap", "Nutrition Label"]
        let sc = UISegmentedControl(items: items)
        sc.translatesAutoresizingMaskIntoConstraints = false
        sc.selectedSegmentIndex = isNutritionLabelMode ? 1 : 0
        sc.selectedSegmentTintColor = UIColor(red: 0.0, green: 0.83, blue: 0.83, alpha: 1.0)
        sc.setTitleTextAttributes([.foregroundColor: UIColor.black, .font: UIFont.systemFont(ofSize: 11, weight: .bold)], for: .selected)
        sc.setTitleTextAttributes([.foregroundColor: UIColor.white, .font: UIFont.systemFont(ofSize: 11, weight: .bold)], for: .normal)
        sc.addTarget(self, action: #selector(modeChanged(_:)), for: .valueChanged)
        overlay.addSubview(sc)
        self.modeSegmentedControl = sc
        
        NSLayoutConstraint.activate([
            sc.bottomAnchor.constraint(equalTo: shutterContainer.topAnchor, constant: -20),
            sc.centerXAnchor.constraint(equalTo: overlay.centerXAnchor),
            sc.widthAnchor.constraint(equalToConstant: 220),
            sc.heightAnchor.constraint(equalToConstant: 32),
            
            refBtn.topAnchor.constraint(equalTo: overlay.safeAreaLayoutGuide.topAnchor, constant: 16),
            refBtn.trailingAnchor.constraint(equalTo: overlay.trailingAnchor, constant: -16),
            refBtn.widthAnchor.constraint(equalToConstant: 140),
            refBtn.heightAnchor.constraint(equalToConstant: 36),
            
            label.topAnchor.constraint(equalTo: refBtn.bottomAnchor, constant: 12),
            label.leadingAnchor.constraint(equalTo: overlay.leadingAnchor, constant: 20),
            label.trailingAnchor.constraint(equalTo: overlay.trailingAnchor, constant: -20),
            label.heightAnchor.constraint(greaterThanOrEqualToConstant: 44),
            
            shutterContainer.bottomAnchor.constraint(equalTo: overlay.safeAreaLayoutGuide.bottomAnchor, constant: -32),
            shutterContainer.centerXAnchor.constraint(equalTo: overlay.centerXAnchor),
            shutterContainer.widthAnchor.constraint(equalToConstant: 72),
            shutterContainer.heightAnchor.constraint(equalToConstant: 72),
            
            shutterBtn.topAnchor.constraint(equalTo: shutterContainer.topAnchor),
            shutterBtn.bottomAnchor.constraint(equalTo: shutterContainer.bottomAnchor),
            shutterBtn.leadingAnchor.constraint(equalTo: shutterContainer.leadingAnchor),
            shutterBtn.trailingAnchor.constraint(equalTo: shutterContainer.trailingAnchor),
            
            cancelBtn.centerYAnchor.constraint(equalTo: shutterContainer.centerYAnchor),
            cancelBtn.leadingAnchor.constraint(equalTo: overlay.leadingAnchor, constant: 32),
            
            galleryBtn.centerYAnchor.constraint(equalTo: shutterContainer.centerYAnchor),
            galleryBtn.trailingAnchor.constraint(equalTo: overlay.trailingAnchor, constant: -32)
        ])
        
        updateOverlay()
    }
    
    @objc private func capturePhoto() {
        let settings = AVCapturePhotoSettings()
        photoOutput?.capturePhoto(with: settings, delegate: self)
    }
    
    @objc private func cancelTapped() {
        onCancel?()
    }
    
    @objc private func galleryTapped() {
        var config = PHPickerConfiguration()
        config.filter = .images
        config.selectionLimit = 1
        let picker = PHPickerViewController(configuration: config)
        picker.delegate = self
        present(picker, animated: true)
    }
    
    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        guard let provider = results.first?.itemProvider,
              provider.canLoadObject(ofClass: UIImage.self) else { return }
        
        provider.loadObject(ofClass: UIImage.self) { [weak self] image, error in
            if let image = image as? UIImage {
                DispatchQueue.main.async {
                    self?.onCapture?(image)
                }
            }
        }
    }
    
    @objc private func toggleReferenceMode() {
        isReferenceMode.toggle()
        updateOverlay()
    }

    @objc private func modeChanged(_ sender: UISegmentedControl) {
        let isLabelMode = (sender.selectedSegmentIndex == 1)
        onModeChanged?(isLabelMode)
    }
    
    func updateOverlay() {
        referenceButton?.isHidden = isNutritionLabelMode
        if isNutritionLabelMode {
            instructionLabel?.isHidden = true
        } else {
            instructionLabel?.isHidden = !isReferenceMode
            if isReferenceMode {
                referenceButton?.backgroundColor = UIColor(red: 0.0, green: 0.83, blue: 0.83, alpha: 1.0)
                referenceButton?.setTitleColor(.black, for: .normal)
                referenceButton?.setTitle("📏 Calibrating", for: .normal)
            } else {
                referenceButton?.backgroundColor = UIColor(red: 0.08, green: 0.08, blue: 0.1, alpha: 1.0)
                referenceButton?.setTitleColor(UIColor(red: 0.63, green: 0.63, blue: 0.67, alpha: 1.0), for: .normal)
                referenceButton?.setTitle("📏 Reference Mode", for: .normal)
            }
        }
        modeSegmentedControl?.selectedSegmentIndex = isNutritionLabelMode ? 1 : 0
    }
    
    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput metadataObjects: [AVMetadataObject], from connection: AVCaptureConnection) {
        guard !hasScannedBarcode,
              let metadataObject = metadataObjects.first,
              let readableObject = metadataObject as? AVMetadataMachineReadableCodeObject,
              let barcodeValue = readableObject.stringValue else { return }
              
        hasScannedBarcode = true
        
        let generator = UIImpactFeedbackGenerator(style: .medium)
        generator.impactOccurred()
        
        onBarcodeScanned?(barcodeValue)
    }
    
    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        guard error == nil, let data = photo.fileDataRepresentation(), let image = UIImage(data: data) else { return }
        onCapture?(image)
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
