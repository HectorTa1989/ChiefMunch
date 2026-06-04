// OnboardingView.swift
// ChiefMunch
// Rebranded from fud-ai OnboardingView (MIT). Full multi-step onboarding preserved.

import SwiftUI
import HealthKit

private let cyan       = Color(hex: 0x00D4D4)
private let cyanGlow   = Color(hex: 0x00FFFF)
private let bgBase     = Color(hex: 0x09090B)
private let bgSurface  = Color(hex: 0x0C0C0F)
private let bgSurface2 = Color(hex: 0x141418)
private let bgSurface3 = Color(hex: 0x1A1A1F)
private let bgOverlay  = Color(hex: 0x27272A)
private let textPrimary   = Color(hex: 0xFAFAFA)
private let textSecondary = Color(hex: 0xA1A1AA)
private let textMuted     = Color(hex: 0x52525B)

struct OnboardingView: View {
    @Binding var hasCompletedOnboarding: Bool

    @Environment(NotificationManager.self) private var notificationManager
    @Environment(FoodStore.self)           private var foodStore
    @Environment(WeightStore.self)         private var weightStore
    @Environment(HealthKitManager.self)    private var healthKitManager
    @Environment(ProfileStore.self)        private var profileStore
    @Environment(StoreManager.self)        private var storeManager

    @AppStorage("useMetric") private var useMetric = false
    @State private var step = 0
    @State private var name = ""
    @State private var gender: Gender = .male
    @State private var isMetric = false
    @State private var heightFeet = 5
    @State private var heightInches = 9
    @State private var heightCm = 175
    @State private var weightKgWhole = 70;  @State private var weightKgTenth = 0
    @State private var weightLbsWhole = 154; @State private var weightLbsTenth = 0
    @State private var birthday = Calendar.current.date(byAdding: .year, value: -25, to: .now)!
    @State private var activityLevel: ActivityLevel = .moderate
    @State private var goal: WeightGoal = .maintain
    @State private var goalWeightKgWhole = 65; @State private var goalWeightKgTenth = 0
    @State private var goalWeightLbsWhole = 143; @State private var goalWeightLbsTenth = 0
    @State private var knowsBodyFat = false
    @State private var bodyFatPct = 20
    @State private var geminiKey = ""
    @State private var showPaywall = false

    private let totalSteps = 8
    private var pct: Double { Double(step) / Double(totalSteps - 1) }
    private func kg(_ whole: Int, _ tenth: Int) -> Double { Double(whole) + Double(tenth) / 10.0 }

