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
    var rebalancedMessage: String = ""
    var isRebalanced: Bool = false
    var isOver: Bool = false
    let onTap: (() -> Void)?

    private var remaining: Int { max(0, goal - consumed) }
    private var progress: CGFloat { goal > 0 ? CGFloat(consumed) / CGFloat(goal) : 0 }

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

    var body: some View {
        HStack(spacing: 0) {
            MacroRingCell(label: "Protein", amount: protein, goal: proteinGoal, unit: "g")
            MacroRingCell(label: "Carbs",   amount: carbs,   goal: carbsGoal,   unit: "g")
            MacroRingCell(label: "Fats",    amount: fat,     goal: fatGoal,     unit: "g")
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
    let onBarcode: () -> Void
    let onVoice: () -> Void
    let onManual: () -> Void
    let onRecent: () -> Void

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
                LogOptionRow(icon: "camera.fill",    label: "AI Photo Scanner", action: onPhotoScan)
                Divider().background(bgOverlay)
                LogOptionRow(icon: "barcode.viewfinder", label: "Barcode Scan",   action: onBarcode)
                Divider().background(bgOverlay)
                LogOptionRow(icon: "mic.fill",       label: "Voice Entry",      action: onVoice)
                Divider().background(bgOverlay)
                LogOptionRow(icon: "magnifyingglass",label: "Manual Search",    action: onManual)
                Divider().background(bgOverlay)
                LogOptionRow(icon: "fork.knife",     label: "Recent Meals",     action: onRecent)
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
