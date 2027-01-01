package app.openrt.nativeapp.ui

import app.openrt.nativeapp.ChatMsg
import app.openrt.nativeapp.ConversationSummary

/**
 * Estado imutável central da tela principal do Prismind, exposto via StateFlow pelo ChatViewModel.
 */
internal data class ChatUiState(
    val sharedText: String? = null,
    val pendingConversationId: String? = null,
    val pendingOpenReminders: Boolean = false,
    val activeConversationId: String = "",
    val conversations: List<ConversationSummary> = emptyList(),
    val messages: List<ChatMsg> = emptyList(),
    val generating: Boolean = false,
    val streamText: String = "",
    val agentStatus: String = "",
    val lastError: String? = null,
    val dark: Boolean = false,
    val dynamicColor: Boolean = false
)
