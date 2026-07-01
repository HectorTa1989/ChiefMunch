// HomeComponents.swift
// ChiefMunch — Home screen components
// Design: Obsidian Cyan (stitch fud_ai_dashboard_alternative_1)

import SwiftUI

// ─────────────────────────────────────────────────────────────
// Design tokens (inline — driven by AppColors / AppThemeColor)
// ─────────────────────────────────────────────────────────────
private let cyanAccent   = Color(hex: 0x00D4D4)
private let cyanGlow     = Color(hex: 0x00FFFF)
private let bgBase       = Color(hex: 0x09090B)
private let bgSurface    = Color(hex: 0x0C0C0F)
private let bgSurface2   = Color(hex: 0x141418)
private let bgSurface3   = Color(hex: 0x1A1A1F)
private let bgOverlay    = Color(hex: 0x27272A)
private let textPrimary  = Color(hex: 0xFAFAFA)
private let textSecondary = Color(hex: 0xA1A1AA)
private let textMuted    = Color(hex: 0x52525B)

// ─────────────────────────────────────────────────────────────
// MARK: - Week Strip
// Matches stitch: selected day = filled cyan circle with glow
// ─────────────────────────────────────────────────────────────

struct WeekEnergyStrip: View {
    @Binding var selectedDate: Date
    let caloriesForDate: (Date) -> Int
    let calorieGoal: Int

    private let calendar = Calendar.current
    private var weekDates: [Date] {
        let today = calendar.startOfDay(for: .now)
        let weekday = calendar.component(.weekday, from: today)
        let daysBack = (weekday - calendar.firstWeekday + 7) % 7
        let monday = calendar.date(byAdding: .day, value: -daysBack, to: today)!
        return (0..<7).map { calendar.date(byAdding: .day, value: $0, to: monday)! }
    }

    var body: some View {
        HStack(spacing: 0) {
            ForEach(weekDates, id: \.self) { date in
                DayCell(
                    date: date,
                    isSelected: calendar.isDate(date, inSameDayAs: selectedDate),
                    isToday: calendar.isDateInToday(date),
                    onTap: { selectedDate = date }
                )
                .frame(maxWidth: .infinity)
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 8)
    }
}

private struct DayCell: View {
    let date: Date
    let isSelected: Bool
    let isToday: Bool
    let onTap: () -> Void

    private let cal = Calendar.current
    private var dayLetter: String {
        date.formatted(.dateTime.weekday(.narrow))
    }
    private var dayNum: Int { cal.component(.day, from: date) }

    var body: some View {
        Button(action: onTap) {
            VStack(spacing: 4) {
                Text(dayLetter)
                    .font(.system(size: 11, weight: .medium))
                    .foregroundColor(isSelected || isToday ? cyanAccent : textMuted)

                ZStack {
                    if isSelected {
                        Circle()
                            .fill(cyanAccent)
                            .frame(width: 32, height: 32)
                            .shadow(color: cyanGlow.opacity(0.5), radius: 6)
                    } else if isToday {
                        Circle()
                            .strokeBorder(cyanAccent, lineWidth: 1.5)
                            .frame(width: 32, height: 32)
                    }

                    Text("\(dayNum)")
                        .font(.system(size: 14, weight: isSelected ? .bold : .medium))
                        .foregroundColor(isSelected ? bgBase : (isToday ? cyanAccent : textPrimary))
                }
            }
            .padding(.vertical, 6)
            .background(isSelected ? cyanAccent.opacity(0.12) : Color.clear)
            .cornerRadius(10)
        }
        .buttonStyle(.plain)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Calorie Card
// Large number, cyan progress bar, remaining text
// ─────────────────────────────────────────────────────────────

struct CalorieCard: View {
    let consumed: Int
    let goal: Int
    var exercise: Int = 0
    var rebalancedMessage: String = ""
    var isRebalanced: Bool = false
    var isOver: Bool = false
    let onTap: (() -> Void)?

    private var remaining: Int { max(0, goal - consumed + exercise) }
    private var progress: CGFloat { goal > 0 ? CGFloat(max(0, consumed - exercise)) / CGFloat(goal) : 0 }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("Calories")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(textPrimary)
                if isRebalanced {
                    Text("Rebalanced")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(bgBase)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 2)
                        .background(isOver ? Color(hex: 0xF59E0B) : Color(hex: 0x10B981))
                        .cornerRadius(6)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 13))
                    .foregroundColor(textMuted)
            }

