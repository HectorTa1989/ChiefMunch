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
            HKQuantityType(.bodyMass),
            HKCategoryType(.sleepAnalysis)
        ]
        do {
            try await store.requestAuthorization(toShare: typesToWrite, read: typesToRead)
            isAuthorized = true
        } catch { isAuthorized = false }
    }

    func readStepsToday() async -> Double? {
        guard isAuthorized else { return nil }
        let type = HKQuantityType(.stepCount)
        let now = Date()
        let start = Calendar.current.startOfDay(for: now)
        let predicate = HKQuery.predicateForSamples(withStart: start, end: now, options: .strictStartDate)
        
        return await withCheckedContinuation { continuation in
            let query = HKStatisticsQuery(quantityType: type, quantitySamplePredicate: predicate, options: .cumulativeSum) { _, stats, _ in
                let sum = stats?.sumQuantity()?.doubleValue(for: .count())
                continuation.resume(returning: sum)
            }
            store.execute(query)
        }
    }

    func readActiveCaloriesToday() async -> Double? {
        guard isAuthorized else { return nil }
        let type = HKQuantityType(.activeEnergyBurned)
        let now = Date()
        let start = Calendar.current.startOfDay(for: now)
        let predicate = HKQuery.predicateForSamples(withStart: start, end: now, options: .strictStartDate)
        
        return await withCheckedContinuation { continuation in
            let query = HKStatisticsQuery(quantityType: type, quantitySamplePredicate: predicate, options: .cumulativeSum) { _, stats, _ in
                let sum = stats?.sumQuantity()?.doubleValue(for: .kilocalorie())
                continuation.resume(returning: sum)
            }
            store.execute(query)
        }
    }

    func readSleepDurationHours() async -> Double? {
        guard isAuthorized else { return nil }
        let type = HKCategoryType(.sleepAnalysis)
        let now = Date()
        let calendar = Calendar.current
        let start = calendar.date(byAdding: .hour, value: -24, to: now) ?? now
        let predicate = HKQuery.predicateForSamples(withStart: start, end: now, options: .strictStartDate)
        
        return await withCheckedContinuation { continuation in
            let query = HKSampleQuery(sampleType: type, predicate: predicate, limit: HKObjectQueryNoLimit, sortDescriptors: nil) { _, samples, _ in
                guard let samples = samples as? [HKCategorySample] else {
                    continuation.resume(returning: nil)
                    return
                }
                var totalSeconds: TimeInterval = 0
                for sample in samples {
                    if sample.value == HKCategoryValueSleepAnalysis.asleep.rawValue ||
                       sample.value == HKCategoryValueSleepAnalysis.asleepCore.rawValue ||
                       sample.value == HKCategoryValueSleepAnalysis.asleepDeep.rawValue ||
                       sample.value == HKCategoryValueSleepAnalysis.asleepREM.rawValue {
                        totalSeconds += sample.endDate.timeIntervalSince(sample.startDate)
                    }
                }
                if totalSeconds > 0 {
                    continuation.resume(returning: totalSeconds / 3600.0)
                } else {
                    var inBedSeconds: TimeInterval = 0
                    for sample in samples {
                        if sample.value == HKCategoryValueSleepAnalysis.inBed.rawValue {
                            inBedSeconds += sample.endDate.timeIntervalSince(sample.startDate)
                        }
                    }
                    if inBedSeconds > 0 {
                        continuation.resume(returning: inBedSeconds / 3600.0)
                    } else {
                        continuation.resume(returning: nil)
                    }
                }
            }
            store.execute(query)
        }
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
