package com.hectorta.chiefmunch.ui.voice

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.FoodSource
import com.hectorta.chiefmunch.models.MealType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// ── Voice entry modes
enum class VoiceMode { SINGLE_FOOD, BATCH_RECIPE }

data class VoiceEntryUiState(
    val transcript: String = "",
    val isListening: Boolean = false,
    val isAnalyzing: Boolean = false,
    val results: List<FoodEntry> = emptyList(),
    val error: String? = null,
    // Feature 6 — Recipe Splitter
    val mode: VoiceMode = VoiceMode.SINGLE_FOOD,
    val portions: Int = 2
)

class VoiceEntryViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(VoiceEntryUiState())
    val uiState: StateFlow<VoiceEntryUiState> = _uiState

    private val _toastEvent = MutableSharedFlow<String>()
    val toastEvent = _toastEvent.asSharedFlow()

    private var lastTranscript = ""

    fun setMode(mode: VoiceMode) {
        _uiState.update { it.copy(mode = mode, results = emptyList(), error = null, transcript = "") }
    }

    fun setPortions(portions: Int) {
        _uiState.update { it.copy(portions = portions.coerceIn(1, 50)) }
    }

    fun startListening(context: Context) {
        if (!container.speechService.isAvailable(context)) {
            _uiState.update { it.copy(error = "Speech recognition not available") }
            return
        }
        _uiState.update { it.copy(isListening = true, error = null, results = emptyList(), transcript = "") }
        viewModelScope.launch {
            container.speechService.recognise(context).collect { text ->
                if (text.isNotBlank()) {
                    lastTranscript = text
                    _uiState.update { it.copy(transcript = text, isListening = false) }
                    analyze(text)
                } else {
                    _uiState.update { it.copy(isListening = false, error = "Could not understand, please try again") }
                }
            }
        }
    }

    fun stopListening() {
        _uiState.update { it.copy(isListening = false) }
    }

    private fun analyze(text: String) {
        _uiState.update { it.copy(isAnalyzing = true, error = null) }
        viewModelScope.launch {
            try {
                val analysisList = when (_uiState.value.mode) {
                    VoiceMode.SINGLE_FOOD  -> container.foodAnalysis.analyzeText(text)
                    VoiceMode.BATCH_RECIPE -> container.foodAnalysis.analyzeRecipe(text, _uiState.value.portions)
                }
                val entries = analysisList.map { analysis ->
                    FoodEntry(
                        name             = analysis.name,
                        calories         = analysis.calories,
                        protein          = analysis.protein,
                        carbs            = analysis.carbs,
                        fat              = analysis.fat,
                        emoji            = analysis.emoji,
                        sugar            = analysis.sugar,
                        fiber            = analysis.fiber,
                        sodium           = analysis.sodium,
                        servingSizeGrams = analysis.servingSizeGrams,
                        source           = FoodSource.TEXT_INPUT,
                        mealType         = MealType.currentMeal
                    )
                }
                _uiState.update { it.copy(isAnalyzing = false, results = entries) }
            } catch (e: java.net.UnknownHostException) {
                val item = com.hectorta.chiefmunch.models.SyncQueueItem(
                    type = "text",
                    text = text,
                    mealType = com.hectorta.chiefmunch.models.MealType.currentMeal
                )
                val currentQueue = container.prefs.syncQueue.first()
                container.prefs.setSyncQueue(currentQueue + item)
                _uiState.update { it.copy(isAnalyzing = false, error = "Offline mode: Saved request to pending sync queue") }
            } catch (e: java.io.IOException) {
                val item = com.hectorta.chiefmunch.models.SyncQueueItem(
                    type = "text",
                    text = text,
                    mealType = com.hectorta.chiefmunch.models.MealType.currentMeal
                )
                val currentQueue = container.prefs.syncQueue.first()
                container.prefs.setSyncQueue(currentQueue + item)
                _uiState.update { it.copy(isAnalyzing = false, error = "Offline mode: Saved request to pending sync queue") }
            } catch (e: Exception) {
                _uiState.update { it.copy(isAnalyzing = false, error = e.message ?: "Analysis failed") }
            }
        }
    }

    fun retry() {
        _uiState.update { it.copy(results = emptyList(), error = null) }
        if (lastTranscript.isNotBlank()) {
            analyze(lastTranscript)
        }
    }
}
