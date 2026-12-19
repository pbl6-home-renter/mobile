package com.rentify.app.landlord.ui.chat

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.chat.ConversationCreateRequestDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.landlord.data.repository.LandlordChatRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ContextChatEvent {
    data class Open(val conversationId: String, val title: String?, val kind: String) : ContextChatEvent
    data class Error(val message: String) : ContextChatEvent
}

class ContextChatViewModel(
    private val chatRepository: LandlordChatRepository
) : BaseViewModel() {

    private val _events = MutableSharedFlow<ContextChatEvent>()
    val events: SharedFlow<ContextChatEvent> = _events.asSharedFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun openChat(contextType: String, contextId: String) {
        if (_isLoading.value) return
        viewModelScope.launch {
            _isLoading.value = true
            try {
                when (val result = chatRepository.findContextConversation(contextType, contextId)) {
                    is NetworkResult.Success -> {
                        val conversation = result.data.data.firstOrNull()
                        if (conversation == null) {
                            _events.emit(ContextChatEvent.Error("Nhóm chat chưa được tạo cho mục này"))
                        } else {
                            _events.emit(
                                ContextChatEvent.Open(
                                    conversationId = conversation.id,
                                    title = conversation.displayName ?: conversation.title,
                                    kind = conversation.kind
                                )
                            )
                        }
                    }
                    is NetworkResult.ApiError -> {
                        _events.emit(ContextChatEvent.Error(result.error?.message ?: "Không thể mở nhóm chat"))
                    }
                    else -> _events.emit(ContextChatEvent.Error("Lỗi kết nối khi mở nhóm chat"))
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun openDirectChat(recipientUserId: String, fallbackTitle: String? = null) {
        if (_isLoading.value) return
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = chatRepository.createConversation(
                    ConversationCreateRequestDto(
                        kind = "direct",
                        recipientUserId = recipientUserId
                    )
                )
                when (result) {
                    is NetworkResult.Success -> {
                        val conversation = result.data.data
                        if (conversation == null) {
                            _events.emit(ContextChatEvent.Error("Không thể mở cuộc trò chuyện"))
                        } else {
                            _events.emit(
                                ContextChatEvent.Open(
                                    conversationId = conversation.id,
                                    title = conversation.displayName ?: conversation.title ?: fallbackTitle,
                                    kind = conversation.kind
                                )
                            )
                        }
                    }
                    is NetworkResult.ApiError -> {
                        _events.emit(ContextChatEvent.Error(result.error?.message ?: "Không thể mở cuộc trò chuyện"))
                    }
                    else -> _events.emit(ContextChatEvent.Error("Lỗi kết nối khi mở cuộc trò chuyện"))
                }
            } finally {
                _isLoading.value = false
            }
        }
    }
}
