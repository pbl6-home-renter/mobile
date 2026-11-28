package com.rentify.app.landlord.ui.chat

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.landlord.data.repository.LandlordChatRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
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

    fun openChat(contextType: String, contextId: String) {
        viewModelScope.launch {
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
        }
    }
}
