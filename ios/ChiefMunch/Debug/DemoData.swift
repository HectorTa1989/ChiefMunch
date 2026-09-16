// DemoData.swift
// ChiefMunch — debug builds only.
//
// Pre-fills two weeks of realistic use so App Store screenshots can be produced
// on a simulator, which has no camera and no real history. Triggered by launch
// arguments from the UI tests; never compiled into Release builds.
//
//   --demo-data     seed profile, meals, weights, water and a Coach chat
//   --demo-review   also open the scan-result screen for a banana, egg and apple
//                   (photo path from the DEMO_MEAL_PHOTO environment variable)

#if DEBUG
import Foundation
import UIKit

enum DemoData {
    static var isRequested: Bool { ProcessInfo.processInfo.arguments.contains("--demo-data") }
    static var reviewRequested: Bool { ProcessInfo.processInfo.arguments.contains("--demo-review") }

    /// Must run before any store is created, since stores read UserDefaults in init.
    static func applyIfRequested() {
        guard isRequested else { return }
        let defaults = UserDefaults.standard
        let encoder = JSONEncoder()
        let cal = Calendar.current
        let today = cal.startOfDay(for: Date())

        func time(daysAgo: Int, _ hour: Int, _ minute: Int) -> Date {
            let day = cal.date(byAdding: .day, value: -daysAgo, to: today)!
            return cal.date(byAdding: .minute, value: hour * 60 + minute, to: day)!
        }

        // ── Profile
        var profile = UserProfile()
        profile.name = "Alex"
        profile.gender = .female
        profile.birthday = cal.date(from: DateComponents(year: 1994, month: 5, day: 12)) ?? profile.birthday
        profile.heightCm = 168
        profile.weightKg = 74.2
        profile.activityLevel = .moderate
        profile.goal = .lose
        profile.goalWeightKg = 68
        defaults.set(try? encoder.encode(profile), forKey: "chiefmunch_user_profile")

        // ── Meals
        func entry(_ name: String, _ emoji: String, _ kcal: Int, _ p: Double, _ c: Double, _ f: Double,
                   fiber: Double, meal: MealType, at date: Date, source: FoodSource = .snapFood) -> FoodEntry {
            var e = FoodEntry(name: name, calories: kcal, protein: p, carbs: c, fat: f, source: source)
            e.emoji = emoji
            e.fiber = fiber
            e.mealType = meal
            e.timestamp = date
            return e
        }

        var entries: [FoodEntry] = [
            entry("Greek yogurt with berries & granola", "🥣", 310, 18, 42, 8, fiber: 5, meal: .breakfast, at: time(daysAgo: 0, 7, 45)),
            entry("Flat white with oat milk", "☕", 110, 3, 13, 5, fiber: 1, meal: .breakfast, at: time(daysAgo: 0, 8, 10), source: .textInput),
            entry("Chicken & quinoa bowl", "🥗", 540, 42, 52, 16, fiber: 8, meal: .lunch, at: time(daysAgo: 0, 12, 40)),
            entry("Banana", "🍌", 105, 1.3, 27, 0.4, fiber: 3.1, meal: .snack, at: time(daysAgo: 0, 16, 5)),
            entry("Boiled egg", "🥚", 72, 6.3, 0.4, 4.8, fiber: 0, meal: .snack, at: time(daysAgo: 0, 16, 5)),
            entry("Apple", "🍎", 95, 0.5, 25, 0.3, fiber: 4.4, meal: .snack, at: time(daysAgo: 0, 16, 5)),
        ]

        let breakfasts: [(String, String, Int, Double, Double, Double, Double)] = [
            ("Oatmeal with peanut butter", "🥣", 380, 13, 52, 14, 7),
            ("Scrambled eggs on toast", "🍳", 420, 24, 30, 22, 3),
            ("Greek yogurt with berries & granola", "🥣", 310, 18, 42, 8, 5),
        ]
        let lunches: [(String, String, Int, Double, Double, Double, Double)] = [
            ("Chicken & quinoa bowl", "🥗", 540, 42, 52, 16, 8),
            ("Turkey avocado wrap", "🌯", 510, 32, 44, 22, 6),
            ("Salmon poke bowl", "🍣", 610, 36, 68, 20, 5),
            ("Lentil soup with bread", "🍲", 460, 22, 66, 10, 14),
        ]
        let dinners: [(String, String, Int, Double, Double, Double, Double)] = [
            ("Grilled salmon, rice & broccoli", "🐟", 620, 42, 55, 22, 6),
            ("Beef stir-fry with noodles", "🍜", 690, 38, 70, 26, 5),
            ("Chicken fajitas", "🌮", 640, 40, 58, 24, 7),
            ("Tofu curry with rice", "🍛", 600, 24, 78, 20, 9),
        ]
        for day in 1...13 {
            let b = breakfasts[day % breakfasts.count]
            let l = lunches[day % lunches.count]
            let d = dinners[(day * 3) % dinners.count]
            entries.append(entry(b.0, b.1, b.2, b.3, b.4, b.5, fiber: b.6, meal: .breakfast, at: time(daysAgo: day, 8, 0)))
            entries.append(entry(l.0, l.1, l.2, l.3, l.4, l.5, fiber: l.6, meal: .lunch, at: time(daysAgo: day, 12, 30)))
            entries.append(entry(d.0, d.1, d.2, d.3, d.4, d.5, fiber: d.6, meal: .dinner, at: time(daysAgo: day, 19, 15)))
            if day % 3 != 0 {
                entries.append(entry("Apple", "🍎", 95, 0.5, 25, 0.3, fiber: 4.4, meal: .snack, at: time(daysAgo: day, 16, 0)))
            }
        }
        defaults.set(try? encoder.encode(entries), forKey: "chiefmunch_food_entries")

        // ── Weight: a steady ~0.6 kg/week downward trend with daily noise
        let weights: [WeightEntry] = stride(from: 30, through: 0, by: -2).map { daysAgo in
            let trend = 74.2 + Double(daysAgo) * (2.6 / 30.0)
            let noise = sin(Double(daysAgo) * 1.7) * 0.25
            return WeightEntry(date: time(daysAgo: daysAgo, 7, 15), weightKg: (trend + noise).rounded(toPlaces: 1))
        }
        defaults.set(try? encoder.encode(weights), forKey: "chiefmunch_weight_entries")

        // ── Water
        let dayKey = DateFormatter()
        dayKey.dateFormat = "yyyy-MM-dd"
        defaults.set(try? encoder.encode([dayKey.string(from: Date()): 1500]), forKey: "chiefmunch_water_logs")

        // ── Coach chat
        let chat = [
            ChatMessage(role: .user, content: "I have some calories left tonight. What's a good high-protein dinner?",
                        timestamp: time(daysAgo: 0, 17, 2)),
            ChatMessage(role: .assistant, content: "You've had about 1,230 kcal today and protein is running a little low, so let dinner do the heavy lifting. Try grilled salmon with roasted broccoli and a small portion of rice — roughly 550 kcal and 40 g of protein. If you're still hungry later, a Greek yogurt adds another 15 g.",
                        timestamp: time(daysAgo: 0, 17, 2)),
            ChatMessage(role: .user, content: "Is losing 2.6 kg this month okay?",
                        timestamp: time(daysAgo: 0, 17, 4)),
            ChatMessage(role: .assistant, content: "Yes — that's about 0.6 kg a week, a steady and sustainable pace toward your 68 kg goal. Keep protein high to protect muscle, and don't worry about day-to-day swings; they're mostly water.",
                        timestamp: time(daysAgo: 0, 17, 4)),
        ]
        defaults.set(try? encoder.encode(chat), forKey: "chiefmunch_chat_history")

        // ── App state
        defaults.set(true, forKey: "hasCompletedOnboarding")
        defaults.set(true, forKey: "useMetric")
        defaults.set(false, forKey: "weeklyRollingEnabled")
        for key in ["aiUsageDay", "aiScansUsedToday", "aiCoachUsedToday"] {
            defaults.removeObject(forKey: key)
        }
    }

