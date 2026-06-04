package com.hectorta.chiefmunch.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class OnboardingState(
    val step: Int = 0,
    val name: String = "",
    val gender: Gender = Gender.MALE,
    val weightKg: String = "70",
    val heightCm: String = "175",
    val activityLevel: ActivityLevel = ActivityLevel.MODERATE,
    val goal: WeightGoal = WeightGoal.MAINTAIN,
    val goalWeightKg: String = "",
    val geminiKey: String = ""
)

class OnboardingViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state.asStateFlow()

    fun nextStep() { _state.value = _state.value.copy(step = (_state.value.step + 1).coerceAtMost(3)) }
    fun prevStep() { _state.value = _state.value.copy(step = (_state.value.step - 1).coerceAtLeast(0)) }

    fun setName(v: String)              { _state.value = _state.value.copy(name = v) }
    fun setGender(v: Gender)            { _state.value = _state.value.copy(gender = v) }
    fun setWeight(v: String)            { _state.value = _state.value.copy(weightKg = v) }
    fun setHeight(v: String)            { _state.value = _state.value.copy(heightCm = v) }
    fun setActivity(v: ActivityLevel)   { _state.value = _state.value.copy(activityLevel = v) }
    fun setGoal(v: WeightGoal)          { _state.value = _state.value.copy(goal = v) }
    fun setGoalWeight(v: String)        { _state.value = _state.value.copy(goalWeightKg = v) }
    fun setGeminiKey(v: String)         { _state.value = _state.value.copy(geminiKey = v) }

    fun save() {
        viewModelScope.launch {
            val s = _state.value
            val profile = UserProfile(
                name          = s.name.takeIf { it.isNotBlank() },
                gender        = s.gender,
                weightKg      = s.weightKg.toDoubleOrNull() ?: 70.0,
                heightCm      = s.heightCm.toDoubleOrNull() ?: 175.0,
                activityLevel = s.activityLevel,
                goal          = s.goal,
                goalWeightKg  = s.goalWeightKg.toDoubleOrNull()
            )
            container.prefs.setUserProfile(profile)
            if (s.geminiKey.isNotBlank()) {
                container.keyStore.setKey("Google Gemini", s.geminiKey)
                container.prefs.setSelectedAIProvider("Google Gemini")
            }
            container.prefs.setOnboardingCompleted(true)
        }
    }
}
