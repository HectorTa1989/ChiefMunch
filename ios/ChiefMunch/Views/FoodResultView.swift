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
    let result: FoodAnalysis
    let mealType: MealType
    @State private var portionMultiplier: Double = 1.0
    let onLog: (FoodAnalysis, Double) -> Void
    @Environment(\.dismiss) private var dismiss

    private var scaledCalories: Int { Int(Double(result.calories) * portionMultiplier) }
    private var scaledProtein:  Int { Int(Double(result.protein)  * portionMultiplier) }
    private var scaledCarbs:    Int { Int(Double(result.carbs)    * portionMultiplier) }
    private var scaledFat:      Int { Int(Double(result.fat)      * portionMultiplier) }

    var body: some View {
        NavigationStack {
            ZStack {
                bgBase.ignoresSafeArea()

                VStack(spacing: 0) {
                    // ── Food photo
                    if let img = result.capturedImage {
                        Image(uiImage: img)
                            .resizable()
                            .scaledToFill()
                            .frame(maxWidth: .infinity)
                            .frame(height: 260)
                            .clipped()
                    } else {
                        Rectangle()
                            .fill(bgSurface2)
                            .frame(maxWidth: .infinity, maxHeight: 180)
                    }

                    ScrollView {
                        VStack(spacing: 12) {
                            // ── Name + portion slider card
                            VStack(alignment: .leading, spacing: 14) {
                                Text(result.name)
                                    .font(.system(size: 22, weight: .bold))
                                    .foregroundColor(textPrimary)

                                HStack {
                                    Button {
                                        portionMultiplier = max(0.25, portionMultiplier - 0.25)
                                    } label: {
                                        Image(systemName: "minus.circle")
                                            .font(.system(size: 22))
                                            .foregroundColor(cyanAccent)
                                    }

                                    Text(portionLabel)
                                        .font(.system(size: 16, weight: .semibold))
                                        .foregroundColor(textPrimary)
                                        .frame(maxWidth: .infinity)

                                    Button {
                                        portionMultiplier = min(5.0, portionMultiplier + 0.25)
                                    } label: {
                                        Image(systemName: "plus.circle")
                                            .font(.system(size: 22))
                                            .foregroundColor(cyanAccent)
                                    }
                                }

                                Slider(
                                    value: $portionMultiplier,
                                    in: 0.25...3.0,
                                    step: 0.25
                                )
                                .tint(cyanAccent)

                                Text("Portion Size")
                                    .font(.system(size: 12))
                                    .foregroundColor(textMuted)
                                    .frame(maxWidth: .infinity, alignment: .center)
                            }
                            .padding(16)
                            .background(bgSurface)
                            .cornerRadius(14)
                            .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(bgOverlay, lineWidth: 1))
                            .padding(.horizontal, 16)

                            // ── Macro grid card
                            HStack(spacing: 0) {
                                MacroCell(label: "Calories", value: "\(scaledCalories)", icon: nil)
                                Divider().background(bgOverlay)
                                MacroCell(label: "Protein",  value: "\(scaledProtein)g",  icon: "🥩")
                                Divider().background(bgOverlay)
                                MacroCell(label: "Carbs",    value: "\(scaledCarbs)g",    icon: "🍞")
                                Divider().background(bgOverlay)
                                MacroCell(label: "Fat",      value: "\(scaledFat)g",      icon: "💧")
                            }
                            .background(bgSurface)
                            .cornerRadius(14)
                            .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(bgOverlay, lineWidth: 1))
                            .padding(.horizontal, 16)

                            Spacer(minLength: 20)

                            // ── Log Meal button (full-width pill)
                            Button {
                                onLog(result, portionMultiplier)
                                dismiss()
                            } label: {
                                Text("Log Meal")
                                    .font(.system(size: 18, weight: .bold))
                                    .foregroundColor(bgBase)
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 56)
                                    .background(cyanAccent)
                                    .clipShape(Capsule())
                            }
                            .padding(.horizontal, 16)
                            .padding(.bottom, 40)
                        }
                        .padding(.top, 16)
                    }
                }
            }
            .navigationTitle("Review and Log Food")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(bgSurface, for: .navigationBar)
            .toolbarColorScheme(.dark, for: .navigationBar)
        }
    }

    private var portionLabel: String {
        if portionMultiplier == 1.0 { return "1 Serving" }
        return String(format: "%.2g× Serving", portionMultiplier)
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
