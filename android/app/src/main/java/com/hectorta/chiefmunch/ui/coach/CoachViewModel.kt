package com.hectorta.chiefmunch.ui.coach

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.ChatMessage
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

class CoachViewModel(private val container: AppContainer) : ViewModel() {

    private val _messages  = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isTyping  = MutableStateFlow(false)
    val isTyping: StateFlow<Boolean> = _isTyping.asStateFlow()

    init {
        container.chatRepository.history
            .onEach { _messages.value = it }
            .launchIn(viewModelScope)
    }

    fun sendMessage(text: String) {
        val userMsg = ChatMessage(
            id        = UUID.randomUUID(),
            role      = ChatMessage.Role.USER,
            content   = text,
            timestamp = Instant.now()
        )
        val updated = _messages.value + userMsg
        _messages.value = updated
        _isTyping.value = true

        viewModelScope.launch {
            try {
                container.chatRepository.save(updated)
                val zone = java.time.ZoneId.systemDefault()
                val today = java.time.LocalDate.now()
                val foodEntries = container.foodRepository.entries.first()
                    .filter { it.timestamp.atZone(zone).toLocalDate() == today }
                val weightLogs = container.weightRepository.entries.first()
                val profile = container.profileRepository.profile.first()

                val reply = container.chatService.chat(updated, foodEntries, weightLogs, profile)
                val withReply = updated + reply
                _messages.value = withReply
                container.chatRepository.save(withReply)
            } catch (e: Exception) {
                val errorMsg = ChatMessage(
                    role    = ChatMessage.Role.ASSISTANT,
                    content = "Sorry, I couldn't reach the AI provider. Please check your API key in Settings."
                )
                _messages.value = updated + errorMsg
            } finally {
                _isTyping.value = false
            }
        }
    }

    fun startVoiceInput() {
        // Voice input triggers speech service — wired up at screen level
    }

    fun clearHistory() {
        viewModelScope.launch {
            _messages.value = emptyList()
            container.chatRepository.clear()
        }
    }
}
