// FoodResultView.swift
// ChiefMunch — AI Meal Summary + Review & Log Food
// Design: log_food_options_2 (AI Meal Summary) + review_and_log_food stitch

import SwiftUI

private let cyanAccent    = Color(hex: 0x00D4D4)
private let cyanGlow      = Color(hex: 0x00FFFF)
private let bgBase        = Color(hex: 0x09090B)
private let bgSurface     = Color(hex: 0x0C0C0F)
private let bgSurface2    = Color(hex: 0x141418)
private let bgSurface3    = Color(hex: 0x1A1A1F)
private let bgOverlay     = Color(hex: 0x27272A)
private let textPrimary   = Color(hex: 0xFAFAFA)
private let textSecondary = Color(hex: 0xA1A1AA)
private let textMuted     = Color(hex: 0x52525B)

// ─────────────────────────────────────────────────────────────
// MARK: - AI Meal Summary Results  (log_food_options_2 design)
// Full-screen: big kcal number, progress bar, 3 macro rows
// ─────────────────────────────────────────────────────────────

struct AIMealSummaryView: View {
    let result: FoodAnalysis
    let onConfirm: () -> Void
    let onDismiss: () -> Void

    var body: some View {
        ZStack {
            // Blurred food background
            if let img = result.capturedImage {
                Image(uiImage: img)
                    .resizable()
                    .scaledToFill()
                    .blur(radius: 20)
                    .opacity(0.3)
                    .ignoresSafeArea()
            }
            bgBase.opacity(0.85).ignoresSafeArea()

            VStack(spacing: 0) {
                // Back button
                HStack {
                    Button {
                        onDismiss()
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundColor(textPrimary)
                    }
                    Spacer()
                }
                .padding(.horizontal, 20)
                .padding(.top, 16)

                Spacer()

                VStack(alignment: .leading, spacing: 0) {
                    // AI Detected badge
                    Text("AI Meal Summary Results")
                        .font(.system(size: 22, weight: .bold))
                        .foregroundColor(textPrimary)
                        .padding(.bottom, 8)

                    Capsule()
                        .fill(cyanAccent)
                        .overlay(
                            Text("AI Detected")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(bgBase)
                        )
                        .frame(height: 26)
                        .fixedSize()
                        .padding(.bottom, 20)

                    // Nutrition card
                    VStack(spacing: 16) {
                        // Calorie big number + bar
                        VStack(alignment: .leading, spacing: 6) {
                            HStack(alignment: .lastTextBaseline, spacing: 4) {
                                Text("\(result.calories)")
                                    .font(.system(size: 52, weight: .black))
                                    .foregroundColor(cyanAccent)
                                Text("kcal")
                                    .font(.system(size: 20, weight: .semibold))
                                    .foregroundColor(textSecondary)
                            }
                            GeometryReader { geo in
                                ZStack(alignment: .leading) {
                                    Capsule().fill(bgSurface3).frame(height: 6)
                                    Capsule()
                                        .fill(LinearGradient(
                                            colors: [cyanAccent, cyanGlow],
                                            startPoint: .leading,
                                            endPoint: .trailing
                                        ))
                                        .frame(width: geo.size.width * 0.72, height: 6)
                                }
                            }
                            .frame(height: 6)
                        }

                        Divider().background(bgOverlay)

                        // Macro rows
                        MacroResultRow(icon: "🧬", label: "Protein",  value: "\(result.protein)g",  fraction: 0.65)
                        Divider().background(bgOverlay)
                        MacroResultRow(icon: "🍜", label: "Carbs",    value: "\(result.carbs)g",    fraction: 0.55)
                        Divider().background(bgOverlay)
                        MacroResultRow(icon: "💧", label: "Fat",      value: "\(result.fat)g",      fraction: 0.38)
                    }
                    .padding(20)
                    .background(bgSurface)
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay, lineWidth: 1))
                }
                .padding(.horizontal, 20)

                Spacer()

                // Confirm & Log button (full-width pill, cyan fill)
                Button(action: onConfirm) {
                    Text("Confirm & Log")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(bgBase)
                        .frame(maxWidth: .infinity)
                        .frame(height: 56)
                        .background(cyanAccent)
                        .clipShape(Capsule())
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 40)
            }
        }
        .background(bgBase)
        .navigationBarHidden(true)
    }
}

