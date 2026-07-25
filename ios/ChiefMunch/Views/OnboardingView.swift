// OnboardingView.swift
// ChiefMunch
// Complete 8-step onboarding redesigned to match premium look & feel, with dynamic theme preview.

import SwiftUI
import HealthKit

private let cyanDefault       = Color(hex: 0x00D4D4)
private let cyanGlowDefault   = Color(hex: 0x00FFFF)
private let bgBaseDefault     = Color(hex: 0x09090B)
private let bgSurfaceDefault  = Color(hex: 0x0C0C0F)
private let bgSurface2Default = Color(hex: 0x141418)
private let bgSurface3Default = Color(hex: 0x1A1A1F)
private let bgOverlayDefault  = Color(hex: 0x27272A)
private let textPrimaryDefault   = Color(hex: 0xFAFAFA)
private let textSecondaryDefault = Color(hex: 0xA1A1AA)
private let textMutedDefault     = Color(hex: 0x52525B)

struct OnboardingTheme {
    let isDark: Bool
    let cyan: Color
    let cyanGlow: Color
    let bgBase: Color
    let bgSurface: Color
    let bgSurface2: Color
    let bgSurface3: Color
    let bgOverlay: Color
    let textPrimary: Color
    let textSecondary: Color
    let textMuted: Color
    
    var accentGradient: LinearGradient {
        LinearGradient(colors: [cyan, cyanGlow], startPoint: .leading, endPoint: .trailing)
    }
}

private struct OnboardingThemeKey: EnvironmentKey {
    static let defaultValue = OnboardingTheme(
        isDark: true,
        cyan: cyanDefault,
        cyanGlow: cyanGlowDefault,
        bgBase: bgBaseDefault,
        bgSurface: bgSurfaceDefault,
        bgSurface2: bgSurface2Default,
        bgSurface3: bgSurface3Default,
        bgOverlay: bgOverlayDefault,
        textPrimary: textPrimaryDefault,
        textSecondary: textSecondaryDefault,
        textMuted: textMutedDefault
    )
}

extension EnvironmentValues {
    var onboardingTheme: OnboardingTheme {
        get { self[OnboardingThemeKey.self] }
        set { self[OnboardingThemeKey.self] = newValue }
    }
}

struct OnboardingView: View {
    @Binding var hasCompletedOnboarding: Bool

    @Environment(NotificationManager.self) private var notificationManager
    @Environment(FoodStore.self)           private var foodStore
    @Environment(WeightStore.self)         private var weightStore
    @Environment(HealthKitManager.self)    private var healthKitManager
    @Environment(ProfileStore.self)        private var profileStore
    @Environment(StoreManager.self)        private var storeManager

    @AppStorage("useMetric") private var useMetric = false
    @AppStorage(AppThemeColor.storageKey) private var themeColorRaw = AppThemeColor.defaultColor.rawValue
    @AppStorage("appearanceMode") private var appearanceMode = "dark"

    @State private var step = 0
    @State private var name = ""
    @State private var gender: Gender = .male
    @State private var isMetric = false
    @State private var heightCm = 175
    @State private var weightWhole = 70
    @State private var activityLevel: ActivityLevel = .moderate
    @State private var goal: WeightGoal = .maintain
    @State private var goalWeightWhole = 65
    @State private var selectedThemeKey = "cyan"
    @State private var selectedAppearanceMode = "dark"
    @State private var geminiKey = ""
    @State private var showPaywall = false

    private let totalSteps = 8
    private var pct: Double { Double(step) / Double(totalSteps - 1) }

    private var currentTheme: OnboardingTheme {
        let isDark = selectedAppearanceMode == "dark"
        let appTheme = AppThemeColor(rawValue: selectedThemeKey) ?? .cyan
        let colors = appTheme.gradientColors
        let startColor = colors.first ?? .orange
        let endColor = colors.last ?? .orange
        
        return OnboardingTheme(
            isDark: isDark,
            cyan: startColor,
            cyanGlow: endColor,
            bgBase: isDark ? Color(hex: 0x09090B) : Color(hex: 0xF4F4F5),
            bgSurface: isDark ? Color(hex: 0x0C0C0F) : Color(hex: 0xFFFFFFFF),
            bgSurface2: isDark ? Color(hex: 0x141418) : Color(hex: 0xE4E4E7),
            bgSurface3: isDark ? Color(hex: 0x1A1A1F) : Color(hex: 0xD4D4D8),
            bgOverlay: isDark ? Color(hex: 0x27272A) : Color(hex: 0xD4D4D8),
            textPrimary: isDark ? Color(hex: 0xFAFAFA) : Color(hex: 0x09090B),
            textSecondary: isDark ? Color(hex: 0xA1A1AA) : Color(hex: 0x71717A),
            textMuted: isDark ? Color(hex: 0x52525B) : Color(hex: 0xA1A1AA)
        )
    }

