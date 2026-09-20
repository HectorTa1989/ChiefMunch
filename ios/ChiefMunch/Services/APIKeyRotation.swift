// APIKeyRotation.swift
// ChiefMunch
//
// Users may store several API keys for one provider so the app can fall back
// when one is rate-limited or revoked. Mirrors the Android implementation in
// services/ai/ApiKeyRotation.kt.

import Foundation

enum APIKeyRotation {

    /// True while a call is being retried across the user's other keys, so the
    /// HTTP layer skips its own backoff: trying the next key is faster.
    @TaskLocal static var isRotating = false

    /// Split a stored key field into individual keys.
    static func split(_ raw: String?) -> [String] {
        let parts = (raw ?? "").split(whereSeparator: { $0 == "," || $0 == ";" || $0.isNewline })
        var seen = Set<String>()
        return parts
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty && seen.insert($0).inserted }
    }

    /// Whether trying a different key could help.
    ///
    /// Rate limits, auth failures and provider outages are per-key or transient.
    /// An ordinary 400 is the request's fault and every key would fail it the
    /// same way, so rotating would just waste the user's other quotas.
    static func shouldRotate(_ error: Error) -> Bool {
        guard case AnalysisError.httpError(let code, let body) = error else { return false }
        switch code {
        case 429, 401, 403:      return true
        case 500...599:          return true
        case 400:                return looksLikeKeyProblem(body)   // Gemini reports bad keys as 400
        default:                 return false
        }
    }

    private static func looksLikeKeyProblem(_ body: String) -> Bool {
        let text = body.lowercased()
        return ["api_key_invalid", "api key not valid", "api key expired", "invalid api key",
                "incorrect api key", "invalid_api_key", "unauthorized", "permission_denied"]
            .contains { text.contains($0) }
    }

    /// Run `call` with each key in turn until one succeeds.
    ///
    /// Starts at `startIndex` (the key that worked last) and wraps around. Stops
    /// at the first error rotating can't fix. When a later key succeeds,
    /// `onKeyWorked` records it so the next request starts there.
    static func withRotation<T>(
        keys: [String],
        startIndex: Int = 0,
        onKeyWorked: (Int) -> Void = { _ in },
        call: (String) async throws -> T
    ) async throws -> T {
        guard !keys.isEmpty else { throw AnalysisError.noAPIKey }
        if keys.count == 1 { return try await call(keys[0]) }

        let begin = min(max(startIndex, 0), keys.count - 1)
        var lastError: Error?

        for offset in 0..<keys.count {
            let index = (begin + offset) % keys.count
            do {
                let result = try await APIKeyRotation.$isRotating.withValue(true) {
                    try await call(keys[index])
                }
                if index != begin { onKeyWorked(index) }
                return result
            } catch is CancellationError {
                throw CancellationError()
            } catch {
                guard shouldRotate(error) else { throw error }
                print("APIKeyRotation: key \(index + 1)/\(keys.count) failed; trying the next one")
                lastError = error
            }
        }
        throw lastError ?? AnalysisError.noAPIKey
    }
}
