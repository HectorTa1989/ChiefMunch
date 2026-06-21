package com.hectorta.chiefmunch.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.MealType
import com.hectorta.chiefmunch.models.UserProfile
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
    val weightLogKg: Double? = null
) {
    val totalCalories: Int   get() = todayEntries.sumOf { it.calories }
    val totalProtein:  Int   get() = todayEntries.sumOf { it.protein }.toInt()
    val totalCarbs:    Int   get() = todayEntries.sumOf { it.carbs }.toInt()
    val totalFat:      Int   get() = todayEntries.sumOf { it.fat }.toInt()

    val calorieGoal:  Int get() = profile?.effectiveCalories ?: 2000
    val proteinGoal:  Int get() = profile?.effectiveProtein  ?: 150
    val carbsGoal:    Int get() = profile?.effectiveCarbs    ?: 200
    val fatGoal:      Int get() = profile?.effectiveFat      ?: 65

    /** If weekly rolling is enabled, show the adjusted goal; else the plain goal */
    val displayCalorieGoal: Int get() =
        if (weeklyRolling.enabled && weeklyRolling.adjustedDailyGoal > 0)
            weeklyRolling.adjustedDailyGoal
        else calorieGoal

    val remainingCalories: Int get() = (displayCalorieGoal - totalCalories).coerceAtLeast(0)

    val entriesByMeal: Map<MealType, List<FoodEntry>>
        get() = MealType.entries.associateWith { meal ->
            todayEntries.filter { it.mealType == meal }
        }
}

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _selectedDate = MutableStateFlow(LocalDate.now())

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
            container.weightRepository.latest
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

            val zone = ZoneId.systemDefault()
            val today = LocalDate.now()
            val dayEntries = entries
                .filter { it.timestamp.atZone(zone).toLocalDate() == day }
                .sortedByDescending { it.timestamp }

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
                weightLogKg = weightKg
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
}

private fun Int.formatSteps(): String = "%,d".format(this)
