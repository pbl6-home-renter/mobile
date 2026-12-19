package com.rentify.app.tenant.data.repository

import com.rentify.app.core.data.repository.BaseRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.InvoiceApiService
import com.rentify.app.core.network.dto.ApiListResponse
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.invoice.InvoiceDetailResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceMyListResponseDto

class TenantInvoiceRepositoryImpl(
    private val invoiceApiService: InvoiceApiService
) : BaseRepository(), TenantInvoiceRepository {

    override suspend fun getMyInvoices(
        status: String?,
        period: String?,
        contractId: String?,
        pageNo: Int,
        pageSize: Int
    ): NetworkResult<ApiListResponse<InvoiceMyListResponseDto>> {
        return safeApiCall {
            invoiceApiService.getMyInvoices(
                period = period,
                contractId = contractId,
                pageNo = pageNo,
                pageSize = pageSize
            )
        }
    }

    override suspend fun getInvoiceDetail(
        invoiceId: String
    ): NetworkResult<ApiSingleResponse<InvoiceDetailResponseDto>> {
        return safeApiCall {
            invoiceApiService.getInvoiceDetail(invoiceId)
        }
    }
}

