package com.rentify.app.tenant.data.repository

import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.payment.InvoicePaymentQrResponseDto
import com.rentify.app.core.network.dto.payment.PaymentHistoryPageDto
import com.rentify.app.core.network.dto.payment.PaymentSummaryDto

interface TenantPaymentRepository {
    suspend fun getInvoicePaymentQr(invoiceId: String): NetworkResult<ApiSingleResponse<InvoicePaymentQrResponseDto>>
    suspend fun getInvoicePaymentSummary(invoiceId: String): NetworkResult<ApiSingleResponse<PaymentSummaryDto>>
    suspend fun getInvoicePaymentHistory(
        invoiceId: String,
        cursor: String? = null
    ): NetworkResult<ApiSingleResponse<PaymentHistoryPageDto>>
}
