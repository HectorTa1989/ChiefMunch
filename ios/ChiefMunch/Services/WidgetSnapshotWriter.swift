// WidgetSnapshotWriter.swift
// ChiefMunch — writes WidgetSnapshot to App Group container for home-screen widgets

import Foundation
import WidgetKit

enum WidgetSnapshotWriter {
    private static let appGroupID  = "group.com.hectorta.chiefmunch"
    private static let snapshotKey = "chiefmunch_widget_snapshot_v1"

    static func buildSnapshot(foodStore: FoodStore, profileStore: ProfileStore) async -> WidgetSnapshot {
        let cals   = foodStore.calories(for: Date())
        let today  = foodStore.entries(for: Date())
        let prot   = today.reduce(0.0) { $0 + $1.protein }
        let profile = profileStore.profile
        let themeKey = UserDefaults.standard.string(forKey: AppThemeColor.storageKey) ?? AppThemeColor.defaultColor.rawValue
        return WidgetSnapshot(
            caloriesToday: cals,
            calorieGoal:   profile?.effectiveCalories ?? 2000,
            proteinToday:  prot,
            proteinGoal:   profile?.effectiveProtein  ?? 150,
            themeColorKey: themeKey,
            lastUpdated:   Date()
        )
    }

    static func write(_ snapshot: WidgetSnapshot) {
        guard let defaults = UserDefaults(suiteName: appGroupID),
              let data = try? JSONEncoder().encode(snapshot)
        else { return }
        defaults.set(data, forKey: snapshotKey)
        WidgetCenter.shared.reloadAllTimelines()
    }

    static func read() -> WidgetSnapshot? {
        guard let defaults = UserDefaults(suiteName: appGroupID),
              let data     = defaults.data(forKey: snapshotKey)
        else { return nil }
        return try? JSONDecoder().decode(WidgetSnapshot.self, from: data)
    }
}
