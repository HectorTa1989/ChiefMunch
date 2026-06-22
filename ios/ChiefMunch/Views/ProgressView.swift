// ProgressView.swift
// ChiefMunch — Progress & Insights screen
// Design: progress_and_insights stitch (Obsidian Cyan)

import SwiftUI

struct ProgressInsightsView: View {
    @Environment(WeightStore.self)   private var weightStore
    @Environment(BodyFatStore.self)  private var bodyFatStore
    @Environment(ProfileStore.self)  private var profileStore
    @Environment(FoodStore.self)     private var foodStore
    @AppStorage("useMetric")         private var useMetric = true

    @State private var selectedRange: ProgressTimeRange = .m1
    @State private var showLogWeight = false
    @State private var showLogBodyFat = false
    @State private var showWeightHistory = false
    @State private var newWeightStr = ""
    @State private var newBodyFatStr = ""

    private var profile: UserProfile? { profileStore.profile }

    // Weight data for selected range
    private var cutoffDate: Date {
        let cal = Calendar.current
        return switch selectedRange {
        case .w1:  cal.date(byAdding: .day,   value: -7,   to: .now)!
        case .m1:  cal.date(byAdding: .month, value: -1,   to: .now)!
        case .m3:  cal.date(byAdding: .month, value: -3,   to: .now)!
        case .all: cal.date(byAdding: .year,  value: -10,  to: .now)!
        }
    }

    private var filteredWeightEntries: [WeightEntry] {
        weightStore.entries(after: cutoffDate)
    }

    private var weightDataPoints: [Double] {
        filteredWeightEntries.map { useMetric ? $0.weightKg : $0.weightLbs }
    }

    private var weightXLabels: [String] {
        guard !filteredWeightEntries.isEmpty else { return [] }
        let fmt = DateFormatter(); fmt.dateFormat = "MMM d"
        let entries = filteredWeightEntries
        let indices = [0, entries.count / 2, entries.count - 1].uniqued()
        return indices.map { fmt.string(from: entries[$0].date) }
    }

    private var currentWeightStr: String {
        guard let w = weightStore.latest else { return "--" }
        return useMetric ? String(format: "%.1f kg", w.weightKg) : String(format: "%.1f lb", w.weightLbs)
    }

    private var goalWeightStr: String {
        guard let g = profile?.goalWeightKg else { return "--" }
        return useMetric ? String(format: "%.1f kg", g) : String(format: "%.1f lb", g * 2.20462)
    }

    private var calorieData: [Int] {
        let days: Int = switch selectedRange {
        case .w1: 7; case .m1: 30; case .m3: 90; case .all: 180
        }
        return (0..<days).map { offset in
            let day = Calendar.current.date(byAdding: .day, value: -offset, to: .now)!
            return foodStore.calories(for: day)
        }.reversed()
    }

    private var calorieAvg: Int {
        let nonzero = calorieData.filter { $0 > 0 }
        return nonzero.isEmpty ? 0 : nonzero.reduce(0, +) / nonzero.count
    }

