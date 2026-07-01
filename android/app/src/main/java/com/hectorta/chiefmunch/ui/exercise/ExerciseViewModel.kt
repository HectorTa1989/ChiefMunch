package com.hectorta.chiefmunch.ui.exercise

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.ActivityType
import com.hectorta.chiefmunch.models.ExerciseEntry
import com.hectorta.chiefmunch.models.ExerciseIntensity
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate

data class ExerciseUiState(
    val logs: List<ExerciseEntry> = emptyList(),
    val todayBurned: Int = 0,
    val selectedActivity: ActivityType = ActivityType.RUNNING,
    val durationMinutes: Int = 30,
    val intensity: ExerciseIntensity = ExerciseIntensity.MODERATE,
    val estimatedCalories: Int = 0,
    val weightKg: Double = 70.0
)

class ExerciseViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ExerciseUiState())
    val state: StateFlow<ExerciseUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val profile = container.profileRepository.profile.first()
            val weightKg = container.weightRepository.latest.first()?.weightKg
                ?: profile?.weightKg ?: 70.0
            _state.update { it.copy(weightKg = weightKg) }
            recalcEstimate()
        }
        viewModelScope.launch {
            container.prefs.exerciseLogs.collect { logs ->
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now()
                val todayBurned = logs
                    .filter { it.timestamp.atZone(zone).toLocalDate() == today }
                    .sumOf { it.caloriesBurned }
                _state.update { it.copy(logs = logs, todayBurned = todayBurned) }
            }
        }
    }

    fun setActivity(a: ActivityType) {
        _state.update { it.copy(selectedActivity = a) }
        recalcEstimate()
    }

    fun setDuration(min: Int) {
        _state.update { it.copy(durationMinutes = min.coerceIn(1, 300)) }
        recalcEstimate()
    }

    fun setIntensity(i: ExerciseIntensity) {
        _state.update { it.copy(intensity = i) }
        recalcEstimate()
    }

    private fun recalcEstimate() {
        val s = _state.value
        val cals = s.selectedActivity.caloriesBurned(s.durationMinutes, s.weightKg, s.intensity.multiplier)
        _state.update { it.copy(estimatedCalories = cals) }
    }

    fun logExercise() {
        val s = _state.value
        val entry = ExerciseEntry(
            timestamp       = Instant.now(),
            activityType    = s.selectedActivity.name,
            durationMinutes = s.durationMinutes,
            caloriesBurned  = s.estimatedCalories,
            intensity       = s.intensity.name
        )
        viewModelScope.launch {
            val current = container.prefs.exerciseLogs.first().toMutableList()
            current.add(0, entry)
            container.prefs.setExerciseLogs(current)
        }
    }

    fun deleteEntry(entry: ExerciseEntry) {
        viewModelScope.launch {
            val updated = container.prefs.exerciseLogs.first().filter { it.id != entry.id }
            container.prefs.setExerciseLogs(updated)
        }
    }
}