    var body: some View {
        ZStack {
            currentTheme.bgBase.ignoresSafeArea()

            VStack(spacing: 0) {
                // Progress bar
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Rectangle().fill(currentTheme.bgSurface2).frame(height: 3)
                        Rectangle()
                            .fill(LinearGradient(colors: [currentTheme.cyan, currentTheme.cyanGlow], startPoint: .leading, endPoint: .trailing))
                            .frame(width: geo.size.width * pct, height: 3)
                            .animation(.easeInOut, value: step)
                    }
                }
                .frame(height: 3)

                // Step dots
                HStack(spacing: 6) {
                    ForEach(0..<totalSteps, id: \.self) { i in
                        Circle()
                            .fill(i <= step ? currentTheme.cyan : currentTheme.bgSurface2)
                            .frame(width: i == step ? 10 : 6, height: i == step ? 10 : 6)
                            .animation(.spring(), value: step)
                    }
                }
                .padding(.top, 12)

                // Page content
                TabView(selection: $step) {
                    WelcomePage(onNext: { step = 1 }).tag(0)
                    
                    RatingPage(onNext: { step = 2 }, onBack: { step = 0 }).tag(1)
                    
                    HeightWeightPage(isMetric: $isMetric, heightCm: $heightCm, weightWhole: $weightWhole, onNext: { step = 3 }, onBack: { step = 1 }).tag(2)
                    
                    ActivityPage(activityLevel: $activityLevel, onNext: { step = 4 }, onBack: { step = 2 }).tag(3)
                    
                    GoalPage(goal: $goal, goalWeightWhole: $goalWeightWhole, isMetric: $isMetric, onNext: { step = 5 }, onBack: { step = 3 }).tag(4)
                    
                    PlanReadyPage(isMetric: isMetric, heightCm: heightCm, weightWhole: weightWhole, activityLevel: activityLevel, goal: goal, onNext: { step = 6 }, onBack: { step = 4 }).tag(5)
                    
                    ChooseYourLookPage(appearanceMode: $selectedAppearanceMode, selectedThemeKey: $selectedThemeKey, onNext: { step = 7 }, onBack: { step = 5 }).tag(6)
                    
                    ApiKeyPage(geminiKey: $geminiKey, onComplete: { finish() }, onSkip: { finish() }, onBack: { step = 6 }).tag(7)
                }
                .tabViewStyle(.page(indexDisplayMode: .never))
                .animation(.easeInOut(duration: 0.3), value: step)
                .environment(\.onboardingTheme, currentTheme)
            }
        }
        .sheet(isPresented: $showPaywall) { PaywallView() }
    }

    private func finish() {
        let finalHeightCm: Double = isMetric ? Double(heightCm) : Double(heightCm) * 2.54
        let finalWeightKg: Double = isMetric ? Double(weightWhole) : Double(weightWhole) * 0.453592
        let finalGoalKg:   Double = isMetric ? Double(goalWeightWhole) : Double(goalWeightWhole) * 0.453592

        let profile = UserProfile(
            name:              name.isEmpty ? nil : name,
            gender:            gender,
            birthday:          Calendar.current.date(byAdding: .year, value: -25, to: .now)!,
            heightCm:          finalHeightCm,
            weightKg:          finalWeightKg,
            activityLevel:     activityLevel,
            goal:              goal,
            bodyFatPercentage: nil,
            goalWeightKg:      finalGoalKg
        )
        profileStore.save(profile)
        Task { await weightStore.seedInitialWeightIfEmpty(weightKg: finalWeightKg) }

        if !geminiKey.isEmpty {
            AIProviderSettings.setAPIKey(geminiKey, for: .gemini)
            AIProviderSettings.currentProvider = .gemini
        }
        useMetric = isMetric
        themeColorRaw = selectedThemeKey
        appearanceMode = selectedAppearanceMode
        hasCompletedOnboarding = true
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Individual pages
// ─────────────────────────────────────────────────────────────

private struct WelcomePage: View {
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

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

private struct RatingPage: View {
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

    let onNext: () -> Void; let onBack: () -> Void
    var body: some View {
        OnboardingPageShell(title: "Give us a rating", subtitle: "Built by users for users.", onBack: onBack) {
            ScrollView {
                VStack(spacing: 20) {
                    HStack(spacing: 6) {
                        ForEach(0..<5) { _ in
                            Image(systemName: "star.fill")
                                .font(.system(size: 32))
                                .foregroundColor(.orange)
                        }
                    }
                    .padding(.vertical, 10)
                    
                    Text("This app was designed for people like you.")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(textPrimary)
                        .multilineTextAlignment(.center)
                    
                    Text("+ 50,000 people")
                        .font(.system(size: 15))
                        .foregroundColor(textSecondary)
                    
                    VStack(spacing: 12) {
                        ReviewCard(user: "Landon Moore", text: "Finally a calorie tracker that uses AI. The photo scanner alone is worth it. I never miss a log anymore.")
                        ReviewCard(user: "Konnor Jung", text: "This app has been a game changer. The AI coach and barcode scanner have kept me incredibly consistent with my daily logging.")
                        ReviewCard(user: "Ethan Levi", text: "Simple, fast, and the design is beautiful. Makes calorie counting actually fun.")
                    }
                }
            }
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }
}

private struct ReviewCard: View {
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

    let user: String; let text: String
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(user).font(.system(size: 15, weight: .bold)).foregroundColor(textPrimary)
                Spacer()
                HStack(spacing: 2) {
                    ForEach(0..<5) { _ in
                        Image(systemName: "star.fill").font(.system(size: 10)).foregroundColor(.orange)
                    }
                }
            }
            Text(text).font(.system(size: 13)).foregroundColor(textSecondary)
        }
        .padding(16)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
    }
}

