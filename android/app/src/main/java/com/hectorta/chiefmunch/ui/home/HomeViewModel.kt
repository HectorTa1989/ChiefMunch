package com.hectorta.chiefmunch.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.MealType
import com.hectorta.chiefmunch.models.UserProfile
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class HomeUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val profile: UserProfile? = null,
    val todayEntries: List<FoodEntry> = emptyList(),
    val favoriteKeys: Set<String> = emptySet()
) {
    val totalCalories: Int   get() = todayEntries.sumOf { it.calories }
    val totalProtein:  Int   get() = todayEntries.sumOf { it.protein }.toInt()
    val totalCarbs:    Int   get() = todayEntries.sumOf { it.carbs }.toInt()
    val totalFat:      Int   get() = todayEntries.sumOf { it.fat }.toInt()

    val calorieGoal:  Int get() = profile?.effectiveCalories ?: 2000
    val proteinGoal:  Int get() = profile?.effectiveProtein  ?: 150
    val carbsGoal:    Int get() = profile?.effectiveCarbs    ?: 200
    val fatGoal:      Int get() = profile?.effectiveFat      ?: 65

    val remainingCalories: Int get() = (calorieGoal - totalCalories).coerceAtLeast(0)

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
        // Keep sync snapshot updated for week-strip calorie dots
        viewModelScope.launch {
            container.foodRepository.entries.collect { entriesSync ->
                container.foodRepository.entriesSync = entriesSync
            }
        }
        combine(
            container.profileRepository.profile,
            container.foodRepository.entries,
            container.foodRepository.favoriteKeys,
            _selectedDate
        ) { profile, entries, favKeys, day ->
            val zone = ZoneId.systemDefault()
            val dayEntries = entries
                .filter { it.timestamp.atZone(zone).toLocalDate() == day }
                .sortedByDescending { it.timestamp }
            _uiState.value.copy(
                selectedDate = day,
                profile      = profile,
                todayEntries = dayEntries,
                favoriteKeys = favKeys
            )
        }
            .onEach { _uiState.value = it }
            .launchIn(viewModelScope)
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

    fun onEntryClick(entry: FoodEntry) {
        // Navigate to edit sheet — handled by HomeScreen directly
    }

    fun openPhotoScanner() { /* Trigger camera sheet via container.analyzingFood */ }
    fun openBarcode()       { /* Trigger barcode scanner */ }
    fun openVoice()         { /* Trigger voice input sheet */ }
    fun openManual()        { /* Trigger manual entry */ }
    fun openRecent()        { /* Trigger saved meals sheet */ }

    fun deleteEntry(entry: FoodEntry) {
        viewModelScope.launch {
            container.foodRepository.delete(entry)
        }
    }
}
