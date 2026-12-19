package com.rentify.app.core.network.api

import com.rentify.app.core.network.dto.ApiListResponse
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.contract.ContractActivateRequestDto
import com.rentify.app.core.network.dto.contract.ContractApplyTemplateRequestDto
import com.rentify.app.core.network.dto.contract.ContractCompleteCheckoutRequestDto
import com.rentify.app.core.network.dto.contract.ContractCreateRequestDto
import com.rentify.app.core.network.dto.contract.ContractDetailResponseDto
import com.rentify.app.core.network.dto.contract.ContractListResponseDto
import com.rentify.app.core.network.dto.contract.ContractMemberAddRequestDto
import com.rentify.app.core.network.dto.contract.ContractMemberLeaveRequestDto
import com.rentify.app.core.network.dto.contract.ContractMemberLeaveResponseDto
import com.rentify.app.core.network.dto.contract.ContractMemberListResponseDto
import com.rentify.app.core.network.dto.contract.ContractMyListResponseDto
import com.rentify.app.core.network.dto.contract.ContractTemplateItemDto
import com.rentify.app.core.network.dto.contract.ContractTenantDetailDto
import com.rentify.app.core.network.dto.contract.ContractTenantListItemDto
import com.rentify.app.core.network.dto.contract.ContractUpdateRequestDto
import com.rentify.app.core.network.dto.contract.DepositSettlementRequestDto
import com.rentify.app.core.network.dto.contract.DepositSettlementResponseDto
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

interface ContractApiService {

    @GET("me/contracts")
    suspend fun getMyContracts(
        @Query("filter[status]") status: String? = null,
        @Query("filter[roomId]") roomId: String? = null,
        @Query("pageNo") pageNo: Int = 1,
        @Query("pageSize") pageSize: Int = 20,
        @Query("format") format: String = "json"
    ): Response<ApiListResponse<ContractMyListResponseDto>>

    @GET("contracts")
    suspend fun getContracts(
        @Query("filter[status]") status: String? = null,
        @Query("filter[roomId]") roomId: String? = null,
        @Query("filter[buildingId]") buildingId: String? = null,
        @Query("filter[tenantId]") tenantId: String? = null,
        @Query("sort") sort: String? = "createdAt",
        @Query("order") order: String? = "desc",
        @Query("pageNo") pageNo: Int = 1,
        @Query("pageSize") pageSize: Int = 50,
        @Query("format") format: String = "json"
    ): Response<ApiListResponse<ContractListResponseDto>>

    @GET("contracts/tenants")
    suspend fun getContractTenants(
        @Query("filter[scope]") scope: String? = null,
        @Query("sort") sort: String = "tenantName",
        @Query("order") order: String = "asc",
        @Query("pageNo") pageNo: Int = 1,
        @Query("pageSize") pageSize: Int = 100
    ): Response<ApiListResponse<ContractTenantListItemDto>>

    @GET("contracts/tenants/{contractMemberId}")
    suspend fun getContractTenantDetail(
        @Path("contractMemberId") contractMemberId: String
    ): Response<ApiSingleResponse<ContractTenantDetailDto>>

    @POST("contracts")
    suspend fun createContract(
        @Body request: ContractCreateRequestDto
    ): Response<ApiSingleResponse<ContractDetailResponseDto>>

    @GET("contracts/{contractId}")
    suspend fun getContractDetail(
        @Path("contractId") contractId: String
    ): Response<ApiSingleResponse<ContractDetailResponseDto>>

    @PATCH("contracts/{contractId}")
    suspend fun updateContract(
        @Path("contractId") contractId: String,
        @Body request: ContractUpdateRequestDto
    ): Response<ApiSingleResponse<ContractDetailResponseDto>>

    @GET("contract-templates")
    suspend fun getContractTemplates(
        @Query("pageNo") pageNo: Int = 1,
        @Query("pageSize") pageSize: Int = 50
    ): Response<ApiListResponse<ContractTemplateItemDto>>

    @PUT("contracts/{contractId}/apply-template")
    suspend fun applyContractTemplate(
        @Path("contractId") contractId: String,
        @Body request: ContractApplyTemplateRequestDto
    ): Response<ApiSingleResponse<ContractDetailResponseDto>>

    @Streaming
    @POST("contracts/{contractId}/generate-draft-document")
    suspend fun generateDraftDocument(
        @Path("contractId") contractId: String
    ): Response<ResponseBody>

    @POST("contracts/{contractId}/activate-contract")
    suspend fun activateContract(
        @Path("contractId") contractId: String,
        @Body request: ContractActivateRequestDto
    ): Response<ApiSingleResponse<ContractDetailResponseDto>>

    @POST("contracts/{contractId}/complete-checkout")
    suspend fun completeCheckout(
        @Path("contractId") contractId: String,
        @Body request: ContractCompleteCheckoutRequestDto
    ): Response<ApiSingleResponse<ContractDetailResponseDto>>

    @POST("contracts/{contractId}/deposit-settlement")
    suspend fun depositSettlement(
        @Path("contractId") contractId: String,
        @Body request: DepositSettlementRequestDto
    ): Response<ApiSingleResponse<DepositSettlementResponseDto>>

    @GET("contract-members")
    suspend fun getContractMembers(
        @Query("filter[contractId]") contractId: String? = null,
        @Query("pageNo") pageNo: Int = 1,
        @Query("pageSize") pageSize: Int = 50,
        @Query("format") format: String = "json"
    ): Response<ApiListResponse<ContractMemberListResponseDto>>

    @POST("contract-members")
    suspend fun addContractMember(
        @Body request: ContractMemberAddRequestDto
    ): Response<ApiSingleResponse<ContractMemberListResponseDto>>

    @POST("contract-members/{tenantId}/leave-contract")
    suspend fun leaveContract(
        @Path("tenantId") tenantId: String,
        @Body request: ContractMemberLeaveRequestDto
    ): Response<ApiSingleResponse<ContractMemberLeaveResponseDto>>
}