            Text("\(consumed)")
                .font(.system(size: 52, weight: .black))
                .foregroundColor(textPrimary)

            Text("of \(goal) kcal")
                .font(.system(size: 14, weight: .medium))
                .foregroundColor(textSecondary)

            if isRebalanced && !rebalancedMessage.isEmpty {
                Text(rebalancedMessage)
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(isOver ? Color(hex: 0xF59E0B) : Color(hex: 0x10B981))
                    .padding(.vertical, 2)
            }

            // Progress bar
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(bgSurface3)
                        .frame(height: 10)
                    Capsule()
                        .fill(LinearGradient(
                            colors: isOver ? [Color(hex: 0xF59E0B), Color(hex: 0xFBBF24)] : [cyanAccent, cyanGlow],
                            startPoint: .leading,
                            endPoint: .trailing
                        ))
                        .frame(width: geo.size.width * min(progress, 1), height: 10)
                }
            }
            .frame(height: 10)

            HStack(spacing: 4) {
                Text("\(remaining) kcal")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(textPrimary)
                Text("Remaining")
                    .font(.system(size: 14))
                    .foregroundColor(textSecondary)
            }
        }
        .padding(20)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .strokeBorder(bgOverlay, lineWidth: 1)
        )
        .onTapGesture { onTap?() }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Macro Rings Row
// 3 circular progress rings side-by-side with cyan glow
// ─────────────────────────────────────────────────────────────

struct MacroRingsRow: View {
    let protein: Int; let proteinGoal: Int
    let carbs: Int;   let carbsGoal: Int
    let fat: Int;     let fatGoal: Int
    var fiber: Double = 0.0
    var fiberGoal: Int = 28

    var body: some View {
        VStack(spacing: 14) {
            HStack(spacing: 0) {
                MacroRingCell(label: "Protein", amount: protein, goal: proteinGoal, unit: "g")
                MacroRingCell(label: "Carbs",   amount: carbs,   goal: carbsGoal,   unit: "g")
                MacroRingCell(label: "Fats",    amount: fat,     goal: fatGoal,     unit: "g")
            }
            // Fiber progress bar
            VStack(spacing: 4) {
                HStack {
                    Text("Fiber").font(.system(size: 12, weight: .medium)).foregroundColor(textSecondary)
                    Spacer()
                    Text("\(String(format: "%g", fiber))g / \(fiberGoal)g")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(fiber >= Double(fiberGoal) ? cyanAccent : textMuted)
                }
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        RoundedRectangle(cornerRadius: 3).fill(bgOverlay).frame(height: 6)
                        RoundedRectangle(cornerRadius: 3).fill(cyanAccent)
                            .frame(width: geo.size.width * min(1.0, CGFloat(fiber) / CGFloat(fiberGoal)), height: 6)
                    }
                }.frame(height: 6)
            }
            .padding(.horizontal, 12)
        }
        .padding(.vertical, 20)
        .padding(.horizontal, 8)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(
            RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay, lineWidth: 1)
        )
    }
}

struct MacroRingCell: View {
    let label: String
    let amount: Int
    let goal: Int
    let unit: String

    private var fraction: CGFloat {
        goal > 0 ? CGFloat(amount) / CGFloat(goal) : 0
    }
    private var pct: Int { Int(fraction * 100) }

