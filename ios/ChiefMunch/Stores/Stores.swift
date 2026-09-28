// Stores.swift
// ChiefMunch — ProfileStore, WeightStore, BodyFatStore, ChatStore

import Foundation
import Observation
import UIKit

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
        Task {
            await HealthKitManager.shared.writeWeight(entry: entry)
        }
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
        healthKit: HealthKitManager,
        weightStore: WeightStore
    ) async {
        let userMsg = ChatMessage(role: .user, content: text)
        messages.append(userMsg)
        persist()

        // Build system context
        let today = foodStore.entries(for: Date())
        let cals  = today.reduce(0) { $0 + $1.calories }
        let prot  = today.reduce(0.0) { $0 + $1.protein }
        let carbs = today.reduce(0.0) { $0 + $1.carbs }
        let fat   = today.reduce(0.0) { $0 + $1.fat }
        let profile = profileStore.profile

        let weightFormatter = DateFormatter()
        weightFormatter.dateStyle = .short
        weightFormatter.timeStyle = .none

        let weightStr = weightStore.entries.suffix(5).map { e in
            let dateStr = weightFormatter.string(from: e.date)
            return "- \(dateStr): \(String(format: "%.1f", e.weightKg)) kg"
        }.joined(separator: "\n")

        let foodStr = today.map { e in
            "- \(e.name) (\(e.calories) kcal, P: \(Int(e.protein))g, C: \(Int(e.carbs))g, F: \(Int(e.fat))g)"
        }.joined(separator: "\n")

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
        You are ChiefMunch AI Coach, a friendly and knowledgeable personal nutrition assistant.

        [User Profile]
        - Goal: \(profile?.goal.displayName ?? "maintain weight")
        - Target Calories: \(profile?.effectiveCalories ?? 2000) kcal
        - Target Protein: \(profile?.effectiveProtein ?? 150)g
        - Target Carbs: \(profile?.effectiveCarbs ?? 200)g
        - Target Fat: \(profile?.effectiveFat ?? 65)g

        [Logged Food Today]
        \(foodStr.isEmpty ? "(No food logged today yet)" : foodStr)
        - Total: \(cals)/\(profile?.effectiveCalories ?? 2000) kcal (P: \(Int(prot))g, C: \(Int(carbs))g, F: \(Int(fat))g)

        [Recent Weight History]
        \(weightStr.isEmpty ? "(No weight logs recorded yet)" : weightStr)
        \(healthContext)

        Role and Instructions:
        1. Keep responses concise (2-4 sentences).
        2. Analyze the user's logged food eaten today and weight history relative to their body goal.
        3. Proactively suggest healthy food choices (e.g. high-protein snacks if protein is low, or lower calorie choices if near budget) and exercise suggestions (e.g. cardio, walking, strength training) that will help them keep up with their body goal.
        4. Be supportive, evidence-based, and practical.
        """

        do {
            let reply = try await GeminiService.shared.chat(
                messages: messages,
                systemPrompt: sysPrompt
            )
            messages.append(reply)
            persist()
        } catch {
            let content: String
            if case AnalysisError.quotaExceeded(let message) = error {
                content = message
            } else if AIQuota.shared.hasOwnCredentials {
                content = "Sorry, I couldn't reach your AI provider. Check your API key in Settings."
            } else {
                content = "Sorry, I couldn't connect right now. Please try again in a moment."
            }
            let errMsg = ChatMessage(
                role: .assistant,
                content: content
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
        Task {
            await HealthKitManager.shared.writeWater(ml: ml, date: Date())
        }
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

// ─────────────────────────────────────────────────────────────
// MARK: - SyncQueueStore
// ─────────────────────────────────────────────────────────────

@Observable
class SyncQueueStore {
    private(set) var queue: [SyncQueueItem] = []
    private let key = "chiefmunch_sync_queue"

    static let shared = SyncQueueStore()

    init() { load() }

    func enqueue(type: String, filePath: String? = nil, text: String? = nil, mealType: MealType) {
        let item = SyncQueueItem(type: type, filePath: filePath, text: text, timestamp: Date().timeIntervalSince1970, mealType: mealType)
        queue.append(item)
        persist()
    }

    func dequeue(id: String) {
        queue.removeAll { $0.id == id }
        persist()
    }

    func persist() {
        if let data = try? JSONEncoder().encode(queue) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }

    func load() {
        guard let data = UserDefaults.standard.data(forKey: key),
              let decoded = try? JSONDecoder().decode([SyncQueueItem].self, from: data)
        else { return }
        queue = decoded
    }

    func sync(foodStore: FoodStore) async {
        guard !queue.isEmpty else { return }

        for item in queue {
            do {
                if item.type == "photo", let filePath = item.filePath {
                    let fileURL = URL(fileURLWithPath: filePath)
                    if let data = try? Data(contentsOf: fileURL),
                       let image = UIImage(data: data) {
                        let result = try await GeminiService.analyzeFood(image: image, raisePaywall: false)
                        for analysis in result {
                            let entry = FoodEntry(
                                name: analysis.name,
                                calories: analysis.calories,
                                protein: analysis.protein,
                                carbs: analysis.carbs,
                                fat: analysis.fat,
                                timestamp: Date(timeIntervalSince1970: item.timestamp),
                                emoji: analysis.emoji,
                                source: .snapFood,
                                mealType: item.mealType
                            )
                            await MainActor.run {
                                foodStore.add(entry)
                            }
                        }
                        try? FileManager.default.removeItem(at: fileURL)
                    }
                } else if item.type == "text", let text = item.text {
                    let result = try await GeminiService.analyzeFood(text: text, raisePaywall: false)
                    for analysis in result {
                        let entry = FoodEntry(
                            name: analysis.name,
                            calories: analysis.calories,
                            protein: analysis.protein,
                            carbs: analysis.carbs,
                            fat: analysis.fat,
                            timestamp: Date(timeIntervalSince1970: item.timestamp),
                            emoji: analysis.emoji,
                            source: .textInput,
                            mealType: item.mealType
                        )
                        await MainActor.run {
                            foodStore.add(entry)
                        }
                    }
                }
                await MainActor.run {
                    dequeue(id: item.id)
                }
            } catch {
                print("Failed to sync offline item: \(error)")
            }
        }
    }
}

