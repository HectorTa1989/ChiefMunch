// SmokeTests.swift
// Launch-level checks run in CI on an iOS Simulator: the app starts, the
// onboarding promise page is honest, and Settings reaches the paywall.
//
// Screenshots are written to $SMOKE_SCREENSHOT_DIR (set by CI) so they can be
// inspected as build artifacts.

import XCTest

final class SmokeTests: XCTestCase {

    override func setUp() {
        continueAfterFailure = false
    }

    private func save(_ app: XCUIApplication, _ name: String) {
        let shot = app.screenshot()
        let attachment = XCTAttachment(screenshot: shot)
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
        if let dir = ProcessInfo.processInfo.environment["SMOKE_SCREENSHOT_DIR"], !dir.isEmpty {
            try? FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
            try? shot.pngRepresentation.write(to: URL(fileURLWithPath: dir).appendingPathComponent("\(name).png"))
        }
    }

    /// Fresh install: onboarding starts, and the second page is the promise page
    /// rather than fabricated reviews.
    func testOnboardingShowsPromiseNotFakeReviews() {
        let app = XCUIApplication()
        app.launchArguments = ["--reset-onboarding"]
        app.launch()

        let getStarted = app.buttons.containing(NSPredicate(format: "label CONTAINS 'Get Started'")).firstMatch
        XCTAssertTrue(getStarted.waitForExistence(timeout: 30), "Welcome page did not appear")
        save(app, "01-welcome")
        getStarted.tap()

        XCTAssertTrue(app.staticTexts["Our promise"].waitForExistence(timeout: 10))
        XCTAssertFalse(app.staticTexts["+ 50,000 people"].exists)
        XCTAssertFalse(app.staticTexts["Landon Moore"].exists)
        save(app, "02-promise")
    }

    /// The floating tab bar used to cover the Coach input, so nobody could type.
    func testCoachInputIsReachable() {
        let app = XCUIApplication()
        app.launchArguments = ["-hasCompletedOnboarding", "YES"]
        app.launch()

        let coachTab = app.buttons.containing(NSPredicate(format: "label CONTAINS 'Coach'")).firstMatch
        XCTAssertTrue(coachTab.waitForExistence(timeout: 30), "Tab bar did not appear")
        coachTab.tap()

        let placeholder = NSPredicate(format: "placeholderValue == 'Type your message...'")
        let field = app.textFields.matching(placeholder).firstMatch.exists
            ? app.textFields.matching(placeholder).firstMatch
            : app.textViews.matching(placeholder).firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 10), "Coach input missing")
        XCTAssertTrue(field.isHittable, "Coach input is covered")
        save(app, "06-coach-input")

        field.tap()
        field.typeText("hello")
        Thread.sleep(forTimeInterval: 1)  // keyboard animation
        save(app, "07-coach-typing")
        XCTAssertTrue(field.isHittable, "Coach input is hidden behind the keyboard")
    }

    /// Onboarded user: Settings shows the plan row and it opens the paywall.
    func testSettingsOpensPaywall() {
        let app = XCUIApplication()
        // UserDefaults argument domain: @AppStorage reads this as completed onboarding.
        app.launchArguments = ["-hasCompletedOnboarding", "YES"]
        app.launch()

        // Tab buttons combine the icon and title into one label.
        let settingsTab = app.buttons.containing(NSPredicate(format: "label CONTAINS 'Settings'")).firstMatch
        XCTAssertTrue(settingsTab.waitForExistence(timeout: 30), "Tab bar did not appear")
        save(app, "03-home")
        settingsTab.tap()

        let upgrade = app.buttons.containing(NSPredicate(format: "label CONTAINS 'Upgrade to Plus'")).firstMatch
        XCTAssertTrue(upgrade.waitForExistence(timeout: 10), "Plan row missing from Settings")
        save(app, "04-settings")
        upgrade.tap()

        XCTAssertTrue(app.staticTexts["ChiefMunch Plus"].waitForExistence(timeout: 10), "Paywall did not open")
        XCTAssertTrue(app.links["Terms of Use"].exists || app.buttons["Terms of Use"].exists,
                      "Terms of Use link missing from the purchase flow")
        save(app, "05-paywall")
    }
}
