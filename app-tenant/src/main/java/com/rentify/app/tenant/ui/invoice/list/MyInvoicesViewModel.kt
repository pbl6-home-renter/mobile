package com.rentify.app.tenant.ui.invoice.list

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.invoice.InvoiceMyListResponseDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.tenant.data.repository.TenantInvoiceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class InvoiceFilterStatus {
    ALL, UNPAID, PAID
}

data class MyInvoicesUiState(
    val isLoading: Boolean = false,
    val selectedStatusFilter: InvoiceFilterStatus = InvoiceFilterStatus.ALL,
    val allInvoices: List<InvoiceMyListResponseDto> = emptyList(),
    val displayedInvoices: List<InvoiceMyListResponseDto> = emptyList(),
    val errorMessage: String? = null
)

class MyInvoicesViewModel(
    private val invoiceRepository: TenantInvoiceRepository
) : BaseViewModel() {

    private val _uiState = MutableStateFlow(MyInvoicesUiState())
    val uiState: StateFlow<MyInvoicesUiState> = _uiState.asStateFlow()

    init {
        loadData()
    }

    fun loadData(isRefresh: Boolean = false) {
        if (!isRefresh) {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        }

        viewModelScope.launch {
            val invoicesResult = invoiceRepository.getMyInvoices(pageSize = 50)

            var invoices: List<InvoiceMyListResponseDto> = _uiState.value.allInvoices
            var error: String? = null

            when (invoicesResult) {
                is NetworkResult.Success -> {
                    invoices = invoicesResult.data.data
                }
                is NetworkResult.ApiError -> {
                    error = invoicesResult.error?.message ?: "Lỗi tải danh sách hóa đơn"
                }
                is NetworkResult.NetworkError -> {
                    error = "Không có kết nối mạng"
                }
                is NetworkResult.UnknownError -> {
                    error = invoicesResult.exception?.message ?: "Đã có lỗi xảy ra"
                }
            }

            val currentFilter = _uiState.value.selectedStatusFilter
            val filtered = applyFilter(invoices, currentFilter)

            _uiState.update {
                it.copy(
                    isLoading = false,
                    allInvoices = invoices,
                    displayedInvoices = filtered,
                    errorMessage = error
                )
            }
        }
    }

    fun setFilter(status: InvoiceFilterStatus) {
        _uiState.update {
            it.copy(
                selectedStatusFilter = status,
                displayedInvoices = applyFilter(it.allInvoices, status)
            )
        }
    }

    private fun applyFilter(
        invoices: List<InvoiceMyListResponseDto>,
        filter: InvoiceFilterStatus
    ): List<InvoiceMyListResponseDto> {
        return when (filter) {
            InvoiceFilterStatus.ALL -> invoices
            InvoiceFilterStatus.UNPAID -> invoices.filter {
                it.invoiceStatus.equals("issued", ignoreCase = true)
            }
            InvoiceFilterStatus.PAID -> invoices.filter {
                it.invoiceStatus.equals("paid", ignoreCase = true)
            }
        }
    }
}

