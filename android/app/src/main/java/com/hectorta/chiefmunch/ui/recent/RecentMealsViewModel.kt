package com.hectorta.chiefmunch.ui.recent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.FoodSource
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RecentMealsViewModel(private val container: AppContainer) : ViewModel() {

    val entries: StateFlow<List<FoodEntry>> = container.foodRepository.entries
        .map { list -> list.sortedByDescending { it.timestamp }.take(30) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customFoods: StateFlow<List<FoodEntry>> = container.prefs.customFoods
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    suspend fun relog(entry: FoodEntry) {
        // Create a new entry with fresh timestamp and new ID so it appears as a new log
        val newEntry = entry.copy(
            id = java.util.UUID.randomUUID(),
            timestamp = java.time.Instant.now()
        )
        container.foodRepository.addEntry(newEntry)
    }

    fun addCustomFood(name: String, calories: Int, protein: Double, carbs: Double, fat: Double) {
        viewModelScope.launch {
            val template = FoodEntry(
                id = java.util.UUID.randomUUID(),
                name = name,
                calories = calories,
                protein = protein,
                carbs = carbs,
                fat = fat,
                emoji = "🍽️",
                source = FoodSource.MANUAL
            )
            val current = container.prefs.customFoods.first()
            container.prefs.setCustomFoods(current + template)
        }
    }

    fun deleteCustomFood(entry: FoodEntry) {
        viewModelScope.launch {
            val current = container.prefs.customFoods.first()
            container.prefs.setCustomFoods(current.filter { it.id != entry.id })
        }
    }
}
