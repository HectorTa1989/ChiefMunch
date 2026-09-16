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
    val isMetric: Boolean = true,
    val activityLevel: ActivityLevel = ActivityLevel.MODERATE,
    val goal: WeightGoal = WeightGoal.MAINTAIN,
    val goalWeightKg: String = "",
    val selectedThemeKey: String = "cyan", // Aurora=purple, CosmicTide=cyan, Verdant=green, Midas=amber, Inferno=orange, Eclipse=teal
    val appearanceMode: String = "dark", // dark or light
    val geminiKey: String = ""
)

class OnboardingViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state.asStateFlow()

    fun nextStep() { _state.value = _state.value.copy(step = (_state.value.step + 1).coerceAtMost(7)) }
    fun prevStep() { _state.value = _state.value.copy(step = (_state.value.step - 1).coerceAtLeast(0)) }

    fun setName(v: String)              { _state.value = _state.value.copy(name = v) }
    fun setGender(v: Gender)            { _state.value = _state.value.copy(gender = v) }
    fun setWeight(v: String)            { _state.value = _state.value.copy(weightKg = v) }
    fun setHeight(v: String)            { _state.value = _state.value.copy(heightCm = v) }
    fun setIsMetric(v: Boolean)         { _state.value = _state.value.copy(isMetric = v) }
    fun setActivity(v: ActivityLevel)   { _state.value = _state.value.copy(activityLevel = v) }
    fun setGoal(v: WeightGoal)          { _state.value = _state.value.copy(goal = v) }
    fun setGoalWeight(v: String)        { _state.value = _state.value.copy(goalWeightKg = v) }
    fun setThemeKey(v: String)          { _state.value = _state.value.copy(selectedThemeKey = v) }
    fun setAppearanceMode(v: String)    { _state.value = _state.value.copy(appearanceMode = v) }
    fun setGeminiKey(v: String)         { _state.value = _state.value.copy(geminiKey = v) }

    /**
     * Persist the profile, then call [onSaved]. Navigate only from [onSaved]: leaving onboarding
     * clears this ViewModel, and a cancelled save used to drop the completed flag, so the next
     * launch started onboarding again.
     */
    fun save(onSaved: () -> Unit) {
        viewModelScope.launch {
            val s = _state.value
            
            // Convert to metric double values for profile saving
            val weight = if (s.isMetric) {
                s.weightKg.toDoubleOrNull() ?: 70.0
            } else {
                (s.weightKg.toDoubleOrNull() ?: 154.0) * 0.453592
            }
            
            val height = if (s.isMetric) {
                s.heightCm.toDoubleOrNull() ?: 175.0
            } else {
                (s.heightCm.toDoubleOrNull() ?: 69.0) * 2.54
            }
            
            val goalWeight = if (s.goalWeightKg.isBlank()) null else {
                if (s.isMetric) {
                    s.goalWeightKg.toDoubleOrNull()
                } else {
                    s.goalWeightKg.toDoubleOrNull()?.let { it * 0.453592 }
                }
            }

            val profile = UserProfile(
                name          = s.name.takeIf { it.isNotBlank() },
                gender        = s.gender,
                weightKg      = weight,
                heightCm      = height,
                activityLevel = s.activityLevel,
                goal          = s.goal,
                goalWeightKg  = goalWeight
            )
            container.prefs.setUserProfile(profile)
            container.prefs.setUseMetric(s.isMetric)
            container.prefs.setAppThemeColor(s.selectedThemeKey)
            container.prefs.setAppearanceMode(s.appearanceMode)
            
            if (s.geminiKey.isNotBlank()) {
                container.keyStore.setKey("Google Gemini", s.geminiKey)
                container.prefs.setSelectedAIProvider("Google Gemini")
            }
            container.prefs.setOnboardingCompleted(true)
            onSaved()
        }
    }
}
