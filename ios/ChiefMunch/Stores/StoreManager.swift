// StoreManager.swift
// ChiefMunch
//
// RevenueCat-backed subscription manager.
// Falls back to native StoreKit when RevenueCat is unconfigured
// (simulator dev builds, no key in Info.plist).

import SwiftUI
import StoreKit
import RevenueCat

// MARK: - RevenueCat configuration

enum RevenueCatConfig {
    static let appleAPIKeyInfoKey = "RevenueCatAppleAPIKey"
    static let entitlementID      = "plus"

    private static var didConfigure = false

    static var apiKey: String? {
        let raw     = (Bundle.main.object(forInfoDictionaryKey: appleAPIKeyInfoKey) as? String) ?? ""
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !trimmed.contains("$(") else { return nil }
        return trimmed
    }

    static var isConfigured: Bool { didConfigure }

    static func configureIfNeeded() {
        guard !didConfigure, let apiKey else { return }
        #if DEBUG
        Purchases.logLevel = .debug
        #endif
        Purchases.configure(withAPIKey: apiKey, appUserID: AIAccessSettings.installID)
        didConfigure = true
    }
}

// MARK: - Product model

struct PlusProduct: Identifiable {
    fileprivate enum Source {
        case revenueCat(Package)
        case storeKit(Product)
    }
    let id: String
    let productId: String
    let title: String
    let displayPrice: String
    let detail: String
    let badge: String?
    fileprivate let source: Source
}

// MARK: - StoreManager

@MainActor
@Observable
class StoreManager {

    // Product IDs — must match App Store Connect + RevenueCat dashboard
    static let weeklyID  = "chiefmunch.plus.weekly"
    static let monthlyID = "chiefmunch.plus.monthly"
    static let yearlyID  = "chiefmunch.plus.yearly"

    private static let allProductIDs: Set<String> = [weeklyID, monthlyID, yearlyID]

    // MARK: - State

    var products: [PlusProduct] = []
    var isSubscribed = false {
        didSet { AIAccessSettings.setActivePlusEntitlement(isSubscribed) }
    }
    var currentSubscriptionProductID: String?

    // Scan / usage tracking (UserDefaults-backed)
    var freeScansUsed: Int {
        didSet { UserDefaults.standard.set(freeScansUsed, forKey: "freeScansUsed") }
    }
    var dailyScansUsed: Int {
        didSet { UserDefaults.standard.set(dailyScansUsed, forKey: "dailyScansUsed") }
    }
    var lastScanDate: Date? {
        didSet { UserDefaults.standard.set(lastScanDate, forKey: "lastScanDate") }
    }

    var hasCheckedEntitlements = false
    var isPurchasing = false
    var purchaseError: String?

    private var transactionListener: Task<Void, Never>?

    // MARK: - Computed

    var canScan: Bool {
        if AIProviderSettings.isUserAPIKey {
            return true
        }
        if isSubscribed {
            resetDailyCounterIfNeeded()
            return dailyScansUsed < AIAccessSettings.paidFoodDailyRequestLimit
        }
        return freeScansUsed < 4
    }

    var canUseApp: Bool {
        if AIProviderSettings.isUserAPIKey {
            return true
        }
        return isSubscribed || freeScansUsed < 4
    }

    var remainingScans: Int {
        if AIProviderSettings.isUserAPIKey {
            return 999
        }
        if isSubscribed {
            resetDailyCounterIfNeeded()
            return max(0, AIAccessSettings.paidFoodDailyRequestLimit - dailyScansUsed)
        }
        return max(0, 3 - freeScansUsed)
    }

    var yearlyProduct:  PlusProduct? { products.first { $0.productId == Self.yearlyID  } }
    var monthlyProduct: PlusProduct? { products.first { $0.productId == Self.monthlyID } }
    var weeklyProduct:  PlusProduct? { products.first { $0.productId == Self.weeklyID  } }

    // MARK: - Init

    init() {
        self.freeScansUsed  = UserDefaults.standard.integer(forKey: "freeScansUsed")
        self.dailyScansUsed = UserDefaults.standard.integer(forKey: "dailyScansUsed")
        self.lastScanDate   = UserDefaults.standard.object(forKey: "lastScanDate") as? Date
        RevenueCatConfig.configureIfNeeded()
        transactionListener = listenForTransactions()
        Task { await loadProducts() }
        Task { await checkEntitlements() }
    }

    deinit { transactionListener?.cancel() }

    // MARK: - Load products

    func loadProducts() async {
        if RevenueCatConfig.isConfigured {
            await loadRevenueCatProducts()
        } else {
            await loadStoreKitProducts()
        }
    }