private struct HeightWeightPage: View {
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

    @Binding var isMetric: Bool
    @Binding var heightCm: Int
    @Binding var weightWhole: Int
    let onNext: () -> Void; let onBack: () -> Void

    var body: some View {
        OnboardingPageShell(title: "Height & weight", subtitle: "Helps compute your daily targets.", onBack: onBack) {
            UnitToggle(isMetric: $isMetric)
                .padding(.bottom, 12)
            
            VStack(alignment: .leading, spacing: 16) {
                Text("How tall are you?").font(.system(size: 15, weight: .semibold)).foregroundColor(textSecondary)
                
                HStack {
                    Picker("", selection: $heightCm) {
                        ForEach(isMetric ? 100...220 : 40...90, id: \.self) { val in
                            Text("\(val)").foregroundColor(textPrimary).tag(val)
                        }
                    }
                    .pickerStyle(.wheel).frame(height: 100).clipped()
                    Text(isMetric ? "cm" : "in").font(.system(size: 15, weight: .bold)).foregroundColor(textSecondary)
                }
                .padding().background(bgSurface).cornerRadius(12).overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))

                Text("What's your weight?").font(.system(size: 15, weight: .semibold)).foregroundColor(textSecondary)
                
                HStack {
                    Picker("", selection: $weightWhole) {
                        ForEach(isMetric ? 30...200 : 70...400, id: \.self) { val in
                            Text("\(val)").foregroundColor(textPrimary).tag(val)
                        }
                    }
                    .pickerStyle(.wheel).frame(height: 100).clipped()
                    Text(isMetric ? "kg" : "lbs").font(.system(size: 15, weight: .bold)).foregroundColor(textSecondary)
                }
                .padding().background(bgSurface).cornerRadius(12).overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))
            }
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }
}

private struct ActivityPage: View {
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

    @Binding var activityLevel: ActivityLevel
    let onNext: () -> Void; let onBack: () -> Void
    var body: some View {
        OnboardingPageShell(title: "Activity Level", subtitle: "On most days you are...", onBack: onBack) {
            VStack(spacing: 8) {
                ForEach(ActivityLevel.allCases.filter { $0 != .extraActive }, id: \.self) { level in
                    let (desc, sub) = getRoutineTexts(for: level)
                    Button { activityLevel = level } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(desc).font(.system(size: 16, weight: .bold)).foregroundColor(activityLevel == level ? cyan : textPrimary)
                                Text(sub).font(.system(size: 13)).foregroundColor(textSecondary)
                            }
                            Spacer()
                            if activityLevel == level {
                                Image(systemName: "checkmark.circle.fill").foregroundColor(cyan)
                            }
                        }
                        .padding(16)
                        .background(activityLevel == level ? cyan.opacity(0.1) : bgSurface)
                        .cornerRadius(16)
                        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(activityLevel == level ? cyan : bgOverlay, lineWidth: activityLevel == level ? 2 : 1))
                    }.buttonStyle(.plain)
                }
            }
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }

    private func getRoutineTexts(for level: ActivityLevel) -> (String, String) {
        switch level {
        case .sedentary: return ("Sedentary", "(mostly seated, little exercise)")
        case .light:     return ("Lightly Active", "(some walking or light movement)")
        case .moderate:  return ("Active", "(regular workouts or physical tasks)")
        case .active, .extraActive: return ("Very Active", "(intense exercise or very physical job)")
        }
    }
}

