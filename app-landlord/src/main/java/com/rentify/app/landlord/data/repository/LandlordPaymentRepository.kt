package com.rentify.app.landlord.data.repository

import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.payment.InvoicePaymentQrResponseDto
import com.rentify.app.core.network.dto.payment.PaymentHistoryItemDto
import com.rentify.app.core.network.dto.payment.PaymentHistoryPageDto
import com.rentify.app.core.network.dto.payment.PaymentManualReceiptRequestDto
import com.rentify.app.core.network.dto.payment.PaymentReceiptResponseDto
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountDto
import com.rentify.app.core.network.dto.payment.PaymentReviewPageDto
import com.rentify.app.core.network.dto.payment.PaymentSummaryDto

interface LandlordPaymentRepository {
    suspend fun getReceivingAccount(): NetworkResult<ApiSingleResponse<PaymentReceivingAccountDto>>
    suspend fun saveReceivingAccount(
        bankCode: String,
        accountNumber: String
    ): NetworkResult<ApiSingleResponse<PaymentReceivingAccountDto>>

    suspend fun recordManualReceipt(
        invoiceId: String,
        request: PaymentManualReceiptRequestDto,
        idempotencyKey: String
    ): NetworkResult<ApiSingleResponse<PaymentReceiptResponseDto>>

    suspend fun getInvoicePaymentSummary(invoiceId: String): NetworkResult<ApiSingleResponse<PaymentSummaryDto>>

    suspend fun getInvoicePaymentHistory(
        invoiceId: String,
        cursor: String? = null
    ): NetworkResult<ApiSingleResponse<PaymentHistoryPageDto>>

    suspend fun getInvoicePaymentQr(invoiceId: String): NetworkResult<ApiSingleResponse<InvoicePaymentQrResponseDto>>

    suspend fun adjustManualReceipt(
        receiptId: String,
        delta: String,
        reason: String,
        idempotencyKey: String
    ): NetworkResult<ApiSingleResponse<PaymentHistoryItemDto>>

    suspend fun recordRefund(
        invoiceId: String,
        amount: String,
        occurredAt: String,
        reason: String,
        idempotencyKey: String
    ): NetworkResult<ApiSingleResponse<PaymentHistoryItemDto>>

    suspend fun getReceiptsForReview(cursor: String? = null): NetworkResult<ApiSingleResponse<PaymentReviewPageDto>>

    suspend fun allocateReceipt(
        receiptId: String,
        invoiceId: String,
        reason: String
    ): NetworkResult<ApiSingleResponse<PaymentReceiptResponseDto>>
}
