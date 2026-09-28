// SettingsView.swift
// ChiefMunch — Settings screen (Obsidian Cyan)

import SwiftUI

private var cyan: Color { cyanAccent }
// Use global dynamic colors defined in Theme.swift
private let colorError    = Color(hex: 0xEF4444)

struct SettingsView: View {
    @Environment(ProfileStore.self)      private var profileStore
    @Environment(FoodStore.self)         private var foodStore
    @Environment(WeightStore.self)       private var weightStore
    @Environment(BodyFatStore.self)      private var bodyFatStore
    @Environment(StoreManager.self)      private var storeManager
    @Environment(HealthKitManager.self)  private var healthKit
    @Environment(NotificationManager.self) private var notifManager

    @AppStorage(AppThemeColor.storageKey) private var themeColorRaw = AppThemeColor.defaultColor.rawValue
    @AppStorage("useMetric")              private var useMetric = true
    @AppStorage("appearanceMode")         private var appearanceMode = "system"
    @AppStorage("weeklyRollingEnabled")   private var weeklyRollingEnabled = false
    @AppStorage("notificationsEnabled")   private var notificationsEnabled = false

    @State private var showProviderPicker  = false
    @State private var showAPIKeyEntry     = false
    @State private var showProfile         = false
    @State private var showPaywall         = false
    @State private var showManage          = false
    @State private var apiKeyEntryProvider: AIProvider = AIProviderSettings.currentProvider
    @State private var showClearConfirm    = false
    @State private var apiKeyEntry         = ""
    @State private var showKey             = false

    private var profile: UserProfile? { profileStore.profile }
    private var provider: AIProvider   { AIProviderSettings.currentProvider }
    private var hasKey: Bool {
        AIProviderSettings.isUserAPIKey || provider == .gemini
    }

    private var planSubtitle: String {
        if AIQuota.shared.hasOwnCredentials { return "Own API key · unlimited" }
        let left = AIQuota.shared.remaining(.scan) ?? AIQuota.freeScansPerDay
        return "\(left) of \(AIQuota.freeScansPerDay) free scans left today"
    }

