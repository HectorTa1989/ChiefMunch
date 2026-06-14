// EmailLoggingScreen.swift
// ChiefMunch — Email receipt logging setup & sync UI

import SwiftUI

private let cyan          = Color(hex: 0x00D4D4)
private let bgBase        = Color(hex: 0x09090B)
private let bgSurface     = Color(hex: 0x0C0C0F)
private let bgSurface2    = Color(hex: 0x141418)
private let bgOverlay     = Color(hex: 0x27272A)
private let textPrimary   = Color(hex: 0xFAFAFA)
private let textSecondary = Color(hex: 0xA1A1AA)
private let textMuted     = Color(hex: 0x52525B)

struct EmailLoggingScreen: View {
    @Environment(FoodStore.self) private var foodStore
    @AppStorage("emailSyncToken") private var emailSyncToken = ""
    @Environment(\.dismiss) private var dismiss

    @State private var isSyncing = false
    @State private var syncMessage: String? = nil
    @State private var isCopied = false

    private var forwardingEmail: String {
        "log+\(emailSyncToken)@log.chiefmunch.app"
    }

    var body: some View {
        ZStack {
            bgBase.ignoresSafeArea()

            ScrollView {
                VStack(spacing: 24) {
                    // Header Card
                    VStack(alignment: .leading, spacing: 12) {
                        HStack {
                            Image(systemName: "envelope.fill")
                                .foregroundColor(cyan)
                                .font(.system(size: 24))
                            Text("Zero-UI Email Logging")
                                .font(.system(size: 18, weight: .bold))
                                .foregroundColor(textPrimary)
                        }
                        
                        Text("Forward receipt confirmation emails from UberEats, DoorDash, Grubhub, or restaurants to your personal email inbox below, and ChiefMunch will automatically parse the dishes, compute macros, and log them into your diary.")
                            .font(.system(size: 14))
                            .foregroundColor(textSecondary)
                            .lineSpacing(4)
                    }
                    .padding(20)
                    .background(bgSurface)
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
                    .padding(.horizontal, 16)

                    // Email Display Card
                    VStack(alignment: .leading, spacing: 10) {
                        Text("YOUR PERSONAL DIARY EMAIL")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundColor(cyan)
                        
                        HStack {
                            Text(forwardingEmail)
                                .font(.system(size: 14, weight: .medium))
                                .foregroundColor(textPrimary)
                                .lineLimit(1)
                                .minimumScaleFactor(0.8)
                            
                            Spacer()
                            
                            Button {
                                UIPasteboard.general.string = forwardingEmail
                                withAnimation {
                                    isCopied = true
                                }
                                Task {
                                    try? await Task.sleep(nanoseconds: 2 * 1_000_000_000)
                                    withAnimation {
                                        isCopied = false
                                    }
                                }
                            } label: {
                                Image(systemName: isCopied ? "checkmark.circle.fill" : "doc.on.doc.fill")
                                    .foregroundColor(isCopied ? Color(hex: 0x10B981) : cyan)
                                    .font(.system(size: 16))
                            }
                        }
                        .padding(14)
                        .background(bgSurface2)
                        .cornerRadius(10)
                        
                        if isCopied {
                            Text("Email copied to clipboard!")
                                .font(.system(size: 12))
                                .foregroundColor(Color(hex: 0x10B981))
                                .frame(maxWidth: .infinity, alignment: .trailing)
                        }
                    }
                    .padding(20)
                    .background(bgSurface)
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
                    .padding(.horizontal, 16)

                    // Sync Trigger Card
                    VStack(spacing: 14) {
                        Button {
                            runManualSync()
                        } label: {
                            HStack {
                                if isSyncing {
                                    ProgressView().tint(bgBase)
                                } else {
                                    Image(systemName: "arrow.clockwise")
                                        .font(.system(size: 16, weight: .bold))
                                }
                                Text(isSyncing ? "Syncing..." : "Sync Ingested Emails")
                                    .font(.system(size: 16, weight: .bold))
                            }
                            .foregroundColor(bgBase)
                            .frame(maxWidth: .infinity)
                            .frame(height: 48)
                            .background(cyan)
                            .cornerRadius(12)
                        }
                        .disabled(isSyncing)
                        
                        if let msg = syncMessage {
                            Text(msg)
                                .font(.system(size: 13, weight: .medium))
                                .foregroundColor(cyan)
                                .multilineTextAlignment(.center)
                        }
                    }
                    .padding(20)
                    .background(bgSurface)
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
                    .padding(.horizontal, 16)

                    // How it works / Rules Card
                    VStack(alignment: .leading, spacing: 14) {
                        Text("How to use:")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(textPrimary)
                        
                        BulletRow("Forward the original official email receipt (not screenshots or print-outs).")
                        BulletRow("Currently supports UberEats, DoorDash, Starbucks, and major restaurant email confirmations.")
                        BulletRow("It can take up to 2-3 minutes for the system to process forwarded emails.")
                    }
                    .padding(20)
                    .background(bgSurface)
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(bgOverlay))
                    .padding(.horizontal, 16)
                }
                .padding(.vertical, 20)
            }
        }
        .navigationTitle("Email Logging")
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(bgSurface, for: .navigationBar)
        .toolbarColorScheme(.dark, for: .navigationBar)
    }

    private func runManualSync() {
        isSyncing = true
        syncMessage = nil
        
        Task {
            let count = await foodStore.syncEmailIngestedEntries(token: emailSyncToken)
            await MainActor.run {
                isSyncing = false
                if count > 0 {
                    syncMessage = "Successfully synced \(count) new food entries! 🎉"
                } else {
                    syncMessage = "Diary is up to date. No new entries found."
                }
            }
        }
    }
}

private struct BulletRow: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            Text("•").foregroundColor(cyan).font(.system(size: 16, weight: .bold))
            Text(text)
                .font(.system(size: 13))
                .foregroundColor(textSecondary)
                .lineLimit(nil)
        }
    }
}
