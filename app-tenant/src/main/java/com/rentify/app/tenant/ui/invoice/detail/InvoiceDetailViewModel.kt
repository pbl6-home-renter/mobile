package com.rentify.app.tenant.ui.invoice.detail

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.invoice.InvoiceDetailResponseDto
import com.rentify.app.core.network.dto.payment.PaymentHistoryItemDto
import com.rentify.app.core.network.dto.payment.PaymentSummaryDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.tenant.data.repository.TenantInvoiceRepository
import com.rentify.app.tenant.data.repository.TenantPaymentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class InvoiceDetailViewModel(
    private val invoiceRepository: TenantInvoiceRepository,
    private val paymentRepository: TenantPaymentRepository
) : BaseViewModel() {

    private val _uiState = MutableStateFlow<UiState<InvoiceDetailResponseDto>>(UiState.Loading)
    val uiState: StateFlow<UiState<InvoiceDetailResponseDto>> = _uiState.asStateFlow()

    private val _paymentSummary = MutableStateFlow<PaymentSummaryDto?>(null)
    val paymentSummary: StateFlow<PaymentSummaryDto?> = _paymentSummary.asStateFlow()

    private val _paymentHistory = MutableStateFlow<List<PaymentHistoryItemDto>>(emptyList())
    val paymentHistory: StateFlow<List<PaymentHistoryItemDto>> = _paymentHistory.asStateFlow()

    fun loadPaymentInfo(invoiceId: String) {
        viewModelScope.launch {
            val summary = paymentRepository.getInvoicePaymentSummary(invoiceId)
            if (summary is NetworkResult.Success) {
                _paymentSummary.value = summary.data.data
            }
            val history = paymentRepository.getInvoicePaymentHistory(invoiceId)
            if (history is NetworkResult.Success) {
                _paymentHistory.value = history.data.data?.items.orEmpty()
            }
        }
    }

    fun loadInvoiceDetail(invoiceId: String) {
        _uiState.value = UiState.Loading
        viewModelScope.launch {
            when (val result = invoiceRepository.getInvoiceDetail(invoiceId)) {
                is NetworkResult.Success -> {
                    val detail = result.data.data
                    if (detail != null) {
                        _uiState.value = UiState.Success(detail)
                    } else {
                        _uiState.value = UiState.Error("Không tìm thấy thông tin hóa đơn")
                    }
                }
                is NetworkResult.ApiError -> {
                    _uiState.value = UiState.Error(result.error?.message ?: "Lỗi tải chi tiết hóa đơn")
                }
                is NetworkResult.NetworkError -> {
                    _uiState.value = UiState.Error("Không có kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _uiState.value = UiState.Error(result.exception?.message ?: "Đã có lỗi xảy ra")
                }
            }
        }
    }
}

