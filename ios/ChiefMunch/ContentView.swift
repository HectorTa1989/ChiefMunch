// ContentView.swift
// ChiefMunch — Root tab navigation
// Design: Obsidian Cyan bottom bar (stitch fud_ai_dashboard_alternative_1)

import SwiftUI

// Use global dynamic colors defined in Theme.swift

enum Tab: String, CaseIterable {
    case home, progress, coach, settings, about

    var label: String {
        switch self {
        case .home:     return "Home"
        case .progress: return "Progress"
        case .coach:    return "Coach"
        case .settings: return "Settings"
        case .about:    return "About"
        }
    }

    var icon: String {
        switch self {
        case .home:     return "house"
        case .progress: return "chart.bar"
        case .coach:    return "bubble.left.and.bubble.right"
        case .settings: return "gearshape"
        case .about:    return "info.circle"
        }
    }

    var selectedIcon: String {
        switch self {
        case .home:     return "house.fill"
        case .progress: return "chart.bar.fill"
        case .coach:    return "bubble.left.and.bubble.right.fill"
        case .settings: return "gearshape.fill"
        case .about:    return "info.circle.fill"
        }
    }
}

struct ContentView: View {
    @Environment(FoodStore.self)    private var foodStore
    @Environment(WeightStore.self)  private var weightStore
    @Environment(BodyFatStore.self) private var bodyFatStore
    @Environment(ProfileStore.self) private var profileStore
    @Environment(ChatStore.self)    private var chatStore
    @Environment(StoreManager.self) private var storeManager
    @Environment(HealthKitManager.self) private var healthKit
    @Environment(NotificationManager.self) private var notifManager
    @Environment(WaterStore.self) private var waterStore

    @State private var selectedTab: Tab = .home
    @State private var showQuotaPaywall = false
    @AppStorage(AppThemeColor.storageKey) private var themeColorRaw = AppThemeColor.defaultColor.rawValue

    var body: some View {
        ZStack(alignment: .bottom) {
            TabView(selection: $selectedTab) {
                HomeView()
                    .tag(Tab.home)
                    .environment(foodStore)
                    .environment(profileStore)
                    .environment(storeManager)
                    .environment(weightStore)
                    .environment(waterStore)

                ProgressInsightsView()
                    .tag(Tab.progress)
                    .environment(weightStore)
                    .environment(bodyFatStore)
                    .environment(profileStore)
                    .environment(foodStore)

                ChatView()
                    .tag(Tab.coach)
                    .environment(foodStore)
                    .environment(profileStore)
                    .environment(storeManager)
                    .environment(chatStore)
                    .environment(healthKit)

                SettingsView()
                    .tag(Tab.settings)
                    .environment(foodStore)
                    .environment(weightStore)
                    .environment(bodyFatStore)
                    .environment(profileStore)
                    .environment(storeManager)
                    .environment(healthKit)
                    .environment(notifManager)

                AboutView()
                    .tag(Tab.about)
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .ignoresSafeArea(edges: .bottom)

            // Custom bottom nav bar
            ChiefMunchTabBar(selectedTab: $selectedTab)
        }
        .background(bgBase.ignoresSafeArea())
        // Any AI request refused for quota lands here, so call sites don't each
        // need billing logic.
        .onReceive(NotificationCenter.default.publisher(for: AIQuota.paywallRequested)) { _ in
            showQuotaPaywall = true
        }
        .sheet(isPresented: $showQuotaPaywall) {
            PlusPaywallView().environment(storeManager)
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Custom Tab Bar
// #09090b bg · cyan active · muted inactive · border top
// ─────────────────────────────────────────────────────────────

struct ChiefMunchTabBar: View {
    @Binding var selectedTab: Tab

    var body: some View {
        HStack(spacing: 0) {
            ForEach(Tab.allCases, id: \.self) { tab in
                Button {
                    selectedTab = tab
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: selectedTab == tab ? tab.selectedIcon : tab.icon)
                            .font(.system(size: 20, weight: .medium))
                            .foregroundColor(selectedTab == tab ? cyanAccent : textMuted)
                        Text(tab.label)
                            .font(.system(size: 10, weight: selectedTab == tab ? .semibold : .regular))
                            .foregroundColor(selectedTab == tab ? cyanAccent : textMuted)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 4)
        .padding(.bottom, 20)         // safe area inset
        .background(
            bgBase
                .overlay(
                    Rectangle()
                        .fill(bgOverlay)
                        .frame(height: 0.5),
                    alignment: .top
                )
        )
    }
}
