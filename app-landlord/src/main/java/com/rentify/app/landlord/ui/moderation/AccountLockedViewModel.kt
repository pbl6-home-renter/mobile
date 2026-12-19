package com.rentify.app.landlord.ui.moderation

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.data.repository.moderation.ModerationRepository
import com.rentify.app.core.data.repository.user.UserRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.moderation.AppealCurrentResponseDto
import com.rentify.app.core.network.dto.moderation.AppealSubmitRequestDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.landlord.data.repository.LandlordMediaRepository
import com.rentify.app.landlord.ui.common.LandlordAccountLockState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AccountLockedEvent {
    data class Success(val message: String) : AccountLockedEvent
    data class Error(val message: String) : AccountLockedEvent
}

class AccountLockedViewModel(
    private val moderationRepository: ModerationRepository,
    private val userRepository: UserRepository,
    private val mediaRepository: LandlordMediaRepository
) : BaseViewModel() {

    private val _appealState = MutableStateFlow<UiState<AppealCurrentResponseDto>>(UiState.Loading)
    val appealState: StateFlow<UiState<AppealCurrentResponseDto>> = _appealState.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _events = MutableSharedFlow<AccountLockedEvent>()
    val events: SharedFlow<AccountLockedEvent> = _events.asSharedFlow()

    init {
        loadCurrentAppeal()
    }

    fun loadCurrentAppeal() {
        _appealState.value = UiState.Loading
        viewModelScope.launch {
            val userResult = userRepository.getCurrentUser()
            if (userResult is NetworkResult.Success) {
                userResult.data.data?.let { LandlordAccountLockState.updateFromUser(it) }
            }
            when (val result = moderationRepository.getMyCurrentAppeal()) {
                is NetworkResult.Success -> {
                    val data = result.data.data
                    _appealState.value = if (data != null) {
                        UiState.Success(data)
                    } else {
                        UiState.Error("Không tải được thông tin khóa tài khoản")
                    }
                }
                is NetworkResult.ApiError -> {
                    _appealState.value = UiState.Error(result.error?.message ?: "Không tải được thông tin khóa tài khoản")
                }
                is NetworkResult.NetworkError -> {
                    _appealState.value = UiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _appealState.value = UiState.Error("Đã xảy ra lỗi không xác định")
                }
            }
        }
    }

    fun submitAppeal(
        content: String,
        contactEmail: String?,
        contactPhone: String?,
        attachments: List<Pair<ByteArray, String>>
    ) {
        val trimmed = content.trim()
        if (trimmed.length < 10 || trimmed.length > 2000) {
            viewModelScope.launch {
                _events.emit(AccountLockedEvent.Error("Nội dung giải trình phải từ 10 đến 2000 ký tự"))
            }
            return
        }

        val userId = LandlordAccountLockState.state.value.userId
        if (attachments.isNotEmpty() && userId.isNullOrBlank()) {
            viewModelScope.launch {
                _events.emit(AccountLockedEvent.Error("Không xác định được tài khoản để tải ảnh minh chứng"))
            }
            return
        }

        _isSubmitting.value = true
        viewModelScope.launch {
            val mediaIds = mutableListOf<String>()
            for ((bytes, fileName) in attachments.take(3)) {
                val contentType = when {
                    fileName.endsWith(".png", ignoreCase = true) -> "image/png"
                    fileName.endsWith(".webp", ignoreCase = true) -> "image/webp"
                    else -> "image/jpeg"
                }
                when (val upload = mediaRepository.uploadMedia(
                    ownerType = "user",
                    ownerId = userId!!,
                    purpose = "appeal_attachment",
                    fileBytes = bytes,
                    fileName = fileName,
                    contentType = contentType
                )) {
                    is NetworkResult.Success -> mediaIds.add(upload.data.id)
                    is NetworkResult.ApiError -> {
                        _isSubmitting.value = false
                        _events.emit(AccountLockedEvent.Error(upload.error?.message ?: "Tải ảnh minh chứng thất bại"))
                        return@launch
                    }
                    is NetworkResult.NetworkError -> {
                        _isSubmitting.value = false
                        _events.emit(AccountLockedEvent.Error("Lỗi kết nối mạng khi tải ảnh"))
                        return@launch
                    }
                    is NetworkResult.UnknownError -> {
                        _isSubmitting.value = false
                        _events.emit(AccountLockedEvent.Error("Không thể tải ảnh minh chứng"))
                        return@launch
                    }
                }
            }

            val request = AppealSubmitRequestDto(
                content = trimmed,
                attachmentMediaIds = mediaIds.takeIf { it.isNotEmpty() },
                contactEmail = contactEmail?.trim()?.takeIf { it.isNotBlank() },
                contactPhone = contactPhone?.trim()?.takeIf { it.isNotBlank() }
            )
            when (val result = moderationRepository.submitAppeal(request)) {
                is NetworkResult.Success -> {
                    _isSubmitting.value = false
                    _events.emit(AccountLockedEvent.Success("Đã gửi đơn khiếu nại thành công"))
                    loadCurrentAppeal()
                }
                is NetworkResult.ApiError -> {
                    _isSubmitting.value = false
                    _events.emit(AccountLockedEvent.Error(result.error?.message ?: "Không thể gửi khiếu nại"))
                }
                is NetworkResult.NetworkError -> {
                    _isSubmitting.value = false
                    _events.emit(AccountLockedEvent.Error("Lỗi kết nối mạng"))
                }
                is NetworkResult.UnknownError -> {
                    _isSubmitting.value = false
                    _events.emit(AccountLockedEvent.Error("Không thể gửi khiếu nại"))
                }
            }
        }
    }
}
