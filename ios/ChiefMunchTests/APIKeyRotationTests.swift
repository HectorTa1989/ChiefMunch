// APIKeyRotationTests.swift
// Mirrors android/app/src/test/.../ApiKeyRotationTest.kt

import XCTest
@testable import ChiefMunch

final class APIKeyRotationTests: XCTestCase {

    // MARK: Splitting what the user entered

    func testSplitsOnCommasSemicolonsAndNewlines() {
        XCTAssertEqual(APIKeyRotation.split(" AIza1 , AIza2\n\nAIza3 ; "), ["AIza1", "AIza2", "AIza3"])
    }

    func testSingleKeyStaysSingleAndDuplicatesCollapse() {
        XCTAssertEqual(APIKeyRotation.split("AIza1"), ["AIza1"])
        XCTAssertEqual(APIKeyRotation.split("AIza1,AIza1"), ["AIza1"])
        XCTAssertEqual(APIKeyRotation.split(nil), [])
        XCTAssertEqual(APIKeyRotation.split("  ,  "), [])
    }

    // MARK: Which failures another key could fix

    func testRotatesOnRateLimitsAuthFailuresAndOutages() {
        XCTAssertTrue(APIKeyRotation.shouldRotate(AnalysisError.httpError(429, "Resource exhausted")))
        XCTAssertTrue(APIKeyRotation.shouldRotate(AnalysisError.httpError(401, "Unauthorized")))
        XCTAssertTrue(APIKeyRotation.shouldRotate(AnalysisError.httpError(403, "PERMISSION_DENIED")))
        XCTAssertTrue(APIKeyRotation.shouldRotate(AnalysisError.httpError(503, "overloaded")))
    }

    func testRotatesOnTheBadKey400() {
        let body = #"{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}"#
        XCTAssertTrue(APIKeyRotation.shouldRotate(AnalysisError.httpError(400, body)))
    }

    func testDoesNotRotateOnAnOrdinaryBadRequest() {
        XCTAssertFalse(APIKeyRotation.shouldRotate(AnalysisError.httpError(400, "Unable to process input image")))
        XCTAssertFalse(APIKeyRotation.shouldRotate(AnalysisError.httpError(404, "model not found")))
        XCTAssertFalse(APIKeyRotation.shouldRotate(URLError(.notConnectedToInternet)))
    }

    // MARK: Trying the keys

    func testFallsThroughToTheFirstKeyThatWorks() async throws {
        var tried: [String] = []
        var remembered = -1
        let result = try await APIKeyRotation.withRotation(
            keys: ["k1", "k2", "k3"],
            onKeyWorked: { remembered = $0 }
        ) { key in
            tried.append(key)
            guard key == "k3" else { throw AnalysisError.httpError(429, "rate limited") }
            return "ok"
        }
        XCTAssertEqual(result, "ok")
        XCTAssertEqual(tried, ["k1", "k2", "k3"])
        XCTAssertEqual(remembered, 2)
    }

    func testStartsAtTheKeyThatWorkedLastAndWrapsAround() async throws {
        var tried: [String] = []
        let result = try await APIKeyRotation.withRotation(keys: ["k1", "k2", "k3"], startIndex: 2) { key in
            tried.append(key)
            guard key == "k1" else { throw AnalysisError.httpError(429, "rate limited") }
            return "ok"
        }
        XCTAssertEqual(result, "ok")
        XCTAssertEqual(tried, ["k3", "k1"])
    }

    func testStopsImmediatelyOnAnErrorAnotherKeyCannotFix() async {
        var tried: [String] = []
        do {
            _ = try await APIKeyRotation.withRotation(keys: ["k1", "k2", "k3"]) { key in
                tried.append(key)
                throw AnalysisError.httpError(400, "Unable to process input image")
            }
            XCTFail("expected the bad request to propagate")
        } catch {
            XCTAssertEqual(tried, ["k1"])
        }
    }

    func testReportsTheLastFailureWhenEveryKeyIsSpent() async {
        var tried: [String] = []
        do {
            _ = try await APIKeyRotation.withRotation(keys: ["k1", "k2"]) { key in
                tried.append(key)
                throw AnalysisError.httpError(429, "quota exhausted for \(key)")
            }
            XCTFail("expected the last failure to propagate")
        } catch AnalysisError.httpError(let code, let body) {
            XCTAssertEqual(tried, ["k1", "k2"])
            XCTAssertEqual(code, 429)
            XCTAssertTrue(body.contains("k2"))
        } catch {
            XCTFail("unexpected error: \(error)")
        }
    }

    func testMarksRotationForTheHTTPLayer() async throws {
        XCTAssertFalse(APIKeyRotation.isRotating)
        var sawFlag = false
        _ = try await APIKeyRotation.withRotation(keys: ["k1", "k2"]) { _ in
            sawFlag = APIKeyRotation.isRotating
            return "ok"
        }
        XCTAssertTrue(sawFlag, "the HTTP layer needs this to skip its backoff")
        XCTAssertFalse(APIKeyRotation.isRotating)
    }
}