private struct GoalPage: View {
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

    @Binding var goal: WeightGoal
    @Binding var goalWeightWhole: Int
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
                    HStack {
                        Picker("", selection: $goalWeightWhole) {
                            ForEach(isMetric ? 30...200 : 70...400, id: \.self) { val in
                                Text("\(val)").foregroundColor(textPrimary).tag(val)
                            }
                        }
                        .pickerStyle(.wheel).frame(height: 100).clipped()
                        Text(isMetric ? "kg" : "lbs").font(.system(size: 15, weight: .bold)).foregroundColor(textSecondary)
                    }
                    .padding().background(bgSurface).cornerRadius(12).overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))
                }
            }
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }
}

private struct PlanReadyPage: View {
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

    let isMetric: Bool
    let heightCm: Int
    let weightWhole: Int
    let activityLevel: ActivityLevel
    let goal: WeightGoal
    let onNext: () -> Void; let onBack: () -> Void

    var body: some View {
        let weight = isMetric ? Double(weightWhole) : Double(weightWhole) * 0.453592
        let height = isMetric ? Double(heightCm) : Double(heightCm) * 2.54
        let profile = UserProfile(
            gender: .male,
            birthday: Calendar.current.date(byAdding: .year, value: -25, to: .now)!,
            heightCm: height,
            weightKg: weight,
            activityLevel: activityLevel,
            goal: goal
        )
        
        return OnboardingPageShell(title: "Your plan is ready", subtitle: "Personalised daily targets, built to reach your goals.", onBack: onBack) {
            VStack(spacing: 20) {
                VStack(spacing: 8) {
                    Text("DAILY CALORIES").font(.system(size: 13, weight: .bold)).foregroundColor(bgBase)
                        .padding(.top, 16)
                    HStack(alignment: .firstTextBaseline) {
                        Text("\(profile.effectiveCalories)").font(.system(size: 48, weight: .black)).foregroundColor(bgBase)
                        Text("kcal").font(.system(size: 18, weight: .bold)).foregroundColor(bgBase)
                    }
                    .padding(.bottom, 16)
                }
                .frame(maxWidth: .infinity)
                .background(LinearGradient(colors: [cyan, cyanGlow], startPoint: .leading, endPoint: .trailing))
                .cornerRadius(20)

                HStack(spacing: 10) {
                    MacroChip(icon: "💪", value: "\(profile.effectiveProtein)g", label: "Protein")
                    MacroChip(icon: "🌾", value: "\(profile.effectiveCarbs)g", label: "Carbs")
                    MacroChip(icon: "💧", value: "\(profile.effectiveFat)g", label: "Fat")
                }

                Text("✓ Includes \(Int(Double(profile.effectiveProtein) * 0.25))g of fiber daily — tuned to your body, goals, and activity.")
                    .font(.system(size: 13))
                    .foregroundColor(textSecondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 16)
            }
            Spacer()
            CTAButton("Import Plan", action: onNext)
        }
    }
}

private struct MacroChip: View {
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

    let icon: String; let value: String; let label: String
    var body: some View {
        VStack(spacing: 8) {
            Text(icon).font(.system(size: 24))
            Text(value).font(.system(size: 18, weight: .black)).foregroundColor(textPrimary)
            Text(label).font(.system(size: 12)).foregroundColor(textSecondary)
        }
        .frame(maxWidth: .infinity).padding(.vertical, 16)
        .background(bgSurface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
    }
}

private struct ChooseYourLookPage: View {
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

    @Binding var appearanceMode: String
    @Binding var selectedThemeKey: String
    let onNext: () -> Void; let onBack: () -> Void

