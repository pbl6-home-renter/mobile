package com.rentify.app.landlord.ui.profile

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.data.repository.user.UserRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountDto
import com.rentify.app.core.network.dto.user.UserChangePasswordRequestDto
import com.rentify.app.core.network.dto.user.UserCurrentResponseDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.landlord.data.repository.LandlordMediaRepository
import com.rentify.app.landlord.data.repository.LandlordPaymentRepository
import com.rentify.app.landlord.ui.common.LandlordAccountLockState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface LandlordProfileEvent {
    data class ShowMessage(val message: String) : LandlordProfileEvent
    data class ShowSuccess(val message: String) : LandlordProfileEvent
    data class ShowError(val message: String) : LandlordProfileEvent
    object ProfileUpdated : LandlordProfileEvent
    object PasswordChanged : LandlordProfileEvent
    object ReceivingAccountSaved : LandlordProfileEvent
}

class LandlordProfileViewModel(
    private val userRepository: UserRepository,
    private val mediaRepository: LandlordMediaRepository,
    private val paymentRepository: LandlordPaymentRepository,
    private val tokenDataStore: TokenDataStore
) : BaseViewModel() {

    private val _profileState = MutableStateFlow<UiState<UserCurrentResponseDto>>(UiState.Loading)
    val profileState: StateFlow<UiState<UserCurrentResponseDto>> = _profileState.asStateFlow()

    private val _receivingAccountState =
        MutableStateFlow<UiState<PaymentReceivingAccountDto?>>(UiState.Loading)
    val receivingAccountState: StateFlow<UiState<PaymentReceivingAccountDto?>> =
        _receivingAccountState.asStateFlow()

    private val _events = MutableSharedFlow<LandlordProfileEvent>()
    val events: SharedFlow<LandlordProfileEvent> = _events.asSharedFlow()

    init {
        loadProfile()
        loadReceivingAccount()
    }

    fun loadReceivingAccount() {
        viewModelScope.launch {
            when (val result = paymentRepository.getReceivingAccount()) {
                is NetworkResult.Success -> _receivingAccountState.value = UiState.Success(result.data.data)
                is NetworkResult.ApiError -> _receivingAccountState.value =
                    UiState.Error(result.error?.message ?: "Không thể tải tài khoản nhận tiền")
                is NetworkResult.NetworkError -> _receivingAccountState.value =
                    UiState.Error("Lỗi kết nối mạng, vui lòng kiểm tra lại")
                is NetworkResult.UnknownError -> _receivingAccountState.value =
                    UiState.Error("Không thể tải tài khoản nhận tiền")
            }
        }
    }

    fun saveReceivingAccount(bankCode: String, accountNumber: String) {
        viewModelScope.launch {
            when (val result = paymentRepository.saveReceivingAccount(bankCode, accountNumber)) {
                is NetworkResult.Success -> {
                    _receivingAccountState.value = UiState.Success(result.data.data)
                    _events.emit(LandlordProfileEvent.ReceivingAccountSaved)
                    _events.emit(LandlordProfileEvent.ShowSuccess("Đã kích hoạt tài khoản nhận tiền"))
                }
                is NetworkResult.ApiError -> {
                    _events.emit(LandlordProfileEvent.ShowError(receivingAccountErrorMessage(result.error?.code, result.error?.message)))
                }
                else -> _events.emit(LandlordProfileEvent.ShowError("Lỗi kết nối khi lưu tài khoản nhận tiền"))
            }
        }
    }

    private fun receivingAccountErrorMessage(code: String?, fallback: String?): String = when (code) {
        "PAYMENT_ACCOUNT_UNAVAILABLE" -> "Không xác minh được tài khoản ngân hàng này"
        "PAYMENT_ACCOUNT_ALREADY_ASSIGNED" -> "Tài khoản này đã được gán cho người dùng khác"
        "DEPENDENCY_UNAVAILABLE" -> "Hệ thống thanh toán đang bận, vui lòng thử lại sau"
        "ACCOUNT_LOCKED" -> "Tài khoản của bạn đang bị khóa"
        else -> fallback ?: "Không thể lưu tài khoản nhận tiền"
    }

    fun loadProfile() {
        viewModelScope.launch {
            when (val result = userRepository.getCurrentUser()) {
                is NetworkResult.Success -> {
                    val user = result.data.data
                    if (user != null) {
                        LandlordAccountLockState.updateFromUser(user)
                        _profileState.value = UiState.Success(user)
                    } else {
                        failLoad("Không tìm thấy thông tin tài khoản")
                    }
                }
                is NetworkResult.ApiError -> failLoad(result.error?.message ?: "Không thể tải thông tin cá nhân")
                is NetworkResult.NetworkError -> failLoad("Lỗi kết nối mạng, vui lòng kiểm tra lại")
                is NetworkResult.UnknownError -> failLoad(result.exception?.message ?: "Đã có lỗi xảy ra")
            }
        }
    }

    fun updateProfile(name: String, phone: String) {
        viewModelScope.launch {
            when (val result = userRepository.updateCurrentUser(name, phone)) {
                is NetworkResult.Success -> {
                    _events.emit(LandlordProfileEvent.ProfileUpdated)
                    _events.emit(LandlordProfileEvent.ShowSuccess("Cập nhật hồ sơ thành công"))
                    loadProfile()
                }
                is NetworkResult.ApiError -> {
                    _events.emit(LandlordProfileEvent.ShowError(result.error?.message ?: "Không thể cập nhật hồ sơ"))
                }
                else -> _events.emit(LandlordProfileEvent.ShowError("Lỗi kết nối khi cập nhật hồ sơ"))
            }
        }
    }

    fun changePassword(currentPassword: String, newPassword: String, confirmPassword: String) {
        viewModelScope.launch {
            val validationError = validatePassword(currentPassword, newPassword, confirmPassword)
            if (validationError != null) {
                _events.emit(LandlordProfileEvent.ShowError(validationError))
                return@launch
            }
            val request = UserChangePasswordRequestDto(
                currentPassword = currentPassword,
                newPassword = newPassword,
                confirmPassword = confirmPassword
            )
            when (val result = userRepository.changePassword(request)) {
                is NetworkResult.Success -> {
                    _events.emit(LandlordProfileEvent.PasswordChanged)
                    _events.emit(LandlordProfileEvent.ShowSuccess("Đổi mật khẩu thành công"))
                }
                is NetworkResult.ApiError -> {
                    _events.emit(LandlordProfileEvent.ShowError(result.error?.message ?: "Lỗi đổi mật khẩu"))
                }
                else -> _events.emit(LandlordProfileEvent.ShowError("Lỗi kết nối khi đổi mật khẩu"))
            }
        }
    }

    fun uploadAvatar(bytes: ByteArray, mimeType: String) {
        viewModelScope.launch {
            val userId = (_profileState.value as? UiState.Success)?.data?.id?.takeIf { it.isNotBlank() }
                ?: tokenDataStore.userId.first().orEmpty()
            if (userId.isBlank()) {
                _events.emit(LandlordProfileEvent.ShowError("Không xác định được tài khoản người dùng"))
                return@launch
            }
            _events.emit(LandlordProfileEvent.ShowMessage("Đang tải ảnh đại diện..."))
            val result = mediaRepository.uploadMedia(
                ownerType = "user",
                ownerId = userId,
                purpose = "avatar",
                fileBytes = bytes,
                fileName = "avatar_${System.currentTimeMillis()}.jpg",
                contentType = mimeType
            )
            when (result) {
                is NetworkResult.Success -> {
                    _events.emit(LandlordProfileEvent.ShowSuccess("Đã cập nhật ảnh đại diện!"))
                    loadProfile()
                }
                is NetworkResult.ApiError -> {
                    _events.emit(LandlordProfileEvent.ShowError(result.error?.message ?: "Không thể tải lên ảnh đại diện"))
                }
                else -> _events.emit(LandlordProfileEvent.ShowError("Lỗi kết nối khi tải ảnh đại diện"))
            }
        }
    }

    private suspend fun failLoad(message: String) {
        if (_profileState.value !is UiState.Success) {
            _profileState.value = UiState.Error(message)
        }
        _events.emit(LandlordProfileEvent.ShowError(message))
    }

    private fun validatePassword(current: String, new: String, confirm: String): String? = when {
        current.isBlank() || new.isBlank() || confirm.isBlank() -> "Vui lòng nhập đầy đủ thông tin"
        new != confirm -> "Mật khẩu xác nhận không trùng khớp"
        !PASSWORD_PATTERN.matches(new) -> "Mật khẩu mới cần tối thiểu 8 ký tự gồm chữ hoa, chữ thường và chữ số"
        new == current -> "Mật khẩu mới không được trùng mật khẩu hiện tại"
        else -> null
    }

    private companion object {
        val PASSWORD_PATTERN = Regex("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$")
    }
}
