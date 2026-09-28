// PlusPaywallView.swift
// ChiefMunch
//
// Named PlusPaywallView (not PaywallView) because RevenueCatUI exports a
// `PaywallView` of its own.

import SwiftUI
import RevenueCat
import RevenueCatUI

enum LegalLinks {
    static let privacy = URL(string: "https://chiefmunch-email-worker.hectorta1989.workers.dev/privacy")!
    static let terms   = URL(string: "https://chiefmunch-email-worker.hectorta1989.workers.dev/terms")!
}

struct PlusPaywallView: View {
    @Environment(StoreManager.self) private var storeManager
    @Environment(\.dismiss) private var dismiss

    var onSubscribed: (() -> Void)?

    var body: some View {
        Group {
            if storeManager.mode == .revenueCat {
                dashboardPaywall
            } else {
                CustomPlusPaywall()
            }
        }
        .onChange(of: storeManager.isSubscribed) { _, subscribed in
            guard subscribed else { return }
            onSubscribed?()
            dismiss()
        }
    }

    /// The paywall designed in the RevenueCat dashboard (RevenueCat's default
    /// layout until one is designed), so copy and pricing presentation can be
    /// changed and A/B tested without an app update.
    private var dashboardPaywall: some View {
        VStack(spacing: 0) {
            Group {
                if let offering = storeManager.currentOffering {
                    RevenueCatUI.PaywallView(offering: offering, displayCloseButton: true)
                } else {
                    // Offerings still loading: RevenueCat resolves the current one itself.
                    RevenueCatUI.PaywallView(displayCloseButton: true)
                }
            }
            .onPurchaseCompleted { customerInfo in
                storeManager.apply(customerInfo)
            }
            .onRestoreCompleted { customerInfo in
                storeManager.apply(customerInfo)
            }
            PaywallFooterLinks()
                .padding(.vertical, 8)
        }
    }
}

// MARK: - Legal + BYOK footer

/// Terms and Privacy links are required in the purchase flow (App Review 3.1.2).
struct PaywallFooterLinks: View {
    var body: some View {
        VStack(spacing: 6) {
            #if DEBUG
            if RevenueCatConfig.isTestStore {
                Text("RevenueCat Test Store — purchases here are simulated.")
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(.orange)
            }
            #endif
            Text("Already pay for an AI provider? You can add your own API key in Settings instead of subscribing.")
                .font(.caption2)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 32)
            HStack(spacing: 16) {
                Link("Terms of Use", destination: LegalLinks.terms)
                Link("Privacy Policy", destination: LegalLinks.privacy)
            }
            .font(.caption)
        }
    }
}

// MARK: - Custom paywall (StoreKit debug builds and key-less builds)

private struct CustomPlusPaywall: View {
    @Environment(StoreManager.self) private var storeManager
    @Environment(\.dismiss) private var dismiss

