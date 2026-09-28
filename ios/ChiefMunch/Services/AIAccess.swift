// AIAccess.swift
// ChiefMunch — AI tiers, daily quota, and proxy identity.
//
// Mirrors the Android implementation (billing/EntitlementGate.kt and
// billing/ProxyAuthInterceptor.kt) so both apps meter the same way against
// the same proxy (chiefmunch-email-worker/src/metering.ts).

import Foundation
import RevenueCat

enum AIRequestKind {
    case scan, coach
}

enum AITier {
    /// A small daily allowance on our keys.
    case free
    /// The user's own API key: never metered, because it costs us nothing.
    case byok
    /// Active `plus` entitlement: higher allowance, Gemini first.
    case plus
}

// ─────────────────────────────────────────────────────────────
// MARK: - Proxy identity
// ─────────────────────────────────────────────────────────────

/// Identifies this install to our AI proxy, which meters usage server-side.
/// Headers are only ever attached to requests bound for our own Worker —
/// never to a provider the user brought their own key for.
enum ProxyAuth {
    static let host = "chiefmunch-email-worker.hectorta1989.workers.dev"
    static let proxyGeminiBaseURL = "https://\(host)/proxy"

    static func isProxy(_ url: URL?) -> Bool { url?.host == host }

    static func apply(to request: inout URLRequest) {
        guard isProxy(request.url) else { return }
        // RevenueCat is configured with the install ID as its app user ID, so
        // the Worker can look this same ID up in RevenueCat to verify Plus.
        let userID = RevenueCatConfig.isConfigured ? Purchases.shared.appUserID : AIAccessSettings.installID
        request.setValue(userID, forHTTPHeaderField: "X-ChiefMunch-User")
        request.setValue(AIAccessSettings.hasActivePlusEntitlement ? "plus" : "free",
                         forHTTPHeaderField: "X-ChiefMunch-Tier")
    }