    var body: some View {
        VStack(spacing: 8) {
            ZStack {
                Circle()
                    .stroke(bgSurface3, lineWidth: 7)
                    .frame(width: 80, height: 80)

                Circle()
                    .trim(from: 0, to: min(fraction, 1))
                    .stroke(
                        AngularGradient(
                            colors: [cyanAccent, cyanGlow],
                            center: .center
                        ),
                        style: StrokeStyle(lineWidth: 7, lineCap: .round)
                    )
                    .frame(width: 80, height: 80)
                    .rotationEffect(.degrees(-90))
                    .shadow(color: cyanAccent.opacity(0.4), radius: 4)

                Text("\(pct)%")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(textPrimary)
            }

            Text(label)
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(textPrimary)

            Text("\(amount)/\(goal)\(unit)")
                .font(.system(size: 11))
                .foregroundColor(textSecondary)

            Text("\(max(0, goal - amount))\(unit) remaining")
                .font(.system(size: 10))
                .foregroundColor(textMuted)
        }
        .frame(maxWidth: .infinity)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Meal Section (Daily Food Log History design)
// ─────────────────────────────────────────────────────────────

struct MealSectionView: View {
    let title: String
    let totalCalories: Int
    let entries: [FoodLogRow]
    let onAdd: () -> Void
    let onEntryTap: (FoodLogRow) -> Void

    var body: some View {
        VStack(spacing: 0) {
            // Header
            HStack {
                Text(title)
                    .font(.system(size: 17, weight: .bold))
                    .foregroundColor(cyanAccent)
                Spacer()
                if totalCalories > 0 {
                    Text("Total: \(totalCalories) kcal")
                        .font(.system(size: 12))
                        .foregroundColor(cyanAccent)
                }
                Button(action: onAdd) {
                    Image(systemName: "plus")
                        .foregroundColor(cyanAccent)
                        .font(.system(size: 16, weight: .semibold))
                }
                .padding(.leading, 8)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)

            Divider().background(bgOverlay)

            // Entries
            if entries.isEmpty {
                Text("Tap + to log \(title.lowercased())")
                    .font(.system(size: 13))
                    .foregroundColor(textMuted)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                    .frame(maxWidth: .infinity, alignment: .leading)
            } else {
                ForEach(entries) { entry in
                    FoodEntryRowView(entry: entry, onTap: { onEntryTap(entry) })
                    if entry.id != entries.last?.id {
                        Divider().background(bgOverlay).padding(.leading, 16)
                    }
                }
            }
        }
        .background(bgSurface)
        .cornerRadius(14)
        .overlay(
            RoundedRectangle(cornerRadius: 14).strokeBorder(bgOverlay, lineWidth: 1)
        )
    }
}

struct FoodLogRow: Identifiable {
    let id: String
    let name: String
    let serving: String
    let calories: Int
    let protein: Int
    let carbs: Int
    let fat: Int
}

private struct FoodEntryRowView: View {
    let entry: FoodLogRow
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(entry.name)
                        .font(.system(size: 15, weight: .medium))
                        .foregroundColor(textPrimary)
                    Text("P: \(entry.protein)g · C: \(entry.carbs)g · F: \(entry.fat)g")
                        .font(.system(size: 12))
                        .foregroundColor(textSecondary)
                }
                Spacer()
                Text("\(entry.calories) kcal")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(cyanAccent)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
        }
        .buttonStyle(.plain)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Log Food Sheet (log_food_options_1 design)
// Bottom sheet with cyan circular icons
// ─────────────────────────────────────────────────────────────

struct LogFoodSheet: View {
    let onDismiss: () -> Void
    let onPhotoScan: () -> Void
    var onGallery: (() -> Void)? = nil
    let onBarcode: () -> Void
    let onVoice: () -> Void
    let onManual: () -> Void
    let onRecent: () -> Void
    let onQuickAdd: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            // Sheet handle
            Capsule()
                .fill(bgOverlay)
                .frame(width: 40, height: 4)
                .padding(.top, 12)
                .padding(.bottom, 8)

            Text("ChiefMunch Log Food")
                .font(.system(size: 18, weight: .bold))
                .foregroundColor(cyanAccent)
                .padding(.bottom, 16)

            VStack(spacing: 0) {
                LogOptionRow(icon: "camera.fill",       label: "AI Photo Scanner",    action: onPhotoScan)
                Divider().background(bgOverlay)
                LogOptionRow(icon: "photo.on.rectangle",label: "Photo from Gallery",  action: onGallery ?? {})
                Divider().background(bgOverlay)
                LogOptionRow(icon: "barcode.viewfinder", label: "Barcode Scan",        action: onBarcode)
                Divider().background(bgOverlay)
                LogOptionRow(icon: "mic.fill",          label: "Voice Entry",          action: onVoice)
                Divider().background(bgOverlay)
                LogOptionRow(icon: "magnifyingglass",   label: "Manual Search",        action: onManual)
                Divider().background(bgOverlay)
                LogOptionRow(icon: "plus.circle.fill",  label: "Quick Add",            action: onQuickAdd)
                Divider().background(bgOverlay)
                LogOptionRow(icon: "fork.knife",        label: "Recent Meals",         action: onRecent)
            }
            .background(bgSurface)
            .cornerRadius(16)
            .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay, lineWidth: 1))
            .padding(.horizontal, 16)

            Button("Close") { onDismiss() }
                .font(.system(size: 16))
                .foregroundColor(cyanAccent)
                .padding(.vertical, 20)
        }
        .background(bgBase)
        .ignoresSafeArea(edges: .bottom)
    }
}

