// ChiefMunchApp.swift
// ChiefMunch
//
// Created by HectorTa1989 — rebranded from fud-ai (MIT)

import SwiftUI
import HealthKit
import WidgetKit
import Network

@main
struct ChiefMunchApp: App {
    #if DEBUG
    // Declared first: stored properties initialise in order, and the stores
    // below read UserDefaults as they are created.
    private let demoSeed: Void = DemoData.applyIfRequested()
    #endif

    @State private var foodStore          = FoodStore()
    @State private var weightStore        = WeightStore()
    @State private var bodyFatStore       = BodyFatStore()
    @State private var notificationManager = NotificationManager()
    @State private var healthKitManager   = HealthKitManager()
    @State private var profileStore       = ProfileStore()
    @State private var chatStore          = ChatStore()
    @State private var storeManager       = StoreManager()   // RevenueCat
    @State private var waterStore         = WaterStore()
    @State private var customFoodStore    = CustomFoodStore()

    private let monitor = NWPathMonitor()
    private let monitorQueue = DispatchQueue(label: "NetworkMonitor")

    @AppStorage("hasCompletedOnboarding") private var hasCompletedOnboarding = false
    @AppStorage("appearanceMode")         private var appearanceMode = "system"
    @AppStorage("notificationsEnabled")   private var notificationsEnabled = false
    @AppStorage(AppThemeColor.storageKey) private var appThemeColorRaw = AppThemeColor.defaultColor.rawValue

    @Environment(\.scenePhase) private var scenePhase

    private var colorScheme: ColorScheme? {
        switch appearanceMode {
        case "light": return .light
        case "dark":  return .dark
        default:      return nil
        }
    }

    init() {
        // Dev: --reset-onboarding launch argument (UITest / Simulator)
        if CommandLine.arguments.contains("--reset-onboarding") {
            UserDefaults.standard.removeObject(forKey: "hasCompletedOnboarding")
            UserDefaults.standard.removeObject(forKey: "userProfile")
        }
        APIKeyManager.migrateIfNeeded()
        // RevenueCat is configured inside StoreManager.init() via RevenueCatConfig
    }

    var body: some Scene {
        WindowGroup {
            Group {
                if hasCompletedOnboarding {
                    ContentView()
                        .environment(foodStore)
                        .environment(weightStore)
                        .environment(bodyFatStore)
                        .environment(notificationManager)
                        .environment(healthKitManager)
                        .environment(profileStore)
                        .environment(chatStore)
                        .environment(storeManager)
                        .environment(waterStore)
                        .environment(customFoodStore)
                } else {
                    OnboardingView(hasCompletedOnboarding: $hasCompletedOnboarding)
                        .environment(notificationManager)
                        .environment(foodStore)
                        .environment(weightStore)
                        .environment(bodyFatStore)
                        .environment(healthKitManager)
                        .environment(profileStore)
                        .environment(chatStore)
                        .environment(storeManager)
                        .environment(waterStore)
                        .environment(customFoodStore)
                }
            }
            .tint(AppThemeColor.color(for: appThemeColorRaw).color)
            .preferredColorScheme(colorScheme)
            .onAppear {
                AppThemeColor.applyAppIconIfNeeded(for: AppThemeColor.color(for: appThemeColorRaw))

                // Monitor network to trigger offline sync retries
                monitor.pathUpdateHandler = { path in
                    if path.status == .satisfied {
                        Task {
                            await SyncQueueStore.shared.sync(foodStore: foodStore)
                        }
                    }
                }
                monitor.start(queue: monitorQueue)

                // Initial sync check
                Task {
                    await SyncQueueStore.shared.sync(foodStore: foodStore)
                }

                // Rearm notification alarms if enabled
                if notificationsEnabled {
                    notificationManager.rearmNotifications(enabled: true)
                }
            }
            .onChange(of: appThemeColorRaw) { _, newValue in
                AppThemeColor.applyAppIconIfNeeded(for: AppThemeColor.color(for: newValue))
            }
            .onReceive(NotificationCenter.default.publisher(for: .userProfileDidChange)) { _ in
                refreshWidgetSnapshot()
            }
        }
    }

    // MARK: - Widget snapshot

    private func refreshWidgetSnapshot() {
        Task {
            let snapshot = await WidgetSnapshotWriter.buildSnapshot(
                foodStore: foodStore,
                profileStore: profileStore
            )
            WidgetSnapshotWriter.write(snapshot)
            WidgetCenter.shared.reloadAllTimelines()
        }
    }
}

extension Notification.Name {
    static let userProfileDidChange = Notification.Name("userProfileDidChange")
}