    var body: some View {
        ZStack { Color(hex: 0x09090B).ignoresSafeArea()
            ScrollView {
                VStack(spacing: 0) {
                    // Header
                    Text("Progress & Insights")
                        .font(.system(size: 24, weight: .black))
                        .foregroundColor(Color(hex: 0xFAFAFA))
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 20)
                        .padding(.top, 56)
                        .padding(.bottom, 16)

                    // Time range picker
                    TimeRangePicker(selected: $selectedRange)

                    Spacer().frame(height: 16)

                    // Weight card
                    WeightChartCard(
                        dataPoints:    weightDataPoints,
                        xLabels:       weightXLabels,
                        currentWeight: currentWeightStr,
                        goalWeight:    goalWeightStr,
                        entryCount:    weightStore.entries.count,
                        unit:          useMetric ? "kg" : "lb",
                        onLogWeight:   { showLogWeight = true },
                        onTapHistory:  { showWeightHistory = true }
                    )

                    Spacer().frame(height: 12)

                    // Calories card
                    CalorieBarChartCard(
                        data: calorieData,
                        avg:  calorieAvg,
                        goal: profile?.effectiveCalories ?? 2000
                    )

                    Spacer().frame(height: 100)
                }
            }
        }
        .sheet(isPresented: $showLogWeight) {
            LogWeightSheet(useMetric: useMetric) { kg in
                weightStore.add(WeightEntry(weightKg: kg))
            }
        }
        .sheet(isPresented: $showWeightHistory) {
            WeightHistorySheet(useMetric: useMetric)
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Log Weight Sheet
// ─────────────────────────────────────────────────────────────

private struct LogWeightSheet: View {
    let useMetric: Bool
    let onSave: (Double) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var wholeNumber = 70
    @State private var tenthNumber = 0

    private var valueKg: Double {
        let val = Double(wholeNumber) + Double(tenthNumber) / 10.0
        return useMetric ? val : val * 0.453592
    }

    var body: some View {
        VStack(spacing: 24) {
            Text("Log Weight")
                .font(.system(size: 20, weight: .bold))
                .foregroundColor(Color(hex: 0xFAFAFA))
                .padding(.top, 24)

            HStack(spacing: 8) {
                Picker("", selection: $wholeNumber) {
                    ForEach(useMetric ? 30...250 : 66...550, id: \.self) {
                        Text("\($0)").foregroundColor(Color(hex: 0xFAFAFA)).tag($0)
                    }
                }
                .pickerStyle(.wheel).frame(width: 90, height: 150).colorScheme(.dark)

                Text(".").font(.system(size: 24, weight: .bold)).foregroundColor(Color(hex: 0xFAFAFA))

                Picker("", selection: $tenthNumber) {
                    ForEach(0...9, id: \.self) {
                        Text("\($0)").foregroundColor(Color(hex: 0xFAFAFA)).tag($0)
                    }
                }
                .pickerStyle(.wheel).frame(width: 60, height: 150).colorScheme(.dark)

                Text(useMetric ? "kg" : "lbs")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(Color(hex: 0xA1A1AA))
            }

            Button {
                onSave(valueKg)
                dismiss()
            } label: {
                Text("Save Weight")
                    .font(.system(size: 17, weight: .bold)).foregroundColor(Color(hex: 0x09090B))
                    .frame(maxWidth: .infinity).frame(height: 52)
                    .background(Color(hex: 0x00D4D4)).clipShape(Capsule())
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 32)
        }
        .background(Color(hex: 0x0C0C0F))
        .presentationDetents([.medium])
    }
}

private struct WeightHistorySheet: View {
    @Environment(WeightStore.self) private var weightStore
    let useMetric: Bool
    @Environment(\.dismiss) private var dismiss

    private var sortedEntries: [WeightEntry] {
        weightStore.entries.sorted(by: { $0.date > $1.date })
    }

    private func formatDate(_ date: Date) -> String {
        let fmt = DateFormatter()
        fmt.dateStyle = .medium
        fmt.timeStyle = .short
        return fmt.string(from: date)
    }

    var body: some View {
        NavigationStack {
            ZStack {
                Color(hex: 0x09090B).ignoresSafeArea()
                
                if sortedEntries.isEmpty {
                    Text("No weight entries yet")
                        .foregroundColor(Color(hex: 0x52525B))
                        .font(.system(size: 16))
                } else {
                    List {
                        ForEach(sortedEntries) { entry in
                            HStack {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(useMetric ? String(format: "%.1f kg", entry.weightKg) : String(format: "%.1f lb", entry.weightLbs))
                                        .font(.system(size: 16, weight: .bold))
                                        .foregroundColor(Color(hex: 0xFAFAFA))
                                    Text(formatDate(entry.date))
                                        .font(.system(size: 12))
                                        .foregroundColor(Color(hex: 0xA1A1AA))
                                }
                                Spacer()
                                Button {
                                    weightStore.delete(entry)
                                } label: {
                                    Image(systemName: "trash")
                                        .foregroundColor(.red)
                                }
                                .buttonStyle(.plain)
                            }
                            .listRowBackground(Color(hex: 0x0C0C0F))
                            .listRowSeparatorTint(Color(hex: 0x27272A))
                        }
                        .onDelete { indexSet in
                            for index in indexSet {
                                let entry = sortedEntries[index]
                                weightStore.delete(entry)
                            }
                        }
                    }
                    .scrollContentBackground(.hidden)
                    .background(Color(hex: 0x09090B))
                }
            }
            .navigationTitle("Weight History")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(Color(hex: 0x0C0C0F), for: .navigationBar)
            .toolbarColorScheme(.dark, for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Done") {
                        dismiss()
                    }
                    .foregroundColor(Color(hex: 0x00D4D4))
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

private extension Array where Element: Hashable {
    func uniqued() -> [Element] {
        var seen = Set<Element>()
        return filter { seen.insert($0).inserted }
    }
}
