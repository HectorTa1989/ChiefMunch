// HealthKitManager.swift + NotificationManager.swift
// ChiefMunch — HealthKit and notification stubs (repackaged from fud-ai, MIT)

import Foundation
import HealthKit
import UserNotifications
import Observation

// ─────────────────────────────────────────────────────────────
// MARK: - HealthKitManager
// ─────────────────────────────────────────────────────────────

@Observable
class HealthKitManager {
    var isAuthorized = false
    private let store = HKHealthStore()

    func requestAuthorization() async {
        guard HKHealthStore.isHealthDataAvailable() else { return }
        let typesToWrite: Set<HKSampleType> = [
            HKQuantityType(.dietaryEnergyConsumed),
            HKQuantityType(.dietaryProtein),
            HKQuantityType(.dietaryCarbohydrates),
            HKQuantityType(.dietaryFatTotal),
            HKQuantityType(.bodyMass)
        ]
        let typesToRead: Set<HKObjectType> = [
            HKQuantityType(.activeEnergyBurned),
            HKQuantityType(.stepCount),
            HKQuantityType(.bodyMass)
        ]
        do {
            try await store.requestAuthorization(toShare: typesToWrite, read: typesToRead)
            isAuthorized = true
        } catch { isAuthorized = false }
    }

    func writeNutrition(entry: FoodEntry) async {
        guard isAuthorized else { return }
        let now = entry.timestamp
        var samples: [HKSample] = []
        let cals = HKQuantitySample(
            type: HKQuantityType(.dietaryEnergyConsumed),
            quantity: HKQuantity(unit: .kilocalorie(), doubleValue: Double(entry.calories)),
            start: now, end: now
        )
        samples.append(cals)
        try? await store.save(samples)
    }

    func writeWeight(entry: WeightEntry) async {
        guard isAuthorized else { return }
        let sample = HKQuantitySample(
            type: HKQuantityType(.bodyMass),
            quantity: HKQuantity(unit: .gramUnit(with: .kilo), doubleValue: entry.weightKg),
            start: entry.date, end: entry.date
        )
        try? await store.save(sample)
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - NotificationManager
// ─────────────────────────────────────────────────────────────

@Observable
class NotificationManager {
    var isAuthorized = false

    func requestAuthorization() async {
        do {
            isAuthorized = try await UNUserNotificationCenter.current()
                .requestAuthorization(options: [.alert, .badge, .sound])
        } catch { isAuthorized = false }
    }

    func scheduleStreakReminder(hour: Int, minute: Int) {
        let content = UNMutableNotificationContent()
        content.title = "🍽️ ChiefMunch"
        content.body = "Don't forget to log today's meals!"
        content.sound = .default

        var comps = DateComponents()
        comps.hour = hour; comps.minute = minute
        let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: true)
        let req = UNNotificationRequest(identifier: "chiefmunch.streak", content: content, trigger: trigger)
        UNUserNotificationCenter.current().add(req)
    }

    func cancelStreakReminder() {
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: ["chiefmunch.streak"])
    }
}
