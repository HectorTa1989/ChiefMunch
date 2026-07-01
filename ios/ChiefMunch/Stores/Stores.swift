// Stores.swift
// ChiefMunch — ProfileStore, WeightStore, BodyFatStore, ChatStore

import Foundation
import Observation

// ─────────────────────────────────────────────────────────────
// MARK: - ProfileStore
// ─────────────────────────────────────────────────────────────

@Observable
class ProfileStore {
    var profile: UserProfile?

    private let key = "chiefmunch_user_profile"

    init() { load() }

    func save(_ p: UserProfile) {
        profile = p
        if let data = try? JSONEncoder().encode(p) {
            UserDefaults.standard.set(data, forKey: key)
        }
        NotificationCenter.default.post(name: .userProfileDidChange, object: nil)
    }

    private func load() {
        guard let data = UserDefaults.standard.data(forKey: key),
              let p    = try? JSONDecoder().decode(UserProfile.self, from: data)
        else { return }
        profile = p
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - WeightStore
// ─────────────────────────────────────────────────────────────

@Observable
class WeightStore {
    private(set) var entries: [WeightEntry] = []
    private let key = "chiefmunch_weight_entries"

    init() { load() }

    var latest: WeightEntry? { entries.max(by: { $0.date < $1.date }) }

    func add(_ entry: WeightEntry) {
        entries.append(entry)
        persist()
    }

    func delete(_ entry: WeightEntry) {
        entries.removeAll { $0.id == entry.id }
        persist()
    }

    func entries(after date: Date) -> [WeightEntry] {
        entries.filter { $0.date > date }.sorted { $0.date < $1.date }
    }

    private func persist() {
        if let data = try? JSONEncoder().encode(entries) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }

    private func load() {
        guard let data = UserDefaults.standard.data(forKey: key),
              let decoded = try? JSONDecoder().decode([WeightEntry].self, from: data)
        else { return }
        entries = decoded
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - BodyFatStore
// ─────────────────────────────────────────────────────────────

@Observable
class BodyFatStore {
    private(set) var entries: [BodyFatEntry] = []
    private let key = "chiefmunch_body_fat_entries"

    init() { load() }

    var latest: BodyFatEntry? { entries.max(by: { $0.date < $1.date }) }

    func add(_ entry: BodyFatEntry) {
        entries.append(entry)
        persist()
    }

    func delete(_ entry: BodyFatEntry) {
        entries.removeAll { $0.id == entry.id }
        persist()
    }

    private func persist() {
        if let data = try? JSONEncoder().encode(entries) { UserDefaults.standard.set(data, forKey: key) }
    }

    private func load() {
        guard let data = UserDefaults.standard.data(forKey: key),
              let decoded = try? JSONDecoder().decode([BodyFatEntry].self, from: data)
        else { return }
        entries = decoded
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - ChatStore
// ─────────────────────────────────────────────────────────────

@Observable
class ChatStore {
    private(set) var messages: [ChatMessage] = []
    private let key = "chiefmunch_chat_history"

    init() { load() }

    func send(
        _ text: String,
        foodStore: FoodStore,
        profileStore: ProfileStore,
        storeManager: StoreManager,
        healthKit: HealthKitManager
    ) async {
        let userMsg = ChatMessage(role: .user, content: text)
        messages.append(userMsg)
        persist()

        // Build system context
        let today = foodStore.entries(for: Date())
        let cals  = today.reduce(0) { $0 + $1.calories }
        let prot  = today.reduce(0.0) { $0 + $1.protein }
        let profile = profileStore.profile

        // Fetch health context
        let sleepHours = await healthKit.readSleepDurationHours()
        let steps      = await healthKit.readStepsToday()
        let activeCals = await healthKit.readActiveCaloriesToday()

        var healthContext = ""
        if sleepHours != nil || steps != nil || activeCals != nil {
            healthContext += "\n\n[HealthKit Context for Today]"
            if let sleep = sleepHours {
                healthContext += String(format: "\n- Sleep duration: %.1f hours", sleep)
            }
            if let st = steps {
                healthContext += String(format: "\n- Steps: %.0f", st)
            }
            if let ac = activeCals {
                healthContext += String(format: "\n- Active Calories Burned: %.0f kcal", ac)
            }
            healthContext += "\nIf the user asks about energy, diet, or fatigue, mention/use these metrics empathetically (e.g. recommend magnesium/sleep prep foods if sleep is low, or refueling options if steps/calories are high)."
        }

        let sysPrompt = """
        You are ChiefMunch AI Coach, a friendly personal nutrition assistant.
        Today's intake: \(cals) kcal · \(Int(prot))g protein.
        User goal: \(profile?.goal.displayName ?? "maintain weight").
        Calorie goal: \(profile?.effectiveCalories ?? 2000) kcal.\(healthContext)
        Be concise, supportive, and evidence-based.
        """

        do {
            let reply = try await GeminiService.shared.chat(
                messages: messages,
                systemPrompt: sysPrompt
            )
            messages.append(reply)
            persist()
        } catch {
            let errMsg = ChatMessage(
                role: .assistant,
                content: "Sorry, I couldn't connect to the AI provider. Check your API key in Settings."
            )
            messages.append(errMsg)
            persist()
        }
    }

    func clear() {
        messages = []
        UserDefaults.standard.removeObject(forKey: key)
    }

    private func persist() {
        if let data = try? JSONEncoder().encode(messages) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }

    private func load() {
        guard let data = UserDefaults.standard.data(forKey: key),
              let decoded = try? JSONDecoder().decode([ChatMessage].self, from: data)
        else { return }
        messages = decoded
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - WaterStore
// ─────────────────────────────────────────────────────────────

@Observable
class WaterStore {
    private(set) var logs: [String: Int] = [:]
    private let key = "chiefmunch_water_logs"

    init() { load() }

    func todayIntake() -> Int {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        let dateString = formatter.string(from: Date())
        return logs[dateString] ?? 0
    }

    func addWater(ml: Int) {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        let dateString = formatter.string(from: Date())
        logs[dateString] = (logs[dateString] ?? 0) + ml
        persist()
    }

    private func persist() {
        if let data = try? JSONEncoder().encode(logs) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }

    private func load() {
        guard let data = UserDefaults.standard.data(forKey: key),
              let decoded = try? JSONDecoder().decode([String: Int].self, from: data)
        else { return }
        logs = decoded
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - CustomFoodStore
// ─────────────────────────────────────────────────────────────

@Observable
class CustomFoodStore {
    private(set) var customFoods: [FoodEntry] = []
    private let key = "chiefmunch_custom_foods"

    init() { load() }

    func add(_ food: FoodEntry) {
        customFoods.append(food)
        persist()
    }

    func delete(id: UUID) {
        customFoods.removeAll { $0.id == id }
        persist()
    }

    private func persist() {
        if let data = try? JSONEncoder().encode(customFoods) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }

    private func load() {
        guard let data = UserDefaults.standard.data(forKey: key),
              let decoded = try? JSONDecoder().decode([FoodEntry].self, from: data)
        else { return }
        customFoods = decoded
    }
}

