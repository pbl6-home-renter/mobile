package com.rentify.app.tenant.ui.myroom

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.payment.InvoicePaymentQrResponseDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.tenant.data.repository.TenantPaymentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class VietQrViewModel(
    private val paymentRepository: TenantPaymentRepository
) : BaseViewModel() {

    private val _uiState = MutableStateFlow<UiState<InvoicePaymentQrResponseDto>>(UiState.Idle)
    val uiState: StateFlow<UiState<InvoicePaymentQrResponseDto>> = _uiState.asStateFlow()

    fun loadQr(invoiceId: String) {
        _uiState.value = UiState.Loading
        viewModelScope.launch {
            _uiState.value = when (val result = paymentRepository.getInvoicePaymentQr(invoiceId)) {
                is NetworkResult.Success -> {
                    val data = result.data.data
                    if (data != null) UiState.Success(data) else UiState.Error("Không tạo được mã QR")
                }
                is NetworkResult.ApiError -> UiState.Error(errorMessage(result.error?.code, result.error?.message))
                is NetworkResult.NetworkError -> UiState.Error("Không có kết nối mạng")
                is NetworkResult.UnknownError -> UiState.Error("Đã có lỗi xảy ra")
            }
        }
    }

    private fun errorMessage(code: String?, message: String?): String = when (code) {
        "PAYMENT_ACCOUNT_NOT_CONFIGURED" -> "Chủ trọ chưa cấu hình tài khoản nhận tiền, vui lòng liên hệ chủ trọ"
        "INVOICE_FULLY_PAID" -> "Hóa đơn đã được thanh toán đủ"
        "INVOICE_PAYMENT_CLOSING" -> "Hóa đơn đang được chốt thanh toán, vui lòng thử lại sau"
        "INVOICE_NOT_ISSUED" -> "Hóa đơn chưa được phát hành"
        "ACCOUNT_LOCKED" -> "Tài khoản đang bị khóa"
        "DEPENDENCY_UNAVAILABLE" -> "Hệ thống thanh toán tạm thời không khả dụng"
        else -> message ?: "Không tạo được mã QR"
    }
}
