// StoreManager.swift
// ChiefMunch
//
// Subscription state for ChiefMunch Plus.
//
// Release builds: RevenueCat with the App Store key only. With no such key in
// the build, subscriptions are unavailable and the app runs on the free tier
// + BYOK.
//
// Debug builds fall back, in order, to the RevenueCat Test Store key (real
// SDK, simulated purchases, no App Store Connect setup needed) and then to
// StoreKit against Products.storekit.
//
// AI usage limits live in AIQuota (Services/AIAccess.swift), not here.

import SwiftUI
import StoreKit
import RevenueCat

// MARK: - RevenueCat configuration

enum RevenueCatConfig {
    static let appleAPIKeyInfoKey = "RevenueCatAppleAPIKey"
    static let testAPIKeyInfoKey  = "RevenueCatTestAPIKey"

    /// Entitlement identifiers that mean "this user has Plus".
    ///
    /// `plus` is the original cross-platform one; `chiefmunch_pro` is what the
    /// dashboard's setup flow suggests. Accepting either means the app works
    /// with whichever the dashboard actually serves, without needing a release.
    /// Android (`BillingManager.kt`) and the AI proxy (`metering.ts`) accept the
    /// same pair — change all three together.
    static let entitlementIDs = ["plus", "chiefmunch_pro"]

    /// Test Store keys simulate purchases with no App Store Connect setup. They
    /// are debug-only: the SDK crashes on purpose if one reaches a release
    /// build, TestFlight included.
    static func isTestStoreKey(_ key: String) -> Bool { key.hasPrefix("test_") }

    private static var didConfigure = false

    private static func infoString(_ key: String) -> String? {
        let raw     = (Bundle.main.object(forInfoDictionaryKey: key) as? String) ?? ""
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !trimmed.contains("$(") else { return nil }
        return trimmed
    }

    /// UI tests run offline and assert on our own paywall, so they get no store
    /// rather than whatever the dashboard happens to serve that day.
    private static var isUITesting: Bool {
        ProcessInfo.processInfo.arguments.contains("--ui-testing")
    }

    static var apiKey: String? {
        #if DEBUG
        if isUITesting { return nil }
        // Falls back to the Test Store until an App Store key exists.
        return infoString(appleAPIKeyInfoKey) ?? infoString(testAPIKeyInfoKey)
        #else
        guard let live = infoString(appleAPIKeyInfoKey), !isTestStoreKey(live) else { return nil }
        return live
        #endif
    }

    /// True when purchases are simulated rather than bought from Apple.
    static var isTestStore: Bool { apiKey.map(isTestStoreKey) ?? false }

    static var isConfigured: Bool { didConfigure }

    static func configureIfNeeded() {
        guard !didConfigure, let apiKey else { return }
        #if DEBUG
        Purchases.logLevel = .debug
        #endif
        // The install ID doubles as the RevenueCat app user ID so our AI proxy
        // can verify Plus for the same ID the app sends it.
        Purchases.configure(withAPIKey: apiKey, appUserID: AIAccessSettings.installID)
        didConfigure = true
    }

    /// The Plus entitlement, when any of the accepted identifiers is active.
    static func activeEntitlement(in info: CustomerInfo) -> EntitlementInfo? {
        for id in entitlementIDs {
            if let entitlement = info.entitlements[id], entitlement.isActive { return entitlement }
        }
        return nil
    }
}

// MARK: - Product model

/// Also the display order on the paywall: best value first.
enum PlanPeriod: Int {
    case yearly, lifetime, monthly, weekly, other
}

struct PlusProduct: Identifiable {
    fileprivate enum Source {
        case revenueCat(Package)
        case storeKit(Product)
    }
    let id: String
    let productId: String
    let period: PlanPeriod
    let title: String
    let displayPrice: String
    /// Price with its billing period, e.g. "$29.99 / year".
    let detail: String
    let badge: String?
    /// Trial or intro-offer terms, e.g. "1-week free trial, then $29.99 / year".
    /// App Review requires these to be stated before purchase.
    let offerTerms: String?
    fileprivate let source: Source
}

// MARK: - StoreManager

@MainActor
@Observable
class StoreManager {

    enum Mode {
        case revenueCat
        case storeKitDebug
        case unavailable
    }

    // Product IDs — must match App Store Connect + RevenueCat dashboard
    static let weeklyID   = "chiefmunch.plus.weekly"
    static let monthlyID  = "chiefmunch.plus.monthly"
    static let yearlyID   = "chiefmunch.plus.yearly"
    static let lifetimeID = "chiefmunch.plus.lifetime"

