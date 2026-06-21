// DatabaseKeysView.swift
// ChiefMunch — Configures USDA & FatSecret API Keys (Obsidian Cyan style)

import SwiftUI

struct DatabaseKeysView: View {
    @Environment(\.dismiss) private var dismiss

    @State private var usdaApiKey: String = ""
    @State private var fatsecretClientId: String = ""
    @State private var fatsecretClientSecret: String = ""

    @State private var showUsdaKey = false
    @State private var showFsSecret = false

    private let cyan          = Color(hex: 0x00D4D4)
    private let bgBase        = Color(hex: 0x09090B)
    private let bgSurface     = Color(hex: 0x0C0C0F)
    private let bgSurface2    = Color(hex: 0x141418)
    private let bgOverlay     = Color(hex: 0x27272A)
    private let textPrimary   = Color(hex: 0xFAFAFA)
    private let textSecondary = Color(hex: 0xA1A1AA)
    private let textMuted     = Color(hex: 0x52525B)

    var body: some View {
        ZStack {
            bgBase.ignoresSafeArea()

            ScrollView {
                VStack(spacing: 24) {
                    // Header Description
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Nutrient Database Keys")
                            .font(.system(size: 24, weight: .black))
                            .foregroundColor(textPrimary)

                        Text("Ground AI macro estimations with official USDA public databases and FatSecret searches. This is stored securely on your device.")
                            .font(.system(size: 14))
                            .foregroundColor(textSecondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 20)
                    .padding(.top, 20)

                    // USDA API Key section
                    VStack(alignment: .leading, spacing: 8) {
                        Text("USDA API Key")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(cyan)

                        HStack {
                            if showUsdaKey {
                                TextField("DEMO_KEY", text: $usdaApiKey)
                                    .autocorrectionDisabled()
                                    .textInputAutocapitalization(.never)
                            } else {
                                SecureField("DEMO_KEY", text: $usdaApiKey)
                                    .autocorrectionDisabled()
                                    .textInputAutocapitalization(.never)
                            }

                            Button {
                                showUsdaKey.toggle()
                            } label: {
                                Image(systemName: showUsdaKey ? "eye.slash" : "eye")
                                    .foregroundColor(textMuted)
                            }
                        }
                        .padding(14)
                        .background(bgSurface)
                        .cornerRadius(12)
                        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))
                        .foregroundColor(textPrimary)
                        .tint(cyan)

                        Text("Free keys can be obtained at api.data.gov. Defaults to DEMO_KEY.")
                            .font(.system(size: 12))
                            .foregroundColor(textMuted)
                    }
                    .padding(.horizontal, 20)

                    // FatSecret Client Credentials section
                    VStack(alignment: .leading, spacing: 12) {
                        Text("FatSecret Credentials")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(cyan)

                        VStack(spacing: 12) {
                            // Client ID
                            VStack(alignment: .leading, spacing: 6) {
                                Text("Client ID")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(textSecondary)

                                TextField("FatSecret Client ID", text: $fatsecretClientId)
                                    .autocorrectionDisabled()
                                    .textInputAutocapitalization(.never)
                                    .padding(14)
                                    .background(bgSurface2)
                                    .cornerRadius(10)
                                    .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(bgOverlay))
                                    .foregroundColor(textPrimary)
                                    .tint(cyan)
                            }

                            // Client Secret
                            VStack(alignment: .leading, spacing: 6) {
                                Text("Client Secret")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(textSecondary)

                                HStack {
                                    if showFsSecret {
                                        TextField("FatSecret Client Secret", text: $fatsecretClientSecret)
                                            .autocorrectionDisabled()
                                            .textInputAutocapitalization(.never)
                                    } else {
                                        SecureField("FatSecret Client Secret", text: $fatsecretClientSecret)
                                            .autocorrectionDisabled()
                                            .textInputAutocapitalization(.never)
                                    }

                                    Button {
                                        showFsSecret.toggle()
                                    } label: {
                                        Image(systemName: showFsSecret ? "eye.slash" : "eye")
                                            .foregroundColor(textMuted)
                                    }
                                }
                                .padding(14)
                                .background(bgSurface2)
                                .cornerRadius(10)
                                .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(bgOverlay))
                                .foregroundColor(textPrimary)
                                .tint(cyan)
                            }
                        }
                        .padding(16)
                        .background(bgSurface)
                        .cornerRadius(14)
                        .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(bgOverlay))

                        Text("Register a free API account at platform.fatsecret.com to search brand names and barcodes.")
                            .font(.system(size: 12))
                            .foregroundColor(textMuted)
                    }
                    .padding(.horizontal, 20)

                    // Actions
                    VStack(spacing: 12) {
                        Button {
                            saveKeys()
                            dismiss()
                        } label: {
                            Text("Save Configuration")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundColor(bgBase)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 14)
                                .background(cyan)
                                .cornerRadius(12)
                                .shadow(color: cyan.opacity(0.3), radius: 6)
                        }

                        Button {
                            dismiss()
                        } label: {
                            Text("Cancel")
                                .font(.system(size: 15, weight: .medium))
                                .foregroundColor(textSecondary)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                        }
                    }
                    .padding(.horizontal, 20)
                    .padding(.top, 16)
                }
            }
        }
        .onAppear {
            loadKeys()
        }
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(bgSurface, for: .navigationBar)
        .toolbarColorScheme(.dark, for: .navigationBar)
    }

    private func loadKeys() {
        usdaApiKey = UserDefaults.standard.string(forKey: "usdaApiKey") ?? "DEMO_KEY"
        fatsecretClientId = UserDefaults.standard.string(forKey: "fatsecretClientId") ?? ""
        fatsecretClientSecret = UserDefaults.standard.string(forKey: "fatsecretClientSecret") ?? ""
    }

    private func saveKeys() {
        let cleanUsda = usdaApiKey.trimmingCharacters(in: .whitespacesAndNewlines)
        UserDefaults.standard.set(cleanUsda.isEmpty ? "DEMO_KEY" : cleanUsda, forKey: "usdaApiKey")
        
        UserDefaults.standard.set(fatsecretClientId.trimmingCharacters(in: .whitespacesAndNewlines), forKey: "fatsecretClientId")
        UserDefaults.standard.set(fatsecretClientSecret.trimmingCharacters(in: .whitespacesAndNewlines), forKey: "fatsecretClientSecret")
    }
}
