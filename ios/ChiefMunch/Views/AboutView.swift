// AboutView.swift
// ChiefMunch

import SwiftUI

struct AboutView: View {
    private let cyan        = Color(hex: 0x00D4D4)
    private let bgBase      = Color(hex: 0x09090B)
    private let bgSurface   = Color(hex: 0x0C0C0F)
    private let bgOverlay   = Color(hex: 0x27272A)
    private let textPrimary = Color(hex: 0xFAFAFA)
    private let textSecondary = Color(hex: 0xA1A1AA)
    private let textMuted   = Color(hex: 0x52525B)

    private let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"

    var body: some View {
        ZStack { bgBase.ignoresSafeArea()
            ScrollView {
                VStack(spacing: 0) {
                    Spacer().frame(height: 56)

                    // App icon
                    ZStack {
                        RoundedRectangle(cornerRadius: 24, style: .continuous)
                            .fill(LinearGradient(colors: [cyan, Color(hex: 0x00FFFF)],
                                                 startPoint: .topLeading, endPoint: .bottomTrailing))
                            .frame(width: 88, height: 88)
                            .shadow(color: cyan.opacity(0.4), radius: 12)
                        Text("CM").font(.system(size: 34, weight: .black)).foregroundColor(bgBase)
                    }

                    Spacer().frame(height: 16)

                    Text("ChiefMunch").font(.system(size: 26, weight: .black)).foregroundColor(textPrimary)
                    Text("v\(version)").font(.system(size: 14)).foregroundColor(textMuted).padding(.top, 2)

                    Spacer().frame(height: 32)

                    // Links
                    VStack(spacing: 8) {
                        AboutRow(icon: "chevron.left.forwardslash.chevron.right",
                                 label: "Source Code",
                                 subtitle: "github.com/HectorTa1989/chiefmunch")
                        AboutRow(icon: "hand.raised.fill",
                                 label: "Privacy Policy",
                                 subtitle: "No data collected or sold to third parties")
                        AboutRow(icon: "star.fill",
                                 label: "Rate on App Store",
                                 subtitle: "Help others discover ChiefMunch")
                        AboutRow(icon: "bubble.left.fill",
                                 label: "Send Feedback",
                                 subtitle: "Open an issue on GitHub")
                    }
                    .padding(.horizontal, 16)

                    Spacer().frame(height: 20)

                    // Open source credits
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Built on Open Source")
                            .font(.system(size: 12, weight: .semibold)).foregroundColor(cyan)
                        Text("ChiefMunch is a commercial white-label of fud-ai by Apoorv Darshan (MIT). Uses Open Food Facts (ODbL), RevenueCat SDK, SwiftUI, HealthKit, and Apple Speech framework.")
                            .font(.system(size: 12)).foregroundColor(textSecondary)
                    }
                    .padding(16)
                    .background(bgSurface)
                    .cornerRadius(14)
                    .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(bgOverlay))
                    .padding(.horizontal, 16)

                    Spacer().frame(height: 100)
                }
            }
        }
    }
}

private struct AboutRow: View {
    let icon: String; let label: String; let subtitle: String
    private let cyan      = Color(hex: 0x00D4D4)
    private let bgSurface = Color(hex: 0x0C0C0F)
    private let bgOverlay = Color(hex: 0x27272A)
    private let textPrimary   = Color(hex: 0xFAFAFA)
    private let textMuted     = Color(hex: 0x52525B)

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon).foregroundColor(cyan).frame(width: 20)
            VStack(alignment: .leading, spacing: 2) {
                Text(label).font(.system(size: 15, weight: .medium)).foregroundColor(textPrimary)
                Text(subtitle).font(.system(size: 12)).foregroundColor(textMuted)
            }
            Spacer()
            Image(systemName: "chevron.right").font(.system(size: 12)).foregroundColor(textMuted)
        }
        .padding(14)
        .background(bgSurface)
        .cornerRadius(12)
        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(bgOverlay))
    }
}