private struct LogOptionRow: View {
    let icon: String
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 16) {
                ZStack {
                    Circle().fill(cyanAccent).frame(width: 44, height: 44)
                    Image(systemName: icon)
                        .foregroundColor(bgBase)
                        .font(.system(size: 18, weight: .semibold))
                }
                Text(label)
                    .font(.system(size: 16, weight: .medium))
                    .foregroundColor(textPrimary)
                Spacer()
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
        }
        .buttonStyle(.plain)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - WaterTrackCard
// ─────────────────────────────────────────────────────────────

struct WaterTrackCard: View {
    let todayMl: Int
    let onAdd: (Int) -> Void

    private let goalMl = 2000
    private var progress: Double {
        Double(todayMl) / Double(goalMl)
    }

    var body: some View {
        VStack(spacing: 12) {
            HStack {
                Text("💧 Water")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(textPrimary)
                Spacer()
            }

            HStack(spacing: 12) {
                // Visual glass progression
                ZStack(alignment: .bottom) {
                    RoundedRectangle(cornerRadius: 6)
                        .stroke(cyanAccent.opacity(0.3), lineWidth: 2)
                        .frame(width: 30, height: 50)
                    
                    RoundedRectangle(cornerRadius: 4)
                        .fill(cyanAccent.opacity(0.7))
                        .frame(width: 26, height: CGFloat(min(progress, 1.0) * 46))
                        .padding(2)
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text("\(todayMl) ml")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(textPrimary)
                    Text("Goal: 2000 ml")
                        .font(.system(size: 11))
                        .foregroundColor(textSecondary)
                }
                Spacer()
            }
            .padding(.vertical, 4)

            HStack(spacing: 8) {
                Button {
                    onAdd(250)
                } label: {
                    Text("+250ml")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(bgBase)
                        .frame(maxWidth: .infinity)
                        .frame(height: 28)
                        .background(cyanAccent)
                        .cornerRadius(6)
                }
                .buttonStyle(.plain)

                Button {
                    onAdd(500)
                } label: {
                    Text("+500ml")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(bgBase)
                        .frame(maxWidth: .infinity)
                        .frame(height: 28)
                        .background(cyanAccent)
                        .cornerRadius(6)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(14)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay, lineWidth: 1))
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - WeightTrackCard
// ─────────────────────────────────────────────────────────────

struct WeightTrackCard: View {
    let latestWeight: Double?
    let useMetric: Bool
    let onLogClick: () -> Void

    private var weightDisplay: String {
        guard let w = latestWeight else { return "--" }
        if useMetric {
            return String(format: "%.1f kg", w)
        } else {
            return String(format: "%.1f lbs", w * 2.20462)
        }
    }

    var body: some View {
        VStack(spacing: 12) {
            HStack {
                Text("⚖️ Weight")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(textPrimary)
                Spacer()
            }

            HStack(spacing: 12) {
                ZStack {
                    Circle()
                        .fill(cyanAccent.opacity(0.1))
                        .frame(width: 40, height: 40)
                    Image(systemName: "scalemass.fill")
                        .font(.system(size: 18))
                        .foregroundColor(cyanAccent)
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text(weightDisplay)
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(textPrimary)
                    Text("Latest Log")
                        .font(.system(size: 11))
                        .foregroundColor(textSecondary)
                }
                Spacer()
            }
            .padding(.vertical, 9)

            Button(action: onLogClick) {
                Text("Log Weight")
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(cyanAccent)
                    .frame(maxWidth: .infinity)
                    .frame(height: 28)
                    .background(bgSurface2)
                    .cornerRadius(6)
                    .overlay(RoundedRectangle(cornerRadius: 6).strokeBorder(bgOverlay, lineWidth: 1))
            }
            .buttonStyle(.plain)
        }
        .padding(14)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay, lineWidth: 1))
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - WeightSliderDialog
// ─────────────────────────────────────────────────────────────

struct WeightSliderDialog: View {
    let currentWeight: Double // always passed in kg
    let useMetric: Bool
    let onSave: (Double) -> Void
    let onDismiss: () -> Void

    @State private var sliderValue: Double

    init(currentWeight: Double, useMetric: Bool, onSave: @escaping (Double) -> Void, onDismiss: @escaping () -> Void) {
        self.useMetric = useMetric
        self.onSave = onSave
        self.onDismiss = onDismiss
        
        let initialVal = useMetric ? currentWeight : (currentWeight * 2.20462)
        self._sliderValue = State(initialValue: initialVal)
    }

    private var displayValueString: String {
        if useMetric {
            return String(format: "%.1f kg", sliderValue)
        } else {
            return String(format: "%.1f lbs", sliderValue)
        }
    }

    var body: some View {
        VStack(spacing: 24) {
            Text("Log Body Weight")
                .font(.system(size: 20, weight: .bold))
                .foregroundColor(textPrimary)
                .padding(.top, 24)

            VStack(spacing: 12) {
                Text(displayValueString)
                    .font(.system(size: 36, weight: .black))
                    .foregroundColor(cyanAccent)
                
                Slider(
                    value: $sliderValue,
                    in: useMetric ? 40.0...180.0 : 90.0...400.0,
                    step: 0.1
                )
                .tint(cyanAccent)
                .padding(.horizontal, 24)

                Text(useMetric ? "Slide to adjust weight (kg)" : "Slide to adjust weight (lbs)")
                    .font(.system(size: 12))
                    .foregroundColor(textSecondary)
            }
            .padding(.vertical, 16)
            .background(bgSurface)
            .cornerRadius(16)
            .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
            .padding(.horizontal, 24)

            VStack(spacing: 12) {
                Button {
                    let savedWeightKg = useMetric ? sliderValue : (sliderValue / 2.20462)
                    onSave(savedWeightKg)
                } label: {
                    Text("Save Weight")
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
// MARK: - Health Score Card
// ─────────────────────────────────────────────────────────────

struct HealthScoreCard: View {
    let score: Int
    let grade: String

    private var gradeColor: Color {
        switch grade {
        case "A": return Color(hex: 0x4ECDC4)
        case "B": return Color(hex: 0x00D4D4)
        case "C": return Color(hex: 0xFFC857)
        case "D": return Color(hex: 0xFF6B35)
        default:  return Color(hex: 0xEE4B6A)
        }
    }

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                Text("Daily Health Score")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(textSecondary)
                Text("\(score) / 100")
                    .font(.system(size: 22, weight: .black))
                    .foregroundColor(textPrimary)
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        RoundedRectangle(cornerRadius: 3).fill(bgOverlay).frame(height: 6)
                        RoundedRectangle(cornerRadius: 3).fill(gradeColor)
                            .frame(width: geo.size.width * min(1.0, CGFloat(score) / 100.0), height: 6)
                            .animation(.easeInOut(duration: 0.8), value: score)
                    }
                }
                .frame(width: 180, height: 6)
            }
            Spacer()
            ZStack {
                Circle().fill(gradeColor.opacity(0.15)).frame(width: 56, height: 56)
                Text(grade)
                    .font(.system(size: 24, weight: .black))
                    .foregroundColor(gradeColor)
            }
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 14)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay, lineWidth: 1))
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Exercise Quick Card (home dashboard widget)
// ─────────────────────────────────────────────────────────────

struct ExerciseQuickCard: View {
    let caloriesBurned: Int
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Image(systemName: "dumbbell.fill")
                        .foregroundColor(Color(hex: 0x00D4D4))
                        .font(.system(size: 16))
                    Text("Exercise")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(Color(hex: 0xA1A1AA))
                    Spacer()
                }
                if caloriesBurned > 0 {
                    Text("-\(caloriesBurned) kcal")
                        .font(.system(size: 20, weight: .black))
                        .foregroundColor(Color(hex: 0x00D4D4))
                    Text("burned today")
                        .font(.system(size: 11))
                        .foregroundColor(Color(hex: 0x52525B))
                } else {
                    Text("Log workout")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(Color(hex: 0x52525B))
                    Text("Tap to add")
                        .font(.system(size: 11))
                        .foregroundColor(Color(hex: 0x52525B))
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color(hex: 0x0C0C0F))
            .cornerRadius(16)
            .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(Color(hex: 0x27272A), lineWidth: 1))
        }
        .buttonStyle(.plain)
    }
}

