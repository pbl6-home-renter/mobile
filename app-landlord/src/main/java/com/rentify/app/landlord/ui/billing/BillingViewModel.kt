package com.rentify.app.landlord.ui.billing

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.invoice.InvoiceDetailResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceGenerateRequestDto
import com.rentify.app.core.network.dto.invoice.InvoiceIssueRequestDto
import com.rentify.app.core.network.dto.invoice.InvoiceListResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceOtherFeeItemDto
import com.rentify.app.core.network.dto.meter.BulkMeterReadingCreateRequestDto
import com.rentify.app.core.network.dto.meter.BulkMeterReadingResponseDto
import com.rentify.app.core.network.dto.meter.MeterReadingCreateRequestDto
import com.rentify.app.core.network.dto.meter.MeterReadingListResponseDto
import com.rentify.app.core.network.dto.payment.InvoicePaymentQrResponseDto
import com.rentify.app.core.network.dto.payment.PaymentHistoryItemDto
import com.rentify.app.core.network.dto.payment.PaymentManualReceiptRequestDto
import com.rentify.app.core.network.dto.payment.PaymentReviewItemDto
import com.rentify.app.core.network.dto.payment.PaymentSummaryDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.landlord.data.repository.LandlordInvoiceRepository
import com.rentify.app.landlord.data.repository.LandlordMediaRepository
import com.rentify.app.landlord.data.repository.LandlordMeterRepository
import com.rentify.app.landlord.data.repository.LandlordPaymentRepository
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface MeterReadingsUiState {
    object Loading : MeterReadingsUiState
    data class Success(val readings: List<MeterReadingListResponseDto>) : MeterReadingsUiState
    data class Error(val message: String) : MeterReadingsUiState
}

sealed interface BulkMeterUiState {
    object Idle : BulkMeterUiState
    object Loading : BulkMeterUiState
    data class Success(val response: BulkMeterReadingResponseDto) : BulkMeterUiState
    data class Error(val message: String) : BulkMeterUiState
}

sealed interface InvoicesUiState {
    object Loading : InvoicesUiState
    data class Success(val invoices: List<InvoiceListResponseDto>) : InvoicesUiState
    data class Error(val message: String) : InvoicesUiState
}

sealed interface InvoiceDetailUiState {
    object Loading : InvoiceDetailUiState
    data class Success(val detail: InvoiceDetailResponseDto) : InvoiceDetailUiState
    data class Error(val message: String) : InvoiceDetailUiState
}

sealed interface BillingActionUiState {
    object Idle : BillingActionUiState
    object Loading : BillingActionUiState
    data class Success(val message: String) : BillingActionUiState
    data class Error(val message: String) : BillingActionUiState
}

