package com.hectorta.chiefmunch.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.MealType
import com.hectorta.chiefmunch.models.UserProfile
import com.hectorta.chiefmunch.models.FoodSource
import com.hectorta.chiefmunch.models.ExerciseEntry
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

// ─────────────────────────────────────────────────────────────
// Feature 3: Weekly Rolling data class
// ─────────────────────────────────────────────────────────────

data class WeeklyRollingState(
    val enabled: Boolean = false,
    /** Adjusted daily calorie target for the rest of this week */
    val adjustedDailyGoal: Int = 0,
    /** How many days remain in the week (including today) */
    val remainingDays: Int = 1,
    /** Total consumed this week so far */
    val weekConsumed: Int = 0,
    /** Weekly budget = original daily goal × 7 */
    val weekBudget: Int = 0
) {
    val isOver: Boolean get() = weekConsumed > weekBudget
    val weekRemaining: Int get() = (weekBudget - weekConsumed).coerceAtLeast(0)
    val rebalancedMessage: String get() = when {
        !enabled -> ""
        weekConsumed <= weekBudget ->
            "On track for the week 🎯"
        remainingDays <= 1 ->
            "You're over this week — start fresh Monday!"
        else ->
            "Over today, no worries! Try ~$adjustedDailyGoal kcal over the next $remainingDays days."
    }
}

// ─────────────────────────────────────────────────────────────
// Feature 5: Health insight banner data
// ─────────────────────────────────────────────────────────────

data class HealthInsight(
    val emoji: String,
    val message: String,
    val suggestion: String
)

