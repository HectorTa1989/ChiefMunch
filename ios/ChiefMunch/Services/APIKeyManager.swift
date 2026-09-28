// APIKeyManager.swift
// ChiefMunch — AI provider settings, Keychain key storage

import Foundation
import Security

// ─────────────────────────────────────────────────────────────
// MARK: - AIProvider
// ─────────────────────────────────────────────────────────────

enum AIProvider: String, CaseIterable, Codable {
    case gemini       = "Google Gemini"
    case openai       = "OpenAI"
    case anthropic    = "Anthropic Claude"
    case xai          = "xAI Grok"
    case openrouter   = "OpenRouter"
    case together     = "Together AI"
    case groq         = "Groq"
    case huggingface  = "Hugging Face"
    case fireworks    = "Fireworks AI"
    case deepinfra    = "DeepInfra"
    case mistral      = "Mistral"
    case ollama       = "Ollama (Local)"
    case custom       = "Custom (OpenAI-compatible)"

    var baseURL: String {
        switch self {
        case .gemini:       return "https://generativelanguage.googleapis.com/v1beta"
        case .openai:       return "https://api.openai.com/v1"
        case .anthropic:    return "https://api.anthropic.com/v1"
        case .xai:          return "https://api.x.ai/v1"
        case .openrouter:   return "https://openrouter.ai/api/v1"
        case .together:     return "https://api.together.xyz/v1"
        case .groq:         return "https://api.groq.com/openai/v1"
        case .huggingface:  return "https://router.huggingface.co/v1"
        case .fireworks:    return "https://api.fireworks.ai/inference/v1"
        case .deepinfra:    return "https://api.deepinfra.com/v1/openai"
        case .mistral:      return "https://api.mistral.ai/v1"
        case .ollama:       return "http://localhost:11434/v1"
        case .custom:       return ""
        }
    }