class BillingViewModel(
    private val meterRepository: LandlordMeterRepository,
    private val invoiceRepository: LandlordInvoiceRepository,
    private val paymentRepository: LandlordPaymentRepository,
    private val mediaRepository: LandlordMediaRepository? = null
) : BaseViewModel() {

    private val _meterReadingsState = MutableStateFlow<MeterReadingsUiState>(MeterReadingsUiState.Loading)
    val meterReadingsState: StateFlow<MeterReadingsUiState> = _meterReadingsState.asStateFlow()

    private val _bulkMeterState = MutableStateFlow<BulkMeterUiState>(BulkMeterUiState.Idle)
    val bulkMeterState: StateFlow<BulkMeterUiState> = _bulkMeterState.asStateFlow()

    private val _invoicesState = MutableStateFlow<InvoicesUiState>(InvoicesUiState.Loading)
    val invoicesState: StateFlow<InvoicesUiState> = _invoicesState.asStateFlow()

    private val _invoiceDetailState = MutableStateFlow<InvoiceDetailUiState>(InvoiceDetailUiState.Loading)
    val invoiceDetailState: StateFlow<InvoiceDetailUiState> = _invoiceDetailState.asStateFlow()

    private val _actionState = MutableStateFlow<BillingActionUiState>(BillingActionUiState.Idle)
    val actionState: StateFlow<BillingActionUiState> = _actionState.asStateFlow()

    private val _paymentSummary = MutableStateFlow<PaymentSummaryDto?>(null)
    val paymentSummary: StateFlow<PaymentSummaryDto?> = _paymentSummary.asStateFlow()

    private val _paymentHistory = MutableStateFlow<List<PaymentHistoryItemDto>>(emptyList())
    val paymentHistory: StateFlow<List<PaymentHistoryItemDto>> = _paymentHistory.asStateFlow()

    private val _historyNextCursor = MutableStateFlow<String?>(null)
    val historyNextCursor: StateFlow<String?> = _historyNextCursor.asStateFlow()

    private val _invoiceQr = MutableStateFlow<InvoicePaymentQrResponseDto?>(null)
    val invoiceQr: StateFlow<InvoicePaymentQrResponseDto?> = _invoiceQr.asStateFlow()

    private val _reviewReceipts = MutableStateFlow<List<PaymentReviewItemDto>>(emptyList())
    val reviewReceipts: StateFlow<List<PaymentReviewItemDto>> = _reviewReceipts.asStateFlow()

    private val _regeneratedInvoiceId = MutableStateFlow<String?>(null)
    val regeneratedInvoiceId: StateFlow<String?> = _regeneratedInvoiceId.asStateFlow()

    private val _hasPendingDraftInvoiceWarning = MutableStateFlow(false)
    val hasPendingDraftInvoiceWarning: StateFlow<Boolean> = _hasPendingDraftInvoiceWarning.asStateFlow()

    fun loadMeterReadings(
        roomId: String? = null,
        period: String? = null,
        type: String? = null
    ) {
        _meterReadingsState.value = MeterReadingsUiState.Loading
        viewModelScope.launch {
            when (val result = meterRepository.getMeterReadings(
                roomId = roomId,
                period = period,
                type = type
            )) {
                is NetworkResult.Success -> {
                    _meterReadingsState.value = MeterReadingsUiState.Success(result.data.data)
                }
                is NetworkResult.ApiError -> {
                    _meterReadingsState.value = MeterReadingsUiState.Error(
                        result.error?.message ?: "Không thể tải danh sách chỉ số điện nước"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _meterReadingsState.value = MeterReadingsUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _meterReadingsState.value = MeterReadingsUiState.Error("Lỗi không xác định")
                }
            }
        }
    }

    fun bulkRecordMeters(request: BulkMeterReadingCreateRequestDto) {
        _bulkMeterState.value = BulkMeterUiState.Loading
        viewModelScope.launch {
            when (val result = meterRepository.bulkCreateMeterReadings(request)) {
                is NetworkResult.Success -> {
                    val data = result.data.data
                    if (data != null) {
                        _bulkMeterState.value = BulkMeterUiState.Success(data)
                    } else {
                        _bulkMeterState.value = BulkMeterUiState.Error("Không có dữ liệu phản hồi từ hệ thống")
                    }
                }
                is NetworkResult.ApiError -> {
                    _bulkMeterState.value = BulkMeterUiState.Error(
                        mapMeterErrorMessage(
                            result.error?.code,
                            result.error?.message,
                            "Lỗi ghi nhận chỉ số hàng loạt"
                        )
                    )
                }
                is NetworkResult.NetworkError -> {
                    _bulkMeterState.value = BulkMeterUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _bulkMeterState.value = BulkMeterUiState.Error("Lỗi không xác định")
                }
            }
        }
    }

    fun loadInvoices(
        status: String? = null,
        roomId: String? = null,
        buildingId: String? = null,
        period: String? = null
    ) {
        _invoicesState.value = InvoicesUiState.Loading
        viewModelScope.launch {
            when (val result = invoiceRepository.getInvoices(
                status = status,
                roomId = roomId,
                buildingId = buildingId,
                period = period
            )) {
                is NetworkResult.Success -> {
                    _invoicesState.value = InvoicesUiState.Success(result.data.data)
                }
                is NetworkResult.ApiError -> {
                    _invoicesState.value = InvoicesUiState.Error(
                        result.error?.message ?: "Không thể tải danh sách hóa đơn"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _invoicesState.value = InvoicesUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _invoicesState.value = InvoicesUiState.Error("Lỗi không xác định")
                }
            }
        }
    }

    fun generateInvoices(buildingId: String, period: String) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            when (val result = invoiceRepository.generateInvoices(
                InvoiceGenerateRequestDto(buildingId = buildingId, period = period)
            )) {
                is NetworkResult.Success -> {
                    val data = result.data.data
                    val genCount = data?.generated?.size ?: 0
                    val recalcCount = data?.recalculated?.size ?: 0
                    val blockedCount = data?.blocked?.size ?: 0
                    val totalOk = genCount + recalcCount
                    val msg = buildString {
                        append("Đã lập/tính toán $totalOk hóa đơn kỳ $period")
                        if (blockedCount > 0) {
                            val reasons = data?.blocked?.map { it.reasonCode }?.distinct()?.joinToString(", ").orEmpty()
                            append(". Có $blockedCount phòng bị chặn ($reasons)")
                        }
                    }
                    _actionState.value = BillingActionUiState.Success(msg)
                    loadInvoices(buildingId = buildingId, period = period)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        result.error?.message ?: "Lỗi lập hóa đơn tự động"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi không xác định")
                }
            }
        }
    }

    fun issueInvoices(invoiceIds: List<String>) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            when (val result = invoiceRepository.issueInvoices(
                InvoiceIssueRequestDto(invoiceIds = invoiceIds)
            )) {
                is NetworkResult.Success -> {
                    val count = result.data.data?.succeeded?.size ?: invoiceIds.size
                    _actionState.value = BillingActionUiState.Success(
                        "Đã phát hành thành công $count hóa đơn"
                    )
                    loadInvoices()
                }
                is NetworkResult.ApiError -> {
                    val code = result.error?.code.orEmpty()
                    val msg = when {
                        code.contains("ZERO", ignoreCase = true) ->
                            "Không thể phát hành hóa đơn có tổng tiền bằng 0đ."
                        code == "INVOICE_IDS_REQUIRED" ->
                            "Vui lòng chọn ít nhất một hóa đơn để phát hành."
                        code == "INVOICE_IDS_TOO_LARGE" ->
                            "Số lượng hóa đơn phát hành cùng lúc vượt quá giới hạn cho phép."
                        else -> result.error?.message ?: "Lỗi phát hành hóa đơn"
                    }
                    _actionState.value = BillingActionUiState.Error(msg)
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi không xác định")
                }
            }
        }
    }

    fun loadInvoiceDetail(invoiceId: String) {
        _invoiceDetailState.value = InvoiceDetailUiState.Loading
        viewModelScope.launch {
            when (val result = invoiceRepository.getInvoiceDetail(invoiceId)) {
                is NetworkResult.Success -> {
                    val detail = result.data.data
                    if (detail != null) {
                        _invoiceDetailState.value = InvoiceDetailUiState.Success(detail)
                    } else {
                        _invoiceDetailState.value = InvoiceDetailUiState.Error("Không tìm thấy thông tin hóa đơn")
                    }
                }
                is NetworkResult.ApiError -> {
                    _invoiceDetailState.value = InvoiceDetailUiState.Error(
                        result.error?.message ?: "Không thể tải chi tiết hóa đơn"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _invoiceDetailState.value = InvoiceDetailUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _invoiceDetailState.value = InvoiceDetailUiState.Error("Lỗi không xác định")
                }
            }
        }
    }

    fun cancelInvoice(invoiceId: String, reason: String) {
        val trimmedReason = reason.trim()
        if (trimmedReason.isEmpty()) {
            _actionState.value = BillingActionUiState.Error("Vui lòng nhập lý do hủy hóa đơn")
            return
        }
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            when (val result = invoiceRepository.cancelInvoice(invoiceId, trimmedReason)) {
                is NetworkResult.Success -> {
                    val status = result.data.data?.status
                    val msg = if (status.equals("pending", ignoreCase = true)) {
                        "Yêu cầu hủy hóa đơn đang được xử lý, vui lòng kiểm tra lại sau."
                    } else {
                        "Hóa đơn đã được hủy thành công"
                    }
                    _actionState.value = BillingActionUiState.Success(msg)
                    loadInvoiceDetail(invoiceId)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        result.error?.message ?: "Lỗi hủy hóa đơn"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi không xác định")
                }
            }
        }
    }

    fun loadPaymentInfo(invoiceId: String) {
        viewModelScope.launch {
            val summary = paymentRepository.getInvoicePaymentSummary(invoiceId)
            if (summary is NetworkResult.Success) {
                _paymentSummary.value = summary.data.data
            }
            val history = paymentRepository.getInvoicePaymentHistory(invoiceId)
            if (history is NetworkResult.Success) {
                _paymentHistory.value = history.data.data?.items.orEmpty()
                _historyNextCursor.value = history.data.data?.nextCursor
            }
        }
    }

    fun loadMorePaymentHistory(invoiceId: String) {
        val cursor = _historyNextCursor.value ?: return
        viewModelScope.launch {
            val history = paymentRepository.getInvoicePaymentHistory(invoiceId, cursor)
            if (history is NetworkResult.Success) {
                _paymentHistory.value = _paymentHistory.value + history.data.data?.items.orEmpty()
                _historyNextCursor.value = history.data.data?.nextCursor
            }
        }
    }

    fun recordManualReceipt(
        invoiceId: String,
        request: PaymentManualReceiptRequestDto,
        idempotencyKey: String
    ) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            when (val result = paymentRepository.recordManualReceipt(invoiceId, request, idempotencyKey)) {
                is NetworkResult.Success -> {
                    _actionState.value = BillingActionUiState.Success("Đã ghi nhận khoản thu thành công")
                    loadPaymentInfo(invoiceId)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        paymentErrorMessage(result.error?.code, result.error?.message, "Lỗi ghi nhận khoản thu")
                    )
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi không xác định")
                }
            }
        }
    }

    fun markInvoicePaid(invoiceId: String, reloadListAfter: Boolean = false) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            when (val result = invoiceRepository.markInvoicePaid(invoiceId)) {
                is NetworkResult.Success -> {
                    _actionState.value = BillingActionUiState.Success("Đã xác nhận thu đủ hóa đơn")
                    if (!reloadListAfter) {
                        loadInvoiceDetail(invoiceId)
                        loadPaymentInfo(invoiceId)
                    }
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        paymentErrorMessage(result.error?.code, result.error?.message, "Lỗi xác nhận thu đủ")
                    )
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi không xác định")
                }
            }
        }
    }

    fun loadInvoiceQr(invoiceId: String) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            when (val result = paymentRepository.getInvoicePaymentQr(invoiceId)) {
                is NetworkResult.Success -> {
                    _invoiceQr.value = result.data.data
                    _actionState.value = BillingActionUiState.Idle
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        paymentErrorMessage(result.error?.code, result.error?.message, "Không thể tạo mã QR thanh toán")
                    )
                }
                is NetworkResult.NetworkError -> _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                is NetworkResult.UnknownError -> _actionState.value = BillingActionUiState.Error("Lỗi không xác định")
            }
        }
    }

    fun clearInvoiceQr() {
        _invoiceQr.value = null
    }

    fun adjustManualReceipt(
        invoiceId: String,
        receiptId: String,
        delta: String,
        reason: String
    ) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            val key = UUID.randomUUID().toString()
            when (val result = paymentRepository.adjustManualReceipt(receiptId, delta, reason, key)) {
                is NetworkResult.Success -> {
                    _actionState.value = BillingActionUiState.Success("Đã điều chỉnh phiếu thu")
                    loadPaymentInfo(invoiceId)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        paymentErrorMessage(result.error?.code, result.error?.message, "Lỗi điều chỉnh phiếu thu")
                    )
                }
                is NetworkResult.NetworkError -> _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                is NetworkResult.UnknownError -> _actionState.value = BillingActionUiState.Error("Lỗi không xác định")
            }
        }
    }

    fun recordRefund(
        invoiceId: String,
        amount: String,
        occurredAt: String,
        reason: String
    ) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            val key = UUID.randomUUID().toString()
            when (val result = paymentRepository.recordRefund(invoiceId, amount, occurredAt, reason, key)) {
                is NetworkResult.Success -> {
                    _actionState.value = BillingActionUiState.Success("Đã ghi nhận hoàn tiền")
                    loadPaymentInfo(invoiceId)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        paymentErrorMessage(result.error?.code, result.error?.message, "Lỗi ghi nhận hoàn tiền")
                    )
                }
                is NetworkResult.NetworkError -> _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                is NetworkResult.UnknownError -> _actionState.value = BillingActionUiState.Error("Lỗi không xác định")
            }
        }
    }

    fun loadReceiptsForReview() {
        viewModelScope.launch {
            val result = paymentRepository.getReceiptsForReview()
            if (result is NetworkResult.Success) {
                _reviewReceipts.value = result.data.data?.items.orEmpty()
            }
        }
    }

    fun allocateReceipt(receiptId: String, invoiceId: String, reason: String) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            when (val result = paymentRepository.allocateReceipt(receiptId, invoiceId, reason)) {
                is NetworkResult.Success -> {
                    _actionState.value = BillingActionUiState.Success("Đã phân bổ giao dịch vào hóa đơn")
                    loadReceiptsForReview()
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        paymentErrorMessage(result.error?.code, result.error?.message, "Không thể phân bổ giao dịch")
                    )
                }
                is NetworkResult.NetworkError -> _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                is NetworkResult.UnknownError -> _actionState.value = BillingActionUiState.Error("Lỗi không xác định")
            }
        }
    }

    fun regenerateVoidedInvoice(buildingId: String, roomId: String, contractId: String, period: String) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            when (val result = invoiceRepository.generateInvoices(InvoiceGenerateRequestDto(buildingId, period))) {
                is NetworkResult.Success -> {
                    val created = result.data.data?.generated.orEmpty() + result.data.data?.recalculated.orEmpty()
                    val matched = created.firstOrNull { it.roomId == roomId || it.contractId == contractId }
                    if (matched != null) {
                        _regeneratedInvoiceId.value = matched.invoiceId
                        _actionState.value = BillingActionUiState.Success("Đã lập lại hóa đơn mới")
                    } else {
                        _actionState.value = BillingActionUiState.Error("Không có hóa đơn mới nào được tạo cho phòng này")
                    }
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        paymentErrorMessage(result.error?.code, result.error?.message, "Không thể lập lại hóa đơn")
                    )
                }
                is NetworkResult.NetworkError -> _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                is NetworkResult.UnknownError -> _actionState.value = BillingActionUiState.Error("Lỗi không xác định")
            }
        }
    }

    fun clearRegeneratedInvoiceId() {
        _regeneratedInvoiceId.value = null
    }

    fun resolveMediaUrls(mediaIds: List<String>, onResult: (List<String>) -> Unit) {
        val repo = mediaRepository ?: return onResult(emptyList())
        viewModelScope.launch {
            val urls = mediaIds.mapNotNull { id ->
                (repo.getMediaDownloadUrl(id) as? NetworkResult.Success)?.data
            }
            onResult(urls)
        }
    }

    private fun paymentErrorMessage(code: String?, message: String?, fallback: String): String = when (code) {
        "INVOICE_NOT_ISSUED" -> "Hóa đơn chưa phát hành hoặc đã thay đổi trạng thái"
        "INVOICE_PAYMENT_CLOSING" -> "Hóa đơn đang được chốt thanh toán, vui lòng thử lại sau"
        "IDEMPOTENCY_KEY_REUSED" -> "Yêu cầu đã được gửi trước đó với nội dung khác, vui lòng thử lại"
        "ACCOUNT_LOCKED" -> "Tài khoản đang bị khóa"
        "FORBIDDEN" -> "Bạn không có quyền thực hiện thao tác này"
        "INVOICE_NOT_FOUND" -> "Không tìm thấy hóa đơn"
        "DEPENDENCY_UNAVAILABLE" -> "Hệ thống thanh toán tạm thời không khả dụng"
        else -> message ?: fallback
    }

    fun clearPendingDraftInvoiceWarning() {
        _hasPendingDraftInvoiceWarning.value = false
    }

    private suspend fun checkPendingDraftInvoices(buildingId: String?, period: String) {
        if (buildingId.isNullOrBlank()) return
        val res = invoiceRepository.getInvoices(
            buildingId = buildingId,
            period = period,
            status = "pending",
            pageSize = 1
        )
        if (res is NetworkResult.Success && res.data.data.isNotEmpty()) {
            _hasPendingDraftInvoiceWarning.value = true
        }
    }

    fun updateExistingReadings(
        updates: List<Pair<String, String>>,
        buildingId: String?,
        period: String
    ) {
        if (updates.isEmpty()) return
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            var successCount = 0
            var lastError: String? = null
            for ((readingId, currentReading) in updates) {
                when (val res = meterRepository.updateMeterReading(readingId, currentReading = currentReading)) {
                    is NetworkResult.Success -> successCount++
                    is NetworkResult.ApiError -> lastError = res.error?.message ?: "Cập nhật chỉ số thất bại"
                    is NetworkResult.NetworkError -> lastError = "Lỗi kết nối mạng"
                    is NetworkResult.UnknownError -> lastError = "Đã xảy ra lỗi khi cập nhật chỉ số"
                }
            }
            if (successCount > 0) {
                checkPendingDraftInvoices(buildingId, period)
                loadMeterReadings(period = period)
                _actionState.value = BillingActionUiState.Success("Đã cập nhật $successCount chỉ số!")
            } else {
                _actionState.value = BillingActionUiState.Error(lastError ?: "Không thể cập nhật chỉ số")
            }
        }
    }

    fun saveDetailedMeterReading(
        roomId: String,
        type: String,
        period: String,
        currentReading: String,
        previousReading: String?,
        isBaseline: Boolean,
        photoBytes: ByteArray?,
        photoFileName: String?,
        photoContentType: String?,
        existingReadingId: String? = null,
        buildingId: String? = null
    ) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            if (!existingReadingId.isNullOrBlank() && !isBaseline) {
                var uploadedMediaId: String? = null
                if (photoBytes != null && photoBytes.isNotEmpty() && mediaRepository != null) {
                    val uploadRes = mediaRepository.uploadMedia(
                        ownerType = "meter_reading",
                        ownerId = existingReadingId,
                        purpose = "meter_reading_evidence",
                        fileBytes = photoBytes,
                        fileName = photoFileName ?: "meter_${System.currentTimeMillis()}.jpg",
                        contentType = photoContentType ?: "image/jpeg"
                    )
                    if (uploadRes is NetworkResult.Success) {
                        uploadedMediaId = uploadRes.data.id
                    }
                }
                when (val result = meterRepository.updateMeterReading(
                    meterReadingId = existingReadingId,
                    currentReading = currentReading,
                    evidenceMediaId = uploadedMediaId
                )) {
                    is NetworkResult.Success -> {
                        checkPendingDraftInvoices(buildingId, period)
                        _actionState.value = BillingActionUiState.Success(
                            "Đã cập nhật chỉ số ${if (type == "electricity") "điện" else "nước"} thành công!"
                        )
                        loadMeterReadings(period = period)
                    }
                    is NetworkResult.ApiError -> {
                        _actionState.value = BillingActionUiState.Error(
                            mapMeterErrorMessage(
                                result.error?.code,
                                result.error?.message,
                                "Cập nhật chỉ số thất bại"
                            )
                        )
                    }
                    is NetworkResult.NetworkError -> {
                        _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                    }
                    is NetworkResult.UnknownError -> {
                        _actionState.value = BillingActionUiState.Error("Đã xảy ra lỗi khi cập nhật chỉ số")
                    }
                }
                return@launch
            }

            val createReq = MeterReadingCreateRequestDto(
                roomId = roomId,
                type = type,
                period = period,
                currentReading = currentReading,
                previousReading = previousReading,
                isBaseline = isBaseline
            )
            when (val result = meterRepository.createMeterReading(createReq)) {
                is NetworkResult.Success -> {
                    val reading = result.data.data
                    if (reading != null && photoBytes != null && photoBytes.isNotEmpty() && mediaRepository != null) {
                        val uploadRes = mediaRepository.uploadMedia(
                            ownerType = "meter_reading",
                            ownerId = reading.id,
                            purpose = "meter_reading_evidence",
                            fileBytes = photoBytes,
                            fileName = photoFileName ?: "meter_${System.currentTimeMillis()}.jpg",
                            contentType = photoContentType ?: "image/jpeg"
                        )
                        if (uploadRes is NetworkResult.Success) {
                            meterRepository.attachEvidence(reading.id, listOf(uploadRes.data.id))
                        }
                    }
                    _actionState.value = BillingActionUiState.Success("Đã lưu chỉ số ${if (type == "electricity") "điện" else "nước"} thành công!")
                    loadMeterReadings(period = period)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        mapMeterErrorMessage(
                            result.error?.code,
                            result.error?.message,
                            "Lưu chỉ số thất bại"
                        )
                    )
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = BillingActionUiState.Error("Đã xảy ra lỗi khi lưu chỉ số")
                }
            }
        }
    }

    fun updatePendingInvoiceExtras(
        invoiceId: String,
        otherFees: List<InvoiceOtherFeeItemDto>?,
        note: String?
    ) {
        _actionState.value = BillingActionUiState.Loading
        viewModelScope.launch {
            when (val result = invoiceRepository.updatePendingInvoiceExtras(invoiceId, otherFees, note)) {
                is NetworkResult.Success -> {
                    _actionState.value = BillingActionUiState.Success("Đã cập nhật phí khác & ghi chú hóa đơn!")
                    loadInvoiceDetail(invoiceId)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = BillingActionUiState.Error(
                        result.error?.message ?: "Cập nhật hóa đơn thất bại"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = BillingActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = BillingActionUiState.Error("Đã xảy ra lỗi khi cập nhật hóa đơn")
                }
            }
        }
    }

    fun resetActionState() {
        _actionState.value = BillingActionUiState.Idle
    }

    private fun mapMeterErrorMessage(code: String?, fallbackMsg: String?, defaultMsg: String): String {
        return when (code.orEmpty()) {
            "BASELINE_REQUIRED" ->
                "Phòng chưa có chỉ số đầu kỳ (bàn giao). Vui lòng tích \"Chỉ số bàn giao / Thay đồng hồ mới\" cho lần nhập đầu tiên."
            "CURRENT_READING_INVALID" ->
                "Chỉ số mới không hợp lệ (không được nhỏ hơn chỉ số cũ)."
            "DUPLICATE_METER_READING" ->
                "Phòng này đã có chỉ số trong kỳ đang chọn."
            "PERIOD_ALREADY_INVOICED" ->
                "Kỳ này đã lập hóa đơn nên không thể thay đổi chỉ số."
            "FORBIDDEN", "ACCOUNT_LOCKED" ->
                "Tài khoản không có quyền thực hiện thao tác này."
            else -> fallbackMsg?.takeIf { it.isNotBlank() } ?: defaultMsg
        }
    }

    fun resetBulkMeterState() {
        _bulkMeterState.value = BulkMeterUiState.Idle
    }
}
