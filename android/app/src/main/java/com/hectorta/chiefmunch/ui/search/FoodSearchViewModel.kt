package com.hectorta.chiefmunch.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.services.OpenFoodFactsService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FoodSearchUiState(
    val query: String = "",
    val results: List<FoodEntry> = emptyList(),
    val isLoading: Boolean = false,
    val hasSearched: Boolean = false,
    val error: String? = null
)

class FoodSearchViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(FoodSearchUiState())
    val uiState: StateFlow<FoodSearchUiState> = _uiState

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun search() {
        val q = _uiState.value.query.trim()
        if (q.isEmpty()) return
        _uiState.update { it.copy(isLoading = true, hasSearched = true, error = null) }
        viewModelScope.launch {
            try {
                val results = OpenFoodFactsService.search(q)
                _uiState.update { it.copy(results = results, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message ?: "Search failed") }
            }
        }
    }

    suspend fun saveEntry(entry: FoodEntry) {
        container.foodRepository.addEntry(entry)
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}