    private func loadRevenueCatProducts() async {
        do {
            let offerings = try await Purchases.shared.offerings()
            guard let current = offerings.current else { return }
            products = current.availablePackages.compactMap { pkg in
                PlusProduct(
                    id:           pkg.identifier,
                    productId:    pkg.storeProduct.productIdentifier,
                    title:        titleFor(pkg.storeProduct.productIdentifier),
                    displayPrice: pkg.storeProduct.localizedPriceString,
                    detail:       detailFor(pkg.storeProduct.productIdentifier,
                                            price: pkg.storeProduct.localizedPriceString),
                    badge:        badgeFor(pkg.storeProduct.productIdentifier),
                    source:       .revenueCat(pkg)
                )
            }.sorted { sortOrder($0.productId) < sortOrder($1.productId) }
        } catch {
            purchaseError = error.localizedDescription
        }
    }

    private func loadStoreKitProducts() async {
        do {
            let skProducts = try await Product.products(for: Self.allProductIDs)
            products = skProducts.map { sk in
                PlusProduct(
                    id:           sk.id,
                    productId:    sk.id,
                    title:        titleFor(sk.id),
                    displayPrice: sk.displayPrice,
                    detail:       detailFor(sk.id, price: sk.displayPrice),
                    badge:        badgeFor(sk.id),
                    source:       .storeKit(sk)
                )
            }.sorted { sortOrder($0.productId) < sortOrder($1.productId) }
        } catch {
            purchaseError = error.localizedDescription
        }
    }

    // MARK: - Check entitlements

    func checkEntitlements() async {
        defer { hasCheckedEntitlements = true }
        if RevenueCatConfig.isConfigured {
            do {
                let info = try await Purchases.shared.customerInfo()
                isSubscribed = info.entitlements[RevenueCatConfig.entitlementID]?.isActive == true
                currentSubscriptionProductID = info.entitlements[RevenueCatConfig.entitlementID]?.productIdentifier
            } catch {
                // Stay on free tier on network error
            }
        } else {
            // StoreKit fallback — check current entitlements
            for await result in Transaction.currentEntitlements {
                if case .verified(let tx) = result, Self.allProductIDs.contains(tx.productID) {
                    isSubscribed = true
                }
            }
        }
    }

    // MARK: - Purchase

    func purchase(_ product: PlusProduct) {
        isPurchasing  = true
        purchaseError = nil
        Task {
            defer { isPurchasing = false }
            do {
                switch product.source {
                case .revenueCat(let pkg):
                    let result = try await Purchases.shared.purchase(package: pkg)
                    isSubscribed = result.customerInfo.entitlements[RevenueCatConfig.entitlementID]?.isActive == true
                case .storeKit(let sk):
                    let result = try await sk.purchase()
                    if case .success(let verification) = result,
                       case .verified(_) = verification {
                        isSubscribed = true
                    }
                }
            } catch {
                purchaseError = error.localizedDescription
            }
        }
    }

    // MARK: - Restore

    func restorePurchases() {
        Task {
            if RevenueCatConfig.isConfigured {
                do {
                    let info = try await Purchases.shared.restorePurchases()
                    isSubscribed = info.entitlements[RevenueCatConfig.entitlementID]?.isActive == true
                } catch {
                    purchaseError = error.localizedDescription
                }
            } else {
                await checkEntitlements()
            }
        }
    }

    // MARK: - Usage tracking

    func recordScan() {
        if AIProviderSettings.isUserAPIKey {
            // User is using their own API key, do not consume subscription/free limits
            return
        }
        if isSubscribed {
            resetDailyCounterIfNeeded()
            dailyScansUsed += 1
        } else {
            freeScansUsed += 1
        }
    }

    private func resetDailyCounterIfNeeded() {
        let cal = Calendar.current
        if let last = lastScanDate, cal.isDateInToday(last) { return }
        dailyScansUsed = 0
        lastScanDate   = Date()
    }

    // MARK: - Transaction listener

    private func listenForTransactions() -> Task<Void, Never> {
        Task.detached {
            for await result in Transaction.updates {
                if case .verified(let tx) = result {
                    await tx.finish()
                    await self.checkEntitlements()
                }
            }
        }
    }

    // MARK: - Helpers

    private func titleFor(_ id: String) -> String {
        if id.contains("yearly")  { return "Yearly" }
        if id.contains("monthly") { return "Monthly" }
        if id.contains("weekly")  { return "Weekly" }
        return id
    }

    private func badgeFor(_ id: String) -> String? {
        id.contains("yearly") ? "Best Value" : nil
    }

    private func detailFor(_ id: String, price: String) -> String {
        if id.contains("yearly")  { return "\(price) / year · save ~50%" }
        if id.contains("monthly") { return "\(price) / month" }
        if id.contains("weekly")  { return "\(price) / week" }
        return price
    }

    private func sortOrder(_ id: String) -> Int {
        if id.contains("yearly")  { return 0 }
        if id.contains("monthly") { return 1 }
        if id.contains("weekly")  { return 2 }
        return 3
    }
}
