package com.rentify.app.landlord.data.repository

import com.rentify.app.core.data.repository.BaseRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.InvoiceApiService
import com.rentify.app.core.network.dto.ApiErrorResponse
import com.rentify.app.core.network.dto.ApiListResponse
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.invoice.InvoiceCancelOutcomeDto
import com.rentify.app.core.network.dto.invoice.InvoiceCancelRequestDto
import com.rentify.app.core.network.dto.invoice.InvoiceDetailResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceGenerateRequestDto
import com.rentify.app.core.network.dto.invoice.InvoiceGenerateResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceIssueRequestDto
import com.rentify.app.core.network.dto.invoice.InvoiceIssueResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceListResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceOtherFeeItemDto
import com.rentify.app.core.network.dto.invoice.InvoiceUpdateExtrasRequestDto
import kotlinx.coroutines.delay
import java.util.UUID

class LandlordInvoiceRepositoryImpl(
    private val invoiceApiService: InvoiceApiService
) : BaseRepository(), LandlordInvoiceRepository {

    override suspend fun getInvoices(
        status: String?,
        roomId: String?,
        buildingId: String?,
        period: String?,
        sort: String?,
        order: String?,
        pageNo: Int,
        pageSize: Int
    ): NetworkResult<ApiListResponse<InvoiceListResponseDto>> {
        return safeApiCall {
            invoiceApiService.getLandlordInvoices(
                status = status,
                roomId = roomId,
                buildingId = buildingId,
                period = period,
                sort = sort,
                order = order,
                pageNo = pageNo,
                pageSize = pageSize
            )
        }
    }

    override suspend fun generateInvoices(
        request: InvoiceGenerateRequestDto
    ): NetworkResult<ApiSingleResponse<InvoiceGenerateResponseDto>> {
        return safeApiCall {
            invoiceApiService.generateInvoices(request)
        }
    }

    override suspend fun issueInvoices(
        request: InvoiceIssueRequestDto,
        idempotencyKey: String?
    ): NetworkResult<ApiSingleResponse<InvoiceIssueResponseDto>> {
        val key = idempotencyKey ?: UUID.randomUUID().toString()
        return safeApiCall {
            invoiceApiService.issueInvoices(key, request)
        }
    }

    override suspend fun getInvoiceDetail(
        invoiceId: String
    ): NetworkResult<ApiSingleResponse<InvoiceDetailResponseDto>> {
        return safeApiCall {
            invoiceApiService.getInvoiceDetail(invoiceId)
        }
    }

    override suspend fun updatePendingInvoiceExtras(
        invoiceId: String,
        otherFees: List<InvoiceOtherFeeItemDto>?,
        note: String?
    ): NetworkResult<ApiSingleResponse<InvoiceDetailResponseDto>> {
        return safeApiCall {
            invoiceApiService.updatePendingInvoiceExtras(
                invoiceId = invoiceId,
                request = InvoiceUpdateExtrasRequestDto(otherFees = otherFees, note = note)
            )
        }
    }

    override suspend fun cancelInvoice(
        invoiceId: String,
        reason: String,
        idempotencyKey: String?
    ): NetworkResult<ApiSingleResponse<InvoiceCancelOutcomeDto>> {
        val key = idempotencyKey ?: UUID.randomUUID().toString()
        val initialResult = safeApiCall {
            invoiceApiService.cancelInvoice(
                idempotencyKey = key,
                invoiceId = invoiceId,
                request = InvoiceCancelRequestDto(reason = reason.trim())
            )
        }
        if (initialResult !is NetworkResult.Success) {
            return initialResult
        }

        val outcome = initialResult.data.data
        val requestId = outcome?.requestId
        if (requestId.isNullOrBlank()) {
            return initialResult
        }

        repeat(6) {
            delay(800)
            val pollResult = safeApiCall {
                invoiceApiService.getCancelRequestStatus(invoiceId, requestId)
            }
            if (pollResult is NetworkResult.Success) {
                val op = pollResult.data.data
                when (op?.status?.lowercase()) {
                    "succeeded" -> {
                        return NetworkResult.Success(
                            ApiSingleResponse(
                                statusCode = 200,
                                code = "INVOICE_CANCELLED",
                                data = InvoiceCancelOutcomeDto(
                                    id = invoiceId,
                                    invoiceStatus = op.invoiceStatus,
                                    requestId = op.requestId,
                                    status = op.status
                                )
                            )
                        )
                    }
                    "failed" -> {
                        val failureCode = op.failureCode ?: "INVOICE_CANCEL_FAILED"
                        return NetworkResult.ApiError(
                            409,
                            ApiErrorResponse(
                                statusCode = 409,
                                code = failureCode,
                                message = "Không thể hủy hóa đơn ($failureCode)"
                            )
                        )
                    }
                }
            }
        }
        return initialResult
    }

    override suspend fun markInvoicePaid(invoiceId: String): NetworkResult<ApiSingleResponse<InvoiceDetailResponseDto>> {
        return safeApiCall { invoiceApiService.markInvoicePaid(invoiceId) }
    }
}