private struct MacroResultRow: View {
    let icon: String
    let label: String
    let value: String
    let fraction: CGFloat

    var body: some View {
        HStack(spacing: 14) {
            ZStack {
                Circle()
                    .strokeBorder(cyanAccent.opacity(0.4), lineWidth: 1.5)
                    .frame(width: 44, height: 44)
                Text(icon)
                    .font(.system(size: 20))
            }
            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text(label)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(textPrimary)
                    Spacer()
                    Text(value)
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(cyanAccent)
                }
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(bgSurface3).frame(height: 5)
                        Capsule()
                            .fill(cyanAccent)
                            .frame(width: geo.size.width * fraction, height: 5)
                    }
                }
                .frame(height: 5)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Review & Log Food  (review_and_log_food design)
// Food image top, name, portion slider, macro grid, Log Meal pill
// ─────────────────────────────────────────────────────────────

struct ReviewAndLogFoodView: View {
    let mealType: MealType
    let onLog: ([FoodEntry]) -> Void
    @Environment(\.dismiss) private var dismiss

    let resultGroup: FoodAnalysisResultGroup

    @State private var checkedItems: Set<UUID>
    @State private var quantityMap: [UUID: Double]
    @State private var editedItems: [UUID: FoodAnalysis]
    @State private var currentItems: [FoodAnalysis]
    @State private var selectedMeal: MealType

    @State private var editingItemId: UUID? = nil
    
    // For Location Refinement
    @State private var isRefining = false
    @State private var refinementError: String? = nil
    @State private var detectedRestaurant: String? = nil

    init(resultGroup: FoodAnalysisResultGroup, mealType: MealType, onLog: @escaping ([FoodEntry]) -> Void) {
        self.resultGroup = resultGroup
        self.mealType = mealType
        self.onLog = onLog
        
        let ids = resultGroup.items.map { $0.id }
        self._checkedItems = State(initialValue: Set(ids))
        self._currentItems = State(initialValue: resultGroup.items)
        
        var qMap: [UUID: Double] = [:]
        var eMap: [UUID: FoodAnalysis] = [:]
        for item in resultGroup.items {
            qMap[item.id] = 1.0
            eMap[item.id] = item
        }
        self._quantityMap = State(initialValue: qMap)
        self._editedItems = State(initialValue: eMap)
        self._selectedMeal = State(initialValue: mealType)
    }

    private var totalCalories: Int {
        var total = 0
        for item in currentItems {
            let id = item.id
            if checkedItems.contains(id) {
                let q = quantityMap[id] ?? 1.0
                let base = editedItems[id] ?? item
                total += Int(Double(base.calories) * q)
            }
        }
        return total
    }

    private var totalProtein: Double {
        var total = 0.0
        for item in currentItems {
            let id = item.id
            if checkedItems.contains(id) {
                let q = quantityMap[id] ?? 1.0
                let base = editedItems[id] ?? item
                total += base.protein * q
            }
        }
        return total
    }

    private var totalCarbs: Double {
        var total = 0.0
        for item in currentItems {
            let id = item.id
            if checkedItems.contains(id) {
                let q = quantityMap[id] ?? 1.0
                let base = editedItems[id] ?? item
                total += base.carbs * q
            }
        }
        return total
    }

    private var totalFat: Double {
        var total = 0.0
        for item in currentItems {
            let id = item.id
            if checkedItems.contains(id) {
                let q = quantityMap[id] ?? 1.0
                let base = editedItems[id] ?? item
                total += base.fat * q
            }
        }
        return total
    }

    private var totalSugar: Double? {
        var total = 0.0
        var hasValue = false
        for item in currentItems {
            let id = item.id
            if checkedItems.contains(id) {
                let q = quantityMap[id] ?? 1.0
                let base = editedItems[id] ?? item
                if let s = base.sugar {
                    total += s * q
                    hasValue = true
                }
            }
        }
        return hasValue ? total : nil
    }

    private var totalFiber: Double? {
        var total = 0.0
        var hasValue = false
        for item in currentItems {
            let id = item.id
            if checkedItems.contains(id) {
                let q = quantityMap[id] ?? 1.0
                let base = editedItems[id] ?? item
                if let f = base.fiber {
                    total += f * q
                    hasValue = true
                }
            }
        }
        return hasValue ? total : nil
    }

