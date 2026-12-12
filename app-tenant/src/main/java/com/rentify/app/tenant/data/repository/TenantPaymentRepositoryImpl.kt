package com.rentify.app.tenant.data.repository

import com.rentify.app.core.data.repository.BaseRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.PaymentApiService
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.payment.InvoicePaymentQrResponseDto
import com.rentify.app.core.network.dto.payment.PaymentHistoryPageDto
import com.rentify.app.core.network.dto.payment.PaymentSummaryDto

class TenantPaymentRepositoryImpl(
    private val paymentApiService: PaymentApiService
) : BaseRepository(), TenantPaymentRepository {

    override suspend fun getInvoicePaymentQr(
        invoiceId: String
    ): NetworkResult<ApiSingleResponse<InvoicePaymentQrResponseDto>> {
        return safeApiCall { paymentApiService.getInvoicePaymentQr(invoiceId) }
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
