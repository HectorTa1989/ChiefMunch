// ScreenshotTests.swift
// Produces App Store screenshots on a simulator, using the debug-only demo data
// (ChiefMunch/Debug/DemoData.swift). Run by the `screenshots` CI job; skipped
// by the smoke tests.
//
// Images are written to $SMOKE_SCREENSHOT_DIR at the simulator's native pixel
// size (1320×2868 on a 6.9-inch iPhone).

import XCTest

final class ScreenshotTests: XCTestCase {

    override func setUp() {
        continueAfterFailure = false
    }

    private func launch(_ arguments: [String]) -> XCUIApplication {
        let app = XCUIApplication()
        // --ui-testing keeps the app off the live store; see RevenueCatConfig.
        app.launchArguments = ["--ui-testing"] + arguments
        if let photo = Bundle(for: ScreenshotTests.self).path(forResource: "demo-meal", ofType: "jpg") {
            app.launchEnvironment["DEMO_MEAL_PHOTO"] = photo
        }
        app.launch()
        return app
    }

    private func save(_ app: XCUIApplication, _ name: String) {
        // Let animations and async content settle before capturing.
        Thread.sleep(forTimeInterval: 2)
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

    private func tab(_ app: XCUIApplication, _ label: String) -> XCUIElement {
        app.buttons.containing(NSPredicate(format: "label CONTAINS %@", label)).firstMatch
    }

    func testAppStoreScreenshots() {
        // 1. Scan result for a real photo of a banana, egg and apple.
        var app = launch(["--demo-data", "--demo-review"])
        XCTAssertTrue(app.staticTexts["TOTAL CALORIES"].waitForExistence(timeout: 30), "Scan result did not open")
        save(app, "01-scan-result")

        // 2. Home: today's budget and macros.
        app.terminate()
        app = launch(["--demo-data"])
        XCTAssertTrue(tab(app, "Progress").waitForExistence(timeout: 30), "Home did not load")
        save(app, "02-home")

        // 3. Home scrolled to today's meals.
        app.swipeUp()
        save(app, "03-meals")

        // 4. Progress: weight trend.
        tab(app, "Progress").tap()
        save(app, "04-progress")

        // 5. Coach conversation.
        tab(app, "Coach").tap()
        XCTAssertTrue(app.staticTexts.containing(NSPredicate(format: "label CONTAINS 'high-protein dinner'")).firstMatch
                        .waitForExistence(timeout: 10), "Coach chat did not load")
        save(app, "05-coach")

        // 6. Onboarding promise page.
        app.terminate()
        app = launch(["--reset-onboarding"])
        let getStarted = app.buttons.containing(NSPredicate(format: "label CONTAINS 'Get Started'")).firstMatch
        XCTAssertTrue(getStarted.waitForExistence(timeout: 30))
        getStarted.tap()
        XCTAssertTrue(app.staticTexts["Our promise"].waitForExistence(timeout: 10))
        save(app, "06-promise")
    }
}