    var body: some View {
        NavigationStack {
            ZStack { bgBase.ignoresSafeArea()
                ScrollView {
                VStack(spacing: 0) {
                    Text("Settings")
                        .font(.system(size: 28, weight: .black)).foregroundColor(textPrimary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 20).padding(.top, 56).padding(.bottom, 20)

                    // ── Subscription
                    SettingSection("ChiefMunch Plus") {
                        if storeManager.isSubscribed {
                            SettingRow(
                                icon: "star.fill",
                                label: "ChiefMunch Plus\(storeManager.activePlanTitle.map { " · \($0)" } ?? "")",
                                value: "Manage or cancel",
                                iconColor: cyan,
                                action: { showManage = true }
                            )
                        } else {
                            SettingRow(
                                icon: "star.fill", label: "Upgrade to Plus",
                                value: planSubtitle,
                                iconColor: cyan,
                                action: { showPaywall = true }
                            )
                        }
                    }

                    // ── Profile
                    SettingSection("Profile") {
                        SettingRow(icon: "person.fill",
                                   label: profile?.displayName ?? "Set up profile",
                                   value: profile.map { "\($0.age)y · \(String(format:"%.0f",useMetric ? $0.weightKg : $0.weightKg*2.20462)) \(useMetric ? "kg" : "lb")" } ?? "Tap to configure",
                                   action: { showProfile = true })
                    }

                    // ── AI Provider
                    SettingSection("AI Provider") {
                        if GeminiService.useAdvancedAIWaterfall {
                            // Show Groq Key
                            let hasGroqKey = AIProviderSettings.apiKey(for: .groq) != nil
                            SettingRow(icon: "bolt.fill", label: "Groq API Key (Fastest)",
                                       value: hasGroqKey ? "Custom Key ✓" : "Not set",
                                       iconColor: hasGroqKey ? cyan : colorError,
                                       action: {
                                           apiKeyEntryProvider = .groq
                                           apiKeyEntry = AIProviderSettings.apiKey(for: .groq) ?? ""
                                           showAPIKeyEntry = true
                                       })

                            // Show Gemini Key (as fallback)
                            let hasGemKey = AIProviderSettings.apiKey(for: .gemini) != nil
                            SettingRow(icon: "cloud.fill", label: "Cloudflare AI + Gemini",
                                       value: "Default Fallbacks ✓",
                                       iconColor: cyan,
                                       action: {
                                           // We can optionally still let them edit Gemini key
                                           apiKeyEntryProvider = .gemini
                                           apiKeyEntry = AIProviderSettings.apiKey(for: .gemini) ?? ""
                                           showAPIKeyEntry = true
                                       })
                        } else {
                            SettingRow(icon: "cpu", label: "Provider",
                                       value: provider.rawValue,
                                       action: { showProviderPicker = true })
                            SettingRow(icon: "key.fill", label: "API Key",
                                       value: hasKey ? (AIProviderSettings.isUserAPIKey ? "Custom Key ✓" : "Default Key ✓") : "Not set",
                                       iconColor: hasKey ? cyan : colorError,
                                       action: { apiKeyEntry = AIProviderSettings.isUserAPIKey ? (AIProviderSettings.currentAPIKey ?? "") : ""; showAPIKeyEntry = true })
                        }

                        NavigationLink {
                            DatabaseKeysView()
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "square.stack.3d.up.fill").foregroundColor(cyan).frame(width: 20)
                                Text("Database Keys").font(.system(size: 15, weight: .medium)).foregroundColor(textPrimary)
                                Spacer()
                                Image(systemName: "chevron.right").font(.system(size: 12)).foregroundColor(Color(hex: 0x52525B))
                            }
                            .padding(.horizontal, 16).padding(.vertical, 13)
                            .background(bgSurface)
                            .cornerRadius(12)
                            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))
                        }
                        .buttonStyle(.plain)
                        .padding(.horizontal, 16).padding(.bottom, 4)
                    }

                    // ── Email Logging
                    SettingSection("Email Ingestion") {
                        NavigationLink {
                            EmailLoggingScreen()
                                .environment(foodStore)
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "envelope.fill").foregroundColor(cyan).frame(width: 20)
                                Text("Email Logging").font(.system(size: 15, weight: .medium)).foregroundColor(textPrimary)
                                Spacer()
                                Image(systemName: "chevron.right").font(.system(size: 12)).foregroundColor(Color(hex: 0x52525B))
                            }
                            .padding(.horizontal, 16).padding(.vertical, 13)
                            .background(bgSurface)
                            .cornerRadius(12)
                            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))
                        }
                        .buttonStyle(.plain)
                        .padding(.horizontal, 16).padding(.bottom, 4)
                    }

                    // ── Appearance
                    SettingSection("Appearance") {
                        // Theme color swatches
                        VStack(alignment: .leading, spacing: 10) {
                            Text("App Color")
                                .font(.system(size: 14, weight: .medium)).foregroundColor(textSecondary)
                                .padding(.horizontal, 16).padding(.top, 14)
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 12) {
                                    ForEach(AppThemeColor.allCases) { color in
                                        let isSelected = themeColorRaw == color.rawValue
                                        Circle()
                                            .fill(color.color)
                                            .frame(width: 34, height: 34)
                                            .overlay(Circle().strokeBorder(isSelected ? textPrimary : Color.clear, lineWidth: 2.5))
                                            .shadow(color: isSelected ? color.color.opacity(0.5) : .clear, radius: 6)
                                            .onTapGesture { themeColorRaw = color.rawValue }
                                    }
                                }
                                .padding(.horizontal, 16).padding(.bottom, 14)
                            }
                        }
                        .background(bgSurface)
                        .cornerRadius(14)
                        .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(bgOverlay))
                        .padding(.horizontal, 16).padding(.bottom, 6)

                        // Dark/Light/System
                        Picker("Appearance", selection: $appearanceMode) {
                            Text("System").tag("system")
                            Text("Light").tag("light")
                            Text("Dark").tag("dark")
                        }
                        .pickerStyle(.segmented)
                        .padding(.horizontal, 16).padding(.bottom, 8)
                    }

                    // ── Units
                    SettingSection("Units") {
                        ToggleRow(icon: "ruler", label: "Use Metric (kg, cm)", isOn: $useMetric)
                    }

                    // ── Goals
                    SettingSection("Goals") {
                        ToggleRow(icon: "calendar.badge.clock", label: "Weekly Rolling Goals", isOn: $weeklyRollingEnabled)
                    }

                    // ── Health
                    SettingSection("Health") {
                        SettingRow(icon: "heart.fill", label: "HealthKit",
                                   value: healthKit.isAuthorized ? "Connected" : "Connect",
                                   iconColor: healthKit.isAuthorized ? Color(hex: 0x34D399) : textMuted,
                                   action: { Task { await healthKit.requestAuthorization() } })
                    }

                    // ── Notifications
                    SettingSection("Notifications") {
                        ToggleRow(
                            icon: "bell.fill",
                            label: "Daily Reminders",
                            isOn: Binding(
                                get: { notificationsEnabled },
                                set: { newValue in
                                    if newValue {
                                        Task {
                                            await notifManager.requestAuthorization()
                                            if notifManager.isAuthorized {
                                                notificationsEnabled = true
                                                notifManager.rearmNotifications(enabled: true)
                                            } else {
                                                notificationsEnabled = false
                                                notifManager.rearmNotifications(enabled: false)
                                            }
                                        }
                                    } else {
                                        notificationsEnabled = false
                                        notifManager.rearmNotifications(enabled: false)
                                    }
                                }
                            )
                        )
                    }

                    // ── Data
                    SettingSection("Data") {
                        SettingRow(icon: "trash.fill", label: "Clear All Data",
                                   value: "", iconColor: colorError, labelColor: colorError,
                                   action: { showClearConfirm = true })
                    }

                    Spacer().frame(height: 100)
                }
            }
            .sheet(isPresented: $showProviderPicker) { ProviderPickerSheet() }
            .sheet(isPresented: $showAPIKeyEntry) {
                APIKeySheet(provider: GeminiService.useAdvancedAIWaterfall ? apiKeyEntryProvider : provider, key: $apiKeyEntry)
            }
            .sheet(isPresented: $showPaywall) { PlusPaywallView().environment(storeManager) }
            .sheet(isPresented: $showManage) { ManageSubscriptionView().environment(storeManager) }
            .confirmationDialog("Clear all data?", isPresented: $showClearConfirm, titleVisibility: .visible) {
                Button("Delete Everything", role: .destructive) {
                    foodStore.clearAll()
                }
                Button("Cancel", role: .cancel) {}
            } message: {
                Text("This will erase your food log, weight history, and chat history. This cannot be undone.")
            }
        }
    }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Reusable setting rows
