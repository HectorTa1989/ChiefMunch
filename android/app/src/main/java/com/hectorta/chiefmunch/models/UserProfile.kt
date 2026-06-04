package com.hectorta.chiefmunch.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

// ─────────────────────────────────────────────────────────────
// Supporting enums
// ─────────────────────────────────────────────────────────────

@Serializable enum class Gender {
    @SerialName("male") MALE,
    @SerialName("female") FEMALE
}

@Serializable enum class ActivityLevel(val multiplier: Double, val displayName: String) {
    SEDENTARY(1.2, "Sedentary"),
    LIGHT(1.375, "Lightly Active"),
    MODERATE(1.55, "Moderately Active"),
    ACTIVE(1.725, "Very Active"),
    EXTRA_ACTIVE(1.9, "Extra Active")
}

@Serializable enum class WeightGoal(val displayName: String) {
    LOSE("Lose Weight"),
    MAINTAIN("Maintain"),
    GAIN("Gain Weight")
}

@Serializable enum class AutoBalanceMacro(val displayName: String) {
    PROTEIN("Protein"),
    CARBS("Carbs"),
    FAT("Fat")
}

// ─────────────────────────────────────────────────────────────
// UserProfile
// BMR / TDEE / macro logic unchanged from fud-ai (MIT)
// ─────────────────────────────────────────────────────────────

@Serializable
data class UserProfile(
    val name: String? = null,
    val gender: Gender = Gender.MALE,
    @Serializable(with = InstantSerializer::class)
    val birthday: Instant = defaultBirthday(),
    val heightCm: Double = 175.0,
    val weightKg: Double = 70.0,
    val activityLevel: ActivityLevel = ActivityLevel.MODERATE,
    val goal: WeightGoal = WeightGoal.MAINTAIN,
    val bodyFatPercentage: Double? = null,
    val goalBodyFatPercentage: Double? = null,
    val useBodyFatInBMR: Boolean? = null,
    val weeklyChangeKg: Double? = null,
    val goalWeightKg: Double? = null,
    val customCalories: Int? = null,
    val customProtein: Int? = null,
    val customFat: Int? = null,
    val customCarbs: Int? = null,
    val autoBalanceMacro: AutoBalanceMacro? = null
) {
    val displayName: String get() = name?.takeIf { it.isNotEmpty() } ?: "User"

    val initials: String get() {
        val parts = displayName.split(" ")
        return if (parts.size >= 2) "${parts[0].take(1)}${parts[1].take(1)}".uppercase()
        else displayName.take(1).uppercase()
    }

    val age: Int get() {
        val birthDate = birthday.atZone(ZoneId.systemDefault()).toLocalDate()
        return Period.between(birthDate, LocalDate.now()).years.coerceAtLeast(0)
    }

    val usesBodyFatForBMR: Boolean
        get() = bodyFatPercentage != null && (useBodyFatInBMR ?: true)

    val bmr: Double get() = if (usesBodyFatForBMR) {
        370.0 + 21.6 * (1.0 - bodyFatPercentage!!) * weightKg           // Katch-McArdle
    } else {
        val base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age - 161.0
        if (gender == Gender.MALE) base + 166.0 else base                // Mifflin-St Jeor
    }

    val tdee: Double get() = bmr * activityLevel.multiplier

    val effectiveCalories: Int get() {
        if (customCalories != null) return customCalories
        val base = tdee
        val deficit = when (goal) {
            WeightGoal.LOSE     -> (weeklyChangeKg ?: 0.5) * 1100.0
            WeightGoal.GAIN     -> -((weeklyChangeKg ?: 0.25) * 1100.0)
            WeightGoal.MAINTAIN -> 0.0
        }
        return (base - deficit).toInt().coerceAtLeast(1200)
    }

    val effectiveProtein: Int get() {
        if (customProtein != null) return customProtein
        return (weightKg * 1.8).toInt()
    }

    val effectiveFat: Int get() {
        if (customFat != null) return customFat
        return (effectiveCalories * 0.25 / 9).toInt()
    }

    val effectiveCarbs: Int get() {
        if (customCarbs != null) return customCarbs
        val remaining = effectiveCalories - effectiveProtein * 4 - effectiveFat * 9
        return (remaining / 4).coerceAtLeast(50)
    }
}

internal fun defaultBirthday(): Instant =
    LocalDate.of(1990, 1, 1)
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
