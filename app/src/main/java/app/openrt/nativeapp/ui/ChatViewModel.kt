package app.openrt.nativeapp.ui

import androidx.lifecycle.ViewModel
import app.openrt.nativeapp.ChatMsg
import app.openrt.nativeapp.ConversationSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * ViewModel responsável pelo estado compartilhado de conversa, streaming e intents externos
 * (`ACTION_SEND` / `ACTION_PROCESS_TEXT`), eliminando variáveis globais em MainActivity.
 */
internal class ChatViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    var generationJob: Job? = null

    fun onSharedTextReceived(text: String?) {
        val cleaned = text?.take(20_000)?.takeIf { it.isNotBlank() } ?: return
        _uiState.update { it.copy(sharedText = cleaned) }
    }

    fun consumeSharedText(): String? {
        val current = _uiState.value.sharedText ?: return null
        _uiState.update { it.copy(sharedText = null) }
        return current
    }

    fun onOpenConversationRequested(id: String) {
        if (id.isBlank()) return
        _uiState.update { it.copy(pendingConversationId = id) }
    }

    fun consumePendingConversationId(): String? {
        val current = _uiState.value.pendingConversationId ?: return null
        _uiState.update { it.copy(pendingConversationId = null) }
        return current
    }

    fun onOpenRemindersRequested() {
        _uiState.update { it.copy(pendingOpenReminders = true) }
    }

    fun consumeOpenReminders(): Boolean {
        if (!_uiState.value.pendingOpenReminders) return false
        _uiState.update { it.copy(pendingOpenReminders = false) }
        return true
    }

    fun setActiveConversationId(id: String) {
        _uiState.update { it.copy(activeConversationId = id) }
    }

    fun setConversations(items: List<ConversationSummary>) {
        _uiState.update { it.copy(conversations = items) }
    }

    fun setMessages(items: List<ChatMsg>) {
        _uiState.update { it.copy(messages = items) }
    }

    fun setGenerating(active: Boolean) {
        _uiState.update { it.copy(generating = active) }
    }

    fun setStreamText(text: String) {
        _uiState.update { it.copy(streamText = text) }
    }

    fun setAgentStatus(status: String) {
        _uiState.update { it.copy(agentStatus = status) }
    }

    fun setLastError(error: String?) {
        _uiState.update { it.copy(lastError = error) }
    }

    fun setTheme(dark: Boolean, dynamicColor: Boolean) {
        _uiState.update { it.copy(dark = dark, dynamicColor = dynamicColor) }
    }

    override fun onCleared() {
        generationJob?.cancel()
        generationJob = null
        super.onCleared()
    }
}
