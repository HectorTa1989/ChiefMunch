// PaywallView.swift
// ChiefMunch

import SwiftUI

struct PaywallView: View {
    @Environment(StoreManager.self) private var storeManager
    @Environment(\.dismiss) private var dismiss

    @State private var selectedProduct: PlusProduct?
    @State private var didNotifySubscription = false

    var onSubscribed: (() -> Void)?

    var body: some View {
        VStack(spacing: 0) {
            Spacer()

            // Hero
            VStack(spacing: 10) {
                ZStack {
                    RoundedRectangle(cornerRadius: 22, style: .continuous)
                        .fill(
                            LinearGradient(
                                colors: AppColors.calorieGradient,
                                startPoint: .topLeading,
                                endPoint: .bottomTrailing
                            )
                        )
                        .frame(width: 80, height: 80)
                        .shadow(color: AppColors.calorie.opacity(0.35), radius: 12, y: 6)

                    Image(systemName: "fork.knife.circle.fill")
                        .font(.system(size: 44))
                        .foregroundStyle(.white)
                }

                Text("ChiefMunch Plus")
                    .font(.system(size: 28, weight: .black, design: .rounded))

                Text("No API key needed. AI food scans,\nvoice logging, and your personal Chef Coach.")
                    .font(.system(.callout, design: .rounded))
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }
            .padding(.horizontal, 24)

            Spacer()

            // Plan cards
            VStack(spacing: 10) {
                ForEach(planOrder()) { product in
                    PaywallPlanCard(
                        product: product,
                        isSelected: selectedProduct?.productId == product.productId,
                        onTap: { selectedProduct = product }
                    )
                }

                // Feature list
                VStack(alignment: .leading, spacing: 6) {
                    featureRow("30 AI food scans per day")
                    featureRow("20 voice transcriptions per day")
                    featureRow("20 Chef Coach messages per day")
                    featureRow("Health Connect & HealthKit sync")
                    featureRow("Home-screen widgets · watchOS companion")
                    featureRow("Switch back to BYOK anytime")
                }
                .font(.system(.footnote, design: .rounded))
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.top, 6)
            }
            .padding(.horizontal, 24)

            Spacer()

            // Subscribe button
            VStack(spacing: 10) {
                Button {
                    guard let product = selectedProduct else { return }
                    storeManager.purchase(product)
                } label: {
                    Group {
                        if storeManager.isPurchasing {
                            ProgressView()
                                .progressViewStyle(.circular)
                                .tint(.white)
                        } else {
                            Text(selectedProduct.map { "Subscribe · \($0.displayPrice)" } ?? "Subscribe")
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
                    .foregroundStyle(.secondary)

                Text("Auto-renews. Cancel anytime in your App Store account settings.")
                    .font(.caption2)
                    .foregroundStyle(.tertiary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 32)
            }
            .padding(.bottom, 32)
        }
        .onAppear {
            // Auto-select yearly
            if selectedProduct == nil {
                selectedProduct = storeManager.yearlyProduct ?? storeManager.products.first
            }
        }
        .onChange(of: storeManager.isSubscribed) { _, subscribed in
            guard subscribed, !didNotifySubscription else { return }
            didNotifySubscription = true
            onSubscribed?()
            dismiss()
        }
    }

    // MARK: - Helpers

    /// Show yearly → monthly → weekly (best value first)
    private func planOrder() -> [PlusProduct] {
        var result: [PlusProduct] = []
        if let y = storeManager.yearlyProduct  { result.append(y) }
        if let m = storeManager.monthlyProduct { result.append(m) }
        if let w = storeManager.weeklyProduct  { result.append(w) }
        return result
    }

    private func featureRow(_ text: String) -> some View {
        Label(text, systemImage: "checkmark.circle.fill")
            .symbolRenderingMode(.hierarchical)
            .foregroundStyle(AppColors.calorie, .secondary)
    }
}

// MARK: - Plan card

private struct PaywallPlanCard: View {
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
                    Text(product.detail)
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
                    .fill(isSelected
                          ? AppColors.calorie.opacity(0.08)
                          : Color(.secondarySystemBackground))
                    .overlay(
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .strokeBorder(isSelected ? AppColors.calorie : Color.clear,
                                          lineWidth: 2)
                    )
            )
        }
        .buttonStyle(.plain)
    }
}
