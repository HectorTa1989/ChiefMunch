package com.hectorta.chiefmunch.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.services.OpenFoodFactsService
import com.hectorta.chiefmunch.services.UsdaService
import com.hectorta.chiefmunch.services.FatSecretService
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchResult(
    val entry: FoodEntry,
    val source: String    // "OpenFoodFacts" | "FatSecret" | "USDA"
)

data class FoodSearchUiState(
    val query: String = "",
    val results: List<SearchResult> = emptyList(),
    val isLoading: Boolean = false,
    val hasSearched: Boolean = false,
    val error: String? = null,
    val activeSource: String? = null  // e.g. "Searching FatSecret..."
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
        _uiState.update { it.copy(isLoading = true, hasSearched = true, error = null, results = emptyList()) }

        viewModelScope.launch {
            try {
                coroutineScope {
                    // Launch all three in parallel
                    val offDeferred = async {
                        try { OpenFoodFactsService.search(q).map { SearchResult(it, "OpenFoodFacts") } }
                        catch (e: Exception) { emptyList() }
                    }
                    val usdaKey = container.prefs.usdaApiKey.first()
                    val usdaDeferred = async {
                        try { parseUsdaResults(UsdaService.search(q, usdaKey)) }
                        catch (e: Exception) { emptyList() }
                    }
                    val fsId  = container.prefs.fatsecretClientId.first()
                    val fsSec = container.prefs.fatsecretClientSecret.first()
                    val fsDeferred = async {
                        if (fsId.isNotBlank() && fsSec.isNotBlank()) {
                            try { parseFatSecretResults(FatSecretService.search(q, fsId, fsSec)) }
                            catch (e: Exception) { emptyList() }
                        } else emptyList()
                    }

                    val merged = (offDeferred.await() + usdaDeferred.await() + fsDeferred.await())
                        .distinctBy { it.entry.favoriteKey }

                    _uiState.update { it.copy(results = merged, isLoading = false) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message ?: "Search failed") }
            }
        }
    }

    /**
     * Parses the plaintext USDA result string into SearchResult list.
     * Each line is like: "- USDA: Apple (per 100g): 52 kcal, P: 0.3g, C: 13.8g, F: 0.2g"
     */
    private fun parseUsdaResults(raw: String): List<SearchResult> {
        val results = mutableListOf<SearchResult>()
        raw.lines().filter { it.startsWith("- USDA:") }.forEach { line ->
            try {
                val rest = line.removePrefix("- USDA: ")
                val nameEnd = rest.indexOf(" (")
                val name = rest.substring(0, nameEnd).trim()
                val kcal = Regex("(\\d+(?:\\.\\d+)?) kcal").find(rest)?.groupValues?.get(1)?.toDoubleOrNull() ?: return@forEach
                val protein = Regex("P: ([\\d.]+)g").find(rest)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val carbs = Regex("C: ([\\d.]+)g").find(rest)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val fat = Regex("F: ([\\d.]+)g").find(rest)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                results.add(SearchResult(
                    entry = FoodEntry(
                        name = name,
                        calories = kcal.toInt(),
                        protein = protein,
                        carbs = carbs,
                        fat = fat,
                        source = com.hectorta.chiefmunch.models.FoodSource.MANUAL
                    ),
                    source = "USDA"
                ))
            } catch (e: Exception) { /* skip malformed */ }
        }
        return results
    }

    /**
     * Parses the FatSecret plaintext result string into SearchResult list.
     * Each line: "- FatSecret: Apple (Per 100g): 52 kcal, P: 0.3g, C: 13.8g, F: 0.2g"
     */
    private fun parseFatSecretResults(raw: String): List<SearchResult> {
        val results = mutableListOf<SearchResult>()
        raw.lines().filter { it.startsWith("- FatSecret:") }.forEach { line ->
            try {
                val rest = line.removePrefix("- FatSecret: ")
                val nameEnd = rest.indexOf(" (")
                val name = rest.substring(0, nameEnd).trim()
                val kcal = Regex("(\\d+(?:\\.\\d+)?) kcal").find(rest)?.groupValues?.get(1)?.toDoubleOrNull() ?: return@forEach
                val protein = Regex("P: ([\\d.]+)g").find(rest)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val carbs = Regex("C: ([\\d.]+)g").find(rest)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val fat = Regex("F: ([\\d.]+)g").find(rest)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                results.add(SearchResult(
                    entry = FoodEntry(
                        name = name,
                        calories = kcal.toInt(),
                        protein = protein,
                        carbs = carbs,
                        fat = fat,
                        source = com.hectorta.chiefmunch.models.FoodSource.MANUAL
                    ),
                    source = "FatSecret"
                ))
            } catch (e: Exception) { /* skip malformed */ }
        }
        return results
    }

    suspend fun saveEntry(entry: FoodEntry) {
        container.foodRepository.addEntry(entry)
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}
