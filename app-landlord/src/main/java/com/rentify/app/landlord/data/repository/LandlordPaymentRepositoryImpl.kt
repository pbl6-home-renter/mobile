package com.rentify.app.landlord.data.repository

import com.rentify.app.core.data.repository.BaseRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.PaymentApiService
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.payment.PaymentHistoryPageDto
import com.rentify.app.core.network.dto.payment.PaymentManualReceiptRequestDto
import com.rentify.app.core.network.dto.payment.PaymentReceiptResponseDto
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountDto
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountRequestDto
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
}