    private var totalSodium: Double? {
        var total = 0.0
        var hasValue = false
        for item in currentItems {
            let id = item.id
            if checkedItems.contains(id) {
                let q = quantityMap[id] ?? 1.0
                let base = editedItems[id] ?? item
                if let s = base.sodium {
                    total += s * q
                    hasValue = true
                }
            }
        }
        return hasValue ? total : nil
    }

    var body: some View {
        NavigationStack {
            ZStack {
                bgBase.ignoresSafeArea()

                VStack(spacing: 0) {
                    ScrollView {
                        VStack(spacing: 16) {
                            // Hero calories
                            BoxHeroView(calories: totalCalories, image: resultGroup.capturedImage)
                            
                            // Macro progress bars
                            MacroSummaryBarRow(protein: totalProtein, carbs: totalCarbs, fat: totalFat)
                            
                            // AR Portion Calibration
                            if let w = resultGroup.widthCm, let h = resultGroup.heightCm {
                                ARCalibrationCard(widthCm: w, heightCm: h)
                            }
                            
                            // Location refinement card
                            LocationRefinementRow(
                                isRefining: isRefining,
                                detectedRestaurant: detectedRestaurant,
                                refinementError: refinementError,
                                onRefine: refineWithLocation
                            )
                            
                            // Secondary nutrients chips
                            SecondaryNutrientsRow(sugar: totalSugar, fiber: totalFiber, sodium: totalSodium)
                            
                            // Detected items checklist
                            VStack(alignment: .leading, spacing: 8) {
                                Text("Detected Items")
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundColor(textSecondary)
                                    .padding(.horizontal, 4)
                                
                                ForEach(currentItems) { item in
                                    let id = item.id
                                    let isChecked = checkedItems.contains(id)
                                    let baseItem = editedItems[id] ?? item
                                    let q = quantityMap[id] ?? 1.0
                                    
                                    FoodItemCard(
                                        item: baseItem,
                                        quantity: q,
                                        isChecked: isChecked,
                                        onCheckChange: { checked in
                                            if checked {
                                                checkedItems.insert(id)
                                            } else {
                                                checkedItems.remove(id)
                                            }
                                        },
                                        onStepperChange: { newQty in
                                            quantityMap[id] = newQty
                                        },
                                        onEdit: {
                                            editingItemId = id
                                        }
                                    )
                                }
                            }
                            .padding(.horizontal, 16)
                            
                            // Meal Type picker
                            MealTypeCard(selectedMeal: $selectedMeal)
                            
                            Spacer().frame(height: 140)
                        }
                    }
                }
                
                // Sticky bottom CTA buttons
                VStack {
                    Spacer()
                    StickyBottomCTA(
                        checkedCount: checkedItems.count,
                        totalCalories: totalCalories,
                        onLog: logItems,
                        onRetake: { dismiss() }
                    )
                }
                .ignoresSafeArea(edges: .bottom)
            }
            .navigationTitle("Review and Log Food")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(bgSurface, for: .navigationBar)
            .toolbarColorScheme(.dark, for: .navigationBar)
            .sheet(item: $editingItemId) { id in
                if let baseItem = editedItems[id] {
                    EditFoodItemSheet(
                        item: baseItem,
                        onSave: { updatedItem in
                            editedItems[id] = updatedItem
                            editingItemId = nil
                        },
                        onDismiss: {
                            editingItemId = nil
                        }
                    )
                    .presentationDetents([.medium])
                }
            }
        }
    }

    private func logItems() {
        let loggedEntries = currentItems.filter { checkedItems.contains($0.id) }.map { item -> FoodEntry in
            let id = item.id
            let q = quantityMap[id] ?? 1.0
            let base = editedItems[id] ?? item
            
            return FoodEntry(
                name:              base.name,
                calories:          Int(Double(base.calories) * q),
                protein:           base.protein * q,
                carbs:             base.carbs   * q,
                fat:               base.fat     * q,
                emoji:             base.emoji,
                source:            resultGroup.capturedImage != nil ? .snapFood : .textInput,
                mealType:          selectedMeal,
                sugar:             base.sugar.map { $0 * q },
                fiber:             base.fiber.map { $0 * q },
                sodium:            base.sodium.map { $0 * q },
                servingSizeGrams:  base.servingSizeGrams.map { $0 * q },
                confidence:        base.confidence
            )
        }
        onLog(loggedEntries)
        dismiss()
    }

