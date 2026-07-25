// RecipeParserView.swift
// ChiefMunch — Recipe / Batch cooking split view

import SwiftUI

struct RecipeParserView: View {
    @Environment(FoodStore.self)    private var foodStore
    @Environment(\.dismiss)         private var dismiss

    @State private var recipeText = ""
    @State private var portions = 2
    @State private var isAnalyzing = false
    @State private var errorMessage: String? = nil
    
    @State private var parsedEntries: [FoodEntry] = []
    @State private var selectedMeal: MealType = .breakfast
    
    private var totalCalories: Int {
        parsedEntries.reduce(0) { $0 + $1.calories }
    }
    
    private var totalProtein: Double {
        parsedEntries.reduce(0.0) { $0 + $1.protein }
    }
    
    private var totalCarbs: Double {
        parsedEntries.reduce(0.0) { $0 + $1.carbs }
    }
    
    private var totalFat: Double {
        parsedEntries.reduce(0.0) { $0 + $1.fat }
    }
    
    var body: some View {
        NavigationStack {
            ZStack {
                bgBase.ignoresSafeArea()
                
                ScrollView {
                    VStack(spacing: 20) {
                        if parsedEntries.isEmpty {
                            // Input form
                            VStack(alignment: .leading, spacing: 16) {
                                Text("Paste recipe ingredients or describe a batch meal, and specify how many portions/servings it makes. We will estimate nutrients per serving.")
                                    .font(.system(size: 14))
                                    .foregroundColor(textSecondary)
                                    .lineSpacing(4)
                                
                                ZStack(alignment: .topLeading) {
                                    if recipeText.isEmpty {
                                        Text("e.g.\n400g Chicken Breast\n2 cups White Rice\n1 tbsp Olive Oil\n200g Broccoli")
                                            .foregroundColor(textSecondary.opacity(0.5))
                                            .font(.system(size: 15))
                                            .padding(.horizontal, 16)
                                            .padding(.vertical, 12)
                                    }
                                    
                                    TextEditor(text: $recipeText)
                                        .scrollContentBackground(.hidden)
                                        .background(bgSurface)
                                        .foregroundColor(textPrimary)
                                        .font(.system(size: 15))
                                        .frame(height: 160)
                                        .cornerRadius(12)
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 12)
                                                .strokeBorder(bgOverlay, lineWidth: 1)
                                        )
                                }
                                
                                // Portions Selector
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text("Portions / Servings")
                                            .font(.system(size: 15, weight: .bold))
                                            .foregroundColor(textPrimary)
                                        Text("Divide recipe into parts")
                                            .font(.system(size: 12))
                                            .foregroundColor(textSecondary)
                                    }
                                    Spacer()
                                    
                                    HStack(spacing: 16) {
                                        Button {
                                            if portions > 1 { portions -= 1 }
                                        } label: {
                                            Image(systemName: "minus")
                                                .foregroundColor(textPrimary)
                                                .frame(width: 32, height: 32)
                                                .background(bgOverlay)
                                                .clipShape(Circle())
                                        }
                                        
                                        Text("\(portions)")
                                            .font(.system(size: 16, weight: .bold))
                                            .foregroundColor(textPrimary)
                                        
                                        Button {
                                            if portions < 50 { portions += 1 }
                                        } label: {
                                            Image(systemName: "plus")
                                                .foregroundColor(textPrimary)
                                                .frame(width: 32, height: 32)
                                                .background(bgOverlay)
                                                .clipShape(Circle())
                                        }
                                    }
                                }
                                .padding(16)
                                .background(bgSurface)
                                .cornerRadius(16)
                                .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay, lineWidth: 1))
                                
                                if let error = errorMessage {
                                    Text(error)
                                        .font(.system(size: 13))
                                        .foregroundColor(.red)
                                        .padding(.horizontal, 4)
                                }
                                
                                Button {
                                    analyzeRecipe()
                                } label: {
                                    HStack {
                                        if isAnalyzing {
                                            ProgressView().tint(bgBase)
                                        } else {
                                            Text("Analyze Recipe")
                                                .font(.system(size: 16, weight: .bold))
                                        }
                                    }
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 52)
                                    .background(cyanAccent)
                                    .foregroundColor(bgBase)
                                    .cornerRadius(16)
                                }
                                .disabled(isAnalyzing || recipeText.isEmpty)
                            }
                            .padding(.horizontal, 16)
                            .padding(.top, 16)
                            
                        } else {
                            // Results display
                            VStack(spacing: 20) {
                                // Hero nutrition card per portion
                                VStack(spacing: 12) {
                                    Text("ESTIMATED NUTRIENTS PER PORTION")
                                        .font(.system(size: 11, weight: .bold))
                                        .foregroundColor(textSecondary)
                                        .tracking(1)
                                    
                                    HStack(alignment: .lastTextBaseline, spacing: 4) {
                                        Text("\(totalCalories)")
                                            .font(.system(size: 48, weight: .black))
                                            .foregroundColor(cyanAccent)
                                        Text("kcal")
                                            .font(.system(size: 18, weight: .bold))
                                            .foregroundColor(textSecondary)
                                    }
                                    
                                    HStack(spacing: 32) {
                                        MacroColumn(label: "Protein", grams: totalProtein, color: .green)
                                        MacroColumn(label: "Carbs", grams: totalCarbs, color: .blue)
                                        MacroColumn(label: "Fat", grams: totalFat, color: .orange)
                                    }
                                    .padding(.top, 8)
                                }
                                .frame(maxWidth: .infinity)
                                .padding(24)
                                .background(bgSurface)
                                .cornerRadius(24)
                                .overlay(RoundedRectangle(cornerRadius: 24).strokeBorder(bgOverlay))
                                
                                // Items breakdown
                                VStack(alignment: .leading, spacing: 12) {
                                    Text("Recipe Breakdown (1 Serving)")
                                        .font(.system(size: 15, weight: .bold))
                                        .foregroundColor(textPrimary)
                                        .padding(.horizontal, 4)
                                    
                                    ForEach(parsedEntries, id: \.name) { entry in
                                        HStack(spacing: 12) {
                                            Text(entry.emoji ?? "🍱")
                                                .font(.system(size: 24))
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(entry.name)
                                                    .font(.system(size: 14, weight: .semibold))
                                                    .foregroundColor(textPrimary)
                                                Text("\(entry.calories) kcal · P: \(Int(entry.protein))g C: \(Int(entry.carbs))g F: \(Int(entry.fat))g")
                                                    .font(.system(size: 12))
                                                    .foregroundColor(textSecondary)
                                            }
                                            Spacer()
                                        }
                                        .padding(14)
                                        .background(bgSurface)
                                        .cornerRadius(16)
                                        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
                                    }
                                }
                                
                                // Log meal select
                                Picker("Meal Type", selection: $selectedMeal) {
                                    ForEach(MealType.allCases) { type in
                                        Text(type.displayName).tag(type)
                                    }
                                }
                                .pickerStyle(.segmented)
                                .padding(.horizontal, 4)
                                
                                HStack(spacing: 12) {
                                    Button("Reset") {
                                        parsedEntries = []
                                    }
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 50)
                                    .background(bgSurface2)
                                    .foregroundColor(textPrimary)
                                    .cornerRadius(16)
                                    
                                    Button("Log Portion") {
                                        logPortion()
                                    }
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 50)
                                    .background(cyanAccent)
                                    .foregroundColor(bgBase)
                                    .cornerRadius(16)
                                    .font(.system(size: 15, weight: .bold))
                                }
                                .padding(.top, 8)
                            }
                            .padding(.horizontal, 16)
                            .padding(.top, 16)
                        }
                    }
                }
            }
            .navigationTitle("Recipe Parser")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Close") {
                        dismiss()
                    }
                    .foregroundColor(cyanAccent)
                }
            }
        }
    }
    
    private func analyzeRecipe() {
        isAnalyzing = true
        errorMessage = nil
        
        Task {
            do {
                let items = try await GeminiService.analyzeRecipe(ingredients: recipeText, portions: portions)
                await MainActor.run {
                    self.parsedEntries = items.map { analysis in
                        FoodEntry(
                            name:              analysis.name,
                            calories:          analysis.calories,
                            protein:           analysis.protein,
                            carbs:             analysis.carbs,
                            fat:               analysis.fat,
                            emoji:             analysis.emoji ?? "🍱",
                            source:            .textInput,
                            mealType:          selectedMeal,
                            sugar:             analysis.sugar,
                            fiber:             analysis.fiber,
                            sodium:            analysis.sodium,
                            servingSizeGrams:  analysis.servingSizeGrams,
                            confidence:        analysis.confidence
                        )
                    }
                    self.isAnalyzing = false
                }
            } catch {
                await MainActor.run {
                    self.errorMessage = "Failed to parse recipe. Please check API Key in settings."
                    self.isAnalyzing = false
                }
            }
        }
    }
    
    private func logPortion() {
        for var entry in parsedEntries {
            entry.mealType = selectedMeal
            foodStore.add(entry)
        }
        dismiss()
    }
}

private struct MacroColumn: View {
    let label: String
    let grams: Double
    let color: Color
    
    var body: some View {
        VStack(spacing: 2) {
            Text(label)
                .font(.system(size: 11))
                .foregroundColor(textSecondary)
            Text(String(format: "%.1fg", grams))
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(color)
        }
    }
}
