package com.rentify.app.tenant.ui.chat

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.chat.ConversationLastMessageDto
import com.rentify.app.core.network.dto.chat.ConversationListResponseDto
import com.rentify.app.core.network.socket.CommunitySocketClient
import com.rentify.app.core.network.socket.CommunitySocketEvent
import com.rentify.app.core.network.socket.SocketMessageReceivedDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.tenant.data.repository.TenantChatRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ChatViewModel(
    private val chatRepository: TenantChatRepository,
    private val tokenDataStore: TokenDataStore
) : BaseViewModel() {

    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _conversationsState = MutableStateFlow<UiState<List<ConversationListResponseDto>>>(UiState.Loading)
    val conversationsState: StateFlow<UiState<List<ConversationListResponseDto>>> = _conversationsState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _unreadConversationsCount = MutableStateFlow(0)
    val unreadConversationsCount: StateFlow<Int> = _unreadConversationsCount.asStateFlow()

    private val _currentUserId = MutableStateFlow<String?>(null)
    val currentUserId: StateFlow<String?> = _currentUserId.asStateFlow()

    private var currentSearchQuery: String? = null
    private var currentKindFilter: String? = null
    private var currentPage: Int = 1
    private var hasNextPage: Boolean = false
    private var loadConversationsJob: Job? = null

    init {
        observeSocketEvents()
    }

    private fun observeSocketEvents() {
        viewModelScope.launch {
            CommunitySocketClient.events.collect { event ->
                if (!_isLoggedIn.value) return@collect
                when (event) {
                    is CommunitySocketEvent.SessionReady -> {
                        if (event.userId.isNotBlank()) {
                            _currentUserId.value = event.userId
                        }
                        if (event.isReconnect) {
                            checkAuthAndLoad(isRefresh = true)
                        }
                    }
                    is CommunitySocketEvent.ChatMessageReceived -> {
                        handleRealtimeMessageReceived(event.payload)
                    }
                    is CommunitySocketEvent.ConversationReadUpdated -> {
                        val currentSuccess = _conversationsState.value as? UiState.Success ?: return@collect
                        val updated = currentSuccess.data.map { conv ->
                            if (conv.id == event.payload.conversationId) {
                                conv.copy(unreadCount = event.payload.unreadCount)
                            } else {
                                conv
                            }
                        }
                        _conversationsState.value = UiState.Success(updated)
                    }
                    is CommunitySocketEvent.ConversationAvailable,
                    is CommunitySocketEvent.ConversationAccessRevoked -> {
                        checkAuthAndLoad(isRefresh = true)
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun handleRealtimeMessageReceived(payload: SocketMessageReceivedDto) {
        val currentSuccess = _conversationsState.value as? UiState.Success
        val currentList = currentSuccess?.data
        if (currentList == null) {
            checkAuthAndLoad(isRefresh = true)
            return
        }

        val existingIndex = currentList.indexOfFirst { it.id == payload.conversationId }
        if (existingIndex == -1) {
            if (currentSearchQuery.isNullOrBlank()) {
                // Hội thoại direct mới có tin nhắn đầu tiên -> refetch GET /conversations theo đặc tả
                checkAuthAndLoad(isRefresh = true)
            }
            return
        }

        val existing = currentList[existingIndex]
        val myUserId = _currentUserId.value
        val isFromMe = !myUserId.isNullOrBlank() && payload.senderUserId == myUserId
        val nextUnread = if (isFromMe) existing.unreadCount else existing.unreadCount + 1

        val updatedConv = existing.copy(
            displayName = payload.conversationName ?: existing.displayName,
            avatarUrl = if (existing.kind == "direct" && !payload.senderAvatarUrl.isNullOrBlank() && !isFromMe) {
                payload.senderAvatarUrl
            } else {
                existing.avatarUrl
            },
            unreadCount = nextUnread,
            lastMessage = ConversationLastMessageDto(
                id = payload.messageId,
                sequence = payload.sequence,
                senderUserId = payload.senderUserId,
                senderName = payload.senderName,
                contentPreview = payload.contentPreview,
                type = payload.type,
                sentAt = payload.createdAt
            )
        )

        val reordered = buildList {
            add(updatedConv)
            currentList.forEachIndexed { idx, item ->
                if (idx != existingIndex) add(item)
            }
        }
        _conversationsState.value = UiState.Success(reordered)
    }

    fun checkAuthAndLoad(isRefresh: Boolean = false) {
        viewModelScope.launch {
            val token = tokenDataStore.accessToken.first()
            _currentUserId.value = tokenDataStore.userId.first()
            val loggedIn = !token.isNullOrBlank()
            _isLoggedIn.value = loggedIn

            if (!loggedIn) {
                loadConversationsJob?.cancel()
                CommunitySocketClient.disconnect()
                _conversationsState.value = UiState.Idle
                _isRefreshing.value = false
                _isLoadingMore.value = false
                _unreadConversationsCount.value = 0
                return@launch
            }

            CommunitySocketClient.ensureConnected(token)
            fetchFirstPage(isRefresh = isRefresh)
        }
    }

    fun updateSearchQuery(rawQuery: String?) {
        val normalized = rawQuery?.trim()?.takeIf { it.isNotEmpty() }
        if (normalized == currentSearchQuery) return
        currentSearchQuery = normalized
        if (_isLoggedIn.value) {
            fetchFirstPage(isRefresh = false)
        }
    }

    fun updateKindFilter(kind: String?) {
        if (kind == currentKindFilter) return
        currentKindFilter = kind
        if (_isLoggedIn.value) {
            fetchFirstPage(isRefresh = false)
        }
    }

    fun hasActiveServerFilterOrQuery(): Boolean =
        !currentSearchQuery.isNullOrBlank() || !currentKindFilter.isNullOrBlank()

    fun loadNextPage() {
        if (!_isLoggedIn.value || _isLoadingMore.value || !hasNextPage) return
        val currentSuccess = _conversationsState.value as? UiState.Success ?: return

        _isLoadingMore.value = true
        val nextPage = currentPage + 1

        viewModelScope.launch {
            val result = chatRepository.getConversations(
                pageNo = nextPage,
                pageSize = PAGE_SIZE,
                kind = currentKindFilter,
                q = currentSearchQuery
            )
            _isLoadingMore.value = false

            if (result is NetworkResult.Success) {
                val newItems = result.data.data
                currentPage = nextPage
                hasNextPage = result.data.pagination?.hasNextPage ?: (newItems.size >= PAGE_SIZE)

                val existingIds = currentSuccess.data.map { it.id }.toSet()
                val merged = currentSuccess.data + newItems.filterNot { it.id in existingIds }
                _conversationsState.value = UiState.Success(merged)
            }
        }
    }

    private fun fetchFirstPage(isRefresh: Boolean) {
        loadConversationsJob?.cancel()

        if (isRefresh) {
            _isRefreshing.value = true
        } else if (_conversationsState.value !is UiState.Success) {
            _conversationsState.value = UiState.Loading
        }

        currentPage = 1
        hasNextPage = false
        _isLoadingMore.value = false

        loadConversationsJob = viewModelScope.launch {
            val result = chatRepository.getConversations(
                pageNo = 1,
                pageSize = PAGE_SIZE,
                kind = currentKindFilter,
                q = currentSearchQuery
            )
            _isRefreshing.value = false

            when (result) {
                is NetworkResult.Success -> {
                    val items = result.data.data
                    hasNextPage = result.data.pagination?.hasNextPage ?: (items.size >= PAGE_SIZE)
                    if (currentSearchQuery.isNullOrBlank() && currentKindFilter.isNullOrBlank()) {
                        _unreadConversationsCount.value = items.count { it.unreadCount > 0 }
                    }
                    _conversationsState.value = UiState.Success(items)
                }
                is NetworkResult.ApiError -> {
                    _conversationsState.value = UiState.Error(
                        result.error?.message ?: "Không thể tải danh sách cuộc trò chuyện"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _conversationsState.value = UiState.Error("Không có kết nối mạng. Vui lòng thử lại.")
                }
                is NetworkResult.UnknownError -> {
                    _conversationsState.value = UiState.Error("Đã xảy ra lỗi không xác định. Vui lòng thử lại.")
                }
            }
        }
    }

    companion object {
        private const val PAGE_SIZE = 20
    }
}