    private func refineWithLocation() {
        isRefining = true
        refinementError = nil
        
        Task {
            let restaurant = await LocationContextService.shared.findNearbyPOI()
            guard let restaurant = restaurant else {
                await MainActor.run {
                    isRefining = false
                    refinementError = "No nearby restaurants found or location access denied."
                }
                return
            }
            
            await MainActor.run {
                self.detectedRestaurant = restaurant
            }
            
            do {
                let image = resultGroup.capturedImage ?? UIImage()
                let refinedList = try await GeminiService.analyzeImageWithContext(image: image, restaurantName: restaurant)
                
                await MainActor.run {
                    var newQMap: [UUID: Double] = [:]
                    var newEMap: [UUID: FoodAnalysis] = [:]
                    var newChecked = Set<UUID>()
                    var finalRefined: [FoodAnalysis] = []
                    
                    // Re-construct state with new returned items
                    for item in refinedList {
                        var itemCopy = item
                        itemCopy.capturedImage = resultGroup.capturedImage
                        itemCopy.widthCm = resultGroup.widthCm
                        itemCopy.heightCm = resultGroup.heightCm
                        
                        finalRefined.append(itemCopy)
                        newQMap[itemCopy.id] = 1.0
                        newEMap[itemCopy.id] = itemCopy
                        newChecked.insert(itemCopy.id)
                    }
                    
                    self.quantityMap = newQMap
                    self.editedItems = newEMap
                    self.checkedItems = newChecked
                    self.currentItems = finalRefined
                    self.isRefining = false
                }
            } catch {
                await MainActor.run {
                    self.isRefining = false
                    self.refinementError = "AI refinement failed: \(error.localizedDescription)"
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Subcomponents for ReviewAndLogFoodView
// ─────────────────────────────────────────────────────────────

struct BoxHeroView: View {
    let calories: Int
    let image: UIImage?
    
    var body: some View {
        VStack(spacing: 8) {
            if let img = image {
                Image(uiImage: img)
                    .resizable()
                    .scaledToFill()
                    .frame(width: 140, height: 140)
                    .clipShape(RoundedRectangle(cornerRadius: 24))
                    .overlay(RoundedRectangle(cornerRadius: 24).strokeBorder(cyanAccent.opacity(0.5), lineWidth: 2))
                    .padding(.top, 16)
            } else {
                Text("🍱")
                    .font(.system(size: 64))
                    .padding(.top, 16)
            }
            
            Text("\(calories)")
                .font(.system(size: 64, weight: .black))
                .foregroundColor(cyanAccent)
            
            Text("TOTAL CALORIES")
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(textMuted)
                .tracking(3)
        }
        .frame(maxWidth: .infinity)
        .padding(.bottom, 16)
    }
}

struct MacroSummaryBarRow: View {
    let protein: Double
    let carbs: Double
    let fat: Double
    
    private var macroTotal: Double {
        (protein * 4 + carbs * 4 + fat * 9).max(1.0)
    }
    
    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("Macronutrients Summary")
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(cyanAccent)
                .tracking(1)
            
            VStack(spacing: 12) {
                MacroResultProgressBar(label: "Protein", grams: protein, ratio: CGFloat(protein * 4 / macroTotal), color: Color(hex: 0x34D399))
                MacroResultProgressBar(label: "Carbs",   grams: carbs,   ratio: CGFloat(carbs * 4 / macroTotal), color: Color(hex: 0x60A5FA))
                MacroResultProgressBar(label: "Fat",     grams: fat,     ratio: CGFloat(fat * 9 / macroTotal), color: Color(hex: 0xFBBF24))
            }
        }
        .padding(16)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
        .padding(.horizontal, 16)
    }
}

struct MacroResultProgressBar: View {
    let label: String
    let grams: Double
    let ratio: CGFloat
    let color: Color
    
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(label)
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(textPrimary)
                Spacer()
                Text(String(format: "%.1f g", grams))
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(textSecondary)
            }
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(bgSurface3)
                        .frame(height: 6)
                    Capsule()
                        .fill(color)
                        .frame(width: geo.size.width * min(ratio, 1.0), height: 6)
                }
            }
            .frame(height: 6)
        }
    }
}

