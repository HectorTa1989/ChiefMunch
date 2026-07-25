package com.hectorta.chiefmunch.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalTime
import java.util.UUID

// ─────────────────────────────────────────────────────────────
// MealType
// ─────────────────────────────────────────────────────────────

@Serializable
enum class MealType {
    @SerialName("breakfast") BREAKFAST,
    @SerialName("lunch")     LUNCH,
    @SerialName("dinner")    DINNER,
    @SerialName("snack")     SNACK,
    @SerialName("other")     OTHER;

    val displayName: String get() = when (this) {
        BREAKFAST -> "Breakfast"
        LUNCH     -> "Lunch"
        DINNER    -> "Dinner"
        SNACK     -> "Snacks"
        OTHER     -> "Other"
    }

    companion object {
        val currentMeal: MealType get() {
            val h = LocalTime.now().hour
            return when (h) {
                in 5..10  -> BREAKFAST
                in 11..14 -> LUNCH
                in 15..20 -> DINNER
                else      -> SNACK
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// FoodSource
// ─────────────────────────────────────────────────────────────

@Serializable
enum class FoodSource {
    @SerialName("snapFood")         SNAP_FOOD,
    @SerialName("nutritionLabel")   NUTRITION_LABEL,
    @SerialName("barcode")          BARCODE,
    @SerialName("textInput")        TEXT_INPUT,
    @SerialName("manual")           MANUAL,
    @SerialName("emailIngest")      EMAIL_INGEST
}

// ─────────────────────────────────────────────────────────────
// ServingUnitOption
// ─────────────────────────────────────────────────────────────

@Serializable
data class ServingUnitOption(
    val unit: String,
    val grams: Double
)

// ─────────────────────────────────────────────────────────────
// FoodEntry — full nutritional data model (unchanged from fud-ai)
// ─────────────────────────────────────────────────────────────

@Serializable
data class FoodEntry(
    @Serializable(with = UuidSerializer::class)
    val id: UUID = UUID.randomUUID(),
    val name: String,
    val calories: Int,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    @Serializable(with = InstantSerializer::class)
    val timestamp: Instant = Instant.now(),
    val imageFilename: String? = null,
    val emoji: String? = null,
    val source: FoodSource,
    val mealType: MealType = MealType.OTHER,
    val sugar: Double? = null,
    val addedSugar: Double? = null,
    val fiber: Double? = null,
    val saturatedFat: Double? = null,
    val monounsaturatedFat: Double? = null,
    val polyunsaturatedFat: Double? = null,
    val cholesterol: Double? = null,
    val sodium: Double? = null,
    val potassium: Double? = null,
    val transFat: Double? = null,
    val calcium: Double? = null,
    val iron: Double? = null,
    val magnesium: Double? = null,
    val zinc: Double? = null,
    val vitaminA: Double? = null,
    val vitaminC: Double? = null,
    val vitaminD: Double? = null,
    val vitaminB12: Double? = null,
    val vitaminE: Double? = null,
    val vitaminK: Double? = null,
    val folate: Double? = null,
    val omega3: Double? = null,
    val servingSizeGrams: Double? = null,
    val servingUnitOptions: List<ServingUnitOption> = emptyList(),
    val selectedServingUnit: String? = null,
    val selectedServingQuantity: Double? = null,
    val confidence: Double? = null
) {
    val favoriteKey: String get() = "${name.lowercase()}|$calories"

    fun duplicatedForLogging(
        logDate: Instant,
        mealType: MealType = MealType.currentMeal
    ): FoodEntry = copy(
        id            = UUID.randomUUID(),
        timestamp     = logDate,
        imageFilename = null,
        mealType      = mealType
    )
}

// ─────────────────────────────────────────────────────────────
// WeightEntry
// ─────────────────────────────────────────────────────────────

@Serializable
data class WeightEntry(
    @Serializable(with = UuidSerializer::class)
    val id: UUID = UUID.randomUUID(),
    @Serializable(with = InstantSerializer::class)
    val date: Instant = Instant.now(),
    val weightKg: Double
) {
    val weightLbs: Double get() = weightKg * 2.20462
}

// ─────────────────────────────────────────────────────────────
// BodyFatEntry
// ─────────────────────────────────────────────────────────────

@Serializable
data class BodyFatEntry(
    @Serializable(with = UuidSerializer::class)
    val id: UUID = UUID.randomUUID(),
    @Serializable(with = InstantSerializer::class)
    val date: Instant = Instant.now(),
    val bodyFatPercentage: Double
)

// ─────────────────────────────────────────────────────────────
// ChatMessage
// ─────────────────────────────────────────────────────────────

@Serializable
data class ChatMessage(
    @Serializable(with = UuidSerializer::class)
    val id: UUID = UUID.randomUUID(),
    val role: Role,
    val content: String,
    val attachmentImageBase64: String? = null,
    @Serializable(with = InstantSerializer::class)
    val timestamp: Instant = Instant.now()
) {
    @Serializable
    enum class Role {
        @SerialName("user")      USER,
        @SerialName("assistant") ASSISTANT
    }

    val isFromUser: Boolean get() = role == Role.USER
}

// ─────────────────────────────────────────────────────────────
// WidgetSnapshot
// ─────────────────────────────────────────────────────────────

@Serializable
data class WidgetSnapshot(
    val caloriesToday: Int = 0,
    val calorieGoal: Int = 2000,
    val proteinToday: Double = 0.0,
    val proteinGoal: Int = 150,
    val themeColorKey: String = "cyan",
    val lastUpdated: Long = System.currentTimeMillis()
)

// ─────────────────────────────────────────────────────────────
// ExerciseEntry — manual exercise log
// ─────────────────────────────────────────────────────────────

enum class ActivityType(val displayName: String, val metValue: Double) {
    RUNNING("Running", 9.8),
    WALKING("Walking", 3.5),
    CYCLING("Cycling", 7.5),
    GYM("Gym / Weights", 5.0),
    SWIMMING("Swimming", 7.0),
    HIIT("HIIT", 10.0),
    YOGA("Yoga", 2.5),
    OTHER("Other", 4.0);

    fun caloriesBurned(durationMinutes: Int, weightKg: Double, intensityMultiplier: Double = 1.0): Int {
        // Mifflin-St Jeor MET formula: kcal = MET × weight(kg) × duration(hr)
        return ((metValue * intensityMultiplier) * weightKg * (durationMinutes / 60.0)).toInt()
    }
}

enum class ExerciseIntensity(val label: String, val multiplier: Double) {
    LIGHT("Light", 0.75),
    MODERATE("Moderate", 1.0),
    INTENSE("Intense", 1.35)
}

@Serializable
data class ExerciseEntry(
    @Serializable(with = UuidSerializer::class)
    val id: UUID = UUID.randomUUID(),
    @Serializable(with = InstantSerializer::class)
    val timestamp: Instant = Instant.now(),
    val activityType: String = ActivityType.OTHER.name,
    val durationMinutes: Int,
    val caloriesBurned: Int,
    val intensity: String = ExerciseIntensity.MODERATE.name,
    val notes: String? = null
)

@Serializable
data class SyncQueueItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val type: String, // "photo" or "text"
    val filePath: String? = null,
    val text: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val mealType: MealType
)

