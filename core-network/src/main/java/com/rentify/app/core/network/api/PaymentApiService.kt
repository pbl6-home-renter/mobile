package com.rentify.app.core.network.api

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
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface PaymentApiService {

    @GET("payments/receiving-account")
    suspend fun getReceivingAccount(): Response<ApiSingleResponse<PaymentReceivingAccountDto>>

    @PUT("payments/receiving-account")
    suspend fun saveReceivingAccount(
        @Body request: PaymentReceivingAccountRequestDto
    ): Response<ApiSingleResponse<PaymentReceivingAccountDto>>

    @POST("payments/invoices/{invoiceId}/manual-receipts")
    suspend fun recordManualReceipt(
        @Path("invoiceId") invoiceId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: PaymentManualReceiptRequestDto
    ): Response<ApiSingleResponse<PaymentReceiptResponseDto>>

    @GET("payments/invoices/{invoiceId}/summary")
    suspend fun getInvoicePaymentSummary(
        @Path("invoiceId") invoiceId: String
    ): Response<ApiSingleResponse<PaymentSummaryDto>>

    @GET("payments/invoices/{invoiceId}/history")
    suspend fun getInvoicePaymentHistory(
        @Path("invoiceId") invoiceId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20
    ): Response<ApiSingleResponse<PaymentHistoryPageDto>>

    @GET("payments/invoices/{invoiceId}/qr")
    suspend fun getInvoicePaymentQr(
        @Path("invoiceId") invoiceId: String
    ): Response<ApiSingleResponse<InvoicePaymentQrResponseDto>>

    @POST("payments/manual-receipts/{receiptId}/adjustments")
    suspend fun adjustManualReceipt(
        @Path("receiptId") receiptId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: PaymentManualReceiptAdjustmentRequestDto
    ): Response<ApiSingleResponse<PaymentHistoryItemDto>>

    @POST("payments/invoices/{invoiceId}/refunds")
    suspend fun recordRefund(
        @Path("invoiceId") invoiceId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: PaymentRefundRequestDto
    ): Response<ApiSingleResponse<PaymentHistoryItemDto>>

    @GET("payments/receipts/review")
    suspend fun getReceiptsForReview(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20
    ): Response<ApiSingleResponse<PaymentReviewPageDto>>

    @POST("payments/receipts/{receiptId}/allocations")
    suspend fun allocateReceipt(
        @Path("receiptId") receiptId: String,
        @Body request: PaymentReceiptAllocationRequestDto
    ): Response<ApiSingleResponse<PaymentReceiptResponseDto>>
}