    private static let allProductIDs: Set<String> = [weeklyID, monthlyID, yearlyID, lifetimeID]

    // MARK: State

    var products: [PlusProduct] = []
    /// The current RevenueCat offering, used to show the dashboard-designed paywall.
    var currentOffering: Offering?
    var isSubscribed = false {
        didSet { AIAccessSettings.setActivePlusEntitlement(isSubscribed) }
    }
    var activePlanTitle: String?

    var hasCheckedEntitlements = false
    var isPurchasing = false
    var purchaseError: String?

    let mode: Mode

    private var updatesTask: Task<Void, Never>?

    // MARK: Init

    init() {
        RevenueCatConfig.configureIfNeeded()
        if RevenueCatConfig.isConfigured {
            mode = .revenueCat
        } else {
            #if DEBUG
            mode = .storeKitDebug
            #else
            mode = .unavailable
            #endif
        }
        // Start from the last known state so the first AI request after launch
        // isn't metered as free for a paying user.
        isSubscribed = mode == .unavailable ? false : AIAccessSettings.hasActivePlusEntitlement

        switch mode {
        case .revenueCat:
            // Renewals, expirations, refunds and purchases made elsewhere.
            updatesTask = Task { [weak self] in
                for await info in Purchases.shared.customerInfoStream {
                    self?.apply(info)
                }
            }
        case .storeKitDebug:
            updatesTask = Task { [weak self] in
                for await result in Transaction.updates {
                    if case .verified(let tx) = result {
                        await tx.finish()
                        await self?.checkEntitlements()
                    }
                }
            }
        case .unavailable:
            break
        }

        Task { await loadProducts() }
        Task { await checkEntitlements() }
    }

    // MARK: Load products

    func loadProducts() async {
        switch mode {
        case .revenueCat:    await loadRevenueCatProducts()
        case .storeKitDebug: await loadStoreKitProducts()
        case .unavailable:   products = []
        }
    }

    private func loadRevenueCatProducts() async {
        do {
            let offerings = try await Purchases.shared.offerings()
            currentOffering = offerings.current
            guard let current = offerings.current else { return }
            products = current.availablePackages.map { pkg in
                let sp = pkg.storeProduct
                let period: PlanPeriod
                switch pkg.packageType {
                case .annual:   period = .yearly
                case .monthly:  period = .monthly
                case .weekly:   period = .weekly
                case .lifetime: period = .lifetime
                default:        period = Self.period(forProductID: sp.productIdentifier)
                }
                let detail = Self.detail(price: sp.localizedPriceString, period: period)
                var terms: String?
                if let intro = sp.introductoryDiscount {
                    let length = Self.describe(intro.subscriptionPeriod)
                    if intro.paymentMode == .freeTrial {
                        terms = "\(length) free trial, then \(detail)"
                    } else {
                        terms = "\(intro.localizedPriceString) for \(length), then \(detail)"
                    }
                }
                return PlusProduct(
                    id: pkg.identifier,
                    productId: sp.productIdentifier,
                    period: period,
                    title: Self.title(period, fallback: sp.localizedTitle),
                    displayPrice: sp.localizedPriceString,
                    detail: detail,
                    badge: Self.badge(period),
                    offerTerms: terms,
                    source: .revenueCat(pkg)
                )
            }.sorted { $0.period.rawValue < $1.period.rawValue }
        } catch {
            purchaseError = error.localizedDescription
        }
    }

    private func loadStoreKitProducts() async {
        do {
            let skProducts = try await Product.products(for: Self.allProductIDs)
            products = skProducts.map { sk in
                let period = Self.period(forProductID: sk.id)
                let detail = Self.detail(price: sk.displayPrice, period: period)
                var terms: String?
                if let intro = sk.subscription?.introductoryOffer, intro.paymentMode == .freeTrial {
                    terms = "\(intro.period.value)-\(Self.unitNoun(intro.period.unit)) free trial, then \(detail)"
                }
                return PlusProduct(
                    id: sk.id,
                    productId: sk.id,
                    period: period,
                    title: Self.title(period, fallback: sk.displayName),
                    displayPrice: sk.displayPrice,
                    detail: detail,
                    badge: Self.badge(period),
                    offerTerms: terms,
                    source: .storeKit(sk)
                )
            }.sorted { $0.period.rawValue < $1.period.rawValue }
        } catch {
            purchaseError = error.localizedDescription
        }
    }