data class HomeUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val profile: UserProfile? = null,
    val todayEntries: List<FoodEntry> = emptyList(),
    val favoriteKeys: Set<String> = emptySet(),
    // Feature 3
    val weeklyRolling: WeeklyRollingState = WeeklyRollingState(),
    // Feature 5
    val healthInsight: HealthInsight? = null,
    val healthInsightDismissed: Boolean = false,
    // Feature 2 — location context saved for camera screen
    val nearbyRestaurant: String? = null,
    val waterIntakeMl: Int = 0,
    val weightLogKg: Double? = null,
    val exerciseCalsBurned: Int = 0,
    val logStreak: Int = 0
) {
    val totalCalories: Int   get() = todayEntries.sumOf { it.calories }
    val totalProtein:  Int   get() = todayEntries.sumOf { it.protein }.toInt()
    val totalCarbs:    Int   get() = todayEntries.sumOf { it.carbs }.toInt()
    val totalFat:      Int   get() = todayEntries.sumOf { it.fat }.toInt()
    val totalFiber:    Double get() = todayEntries.sumNotNull { it.fiber }

    val calorieGoal:  Int get() = profile?.effectiveCalories ?: 2000
    val proteinGoal:  Int get() = profile?.effectiveProtein  ?: 150
    val carbsGoal:    Int get() = profile?.effectiveCarbs    ?: 200
    val fatGoal:      Int get() = profile?.effectiveFat      ?: 65
    val fiberGoal:    Int get() = 28 // FDA recommended daily fiber

    /** If weekly rolling is enabled, show the adjusted goal; else the plain goal */
    val displayCalorieGoal: Int get() =
        if (weeklyRolling.enabled && weeklyRolling.adjustedDailyGoal > 0)
            weeklyRolling.adjustedDailyGoal
        else calorieGoal

    /** Remaining = goal - consumed + exercise burned (exercise earns back calories) */
    val remainingCalories: Int get() = (displayCalorieGoal - totalCalories + exerciseCalsBurned).coerceAtLeast(0)

    val entriesByMeal: Map<MealType, List<FoodEntry>>
        get() = MealType.entries.associateWith { meal ->
            todayEntries.filter { it.mealType == meal }
        }

    /** 0-100 health score based on: calories ±15% (30pts), protein (25pts), water (20pts), streak (15pts), exercise (10pts) */
    val healthScore: Int get() {
        var score = 0
        val calRatio = if (calorieGoal > 0) totalCalories.toFloat() / calorieGoal else 0f
        if (calRatio in 0.85f..1.15f) score += 30 else if (calRatio in 0.70f..1.30f) score += 15
        val protRatio = if (proteinGoal > 0) totalProtein.toFloat() / proteinGoal else 0f
        score += (protRatio.coerceIn(0f, 1f) * 25).toInt()
        val waterRatio = waterIntakeMl.toFloat() / 1500f
        score += (waterRatio.coerceIn(0f, 1f) * 20).toInt()
        if (logStreak >= 3) score += 15 else if (logStreak >= 1) score += 8
        if (exerciseCalsBurned > 0) score += 10
        return score.coerceIn(0, 100)
    }
    val healthGrade: String get() = when {
        healthScore >= 90 -> "A"
        healthScore >= 75 -> "B"
        healthScore >= 55 -> "C"
        healthScore >= 35 -> "D"
        else -> "F"
    }
}

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    private val _healthConnectActiveCals = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            container.foodRepository.entries.collect { entriesSync ->
                container.foodRepository.entriesSync = entriesSync
            }
        }

        // Combine all reactive sources
        combine(
            container.profileRepository.profile,
            container.foodRepository.entries,
            container.foodRepository.favoriteKeys,
            _selectedDate,
            container.prefs.weeklyRollingEnabled,
            container.prefs.waterLogs,
            container.weightRepository.latest,
            container.prefs.exerciseLogs,
            _healthConnectActiveCals
        ) { array ->
            val profile = array[0] as UserProfile?
            @Suppress("UNCHECKED_CAST")
            val entries = array[1] as List<FoodEntry>
            @Suppress("UNCHECKED_CAST")
            val favKeys = array[2] as Set<String>
            val day = array[3] as LocalDate
            val weeklyRollingEnabled = array[4] as Boolean
            @Suppress("UNCHECKED_CAST")
            val waterLogsMap = array[5] as Map<String, Int>
            val latestWeight = array[6] as com.hectorta.chiefmunch.models.WeightEntry?
            @Suppress("UNCHECKED_CAST")
            val exerciseLogs = array[7] as List<ExerciseEntry>
            val hcActiveCals = array[8] as Int

            val zone = ZoneId.systemDefault()
            val today = LocalDate.now()
            val dayEntries = entries
                .filter { it.timestamp.atZone(zone).toLocalDate() == day }
                .sortedByDescending { it.timestamp }

            // Exercise calories burned today
            val todayExerciseCals = exerciseLogs
                .filter { it.timestamp.atZone(zone).toLocalDate() == day }
                .sumOf { it.caloriesBurned } + (if (day == today) hcActiveCals else 0)

            // Log streak: count consecutive days before today with at least one food entry
            val streak = run {
                var count = 0
                var checkDay = today.minusDays(1)
                while (true) {
                    val hasLog = entries.any { it.timestamp.atZone(zone).toLocalDate() == checkDay }
                    if (!hasLog) break
                    count++
                    checkDay = checkDay.minusDays(1)
                }
                // Add today if already logged something
                if (dayEntries.isNotEmpty()) count + 1 else count
            }

            // Feature 3: weekly rolling calculation
            val baseGoal = profile?.effectiveCalories ?: 2000
            val weeklyRolling = if (weeklyRollingEnabled) {
                val monday = today.with(DayOfWeek.MONDAY)
                val weekConsumed = entries
                    .filter {
                        val d = it.timestamp.atZone(zone).toLocalDate()
                        !d.isBefore(monday) && !d.isAfter(today)
                    }
                    .sumOf { it.calories }
                val daysElapsed = today.dayOfWeek.value // 1=Mon … 7=Sun
                val remainingDays = (8 - daysElapsed).coerceAtLeast(1)
                val weekBudget = baseGoal * 7
                val adjustedDailyGoal = if (remainingDays > 0)
                    ((weekBudget - weekConsumed) / remainingDays).coerceAtLeast(0)
                else 0
                WeeklyRollingState(
                    enabled            = true,
                    adjustedDailyGoal  = adjustedDailyGoal,
                    remainingDays      = remainingDays,
                    weekConsumed       = weekConsumed,
                    weekBudget         = weekBudget
                )
            } else WeeklyRollingState()

            val dayStr = day.toString()
            val waterIntake = waterLogsMap[dayStr] ?: 0
            val weightKg = latestWeight?.weightKg

            _uiState.value.copy(
                selectedDate = day,
                profile      = profile,
                todayEntries = dayEntries,
                favoriteKeys = favKeys,
                weeklyRolling = weeklyRolling,
                waterIntakeMl = waterIntake,
                weightLogKg = weightKg,
                exerciseCalsBurned = todayExerciseCals,
                logStreak = streak
            )
        }
            .onEach { _uiState.value = it }
            .launchIn(viewModelScope)

        // Feature 5: load health insights on startup
        viewModelScope.launch { loadHealthInsight() }

        // Feature 4: Sync email-ingested entries on startup
        viewModelScope.launch {
            try {
                val token = container.prefs.emailSyncToken.first()
                if (!token.isNullOrBlank()) {
                    container.foodRepository.syncEmailIngestedEntries(token)
                }
            } catch (e: Exception) {}
        }
    }

    // ── Feature 5: derive a daily health insight from Health Connect ──────

    private suspend fun loadHealthInsight() {
        if (!container.health.isAvailable()) return
        val sleepHours = container.health.readSleepDurationHours()
        val steps      = container.health.readStepsToday()
        val activeCals = container.health.readActiveCaloriesToday()
        if (activeCals != null) {
            _healthConnectActiveCals.value = activeCals.toInt()
        }

        val insight: HealthInsight? = when {
            sleepHours != null && sleepHours < 6.5 -> HealthInsight(
                emoji      = "😴",
                message    = "You slept %.1fh last night".format(sleepHours),
                suggestion = "Try magnesium-rich foods: spinach, pumpkin seeds, dark chocolate"
            )
            activeCals != null && activeCals > 500 -> HealthInsight(
                emoji      = "🔥",
                message    = "You burned ${activeCals.toInt()} active kcal today",
                suggestion = "Consider extra carbs to refuel — oats, banana, or sweet potato"
            )
            steps != null && steps > 12000 -> HealthInsight(
                emoji      = "🚶",
                message    = "${steps.toInt().formatSteps()} steps logged",
                suggestion = "Great movement! Prioritise protein to support muscle recovery"
            )
            sleepHours != null && sleepHours > 9 -> HealthInsight(
                emoji      = "💤",
                message    = "You slept %.1fh — well rested!".format(sleepHours),
                suggestion = "Your body is primed. Hit your protein goal today for best results"
            )
            else -> null
        }
        _uiState.update { it.copy(healthInsight = insight) }
    }

    fun dismissHealthInsight() {
        _uiState.update { it.copy(healthInsightDismissed = true) }
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
    }

    fun caloriesForDate(date: LocalDate): Int {
        val zone = ZoneId.systemDefault()
        return container.foodRepository.entriesSync
            .filter { it.timestamp.atZone(zone).toLocalDate() == date }
            .sumOf { it.calories }
    }

    fun onEntryClick(entry: FoodEntry) {}

    fun deleteEntry(entry: FoodEntry) {
        viewModelScope.launch {
            container.foodRepository.delete(entry)
        }
    }

    fun logWater(ml: Int) {
        viewModelScope.launch {
            val dateStr = _selectedDate.value.toString()
            val currentLogs = container.prefs.waterLogs.first().toMutableMap()
            val currentVal = currentLogs[dateStr] ?: 0
            currentLogs[dateStr] = (currentVal + ml).coerceAtLeast(0)
            container.prefs.setWaterLogs(currentLogs)
            
            // Sync to Health Connect
            val selectedInstant = if (_selectedDate.value == java.time.LocalDate.now()) {
                java.time.Instant.now()
            } else {
                _selectedDate.value.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant()
            }
            container.health.writeHydration(ml, selectedInstant)
        }
    }

    fun logWeight(kg: Double) {
        viewModelScope.launch {
            container.weightRepository.addEntry(
                com.hectorta.chiefmunch.models.WeightEntry(
                    weightKg = kg,
                    date = java.time.Instant.now()
                )
            )
        }
    }

    fun quickAddFood(name: String, calories: Int, protein: Double, carbs: Double, fat: Double, mealType: MealType) {
        viewModelScope.launch {
            val entry = FoodEntry(
                name = name.ifBlank { "Quick Add" },
                calories = calories,
                protein = protein,
                carbs = carbs,
                fat = fat,
                mealType = mealType,
                timestamp = java.time.Instant.now(),
                source = FoodSource.MANUAL
            )
            container.foodRepository.addEntry(entry)
        }
    }

    fun logExercise(entry: ExerciseEntry) {
        viewModelScope.launch {
            val current = container.prefs.exerciseLogs.first().toMutableList()
            current.add(0, entry)
            container.prefs.setExerciseLogs(current)
        }
    }

    fun deleteExercise(entry: ExerciseEntry) {
        viewModelScope.launch {
            val current = container.prefs.exerciseLogs.first().filter { it.id != entry.id }
            container.prefs.setExerciseLogs(current)
        }
    }
}

private fun Int.formatSteps(): String = "%,d".format(this)

private fun List<FoodEntry>.sumNotNull(selector: (FoodEntry) -> Double?): Double =
    this.mapNotNull(selector).sum()