// ─────────────────────────────────────────────────────────────

private struct SettingSection<Content: View>: View {
    let title: String
    @ViewBuilder let content: () -> Content
    init(_ title: String, @ViewBuilder content: @escaping () -> Content) {
        self.title = title; self.content = content
    }
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title).font(.system(size: 11, weight: .semibold)).foregroundColor(cyan)
                .padding(.horizontal, 20).padding(.top, 16)
            content()
        }
    }
}

private struct SettingRow: View {
    let icon: String; let label: String; let value: String
    var iconColor: Color = Color(hex: 0x00D4D4)
    var labelColor: Color = Color(hex: 0xFAFAFA)
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon).foregroundColor(iconColor).frame(width: 20)
                Text(label).font(.system(size: 15, weight: .medium)).foregroundColor(labelColor)
                Spacer()
                if !value.isEmpty {
                    Text(value).font(.system(size: 13)).foregroundColor(Color(hex: 0x52525B))
                }
                Image(systemName: "chevron.right").font(.system(size: 12)).foregroundColor(Color(hex: 0x52525B))
            }
            .padding(.horizontal, 16).padding(.vertical, 13)
            .background(bgSurface)
            .cornerRadius(12)
            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))
        }
        .buttonStyle(.plain)
        .padding(.horizontal, 16).padding(.bottom, 4)
    }
}