    var body: some View {
        OnboardingPageShell(title: "Choose Your Look", subtitle: "Select appearance and color theme.", onBack: onBack) {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    Text("DISPLAY MODE").font(.system(size: 13, weight: .bold)).foregroundColor(textSecondary)
                    
                    HStack(spacing: 8) {
                        ForEach(["light", "dark"], id: \.self) { mode in
                            Button { appearanceMode = mode } label: {
                                Text(mode.capitalized)
                                    .font(.system(size: 15, weight: .bold))
                                    .foregroundColor(appearanceMode == mode ? textPrimary : textSecondary)
                                    .frame(maxWidth: .infinity).frame(height: 44)
                                    .background(appearanceMode == mode ? bgSurface2 : Color.clear)
                                    .cornerRadius(10)
                                    .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(appearanceMode == mode ? cyan : bgOverlay))
                            }.buttonStyle(.plain)
                        }
                    }
                    .padding(4).background(bgSurface).cornerRadius(12)

                    Text("COLOR THEME").font(.system(size: 13, weight: .bold)).foregroundColor(textSecondary)
                    
                    let themes = [
                        ("purple", "Aurora", [Color.purple, Color.blue]),
                        ("cyan", "Cosmic Tide", [Color(hex: 0x00D4D4), Color(hex: 0x00FFFF)]),
                        ("green", "Verdant", [Color.green, Color.mint]),
                        ("amber", "Midas", [Color.yellow, Color.orange]),
                        ("red", "Inferno", [Color.red, Color.orange]),
                        ("teal", "Eclipse", [Color.teal, Color.cyan])
                    ]
                    
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                        ForEach(themes, id: \.1) { (key, name, colors) in
                            Button { selectedThemeKey = key } label: {
                                VStack(alignment: .leading, spacing: 8) {
                                    RoundedRectangle(cornerRadius: 8)
                                        .fill(LinearGradient(colors: colors, startPoint: .leading, endPoint: .trailing))
                                        .frame(height: 48)
                                    HStack {
                                        Text(name).font(.system(size: 14, weight: .bold)).foregroundColor(textPrimary)
                                        Spacer()
                                        Image(systemName: selectedThemeKey == key ? "largecircle.fill.circle" : "circle")
                                            .foregroundColor(selectedThemeKey == key ? cyan : textMuted)
                                    }
                                }
                                .padding(12)
                                .background(bgSurface)
                                .cornerRadius(16)
                                .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(selectedThemeKey == key ? cyan : bgOverlay, lineWidth: selectedThemeKey == key ? 2 : 1))
                            }.buttonStyle(.plain)
                        }
                    }
                }
            }
            Spacer()
            CTAButton("Continue", action: onNext)
        }
    }
}

private struct ApiKeyPage: View {
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

    @Binding var geminiKey: String
    let onComplete: () -> Void; let onSkip: () -> Void; let onBack: () -> Void
    @State private var showKey = false
    var body: some View {
        OnboardingPageShell(title: "AI Provider", subtitle: "Add a free Gemini key — or skip and use ChiefMunch Plus.", onBack: onBack) {
            Text("Recommended: Google Gemini (free tier)")
                .font(.system(size: 12, weight: .semibold)).foregroundColor(cyan)
            HStack {
                if showKey {
                    TextField("Gemini API Key", text: $geminiKey).onboardingField(theme: theme)
                } else {
                    SecureField("Gemini API Key", text: $geminiKey).onboardingField(theme: theme)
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
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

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
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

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
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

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
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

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
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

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
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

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
    @Environment(\.onboardingTheme) private var theme
    private var cyan: Color { theme.cyan }
    private var cyanGlow: Color { theme.cyanGlow }
    private var bgBase: Color { theme.bgBase }
    private var bgSurface: Color { theme.bgSurface }
    private var bgSurface2: Color { theme.bgSurface2 }
    private var bgOverlay: Color { theme.bgOverlay }
    private var textPrimary: Color { theme.textPrimary }
    private var textSecondary: Color { theme.textSecondary }
    private var textMuted: Color { theme.textMuted }

    let icon: String; let text: String
    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon).foregroundColor(cyan).frame(width: 20)
            Text(text).font(.system(size: 15)).foregroundColor(textPrimary)
        }
    }
}

private extension View {
    func onboardingField(theme: OnboardingTheme) -> some View {
        self.padding(12)
            .background(theme.bgSurface2)
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(theme.bgOverlay))
            .foregroundColor(theme.textPrimary)
    }
}

extension WeightStore {
    func seedInitialWeightIfEmpty(weightKg: Double) async {
        guard entries.isEmpty else { return }
        add(WeightEntry(weightKg: weightKg))
    }
}