    var models: [String] {
        switch self {
        case .gemini:       return ["gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"]
        case .openai:       return ["gpt-4o", "gpt-4o-mini", "gpt-4.1", "gpt-4.1-mini"]
        case .anthropic:    return ["claude-sonnet-4-6", "claude-opus-4-7", "claude-haiku-4-5"]
        case .xai:          return ["grok-2-vision-1212", "grok-vision-beta"]
        case .openrouter:   return ["google/gemini-2.5-flash", "openai/gpt-4o", "anthropic/claude-sonnet-4-6"]
        case .together:     return ["meta-llama/Llama-3.2-11B-Vision-Instruct-Turbo"]
        case .groq:         return ["llama-3.2-11b-vision-preview", "llama-3.2-90b-vision-preview"]
        case .huggingface:  return ["meta-llama/Llama-3.2-11B-Vision-Instruct"]
        case .fireworks:    return ["accounts/fireworks/models/llama-v3p2-11b-vision-instruct"]
        case .deepinfra:    return ["meta-llama/Llama-3.2-11B-Vision-Instruct"]
        case .mistral:      return ["pixtral-12b-2409", "mistral-small-latest"]
        case .ollama:       return ["llava", "llama3.2-vision", "moondream"]
        case .custom:       return []
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - AIProviderSettings
// ─────────────────────────────────────────────────────────────

enum AIProviderSettings {
    static var currentProvider: AIProvider {
        get {
            let raw = UserDefaults.standard.string(forKey: "selectedAIProvider") ?? AIProvider.gemini.rawValue
            return AIProvider(rawValue: raw) ?? .gemini
        }
        set { UserDefaults.standard.set(newValue.rawValue, forKey: "selectedAIProvider") }
    }

    static var currentModel: String {
        get { UserDefaults.standard.string(forKey: "selectedAIModel") ?? currentProvider.models.first ?? "gemini-2.5-flash" }
        set { UserDefaults.standard.set(newValue, forKey: "selectedAIModel") }
    }

    static var currentBaseURL: String {
        get {
            if let custom = UserDefaults.standard.string(forKey: "customBaseURL_\(currentProvider.rawValue)"), !custom.isEmpty {
                return custom
            }
            if currentProvider == .gemini && !isUserAPIKey {
                return "https://chiefmunch-email-worker.hectorta1989.workers.dev/proxy"
            }
            return currentProvider.baseURL
        }
    }

    static var currentAPIKey: String? {
        if currentProvider == .gemini && !isUserAPIKey {
            return nil
        }
        return apiKey(for: currentProvider)
    }

    static var isUserAPIKey: Bool {
        UserDefaults.standard.bool(forKey: "isUserAPIKey_\(currentProvider.rawValue)")
    }

    static func apiKey(for provider: AIProvider) -> String? {
        if let storedKey = KeychainHelper.load(key: "apikey_\(provider.rawValue)"), !storedKey.isEmpty {
            return storedKey
        }
        return nil
    }

    /// Every key stored for `provider`. Users may enter several (comma, semicolon
    /// or newline separated) so the app can fall back when one is rate-limited.
    static func apiKeys(for provider: AIProvider) -> [String] {
        APIKeyRotation.split(KeychainHelper.load(key: "apikey_\(provider.rawValue)"))
    }

    /// Index of the key that worked last, so a spent key isn't retried first every time.
    static func preferredKeyIndex(for provider: AIProvider) -> Int {
        UserDefaults.standard.integer(forKey: "keyIndex_\(provider.rawValue)")
    }

    static func setPreferredKeyIndex(_ index: Int, for provider: AIProvider) {
        UserDefaults.standard.set(index, forKey: "keyIndex_\(provider.rawValue)")
    }

    static func setAPIKey(_ key: String?, for provider: AIProvider, isUserProvided: Bool = true) {
        let k = "apikey_\(provider.rawValue)"
        let userKeyFlag = "isUserAPIKey_\(provider.rawValue)"
        if let key, !key.isEmpty {
            KeychainHelper.save(key: k, value: key)
            UserDefaults.standard.set(isUserProvided, forKey: userKeyFlag)
        } else {
            KeychainHelper.delete(key: k)
            UserDefaults.standard.removeObject(forKey: userKeyFlag)
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - KeychainHelper
// ─────────────────────────────────────────────────────────────

struct KeychainHelper {
    private static let service = "com.hectorta.chiefmunch"

    static func save(key: String, value: String) {
        guard let data = value.data(using: .utf8) else { return }
        delete(key: key)
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
            kSecValueData as String: data,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlock
        ]
        SecItemAdd(query as CFDictionary, nil)
    }

    static func load(key: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: AnyObject?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
              let data = result as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    static func delete(key: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key
        ]
        SecItemDelete(query as CFDictionary)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - APIKeyManager
// ─────────────────────────────────────────────────────────────

struct APIKeyManager {
    static func migrateIfNeeded() {
        guard AIProviderSettings.apiKey(for: .gemini) == nil,
              let url = Bundle.main.url(forResource: "Secrets", withExtension: "plist"),
              let data = try? Data(contentsOf: url),
              let plist = try? PropertyListSerialization.propertyList(from: data, format: nil) as? [String: Any],
              let key = plist["GEMINI_API_KEY"] as? String,
              key != "YOUR_API_KEY_HERE"
        else { return }
        AIProviderSettings.setAPIKey(key, for: .gemini, isUserProvided: false)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - AIAccessSettings (RevenueCat entitlement helpers)
// ─────────────────────────────────────────────────────────────

enum AIAccessSettings {
    static let paidFoodDailyRequestLimit = 30

    static var installID: String {
        if let id = UserDefaults.standard.string(forKey: "chiefmunch_install_id") { return id }
        let id = UUID().uuidString
        UserDefaults.standard.set(id, forKey: "chiefmunch_install_id")
        return id
    }

    static var hasActivePlusEntitlement: Bool {
        get { UserDefaults.standard.bool(forKey: "chiefmunch_plus_active") }
    }

    static func setActivePlusEntitlement(_ active: Bool) {
        UserDefaults.standard.set(active, forKey: "chiefmunch_plus_active")
    }
}