    @State private var selectedProduct: PlusProduct?

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                HStack {
                    Spacer()
                    Button { dismiss() } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.title2)
                            .foregroundStyle(.secondary)
                    }
                    .accessibilityLabel("Close")
                }
                .padding(.horizontal, 20)
                .padding(.top, 12)

                VStack(spacing: 10) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 22, style: .continuous)
                            .fill(LinearGradient(colors: AppColors.calorieGradient,
                                                 startPoint: .topLeading, endPoint: .bottomTrailing))
                            .frame(width: 80, height: 80)
                        Image(systemName: "fork.knife.circle.fill")
                            .font(.system(size: 44))
                            .foregroundStyle(.white)
                    }
                    Text("ChiefMunch Plus")
                        .font(.system(size: 28, weight: .black, design: .rounded))
                    Text("No API key needed. Higher daily AI limits, with Gemini 2.5 Flash first for scans and your Coach.")
                        .font(.system(.callout, design: .rounded))
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                .padding(.horizontal, 24)

                VStack(spacing: 10) {
                    if storeManager.mode == .unavailable {
                        Text("Subscriptions aren't available in this build.")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    } else if storeManager.products.isEmpty {
                        ProgressView()
                    }
                    ForEach(storeManager.products) { product in
                        PlanCard(product: product,
                                 isSelected: selectedProduct?.id == product.id,
                                 onTap: { selectedProduct = product })
                    }

                    // Only what Plus actually adds; everything else is free for everyone.
                    VStack(alignment: .leading, spacing: 6) {
                        featureRow("\(AIQuota.plusScansPerDay) AI food scans per day (free: \(AIQuota.freeScansPerDay))")
                        featureRow("\(AIQuota.plusCoachPerDay) Coach messages per day (free: \(AIQuota.freeCoachPerDay))")
                        featureRow("Gemini 2.5 Flash first for photo analysis and Coach")
                        featureRow("No API key or AI account needed")
                    }
                    .font(.system(.footnote, design: .rounded))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.top, 6)
                }
                .padding(.horizontal, 24)

                VStack(spacing: 10) {
                    Button {
                        guard let product = selectedProduct else { return }
                        storeManager.purchase(product)
                    } label: {
                        Group {
                            if storeManager.isPurchasing {
                                ProgressView().tint(.white)
                            } else {
                                Text(buttonTitle)
                                    .font(.system(.body, design: .rounded, weight: .bold))
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .frame(height: 54)
                        .background(AppColors.calorie)
                        .foregroundStyle(.white)
                        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                    }
                    .disabled(selectedProduct == nil || storeManager.isPurchasing)
                    .padding(.horizontal, 24)

                    if let error = storeManager.purchaseError {
                        Text(error)
                            .font(.caption)
                            .foregroundStyle(.red)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 24)
                    }

                    Button("Restore Purchases") { storeManager.restorePurchases() }
                        .font(.system(.footnote, design: .rounded))

                    // Price, period and trial terms beside the purchase button.
                    Text(disclosure)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 28)

                    PaywallFooterLinks()
                }
                .padding(.bottom, 32)
            }
        }
        .onAppear { selectDefault() }
        .onChange(of: storeManager.products.count) { _, _ in selectDefault() }
    }

    private var buttonTitle: String {
        guard let product = selectedProduct else { return "Subscribe" }
        return product.offerTerms != nil ? "Start free trial" : "Subscribe · \(product.displayPrice)"
    }

    private var disclosure: String {
        guard let product = selectedProduct else {
            return "Payment is charged to your Apple ID."
        }
        // Trial terms carry no full stop of their own, and without one this ran
        // into the next sentence: "…/ year Payment is charged…".
        var terms = product.offerTerms ?? product.detail
        if !terms.hasSuffix(".") { terms += "." }

        if product.period == .lifetime {
            return "\(terms) A one-off purchase, not a subscription: nothing renews. Payment is charged to your Apple ID."
        }
        return "\(terms) Payment is charged to your Apple ID. Renews automatically unless cancelled at least 24 hours before the end of the current period. Manage or cancel in Settings → ChiefMunch Plus or in your App Store account."
    }

    private func selectDefault() {
        if selectedProduct == nil {
            selectedProduct = storeManager.products.first { $0.period == .yearly } ?? storeManager.products.first
        }
    }

    private func featureRow(_ text: String) -> some View {
        Label(text, systemImage: "checkmark.circle.fill")
            .symbolRenderingMode(.hierarchical)
            .foregroundStyle(AppColors.calorie, .secondary)
    }
}

private struct PlanCard: View {
    let product: PlusProduct
    let isSelected: Bool
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(product.title)
                            .font(.system(.body, design: .rounded, weight: .semibold))
                        if let badge = product.badge {
                            Text(badge)
                                .font(.system(.caption2, design: .rounded, weight: .bold))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 2)
                                .background(AppColors.calorie)
                                .foregroundStyle(.white)
                                .clipShape(Capsule())
                        }
                    }
                    Text(product.offerTerms ?? product.detail)
                        .font(.system(.caption, design: .rounded))
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Text(product.displayPrice)
                    .font(.system(.body, design: .rounded, weight: .bold))
                    .foregroundStyle(isSelected ? AppColors.calorie : .primary)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
            .background(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .fill(isSelected ? AppColors.calorie.opacity(0.08) : Color(.secondarySystemBackground))
                    .overlay(
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .strokeBorder(isSelected ? AppColors.calorie : Color.clear, lineWidth: 2)
                    )
            )
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Manage subscription

/// Self-service management: cancel, restore, get help — without hunting
/// through iOS Settings.
struct ManageSubscriptionView: View {
    @Environment(StoreManager.self) private var storeManager
    @Environment(\.dismiss) private var dismiss
    @State private var showStoreKitManage = false

    var body: some View {
        switch storeManager.mode {
        case .revenueCat:
            CustomerCenterView()
                .onDisappear { Task { await storeManager.checkEntitlements() } }
        case .storeKitDebug, .unavailable:
            NavigationStack {
                VStack(spacing: 16) {
                    Text(storeManager.isSubscribed
                         ? "ChiefMunch Plus · \(storeManager.activePlanTitle ?? "active")"
                         : "No active subscription")
                        .font(.headline)
                    Button("Manage in App Store") { showStoreKitManage = true }
                        .buttonStyle(.borderedProminent)
                    Button("Restore Purchases") { storeManager.restorePurchases() }
                }
                .padding()
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
                }
                .manageSubscriptionsSheet(isPresented: $showStoreKitManage)
            }
        }
    }
}