struct ARCalibrationCard: View {
    let widthCm: Double
    let heightCm: Double
    
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("📏 AR Portion Calibration")
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(cyanAccent)
            
            Text(String(format: "Estimated size: %.1f cm × %.1f cm", widthCm, heightCm))
                .font(.system(size: 15, weight: .bold))
                .foregroundColor(textPrimary)
            
            Text("Portion volume and calorie density calibrated using reference object scaling.")
                .font(.system(size: 11))
                .foregroundColor(textMuted)
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(cyanAccent.opacity(0.3)))
        .padding(.horizontal, 16)
    }
}

struct LocationRefinementRow: View {
    let isRefining: Bool
    let detectedRestaurant: String?
    let refinementError: String?
    let onRefine: () -> Void
    
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("Location Context")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(cyanAccent)
                Spacer()
                if isRefining {
                    ProgressView().tint(cyanAccent)
                }
            }
            
            if isRefining {
                Text("Analyzing menu & refining estimates...")
                    .font(.system(size: 13))
                    .foregroundColor(textSecondary)
            } else {
                let btnText = detectedRestaurant != nil ? "Refine as \(detectedRestaurant!) menu item" : "Refine with Location"
                Button(action: onRefine) {
                    HStack {
                        Image(systemName: "location.fill")
                            .font(.system(size: 14))
                        Text(btnText)
                            .font(.system(size: 14, weight: .bold))
                    }
                    .foregroundColor(bgBase)
                    .frame(maxWidth: .infinity)
                    .frame(height: 40)
                    .background(cyanAccent)
                    .cornerRadius(10)
                }
                .buttonStyle(.plain)
                
                if let err = refinementError {
                    Text(err)
                        .font(.system(size: 12))
                        .foregroundColor(Color(hex: 0xEF4444))
                } else {
                    let infoText = detectedRestaurant != nil ? "Found near \(detectedRestaurant!). Tap to match specific menu items." : "Detect if you are at a restaurant to match specific menu items."
                    Text(infoText)
                        .font(.system(size: 11))
                        .foregroundColor(textMuted)
                }
            }
        }
        .padding(16)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
        .padding(.horizontal, 16)
    }
}

struct SecondaryNutrientsRow: View {
    let sugar: Double?
    let fiber: Double?
    let sodium: Double?
    
