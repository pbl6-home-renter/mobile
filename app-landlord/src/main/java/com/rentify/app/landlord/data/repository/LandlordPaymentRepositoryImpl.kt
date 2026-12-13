package com.rentify.app.landlord.data.repository

import com.rentify.app.core.data.repository.BaseRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.PaymentApiService
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.payment.InvoicePaymentQrResponseDto
import com.rentify.app.core.network.dto.payment.PaymentHistoryItemDto
import com.rentify.app.core.network.dto.payment.PaymentHistoryPageDto
import com.rentify.app.core.network.dto.payment.PaymentManualReceiptAdjustmentRequestDto
import com.rentify.app.core.network.dto.payment.PaymentManualReceiptRequestDto
import com.rentify.app.core.network.dto.payment.PaymentReceiptAllocationRequestDto
import com.rentify.app.core.network.dto.payment.PaymentReceiptResponseDto
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountDto
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountRequestDto
import com.rentify.app.core.network.dto.payment.PaymentRefundRequestDto
import com.rentify.app.core.network.dto.payment.PaymentReviewPageDto
import com.rentify.app.core.network.dto.payment.PaymentSummaryDto

class LandlordPaymentRepositoryImpl(
    private val paymentApiService: PaymentApiService
) : BaseRepository(), LandlordPaymentRepository {

    override suspend fun getReceivingAccount(): NetworkResult<ApiSingleResponse<PaymentReceivingAccountDto>> {
        return safeApiCall { paymentApiService.getReceivingAccount() }
    }

    override suspend fun saveReceivingAccount(
        bankCode: String,
        accountNumber: String
    ): NetworkResult<ApiSingleResponse<PaymentReceivingAccountDto>> {
        return safeApiCall {
            paymentApiService.saveReceivingAccount(
                PaymentReceivingAccountRequestDto(bankCode = bankCode, accountNumber = accountNumber)
            )
        }
    }

    override suspend fun recordManualReceipt(
        invoiceId: String,
        request: PaymentManualReceiptRequestDto,
        idempotencyKey: String
    ): NetworkResult<ApiSingleResponse<PaymentReceiptResponseDto>> {
        return safeApiCall { paymentApiService.recordManualReceipt(invoiceId, idempotencyKey, request) }
    }

    override suspend fun getInvoicePaymentSummary(
        invoiceId: String
    ): NetworkResult<ApiSingleResponse<PaymentSummaryDto>> {
        return safeApiCall { paymentApiService.getInvoicePaymentSummary(invoiceId) }
    }

    override suspend fun getInvoicePaymentHistory(
        invoiceId: String,
        cursor: String?
    ): NetworkResult<ApiSingleResponse<PaymentHistoryPageDto>> {
        return safeApiCall { paymentApiService.getInvoicePaymentHistory(invoiceId, cursor) }
    }

    override suspend fun getInvoicePaymentQr(
        invoiceId: String
    ): NetworkResult<ApiSingleResponse<InvoicePaymentQrResponseDto>> {
        return safeApiCall { paymentApiService.getInvoicePaymentQr(invoiceId) }
    }

    override suspend fun adjustManualReceipt(
        receiptId: String,
        delta: String,
        reason: String,
        idempotencyKey: String
    ): NetworkResult<ApiSingleResponse<PaymentHistoryItemDto>> {
        return safeApiCall {
            paymentApiService.adjustManualReceipt(
                receiptId = receiptId,
                idempotencyKey = idempotencyKey,
                request = PaymentManualReceiptAdjustmentRequestDto(delta = delta, reason = reason)
            )
        }
    }

    override suspend fun recordRefund(
        invoiceId: String,
        amount: String,
        occurredAt: String,
        reason: String,
        idempotencyKey: String
    ): NetworkResult<ApiSingleResponse<PaymentHistoryItemDto>> {
        return safeApiCall {
            paymentApiService.recordRefund(
                invoiceId = invoiceId,
                idempotencyKey = idempotencyKey,
                request = PaymentRefundRequestDto(amount = amount, occurredAt = occurredAt, reason = reason)
            )
        }
    }

    override suspend fun getReceiptsForReview(
        cursor: String?
    ): NetworkResult<ApiSingleResponse<PaymentReviewPageDto>> {
        return safeApiCall { paymentApiService.getReceiptsForReview(cursor = cursor) }
    }

    override suspend fun allocateReceipt(
        receiptId: String,
        invoiceId: String,
        reason: String
    ): NetworkResult<ApiSingleResponse<PaymentReceiptResponseDto>> {
        return safeApiCall {
            paymentApiService.allocateReceipt(
                receiptId = receiptId,
                request = PaymentReceiptAllocationRequestDto(invoiceId = invoiceId, reason = reason)
            )
        }
    }
}
