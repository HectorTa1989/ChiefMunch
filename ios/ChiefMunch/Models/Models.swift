// Models.swift
// ChiefMunch — All Swift data models
// Ported from fud-ai (MIT). Logic unchanged; only package/type names updated.

import Foundation

// ─────────────────────────────────────────────────────────────
// MARK: - MealType
// ─────────────────────────────────────────────────────────────

enum MealType: String, Codable, CaseIterable, Identifiable {
    case breakfast, lunch, dinner, snack, other
    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .breakfast: return "Breakfast"
        case .lunch:     return "Lunch"
        case .dinner:    return "Dinner"
        case .snack:     return "Snacks"
        case .other:     return "Other"
        }
    }

    static var currentMeal: MealType {
        let h = Calendar.current.component(.hour, from: .now)
        switch h {
        case 5...10: return .breakfast
        case 11...14: return .lunch
        case 15...20: return .dinner
        default:      return .snack
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - FoodSource
// ─────────────────────────────────────────────────────────────

enum FoodSource: String, Codable {
    case snapFood, nutritionLabel, barcode, textInput, manual, emailIngest
}

// ─────────────────────────────────────────────────────────────
// MARK: - ServingUnitOption
// ─────────────────────────────────────────────────────────────

struct ServingUnitOption: Codable, Hashable {
    let unit: String
    let grams: Double
}

// ─────────────────────────────────────────────────────────────
// MARK: - FoodEntry
// ─────────────────────────────────────────────────────────────

struct FoodEntry: Codable, Identifiable, Hashable {
    var id: UUID = UUID()
    var name: String
    var calories: Int
    var protein: Double
    var carbs: Double
    var fat: Double
    var timestamp: Date = Date()
    var imageFilename: String?
    var emoji: String?
    var source: FoodSource
    var mealType: MealType = .other

    // Optional nutrients
    var sugar: Double?
    var addedSugar: Double?
    var fiber: Double?
    var saturatedFat: Double?
    var monounsaturatedFat: Double?
    var polyunsaturatedFat: Double?
    var cholesterol: Double?
    var sodium: Double?
    var potassium: Double?
    var transFat: Double?
    var calcium: Double?
    var iron: Double?
    var magnesium: Double?
    var zinc: Double?
    var vitaminA: Double?
    var vitaminC: Double?
    var vitaminD: Double?
    var vitaminB12: Double?
    var vitaminE: Double?
    var vitaminK: Double?
    var folate: Double?
    var omega3: Double?
    var servingSizeGrams: Double?
    var servingUnitOptions: [ServingUnitOption] = []
    var selectedServingUnit: String?
    var selectedServingQuantity: Double?
    var confidence: Double?

    var favoriteKey: String { "\(name.lowercased())|\(calories)" }

    func duplicatedForLogging(logDate: Date, mealType: MealType = .currentMeal) -> FoodEntry {
        var copy = self
        copy.id            = UUID()
        copy.timestamp     = logDate
        copy.imageFilename = nil
        copy.mealType      = mealType
        return copy
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - WeightEntry
// ─────────────────────────────────────────────────────────────

struct WeightEntry: Codable, Identifiable {
    var id: UUID = UUID()
    var date: Date = Date()
    var weightKg: Double

    var weightLbs: Double { weightKg * 2.20462 }
}

// ─────────────────────────────────────────────────────────────
// MARK: - BodyFatEntry
// ─────────────────────────────────────────────────────────────

struct BodyFatEntry: Codable, Identifiable {
    var id: UUID = UUID()
    var date: Date = Date()
    var bodyFatPercentage: Double
}

// ─────────────────────────────────────────────────────────────
// MARK: - ChatMessage
// ─────────────────────────────────────────────────────────────

struct ChatMessage: Codable, Identifiable {
    var id: UUID = UUID()
    var role: Role
    var content: String
    var attachmentImageBase64: String?
    var timestamp: Date = Date()

    enum Role: String, Codable { case user, assistant }
    var isFromUser: Bool { role == .user }
}

// ─────────────────────────────────────────────────────────────
// MARK: - UserProfile
// ─────────────────────────────────────────────────────────────

enum Gender: String, Codable, CaseIterable { case male, female }

enum ActivityLevel: String, Codable, CaseIterable {
    case sedentary, light, moderate, active, extraActive

    var multiplier: Double {
        switch self {
        case .sedentary:   return 1.2
        case .light:       return 1.375
        case .moderate:    return 1.55
        case .active:      return 1.725
        case .extraActive: return 1.9
        }
    }

    var displayName: String {
        switch self {
        case .sedentary:   return "Sedentary"
        case .light:       return "Lightly Active"
        case .moderate:    return "Moderately Active"
        case .active:      return "Very Active"
        case .extraActive: return "Extra Active"
        }
    }
}

enum WeightGoal: String, Codable, CaseIterable {
    case lose, maintain, gain
    var displayName: String {
        switch self {
        case .lose:     return "Lose Weight"
        case .maintain: return "Maintain"
        case .gain:     return "Gain Weight"
        }
    }
}

struct UserProfile: Codable {
    var name: String?
    var gender: Gender = .male
    var birthday: Date = Calendar.current.date(from: DateComponents(year: 1990, month: 1, day: 1)) ?? Date()
    var heightCm: Double = 175.0
    var weightKg: Double = 70.0
    var activityLevel: ActivityLevel = .moderate
    var goal: WeightGoal = .maintain
    var bodyFatPercentage: Double?
    var goalBodyFatPercentage: Double?
    var useBodyFatInBMR: Bool?
    var weeklyChangeKg: Double?
    var goalWeightKg: Double?
    var customCalories: Int?
    var customProtein: Int?
    var customFat: Int?
    var customCarbs: Int?

    var displayName: String { name?.nilIfEmpty ?? "User" }

    var age: Int {
        Calendar.current.dateComponents([.year], from: birthday, to: Date()).year ?? 0
    }

    var usesBodyFatForBMR: Bool {
        bodyFatPercentage != nil && (useBodyFatInBMR ?? true)
    }

    var bmr: Double {
        if usesBodyFatForBMR {
            return 370.0 + 21.6 * (1.0 - bodyFatPercentage!) * weightKg
        } else {
            let base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * Double(age) - 161.0
            return gender == .male ? base + 166.0 : base
        }
    }

    var tdee: Double { bmr * activityLevel.multiplier }

    var effectiveCalories: Int {
        if let c = customCalories { return c }
        let deficit: Double = {
            switch goal {
            case .lose:     return (weeklyChangeKg ?? 0.5) * 1100
            case .gain:     return -((weeklyChangeKg ?? 0.25) * 1100)
            case .maintain: return 0
            }
        }()
        return max(1200, Int(tdee - deficit))
    }

    var effectiveProtein: Int  { customProtein ?? Int(weightKg * 1.8) }
    var effectiveFat: Int      { customFat ?? Int(Double(effectiveCalories) * 0.25 / 9) }
    var effectiveCarbs: Int {
        if let c = customCarbs { return c }
        return max(50, Int((Double(effectiveCalories) - Double(effectiveProtein) * 4 - Double(effectiveFat) * 9) / 4))
    }
}

private extension String {
    var nilIfEmpty: String? { isEmpty ? nil : self }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Widget Snapshot
// ─────────────────────────────────────────────────────────────

struct WidgetSnapshot: Codable {
    var caloriesToday: Int = 0
    var calorieGoal: Int = 2000
    var proteinToday: Double = 0
    var proteinGoal: Int = 150
    var themeColorKey: String = AppThemeColor.defaultColor.rawValue
    var lastUpdated: Date = Date()
}

// ─────────────────────────────────────────────────────────────
// MARK: - Weekly Rolling State
// ─────────────────────────────────────────────────────────────

struct WeeklyRollingState {
    var enabled: Bool = false
    var adjustedDailyGoal: Int = 0
    var remainingDays: Int = 1
    var weekConsumed: Int = 0
    var weekBudget: Int = 0

    var isOver: Bool { weekConsumed > weekBudget }
    var weekRemaining: Int { max(0, weekBudget - weekConsumed) }
    var rebalancedMessage: String {
        guard enabled else { return "" }
        if weekConsumed <= weekBudget {
            return "On track for the week 🎯"
        } else if remainingDays <= 1 {
            return "You're over this week — start fresh Monday!"
        } else {
            return "Over today, no worries! Try ~\(adjustedDailyGoal) kcal over the next \(remainingDays) days."
        }
    }
}

// ─────────────────────────────────────────────────────────────
// MARK: - Health Insight
// ─────────────────────────────────────────────────────────────

struct HealthInsight: Codable, Identifiable {
    var id: UUID = UUID()
    let emoji: String
    let message: String
    let suggestion: String
}

// ─────────────────────────────────────────────────────────────
// MARK: - SyncQueueItem
// ─────────────────────────────────────────────────────────────

struct SyncQueueItem: Codable, Identifiable {
    var id: String = UUID().uuidString
    let type: String // "photo" or "text"
    let filePath: String?
    let text: String?
    let timestamp: Double
    let mealType: MealType
}