    var body: some View {
        let hasData = sugar != nil || fiber != nil || sodium != nil
        if hasData {
            VStack(alignment: .leading, spacing: 12) {
                Text("More Details Summary")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(cyanAccent)
                
                HStack(spacing: 8) {
                    if let s = sugar {
                        NutrientChipView(label: "Sugar", value: String(format: "%.1f g", s))
                    }
                    if let f = fiber {
                        NutrientChipView(label: "Fiber", value: String(format: "%.1f g", f))
                    }
                    if let n = sodium {
                        NutrientChipView(label: "Sodium", value: String(format: "%.0f mg", n))
                    }
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(bgSurface)
            .cornerRadius(16)
            .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
            .padding(.horizontal, 16)
        }
    }
}

struct NutrientChipView: View {
    let label: String
    let value: String
    
    var body: some View {
        VStack(spacing: 2) {
            Text(label)
                .font(.system(size: 10))
                .foregroundColor(textSecondary)
            Text(value)
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(textPrimary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 8)
        .background(bgSurface2)
        .cornerRadius(8)
    }
}

struct FoodItemCard: View {
    let item: FoodAnalysis
    let quantity: Double
    let isChecked: Bool
    let onCheckChange: (Bool) -> Void
    let onStepperChange: (Double) -> Void
    let onEdit: () -> Void
    
    var body: some View {
        VStack(spacing: 12) {
            RowView()
            
            if isChecked {
                HStack {
                    Spacer().frame(width: 44)
                    
                    HStack(spacing: 12) {
                        Button {
                            if quantity > 0.5 {
                                onStepperChange(max(0.5, quantity - 0.5))
                            }
                        } label: {
                            Image(systemName: "minus.circle.fill")
                                .font(.system(size: 20))
                                .foregroundColor(cyanAccent)
                        }
                        
                        Text(String(format: "%.1fx", quantity))
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(textPrimary)
                        
                        Button {
                            onStepperChange(quantity + 0.5)
                        } label: {
                            Image(systemName: "plus.circle.fill")
                                .font(.system(size: 20))
                                .foregroundColor(cyanAccent)
                        }
                    }
                    
                    Spacer()
                    
                    Button(action: onEdit) {
                        Text("Edit Details")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(cyanAccent)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(14)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
    }
    
    @ViewBuilder
    private func RowView() -> some View {
        HStack(alignment: .center, spacing: 10) {
            Button {
                onCheckChange(!isChecked)
            } label: {
                Image(systemName: isChecked ? "checkmark.square.fill" : "square")
                    .font(.system(size: 22))
                    .foregroundColor(isChecked ? cyanAccent : textMuted)
            }
            .buttonStyle(.plain)
            
            Text(item.emoji ?? "🍽️")
                .font(.system(size: 28))
            
            VStack(alignment: .leading, spacing: 2) {
                Text(item.name)
                    .font(.system(size: 15, weight: .bold))
                    .foregroundColor(textPrimary)
                
                Text(String(format: "P: %.0fg · C: %.0fg · F: %.0fg", item.protein * quantity, item.carbs * quantity, item.fat * quantity))
                    .font(.system(size: 11))
                    .foregroundColor(textMuted)
                
                if let grams = item.servingSizeGrams {
                    Text(String(format: "~%.0f g portion", grams * quantity))
                        .font(.system(size: 11))
                        .foregroundColor(cyanAccent)
                }
                
                if let conf = item.confidence {
                    let badge: (String, Color) = {
                        if conf >= 0.85 { return ("High Confidence 🟢", Color(hex: 0x34D399)) }
                        else if conf >= 0.6 { return ("Medium Confidence 🟡", Color(hex: 0xFBBF24)) }
                        else { return ("Low Confidence 🔴", Color(hex: 0xF87171)) }
                    }()
                    Text(badge.0)
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(badge.1)
                        .padding(.top, 2)
                }
            }
            
            Spacer()
            
            Text(String(format: "%.0f kcal", Double(item.calories) * quantity))
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(cyanAccent)
        }
    }
}

struct MealTypeCard: View {
    @Binding var selectedMeal: MealType
    
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Add to Meal")
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(cyanAccent)
            
            HStack(spacing: 6) {
                ForEach(MealType.allCases) { meal in
                    let active = meal == selectedMeal
                    Button {
                        selectedMeal = meal
                    } label: {
                        Text(meal.displayName)
                            .font(.system(size: 10, weight: active ? .bold : .regular))
                            .foregroundColor(active ? bgBase : textSecondary)
                            .frame(maxWidth: .infinity)
                            .frame(height: 32)
                            .background(active ? cyanAccent : bgSurface2)
                            .cornerRadius(16)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(16)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
        .padding(.horizontal, 16)
    }
}

struct StickyBottomCTA: View {
    let checkedCount: Int
    let totalCalories: Int
    let onLog: () -> Void
    let onRetake: () -> Void
    
    var body: some View {
        VStack(spacing: 8) {
            Button(action: onLog) {
                let btnLabel = checkedCount == 1 ? "Log 1 Item" : "Log \(checkedCount) Items"
                Text("\(btnLabel) · \(totalCalories) kcal")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(bgBase)
                    .frame(maxWidth: .infinity)
                    .frame(height: 52)
                    .background(checkedCount > 0 ? cyanAccent : textMuted)
                    .cornerRadius(14)
                    .shadow(color: (checkedCount > 0 ? cyanGlow : Color.clear).opacity(0.3), radius: 6)
            }
            .disabled(checkedCount == 0)
            
            Button(action: onRetake) {
                Text("Retake Photo")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(textSecondary)
                    .frame(maxWidth: .infinity)
                    .frame(height: 44)
                    .background(bgSurface)
                    .cornerRadius(14)
                    .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(bgOverlay))
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 12)
        .padding(.bottom, 34)
        .background(
            LinearGradient(
                colors: [Color.clear, bgBase.opacity(0.95), bgBase],
                startPoint: .top,
                endPoint: .bottom
            )
        )
    }
}

struct EditFoodItemSheet: View {
    let item: FoodAnalysis
    let onSave: (FoodAnalysis) -> Void
    let onDismiss: () -> Void
    
    @State private var name: String
    @State private var calories: String
    @State private var protein: String
    @State private var carbs: String
    @State private var fat: String
    
    init(item: FoodAnalysis, onSave: @escaping (FoodAnalysis) -> Void, onDismiss: @escaping () -> Void) {
        self.item = item
        self.onSave = onSave
        self.onDismiss = onDismiss
        
        self._name = State(initialValue: item.name)
        self._calories = State(initialValue: "\(item.calories)")
        self._protein = State(initialValue: "\(item.protein)")
        self._carbs = State(initialValue: "\(item.carbs)")
        self._fat = State(initialValue: "\(item.fat)")
    }
    
    var body: some View {
        VStack(spacing: 20) {
            Text("Edit Item")
                .font(.system(size: 18, weight: .bold))
                .foregroundColor(textPrimary)
                .padding(.top, 20)
            
            VStack(spacing: 12) {
                TextField("Name", text: $name)
                    .padding(10)
                    .background(bgSurface2)
                    .cornerRadius(8)
                    .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(bgOverlay))
                    .foregroundColor(textPrimary)
                
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Calories").font(.system(size: 10)).foregroundColor(textSecondary)
                        TextField("Calories", text: $calories)
                            .keyboardType(.numberPad)
                            .padding(10)
                            .background(bgSurface2)
                            .cornerRadius(8)
                            .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(bgOverlay))
                            .foregroundColor(textPrimary)
                    }
                    
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Protein (g)").font(.system(size: 10)).foregroundColor(textSecondary)
                        TextField("Protein", text: $protein)
                            .keyboardType(.decimalPad)
                            .padding(10)
                            .background(bgSurface2)
                            .cornerRadius(8)
                            .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(bgOverlay))
                            .foregroundColor(textPrimary)
                    }
                }
                
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Carbs (g)").font(.system(size: 10)).foregroundColor(textSecondary)
                        TextField("Carbs", text: $carbs)
                            .keyboardType(.decimalPad)
                            .padding(10)
                            .background(bgSurface2)
                            .cornerRadius(8)
                            .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(bgOverlay))
                            .foregroundColor(textPrimary)
                    }
                    
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Fat (g)").font(.system(size: 10)).foregroundColor(textSecondary)
                        TextField("Fat", text: $fat)
                            .keyboardType(.decimalPad)
                            .padding(10)
                            .background(bgSurface2)
                            .cornerRadius(8)
                            .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(bgOverlay))
                            .foregroundColor(textPrimary)
                    }
                }
            }
            .padding(.horizontal, 20)
            