private struct ToggleRow: View {
    let icon: String; let label: String; @Binding var isOn: Bool
    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon).foregroundColor(cyan).frame(width: 20)
            Text(label).font(.system(size: 15, weight: .medium)).foregroundColor(textPrimary)
            Spacer()
            Toggle("", isOn: $isOn).labelsHidden().tint(cyan)
        }
        .padding(.horizontal, 16).padding(.vertical, 12)
        .background(bgSurface)
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))
        .padding(.horizontal, 16).padding(.bottom, 4)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Provider picker sheet
// ─────────────────────────────────────────────────────────────

private struct ProviderPickerSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var selected = AIProviderSettings.currentProvider
    var body: some View {
        NavigationStack {
            List(AIProvider.allCases, id: \.self) { provider in
                Button {
                    AIProviderSettings.currentProvider = provider
                    AIProviderSettings.currentModel = provider.models.first ?? ""
                    selected = provider; dismiss()
                } label: {
                    HStack {
                        Text(provider.rawValue).foregroundColor(textPrimary)
                        Spacer()
                        if provider == selected { Image(systemName: "checkmark").foregroundColor(cyan) }
                    }
                }
                .listRowBackground(bgSurface)
            }
            .scrollContentBackground(.hidden)
            .background(bgBase)
            .navigationTitle("AI Provider").navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(bgSurface, for: .navigationBar)
            .toolbarColorScheme(.dark, for: .navigationBar)
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - API key entry sheet
// ─────────────────────────────────────────────────────────────

private struct APIKeySheet: View {
    let provider: AIProvider
    @Binding var key: String
    @Environment(\.dismiss) private var dismiss
    @State private var showKey = false
    var body: some View {
        VStack(spacing: 20) {
            Text("\(provider.rawValue) API Key")
                .font(.system(size: 18, weight: .bold)).foregroundColor(textPrimary).padding(.top, 24)
            HStack {
                Group {
                    if showKey { TextField("API Key", text: $key) }
                    else { SecureField("API Key", text: $key) }
                }
                .padding(12).background(bgSurface2).cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))
                .foregroundColor(textPrimary).tint(cyan)
                Button { showKey.toggle() } label: {
                    Image(systemName: showKey ? "eye.slash" : "eye").foregroundColor(textMuted)
                }
            }
            .padding(.horizontal, 24)
            Text("Stored in the iOS Keychain on this device only, never sent to ChiefMunch. Have more than one key? Separate them with commas and ChiefMunch moves to the next one when a key hits its rate limit.")
                .font(.system(size: 12)).foregroundColor(textMuted)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 24)
            HStack(spacing: 12) {
                Button("Clear") {
                    AIProviderSettings.setAPIKey(nil, for: provider); key = ""; dismiss()
                }
                .foregroundColor(colorError).padding(.horizontal, 20).padding(.vertical, 12)
                .background(colorError.opacity(0.1)).cornerRadius(10)
                Button("Save") {
                    AIProviderSettings.setAPIKey(key.isEmpty ? nil : key, for: provider); dismiss()
                }
                .foregroundColor(bgBase).padding(.horizontal, 20).padding(.vertical, 12)
                .background(cyan).cornerRadius(10).fontWeight(.bold)
            }
            Spacer()
        }
        .background(bgBase)
        .presentationDetents([.medium])
    }
}