    /// Reads the server's reason from a 402 body like `{"code":"quota_exceeded"}`.
    static func quotaCode(from data: Data) -> String {
        let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
        return json?["code"] as? String ?? "quota_exceeded"
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Quota
// ─────────────────────────────────────────────────────────────

/// Decides whether an AI request is within today's allowance.
///
/// This is the client half of metering and a UX affordance, not a security
/// boundary: the proxy enforces its own limits, because anything checked only
/// on-device can be bypassed.
final class AIQuota: @unchecked Sendable {
    static let shared = AIQuota()

    static let freeScansPerDay = 3
    static let freeCoachPerDay = 5
    static let plusScansPerDay = 30
    static let plusCoachPerDay = 50

    /// Posted on the main queue when a request was refused for quota. The root
    /// view presents the paywall, so individual call sites don't need to.
    static let paywallRequested = Notification.Name("ChiefMunch.paywallRequested")

    private let lock = NSLock()
    private let defaults = UserDefaults.standard
    private let dayKey = "aiUsageDay"
    private let scansKey = "aiScansUsedToday"
    private let coachKey = "aiCoachUsedToday"

    // MARK: Credentials

    /// The provider to route to when the user supplied their own credentials,
    /// or nil when they supplied none (our keys, metered). One definition
    /// decides both routing and metering, so the two can't disagree.
    var ownProvider: AIProvider? {
        let selected = AIProviderSettings.currentProvider
        if isConfigured(selected) { return selected }
        // Honour a key entered without changing the provider picker.
        return AIProvider.allCases.first { $0.requiresUserKey && isConfigured($0) }
    }

    var hasOwnCredentials: Bool { ownProvider != nil }

    private func isConfigured(_ provider: AIProvider) -> Bool {
        if !provider.requiresUserKey {
            let custom = defaults.string(forKey: "customBaseURL_\(provider.rawValue)") ?? ""
            return !custom.isEmpty
        }
        let userProvided = defaults.bool(forKey: "isUserAPIKey_\(provider.rawValue)")
        return userProvided && !(AIProviderSettings.apiKey(for: provider) ?? "").isEmpty
    }

    var tier: AITier {
        if AIAccessSettings.hasActivePlusEntitlement { return .plus }
        if hasOwnCredentials { return .byok }
        return .free
    }

    private func limit(_ tier: AITier, _ kind: AIRequestKind) -> Int? {
        switch (tier, kind) {
        case (.byok, _):       return nil
        case (.plus, .scan):   return Self.plusScansPerDay
        case (.plus, .coach):  return Self.plusCoachPerDay
        case (.free, .scan):   return Self.freeScansPerDay
        case (.free, .coach):  return Self.freeCoachPerDay
        }
    }

    // MARK: Counters

    private var today: String {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: Date())
    }

    private func key(_ kind: AIRequestKind) -> String { kind == .scan ? scansKey : coachKey }

    /// Must be called with `lock` held.
    private func usedLocked(_ kind: AIRequestKind) -> Int {
        guard defaults.string(forKey: dayKey) == today else { return 0 }
        return defaults.integer(forKey: key(kind))
    }

    /// Must be called with `lock` held.
    private func addLocked(_ kind: AIRequestKind, _ delta: Int) {
        let day = today
        if defaults.string(forKey: dayKey) != day {
            defaults.set(day, forKey: dayKey)
            defaults.set(0, forKey: scansKey)
            defaults.set(0, forKey: coachKey)
        }
        defaults.set(max(0, defaults.integer(forKey: key(kind)) + delta), forKey: key(kind))
    }

    /// Remaining allowance for display, or nil when unmetered.
    func remaining(_ kind: AIRequestKind) -> Int? {
        if hasOwnCredentials { return nil }
        guard let limit = limit(tier, kind) else { return nil }
        lock.lock(); defer { lock.unlock() }
        return max(0, limit - usedLocked(kind))
    }

    /// Whether a request could start right now, without consuming anything.
    func canStart(_ kind: AIRequestKind) -> Bool {
        remaining(kind).map { $0 > 0 } ?? true
    }

    // MARK: Metering

    /// Run one metered AI request.
    ///
    /// Consumes a unit first (or throws `quotaExceeded` and raises the
    /// paywall). If the request then fails for an ordinary reason the unit is
    /// given back, so a flaky connection doesn't eat the allowance. If the
    /// proxy itself reports the user out of quota, the local counter is marked
    /// exhausted so app and server agree.
    ///
    /// Pass `raisePaywall: false` for work the user didn't just start, such as
    /// replaying the offline queue.
    func metered<T>(
        _ kind: AIRequestKind,
        raisePaywall: Bool = true,
        _ body: () async throws -> T
    ) async throws -> T {
        let currentTier = tier
        let limit = hasOwnCredentials ? nil : self.limit(currentTier, kind)

        if let limit {
            lock.lock()
            let used = usedLocked(kind)
            if used >= limit {
                lock.unlock()
                if raisePaywall { requestPaywall() }
                throw AnalysisError.quotaExceeded(Self.message(kind, limit: limit))
            }
            addLocked(kind, 1)
            lock.unlock()
        }

        do {
            return try await body()
        } catch AnalysisError.serverQuotaExceeded(let code) {
            if let limit {
                lock.lock()
                addLocked(kind, max(0, limit - usedLocked(kind)))
                lock.unlock()
            }
            if raisePaywall { requestPaywall() }
            throw AnalysisError.quotaExceeded(Self.serverMessage(code))
        } catch {
            if limit != nil {
                lock.lock()
                addLocked(kind, -1)
                lock.unlock()
            }
            throw error
        }
    }

    private func requestPaywall() {
        DispatchQueue.main.async {
            NotificationCenter.default.post(name: Self.paywallRequested, object: nil)
        }
    }

    private static func message(_ kind: AIRequestKind, limit: Int) -> String {
        switch kind {
        case .scan:  return "You've used all \(limit) AI scans for today."
        case .coach: return "You've used all \(limit) Coach messages for today."
        }
    }

    private static func serverMessage(_ code: String) -> String {
        switch code {
        case "network_quota_exceeded":
            return "Today's free AI allowance for your network is used up."
        case "free_capacity_reached":
            return "Free AI capacity is used up for today. Try again tomorrow, subscribe, or use your own API key."
        default:
            return "You've reached today's AI limit."
        }
    }
}

extension AIProvider {
    /// Ollama and custom endpoints can run without a key; everything else needs one.
    var requiresUserKey: Bool {
        switch self {
        case .ollama, .custom: return false
        default:               return true
        }
    }
}