    // MARK: Entitlements

    func checkEntitlements() async {
        defer { hasCheckedEntitlements = true }
        switch mode {
        case .revenueCat:
            if let info = try? await Purchases.shared.customerInfo() {
                apply(info)
            }
        case .storeKitDebug:
            var active = false
            var plan: String?
            for await result in Transaction.currentEntitlements {
                if case .verified(let tx) = result, Self.allProductIDs.contains(tx.productID) {
                    active = true
                    plan = Self.title(Self.period(forProductID: tx.productID), fallback: tx.productID)
                }
            }
            isSubscribed = active
            activePlanTitle = plan
        case .unavailable:
            isSubscribed = false
        }
    }

    /// Called by RevenueCat's paywall and Customer Center callbacks too.
    func apply(_ info: CustomerInfo) {
        guard let entitlement = RevenueCatConfig.activeEntitlement(in: info) else {
            isSubscribed = false
            activePlanTitle = nil
            return
        }
        isSubscribed = true
        let period = Self.period(forProductID: entitlement.productIdentifier)
        activePlanTitle = period == .other ? nil : Self.title(period, fallback: "")
    }

    // MARK: Purchase

    func purchase(_ product: PlusProduct) {
        isPurchasing  = true
        purchaseError = nil
        Task {
            defer { isPurchasing = false }
            do {
                switch product.source {
                case .revenueCat(let pkg):
                    let result = try await Purchases.shared.purchase(package: pkg)
                    if !result.userCancelled { apply(result.customerInfo) }
                case .storeKit(let sk):
                    let result = try await sk.purchase()
                    if case .success(let verification) = result, case .verified(let tx) = verification {
                        await tx.finish()
                        await checkEntitlements()
                    }
                }
            } catch {
                purchaseError = error.localizedDescription
            }
        }
    }

    // MARK: Restore

    func restorePurchases() {
        purchaseError = nil
        Task {
            switch mode {
            case .revenueCat:
                do {
                    let info = try await Purchases.shared.restorePurchases()
                    apply(info)
                    if !isSubscribed { purchaseError = "No active subscription found for this Apple ID." }
                } catch {
                    purchaseError = error.localizedDescription
                }
            case .storeKitDebug:
                try? await AppStore.sync()
                await checkEntitlements()
            case .unavailable:
                purchaseError = "Subscriptions aren't available in this build."
            }
        }
    }

    // MARK: Helpers

    static func period(forProductID id: String) -> PlanPeriod {
        let lower = id.lowercased()
        if lower.contains("lifetime") || lower.contains("forever") { return .lifetime }
        if lower.contains("year") || lower.contains("annual") { return .yearly }
        if lower.contains("month") { return .monthly }
        if lower.contains("week")  { return .weekly }
        return .other
    }

    static func title(_ period: PlanPeriod, fallback: String) -> String {
        switch period {
        case .yearly:   return "Yearly"
        case .lifetime: return "Lifetime"
        case .monthly:  return "Monthly"
        case .weekly:   return "Weekly"
        case .other:    return fallback
        }
    }

    /// Price as shown on the plan row. A lifetime purchase has no period to
    /// divide by, so it must not read "$99.99 / period".
    static func detail(price: String, period: PlanPeriod) -> String {
        switch period {
        case .lifetime: return "\(price) once"
        case .other:    return price
        default:        return "\(price) / \(noun(period))"
        }
    }

    static func badge(_ period: PlanPeriod) -> String? {
        switch period {
        case .yearly:   return "Best Value"
        case .lifetime: return "One-time"
        default:        return nil
        }
    }

    static func noun(_ period: PlanPeriod) -> String {
        switch period {
        case .yearly:   return "year"
        case .lifetime: return "lifetime"
        case .monthly:  return "month"
        case .weekly:   return "week"
        case .other:    return "period"
        }
    }

    private static func describe(_ period: RevenueCat.SubscriptionPeriod) -> String {
        let unit: String
        switch period.unit {
        case .day:   unit = "day"
        case .week:  unit = "week"
        case .month: unit = "month"
        case .year:  unit = "year"
        @unknown default: unit = "period"
        }
        return "\(period.value)-\(unit)"
    }

    private static func unitNoun(_ unit: Product.SubscriptionPeriod.Unit) -> String {
        switch unit {
        case .day:   return "day"
        case .week:  return "week"
        case .month: return "month"
        case .year:  return "year"
        @unknown default: return "period"
        }
    }
}