            HStack(spacing: 12) {
                Button(action: onDismiss) {
                    Text("Cancel")
                        .font(.system(size: 15))
                        .foregroundColor(textSecondary)
                        .frame(maxWidth: .infinity)
                        .frame(height: 44)
                        .background(bgSurface)
                        .cornerRadius(10)
                        .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(bgOverlay))
                }
                .buttonStyle(.plain)
                
                Button {
                    let finalItem = FoodAnalysis(
                        id: item.id,
                        name: name,
                        calories: Int(calories) ?? item.calories,
                        protein: Double(protein) ?? item.protein,
                        carbs: Double(carbs) ?? item.carbs,
                        fat: Double(fat) ?? item.fat,
                        emoji: item.emoji,
                        sugar: item.sugar,
                        fiber: item.fiber,
                        sodium: item.sodium,
                        servingSizeGrams: item.servingSizeGrams,
                        confidence: item.confidence,
                        capturedImage: item.capturedImage,
                        widthCm: item.widthCm,
                        heightCm: item.heightCm
                    )
                    onSave(finalItem)
                } label: {
                    Text("Save Changes")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(bgBase)
                        .frame(maxWidth: .infinity)
                        .frame(height: 44)
                        .background(cyanAccent)
                        .cornerRadius(10)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
        }
        .background(bgBase)
    }
}

private struct MacroCell: View {
    let label: String
    let value: String
    let icon: String?

    var body: some View {
        VStack(spacing: 4) {
            if let icon { Text(icon).font(.system(size: 16)) }
            Text(label)
                .font(.system(size: 11))
                .foregroundColor(textSecondary)
            Text(value)
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(textPrimary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 14)
    }
}
