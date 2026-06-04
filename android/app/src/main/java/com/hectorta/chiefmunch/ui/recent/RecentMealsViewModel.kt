package com.hectorta.chiefmunch.ui.recent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class RecentMealsViewModel(private val container: AppContainer) : ViewModel() {

    val entries: StateFlow<List<FoodEntry>> = container.foodRepository.entries
        .map { list -> list.sortedByDescending { it.timestamp }.take(30) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    suspend fun relog(entry: FoodEntry) {
        // Create a new entry with fresh timestamp and new ID so it appears as a new log
        val newEntry = entry.copy(
            id = java.util.UUID.randomUUID(),
            timestamp = java.time.Instant.now()
        )
        container.foodRepository.addEntry(newEntry)
    }
}
