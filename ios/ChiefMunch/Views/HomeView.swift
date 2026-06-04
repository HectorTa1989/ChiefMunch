// HomeView.swift
// ChiefMunch — Home screen
// Wires together WeekEnergyStrip, CalorieCard, MacroRingsRow, MealSections, LogFoodSheet

import SwiftUI

struct HomeView: View {
    @Environment(FoodStore.self)    private var foodStore
    @Environment(ProfileStore.self) private var profileStore
    @Environment(StoreManager.self) private var storeManager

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
    @State private var analyzingResult: FoodAnalysis? = nil
    @State private var capturedImage: UIImage? = nil

    private var profile: UserProfile? { profileStore.profile }
    private var dayEntries: [FoodEntry] { foodStore.entries(for: selectedDate) }

    private var calorieGoal: Int  { profile?.effectiveCalories ?? 2000 }
    private var proteinGoal: Int  { profile?.effectiveProtein  ?? 150  }
    private var carbsGoal:   Int  { profile?.effectiveCarbs    ?? 200  }
    private var fatGoal:     Int  { profile?.effectiveFat      ?? 65   }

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
                        calorieGoal: calorieGoal
                    )
                    .padding(.horizontal, 4)

                    // Calorie card
                    CalorieCard(
                        consumed: totalCalories,
                        goal: calorieGoal,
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
                onImagePicked: { _ in showBarcode = false },
                onCancel: { showBarcode = false })
                .ignoresSafeArea()
        }
        .sheet(isPresented: $showVoice) {
            VoiceInputSheet(onResult: { text in
                showVoice = false
                Task {
                    let result = try? await GeminiService.analyzeFood(text: text)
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
                var result = try await GeminiService.analyzeFood(image: image)
                result.capturedImage = image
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
    let onImagePicked: (UIImage) -> Void
    let onCancel: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = UIImagePickerController.isSourceTypeAvailable(sourceType) ? sourceType : .photoLibrary
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ vc: UIImagePickerController, context: Context) {}

    class Coordinator: NSObject, UINavigationControllerDelegate, UIImagePickerControllerDelegate {
        let parent: ImagePickerView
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
