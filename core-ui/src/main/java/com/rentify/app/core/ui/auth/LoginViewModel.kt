package com.rentify.app.core.ui.auth

import com.rentify.app.core.data.repository.auth.AuthRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.auth.AuthLoginRequestDto
import com.rentify.app.core.network.dto.auth.AuthLoginResponseDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.core.ui.state.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LoginViewModel(
    private val authRepository: AuthRepository,
    private val expectedRole: String
) : BaseViewModel() {

    private val _loginState = MutableStateFlow<UiState<AuthLoginResponseDto>>(UiState.Idle)
    val loginState: StateFlow<UiState<AuthLoginResponseDto>> = _loginState.asStateFlow()

    private val _needsEmailVerification = MutableStateFlow(false)
    val needsEmailVerification: StateFlow<Boolean> = _needsEmailVerification.asStateFlow()

    private val _isNetworkError = MutableStateFlow(false)
    val isNetworkError: StateFlow<Boolean> = _isNetworkError.asStateFlow()

    fun login(identifier: String, password: String, rememberMe: Boolean = true) {
        if (identifier.isBlank() || password.isBlank()) return

        _loginState.value = UiState.Loading
        _needsEmailVerification.value = false
        _isNetworkError.value = false
        launchSafe(
            onError = { throwable ->
                _loginState.value = UiState.Error(throwable.message ?: "Đã có lỗi xảy ra")
            }
        ) {
            val request = AuthLoginRequestDto(
                identifier = identifier.trim(),
                password = password,
                rememberMe = rememberMe
            )
            when (val result = authRepository.login(request)) {
                is NetworkResult.Success -> {
                    val loginData = result.data.data
                    if (loginData != null && !loginData.profile.role.equals(expectedRole, ignoreCase = true)) {
                        authRepository.logout()
                        _loginState.value = UiState.Error(INVALID_CREDENTIALS_MESSAGE)
                    } else if (loginData != null) {
                        _loginState.value = UiState.Success(loginData)
                    } else {
                        _loginState.value = UiState.Error("Đã có lỗi xảy ra khi xử lý dữ liệu")
                    }
                }
                is NetworkResult.ApiError -> {
                    val errorCode = result.error?.code ?: result.code.toString()
                    _needsEmailVerification.value = result.code == 403 || errorCode == "EMAIL_NOT_VERIFIED"
                    val errorMessage = when (errorCode) {
                        "AUTH_LOGIN_INVALID_CREDENTIALS", "INVALID_CREDENTIALS" -> INVALID_CREDENTIALS_MESSAGE
                        "ACCOUNT_LOCKED" -> "Tài khoản của bạn đã bị khóa"
                        "EMAIL_NOT_VERIFIED" -> "Email chưa được xác minh. Vui lòng kiểm tra hộp thư email để kích hoạt tài khoản."
                        else -> if (result.code == 403) {
                            "Email chưa được xác minh. Vui lòng kiểm tra hộp thư email để kích hoạt tài khoản."
                        } else {
                            result.error?.message ?: "Đăng nhập thất bại (Mã $errorCode)"
                        }
                    }
                    _loginState.value = UiState.Error(errorMessage)
                }
                is NetworkResult.NetworkError -> {
                    _isNetworkError.value = true
                    _loginState.value = UiState.Error("Không có kết nối mạng, vui lòng kiểm tra lại")
                }
                is NetworkResult.UnknownError -> {
                    _loginState.value = UiState.Error(result.exception?.message ?: "Đã có lỗi không xác định xảy ra")
                }
            }
        }
    }

    fun resetState() {
        _loginState.value = UiState.Idle
    }

    private companion object {
        const val INVALID_CREDENTIALS_MESSAGE = "Email hoặc mật khẩu không chính xác"
    }
}