    /// The scan result shown by `--demo-review`: the banana, egg and apple photo.
    static func reviewGroup() -> FoodAnalysisResultGroup {
        let photo = ProcessInfo.processInfo.environment["DEMO_MEAL_PHOTO"].flatMap { UIImage(contentsOfFile: $0) }
        let items = [
            FoodAnalysis(name: "Banana", calories: 105, protein: 1.3, carbs: 27.0, fat: 0.4, emoji: "🍌",
                         sugar: 14.4, fiber: 3.1, sodium: 1, servingSizeGrams: 118, confidence: 0.95),
            FoodAnalysis(name: "Boiled egg", calories: 72, protein: 6.3, carbs: 0.4, fat: 4.8, emoji: "🥚",
                         sugar: 0.2, fiber: 0, sodium: 62, servingSizeGrams: 50, confidence: 0.9),
            FoodAnalysis(name: "Apple", calories: 95, protein: 0.5, carbs: 25.0, fat: 0.3, emoji: "🍎",
                         sugar: 18.9, fiber: 4.4, sodium: 2, servingSizeGrams: 182, confidence: 0.94),
        ]
        return FoodAnalysisResultGroup(items: items, capturedImage: photo, widthCm: nil, heightCm: nil)
    }
}

private extension Double {
    func rounded(toPlaces places: Int) -> Double {
        let factor = pow(10.0, Double(places))
        return (self * factor).rounded() / factor
    }
}
#endif