    var body: some View {
        ZStack {
            bgBase.ignoresSafeArea()

            VStack(spacing: 0) {
                // Progress bar
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Rectangle().fill(bgSurface2).frame(height: 3)
                        Rectangle()
                            .fill(LinearGradient(colors: [cyan, cyanGlow], startPoint: .leading, endPoint: .trailing))
                            .frame(width: geo.size.width * pct, height: 3)
                            .animation(.easeInOut, value: step)
                    }
                }
                .frame(height: 3)

                // Step dots
                HStack(spacing: 6) {
                    ForEach(0..<totalSteps, id: \.self) { i in
                        Circle()
                            .fill(i <= step ? cyan : bgSurface2)
                            .frame(width: i == step ? 10 : 6, height: i == step ? 10 : 6)
                            .animation(.spring(), value: step)
                    }
                }
                .padding(.top, 12)

                // Page content
                TabView(selection: $step) {
                    WelcomePage(onNext: { step = 1 }).tag(0)
                    NameGenderPage(name: $name, gender: $gender, onNext: { step = 2 }, onBack: { step = 0 }).tag(1)
                    HeightPage(isMetric: $isMetric, heightFeet: $heightFeet, heightInches: $heightInches, heightCm: $heightCm, onNext: { step = 3 }, onBack: { step = 1 }).tag(2)
                    WeightPage(isMetric: $isMetric, kgWhole: $weightKgWhole, kgTenth: $weightKgTenth, lbsWhole: $weightLbsWhole, lbsTenth: $weightLbsTenth, birthday: $birthday, onNext: { step = 4 }, onBack: { step = 2 }).tag(3)
                    ActivityPage(activityLevel: $activityLevel, onNext: { step = 5 }, onBack: { step = 3 }).tag(4)
                    GoalPage(goal: $goal, kgWhole: $goalWeightKgWhole, kgTenth: $goalWeightKgTenth, lbsWhole: $goalWeightLbsWhole, lbsTenth: $goalWeightLbsTenth, isMetric: $isMetric, onNext: { step = 6 }, onBack: { step = 4 }).tag(5)
                    BodyFatPage(knowsBodyFat: $knowsBodyFat, bodyFatPct: $bodyFatPct, onNext: { step = 7 }, onBack: { step = 5 }).tag(6)
                    APIKeyPage(geminiKey: $geminiKey, onComplete: { finish() }, onSkip: { finish() }, onBack: { step = 6 }).tag(7)
                }
                .tabViewStyle(.page(indexDisplayMode: .never))
                .animation(.easeInOut(duration: 0.3), value: step)
            }
        }
        .sheet(isPresented: $showPaywall) { PaywallView() }
    }

    private func finish() {
        // Compute final height in cm
        let finalHeightCm: Double = isMetric ? Double(heightCm) : Double(heightFeet) * 30.48 + Double(heightInches) * 2.54
        let finalWeightKg: Double = isMetric ? kg(weightKgWhole, weightKgTenth) : kg(weightLbsWhole, weightLbsTenth) * 0.453592
        let finalGoalKg:   Double = isMetric ? kg(goalWeightKgWhole, goalWeightKgTenth) : kg(goalWeightLbsWhole, goalWeightLbsTenth) * 0.453592

        let profile = UserProfile(
            name:              name.isEmpty ? nil : name,
            gender:            gender,
            birthday:          birthday,
            heightCm:          finalHeightCm,
            weightKg:          finalWeightKg,
            activityLevel:     activityLevel,
            goal:              goal,
            bodyFatPercentage: knowsBodyFat ? Double(bodyFatPct) : nil,
            goalWeightKg:      finalGoalKg
        )
        profileStore.save(profile)
        Task { await weightStore.seedInitialWeightIfEmpty(weightKg: finalWeightKg) }

        if !geminiKey.isEmpty {
            AIProviderSettings.setAPIKey(geminiKey, for: .gemini)
            AIProviderSettings.currentProvider = .gemini
        }
        useMetric = isMetric
        hasCompletedOnboarding = true
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Individual pages
// ─────────────────────────────────────────────────────────────

private struct WelcomePage: View {
    let onNext: () -> Void
    var body: some View {
        VStack(spacing: 24) {
            Spacer()
            ZStack {
                RoundedRectangle(cornerRadius: 28, style: .continuous)
                    .fill(LinearGradient(colors: [cyan, cyanGlow], startPoint: .topLeading, endPoint: .bottomTrailing))
                    .frame(width: 100, height: 100)
                    .shadow(color: cyanGlow.opacity(0.4), radius: 16)
                Text("CM").font(.system(size: 40, weight: .black)).foregroundColor(bgBase)
            }
            Text("ChiefMunch").font(.system(size: 34, weight: .black)).foregroundColor(textPrimary)
            Text("AI-powered food & calorie tracking.\nSnap, scan, or speak your meals.")
                .font(.system(size: 17)).foregroundColor(textSecondary).multilineTextAlignment(.center)
            VStack(alignment: .leading, spacing: 12) {
                FeatureLine(icon: "camera.fill",      text: "AI photo analysis — snap any meal")
                FeatureLine(icon: "mic.fill",         text: "Voice food logging")
                FeatureLine(icon: "barcode.viewfinder", text: "Barcode scanner (Open Food Facts)")
                FeatureLine(icon: "bubble.left.fill", text: "Personal nutrition coach")
            }
            .padding(.horizontal, 32)
            Spacer()
            CTAButton("Get Started", action: onNext)
                .padding(.horizontal, 24)
                .padding(.bottom, 40)
        }
    }
}

private struct NameGenderPage: View {
    @Binding var name: String; @Binding var gender: Gender
    let onNext: () -> Void; let onBack: () -> Void
    var body: some View {
        OnboardingPageShell(title: "Your Profile", subtitle: "Personalises your calorie & macro goals.", onBack: onBack) {
            TextField("Name (optional)", text: $name)
                .onboardingField()
            VStack(alignment: .leading, spacing: 8) {
                Text("Gender").font(.system(size: 13, weight: .medium)).foregroundColor(textSecondary)
                HStack(spacing: 10) {
                    ForEach(Gender.allCases, id: \.self) { g in
                        SelectionPill(label: g.rawValue.capitalized, isSelected: gender == g) { gender = g }
                    }
                }
            }
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }
}

private struct HeightPage: View {
    @Binding var isMetric: Bool
    @Binding var heightFeet: Int; @Binding var heightInches: Int; @Binding var heightCm: Int
    let onNext: () -> Void; let onBack: () -> Void
    var body: some View {
        OnboardingPageShell(title: "Your Height", subtitle: "Used to calculate BMR.", onBack: onBack) {
            UnitToggle(isMetric: $isMetric)
            if isMetric {
                WheelPickerRow(label: "cm", value: $heightCm, range: 100...250)
            } else {
                HStack(spacing: 16) {
                    WheelPickerRow(label: "ft", value: $heightFeet, range: 3...8)
                    WheelPickerRow(label: "in", value: $heightInches, range: 0...11)
                }
            }
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }
}

private struct WeightPage: View {
    @Binding var isMetric: Bool
    @Binding var kgWhole: Int; @Binding var kgTenth: Int
    @Binding var lbsWhole: Int; @Binding var lbsTenth: Int
    @Binding var birthday: Date
    let onNext: () -> Void; let onBack: () -> Void
    var body: some View {
        OnboardingPageShell(title: "Weight & Age", subtitle: "Helps compute your daily calorie target.", onBack: onBack) {
            if isMetric {
                HStack(spacing: 8) {
                    WheelPickerRow(label: "kg", value: $kgWhole, range: 30...250)
                    WheelPickerRow(label: ".", value: $kgTenth, range: 0...9)
                }
            } else {
                HStack(spacing: 8) {
                    WheelPickerRow(label: "lbs", value: $lbsWhole, range: 66...550)
                    WheelPickerRow(label: ".", value: $lbsTenth, range: 0...9)
                }
            }
            DatePicker("Birthday", selection: $birthday, displayedComponents: .date)
                .datePickerStyle(.compact)
                .colorScheme(.dark)
                .tint(cyan)
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }
}

private struct ActivityPage: View {
    @Binding var activityLevel: ActivityLevel
    let onNext: () -> Void; let onBack: () -> Void
    var body: some View {
        OnboardingPageShell(title: "Activity Level", subtitle: "How active are you on most days?", onBack: onBack) {
            VStack(spacing: 8) {
                ForEach(ActivityLevel.allCases, id: \.self) { level in
                    SelectionRow(label: level.displayName, isSelected: activityLevel == level) {
                        activityLevel = level
                    }
                }
            }
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }
}

private struct GoalPage: View {
    @Binding var goal: WeightGoal
    @Binding var kgWhole: Int; @Binding var kgTenth: Int
    @Binding var lbsWhole: Int; @Binding var lbsTenth: Int
    @Binding var isMetric: Bool
    let onNext: () -> Void; let onBack: () -> Void
    var body: some View {
        OnboardingPageShell(title: "Your Goal", subtitle: "What are you working towards?", onBack: onBack) {
            VStack(spacing: 8) {
                ForEach(WeightGoal.allCases, id: \.self) { g in
                    let icon = g == .lose ? "📉" : g == .gain ? "📈" : "⚖️"
                    SelectionRow(label: "\(icon) \(g.displayName)", isSelected: goal == g) { goal = g }
                }
            }
            if goal != .maintain {
                VStack(alignment: .leading, spacing: 6) {
                    Text("Goal weight").font(.system(size: 13, weight: .medium)).foregroundColor(textSecondary)
                    if isMetric {
                        HStack(spacing: 8) {
                            WheelPickerRow(label: "kg", value: $kgWhole, range: 30...250)
                            WheelPickerRow(label: ".", value: $kgTenth, range: 0...9)
                        }
                    } else {
                        HStack(spacing: 8) {
                            WheelPickerRow(label: "lbs", value: $lbsWhole, range: 66...550)
                            WheelPickerRow(label: ".", value: $lbsTenth, range: 0...9)
                        }
                    }
                }
            }
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }
}

private struct BodyFatPage: View {
    @Binding var knowsBodyFat: Bool; @Binding var bodyFatPct: Int
    let onNext: () -> Void; let onBack: () -> Void
    var body: some View {
        OnboardingPageShell(title: "Body Fat %", subtitle: "Optional — enables Katch-McArdle BMR for lean mass.", onBack: onBack) {
            Toggle(isOn: $knowsBodyFat) {
                Text("I know my body fat %").foregroundColor(textPrimary)
            }.tint(cyan)
            if knowsBodyFat {
                WheelPickerRow(label: "%", value: $bodyFatPct, range: 3...60)
            }
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }
}

private struct APIKeyPage: View {
    @Binding var geminiKey: String
    let onComplete: () -> Void; let onSkip: () -> Void; let onBack: () -> Void
    @State private var showKey = false
    var body: some View {
        OnboardingPageShell(title: "AI Provider", subtitle: "Add a free Gemini key — or skip and use ChiefMunch Plus.", onBack: onBack) {
            Text("Recommended: Google Gemini (free tier)")
                .font(.system(size: 12, weight: .semibold)).foregroundColor(cyan)
            HStack {
                if showKey {
                    TextField("Gemini API Key", text: $geminiKey).onboardingField()
                } else {
                    SecureField("Gemini API Key", text: $geminiKey).onboardingField()
                }
                Button { showKey.toggle() } label: {
                    Image(systemName: showKey ? "eye.slash" : "eye").foregroundColor(textMuted)
                }
            }
            Text("Get a free key at aistudio.google.com. Stored encrypted on-device only.")
                .font(.system(size: 12)).foregroundColor(textMuted)
            Spacer()
            CTAButton("Start ChiefMunching 🍔", action: onComplete)
            Button("Skip for now") { onSkip() }
                .font(.system(size: 15)).foregroundColor(textMuted)
                .padding(.bottom, 8)
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Reusable onboarding sub-components
// ─────────────────────────────────────────────────────────────

private struct OnboardingPageShell<Content: View>: View {
    let title: String; let subtitle: String; let onBack: () -> Void
    @ViewBuilder let content: () -> Content
    var body: some View {
        VStack(alignment: .leading, spacing: 20) {
            HStack(alignment: .top) {
                Button(action: onBack) {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .semibold)).foregroundColor(textPrimary)
                }
                VStack(alignment: .leading, spacing: 4) {
                    Text(title).font(.system(size: 26, weight: .black)).foregroundColor(textPrimary)
                    Text(subtitle).font(.system(size: 14)).foregroundColor(textSecondary)
                }
            }
            .padding(.top, 16)
            content()
        }
        .padding(.horizontal, 24)
        .padding(.bottom, 40)
    }
}

private struct CTAButton: View {
    let title: String; let action: () -> Void
    init(_ title: String, action: @escaping () -> Void) { self.title = title; self.action = action }
    var body: some View {
        Button(action: action) {
            Text(title).font(.system(size: 17, weight: .bold)).foregroundColor(bgBase)
                .frame(maxWidth: .infinity).frame(height: 54)
                .background(cyan).clipShape(Capsule())
        }
    }
}

private struct SelectionRow: View {
    let label: String; let isSelected: Bool; let onTap: () -> Void
    var body: some View {
        Button(action: onTap) {
            HStack {
                Text(label).font(.system(size: 15, weight: .medium)).foregroundColor(isSelected ? cyan : textPrimary)
                Spacer()
                if isSelected { Image(systemName: "checkmark").foregroundColor(cyan) }
            }
            .padding(14)
            .background(isSelected ? cyan.opacity(0.1) : bgSurface)
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(isSelected ? cyan : bgOverlay, lineWidth: isSelected ? 1.5 : 1))
        }.buttonStyle(.plain)
    }
}

private struct SelectionPill: View {
    let label: String; let isSelected: Bool; let onTap: () -> Void
    var body: some View {
        Button(action: onTap) {
            Text(label).font(.system(size: 14, weight: .semibold))
                .foregroundColor(isSelected ? bgBase : textSecondary)
                .padding(.horizontal, 20).padding(.vertical, 10)
                .background(isSelected ? cyan : bgSurface)
                .cornerRadius(10)
                .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(isSelected ? cyan : bgOverlay))
        }.buttonStyle(.plain).frame(maxWidth: .infinity)
    }
}

private struct WheelPickerRow: View {
    let label: String; @Binding var value: Int; let range: ClosedRange<Int>
    var body: some View {
        HStack(spacing: 4) {
            Picker("", selection: $value) {
                ForEach(range, id: \.self) { Text("\($0)").foregroundColor(textPrimary).tag($0) }
            }
            .pickerStyle(.wheel).frame(width: 80, height: 120)
            .colorScheme(.dark).tint(cyan)
            Text(label).font(.system(size: 14, weight: .semibold)).foregroundColor(textSecondary)
        }
    }
}

private struct UnitToggle: View {
    @Binding var isMetric: Bool
    var body: some View {
        HStack(spacing: 0) {
            ForEach([("Imperial", false), ("Metric", true)], id: \.0) { (name, metric) in
                Button { isMetric = metric } label: {
                    Text(name).font(.system(size: 13, weight: .semibold))
                        .foregroundColor(isMetric == metric ? bgBase : textSecondary)
                        .frame(maxWidth: .infinity).padding(.vertical, 8)
                        .background(isMetric == metric ? cyan : Color.clear)
                        .cornerRadius(8)
                }.buttonStyle(.plain)
            }
        }
        .padding(3).background(bgSurface).cornerRadius(10)
        .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(bgOverlay))
    }
}

private struct FeatureLine: View {
    let icon: String; let text: String
    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon).foregroundColor(cyan).frame(width: 20)
            Text(text).font(.system(size: 15)).foregroundColor(textPrimary)
        }
    }
}

private extension View {
    func onboardingField() -> some View {
        self.padding(12)
            .background(bgSurface2)
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))
            .foregroundColor(textPrimary)
    }
}

extension WeightStore {
    func seedInitialWeightIfEmpty(weightKg: Double) async {
        guard entries.isEmpty else { return }
        add(WeightEntry(weightKg: weightKg))
    }
}
