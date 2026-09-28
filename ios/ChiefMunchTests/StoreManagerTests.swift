// StoreManagerTests.swift
// Plan naming and key handling — the parts that don't need a live store.

import XCTest
@testable import ChiefMunch

// StoreManager is @MainActor, so its helpers have to be called from there.
@MainActor
final class StoreManagerTests: XCTestCase {

    // MARK: Which plan a product ID describes

    func testRecognisesEachBillingPeriod() {
        XCTAssertEqual(StoreManager.period(forProductID: "chiefmunch.plus.yearly"), .yearly)
        XCTAssertEqual(StoreManager.period(forProductID: "chiefmunch.plus.monthly"), .monthly)
        XCTAssertEqual(StoreManager.period(forProductID: "chiefmunch.plus.weekly"), .weekly)
        XCTAssertEqual(StoreManager.period(forProductID: "chiefmunch.plus.lifetime"), .lifetime)
    }

    /// The dashboard's own setup flow names products "yearly" / "lifetime"
    /// without a prefix, so bare identifiers have to work too.
    func testRecognisesBareAndAnnualNaming() {
        XCTAssertEqual(StoreManager.period(forProductID: "lifetime"), .lifetime)
        XCTAssertEqual(StoreManager.period(forProductID: "yearly"), .yearly)
        XCTAssertEqual(StoreManager.period(forProductID: "chiefmunch_annual_sub"), .yearly)
        XCTAssertEqual(StoreManager.period(forProductID: "something_else"), .other)
    }

    // MARK: How a plan reads on the paywall

    func testLifetimeIsNotPricedPerPeriod() {
        XCTAssertEqual(StoreManager.detail(price: "$99.99", period: .lifetime), "$99.99 once")
        XCTAssertEqual(StoreManager.detail(price: "$59.99", period: .yearly), "$59.99 / year")
        XCTAssertEqual(StoreManager.detail(price: "$9.99", period: .monthly), "$9.99 / month")
        // An unrecognised period would read "$4.99 / period", which is worse than nothing.
        XCTAssertEqual(StoreManager.detail(price: "$4.99", period: .other), "$4.99")
    }

    func testOnlyYearlyAndLifetimeAreBadged() {
        XCTAssertEqual(StoreManager.badge(.yearly), "Best Value")
        XCTAssertEqual(StoreManager.badge(.lifetime), "One-time")
        XCTAssertNil(StoreManager.badge(.monthly))
        XCTAssertNil(StoreManager.badge(.weekly))
    }

    func testPlansAreOrderedBestValueFirst() {
        let order: [PlanPeriod] = [.weekly, .monthly, .lifetime, .yearly]
            .sorted { $0.rawValue < $1.rawValue }
        XCTAssertEqual(order, [.yearly, .lifetime, .monthly, .weekly])
    }

    func testTitlesFallBackToTheStoreName() {
        XCTAssertEqual(StoreManager.title(.lifetime, fallback: "ignored"), "Lifetime")
        XCTAssertEqual(StoreManager.title(.other, fallback: "ChiefMunch Plus"), "ChiefMunch Plus")
    }

    // MARK: Store keys

    func testTestStoreKeysAreRecognised() {
        XCTAssertTrue(RevenueCatConfig.isTestStoreKey("test_scHaHAGbiKshnxMvaHAbwNWkykj"))
        XCTAssertFalse(RevenueCatConfig.isTestStoreKey("appl_aBcDeFgHiJkLmNoPqRsTuVwXyZ"))
    }

    /// A Test Store key crashes a release build by design, so release must
    /// never resolve one — and unit tests run against a Debug build, where the
    /// `--ui-testing` argument is absent, so the key is allowed here.
    func testReleaseBuildsRefuseTestStoreKeys() {
        #if DEBUG
        XCTAssertNotNil(RevenueCatConfig.apiKey, "Debug builds should fall back to the Test Store key")
        XCTAssertTrue(RevenueCatConfig.isTestStore)
        #else
        if let key = RevenueCatConfig.apiKey {
            XCTAssertFalse(RevenueCatConfig.isTestStoreKey(key))
        }
        #endif
    }

    func testBothEntitlementNamesCount() {
        // The dashboard may call it either; Android and the AI proxy agree.
        XCTAssertEqual(RevenueCatConfig.entitlementIDs, ["plus", "chiefmunch_pro"])
    }
}
