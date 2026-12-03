package com.rentify.app.landlord.data.repository

import com.rentify.app.core.data.repository.BaseRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.ContractApiService
import com.rentify.app.core.network.dto.ApiListResponse
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.contract.ContractTenantDetailDto
import com.rentify.app.core.network.dto.contract.ContractTenantListItemDto

class LandlordTenantRepositoryImpl(
    private val contractApiService: ContractApiService
) : BaseRepository(), LandlordTenantRepository {

    override suspend fun getTenants(
        scope: String,
        pageNo: Int,
        pageSize: Int
    ): NetworkResult<ApiListResponse<ContractTenantListItemDto>> {
        return safeApiCall {
            contractApiService.getContractTenants(scope = scope, pageNo = pageNo, pageSize = pageSize)
        }
    }

    override suspend fun getTenantDetail(
        contractMemberId: String
    ): NetworkResult<ApiSingleResponse<ContractTenantDetailDto>> {
        return safeApiCall {
            contractApiService.getContractTenantDetail(contractMemberId)
        }
    }
}
