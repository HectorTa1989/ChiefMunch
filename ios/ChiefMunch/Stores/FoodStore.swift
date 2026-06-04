// FoodStore.swift
// ChiefMunch

import Foundation
import Observation

@Observable
class FoodStore {
    private(set) var entries: [FoodEntry] = []
    private(set) var favoriteKeys: Set<String> = []

    private let storageKey = "chiefmunch_food_entries"
    private let favKey     = "chiefmunch_favorite_keys"

    init() { load() }

    // ── Public API ────────────────────────────────────────────

    func entries(for date: Date) -> [FoodEntry] {
        let cal = Calendar.current
        return entries.filter { cal.isDate($0.timestamp, inSameDayAs: date) }
            .sorted { $0.timestamp > $1.timestamp }
    }

    func calories(for date: Date) -> Int {
        entries(for: date).reduce(0) { $0 + $1.calories }
    }

    func add(_ entry: FoodEntry) {
        entries.append(entry)
        persist()
    }

    func update(_ entry: FoodEntry) {
        if let idx = entries.firstIndex(where: { $0.id == entry.id }) {
            entries[idx] = entry
            persist()
        }
    }

    func delete(_ entry: FoodEntry) {
        entries.removeAll { $0.id == entry.id }
        persist()
    }

    func toggleFavorite(_ entry: FoodEntry) {
        if favoriteKeys.contains(entry.favoriteKey) {
            favoriteKeys.remove(entry.favoriteKey)
        } else {
            favoriteKeys.insert(entry.favoriteKey)
        }
        persistFavorites()
    }

    func isFavorite(_ entry: FoodEntry) -> Bool {
        favoriteKeys.contains(entry.favoriteKey)
    }

    // ── Persistence ──────────────────────────────────────────

    private func persist() {
        if let data = try? JSONEncoder().encode(entries) {
            UserDefaults.standard.set(data, forKey: storageKey)
        }
    }

    private func persistFavorites() {
        if let data = try? JSONEncoder().encode(Array(favoriteKeys)) {
            UserDefaults.standard.set(data, forKey: favKey)
        }
    }

    private func load() {
        if let data = UserDefaults.standard.data(forKey: storageKey),
           let decoded = try? JSONDecoder().decode([FoodEntry].self, from: data) {
            entries = decoded
        }
        if let data = UserDefaults.standard.data(forKey: favKey),
           let decoded = try? JSONDecoder().decode([String].self, from: data) {
            favoriteKeys = Set(decoded)
        }
    }

    func clearAll() {
        entries = []
        favoriteKeys = []
        UserDefaults.standard.removeObject(forKey: storageKey)
        UserDefaults.standard.removeObject(forKey: favKey)
    }
}
