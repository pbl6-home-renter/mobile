package com.rentify.app.landlord.data.repository

import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.ApiListResponse
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.contract.ContractTenantDetailDto
import com.rentify.app.core.network.dto.contract.ContractTenantListItemDto

interface LandlordTenantRepository {
    suspend fun getTenants(
        scope: String,
        pageNo: Int = 1,
        pageSize: Int = 100
    ): NetworkResult<ApiListResponse<ContractTenantListItemDto>>

    suspend fun getTenantDetail(
        contractMemberId: String
    ): NetworkResult<ApiSingleResponse<ContractTenantDetailDto>>
}
