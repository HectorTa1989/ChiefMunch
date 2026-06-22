package com.hectorta.chiefmunch.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.WeightEntry
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class ProgressUiState(
    val weightData: List<Float> = emptyList(),
    val weightXLabels: List<String> = emptyList(),
    val currentWeight: String = "--",
    val goalWeight: String = "--",
    val weightEntryCount: Int = 0,
    val calorieData: List<Int> = emptyList(),
    val calorieAvg: Int = 0,
    val calorieGoal: Int = 2000,
    val useMetric: Boolean = true,
    val rawWeightEntries: List<WeightEntry> = emptyList()
)

class ProgressViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(ProgressUiState())
    val uiState: StateFlow<ProgressUiState> = _uiState.asStateFlow()

    private val _rangeKey = MutableStateFlow("1M")

    init {
        combine(
            container.weightRepository.entries,
            container.foodRepository.entries,
            container.profileRepository.profile,
            container.prefs.useMetric,
            _rangeKey
        ) { weightEntries, foodEntries, profile, useMetric, range ->
            val days = when (range) {
                "1W"  -> 7
                "1M"  -> 30
                "3M"  -> 90
                "ALL" -> 730
                else  -> 30
            }
            val since = Instant.now().minusSeconds(days.toLong() * 86400)
            val zone  = ZoneId.systemDefault()

            // Weight chart
            val filteredWeight = weightEntries
                .filter { it.date.isAfter(since) }
                .sortedBy { it.date }
            val wData   = filteredWeight.map { if (useMetric) it.weightKg.toFloat() else it.weightLbs.toFloat() }
            val wLabels = weightXLabels(filteredWeight, zone)
            val current = filteredWeight.lastOrNull()?.let {
                if (useMetric) "%.1f kg".format(it.weightKg) else "%.1f lb".format(it.weightLbs)
            } ?: "--"
            val goal    = profile?.goalWeightKg?.let {
                if (useMetric) "%.1f kg".format(it) else "%.1f lb".format(it * 2.20462)
            } ?: "--"

            // Calorie chart — one bar per day
            val calByDay = (0 until days).map { offset ->
                val day = LocalDate.now().minusDays(offset.toLong())
                foodEntries.filter { it.timestamp.atZone(zone).toLocalDate() == day }.sumOf { it.calories }
            }.reversed()
            val avg = if (calByDay.isNotEmpty()) calByDay.average().toInt() else 0

            ProgressUiState(
                weightData       = wData,
                weightXLabels    = wLabels,
                currentWeight    = current,
                goalWeight       = goal,
                weightEntryCount = weightEntries.size,
                calorieData      = calByDay,
                calorieAvg       = avg,
                calorieGoal      = profile?.effectiveCalories ?: 2000,
                useMetric        = useMetric,
                rawWeightEntries = weightEntries
            )
        }
            .onEach { _uiState.value = it }
            .launchIn(viewModelScope)
    }

    fun setRange(key: String) { _rangeKey.value = key }

    fun logWeight(kg: Double) {
        viewModelScope.launch {
            container.weightRepository.addEntry(WeightEntry(weightKg = kg))
        }
    }

    fun deleteWeightEntry(entry: WeightEntry) {
        viewModelScope.launch {
            container.weightRepository.deleteEntry(entry)
        }
    }

    private fun weightXLabels(entries: List<WeightEntry>, zone: ZoneId): List<String> {
        if (entries.isEmpty()) return emptyList()
        val fmt = DateTimeFormatter.ofPattern("MMM d")
        val indices = listOf(0, entries.size / 2, entries.size - 1).distinct()
        return indices.map { entries[it].date.atZone(zone).toLocalDate().format(fmt) }
    }
}
