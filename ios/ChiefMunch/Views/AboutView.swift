// AboutView.swift
// ChiefMunch

import SwiftUI
import StoreKit

struct AboutView: View {
    @Environment(\.openURL) private var openURL
    @Environment(\.requestReview) private var requestReview
    private let supportEmail = (Bundle.main.object(forInfoDictionaryKey: "ChiefMunchSupportEmail") as? String) ?? ""
    private var cyan: Color { cyanAccent }
    // Use global dynamic colors defined in Theme.swift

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
                        Button { openURL(LegalLinks.privacy) } label: {
                            AboutRow(icon: "hand.raised.fill",
                                     label: "Privacy Policy",
                                     subtitle: "What leaves your device, and what doesn't")
                        }.buttonStyle(.plain)
                        Button { openURL(LegalLinks.terms) } label: {
                            AboutRow(icon: "doc.text.fill",
                                     label: "Terms of Use",
                                     subtitle: "Subscriptions, AI estimates and your responsibilities")
                        }.buttonStyle(.plain)
                        Button { requestReview() } label: {
                            AboutRow(icon: "star.fill",
                                     label: "Rate ChiefMunch",
                                     subtitle: "Help others discover ChiefMunch")
                        }.buttonStyle(.plain)
                        if !supportEmail.isEmpty, !supportEmail.contains("$("),
                           let mail = URL(string: "mailto:\(supportEmail)?subject=ChiefMunch%20feedback") {
                            Button { openURL(mail) } label: {
                                AboutRow(icon: "bubble.left.fill",
                                         label: "Send Feedback",
                                         subtitle: supportEmail)
                            }.buttonStyle(.plain)
                        }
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
