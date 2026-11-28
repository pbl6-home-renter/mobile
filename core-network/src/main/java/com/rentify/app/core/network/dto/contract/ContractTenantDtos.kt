package com.rentify.app.core.network.dto.contract

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ContractTenantListItemDto(
    @field:Json(name = "contractMemberId") val contractMemberId: String,
    @field:Json(name = "tenantName") val tenantName: String? = null,
    @field:Json(name = "isLinked") val isLinked: Boolean = false,
    @field:Json(name = "scope") val scope: String = "current",
    @field:Json(name = "contractCount") val contractCount: Int = 1
)

@JsonClass(generateAdapter = true)
data class ContractTenantMembershipDto(
    @field:Json(name = "contractMemberId") val contractMemberId: String,
    @field:Json(name = "contractId") val contractId: String,
    @field:Json(name = "roomId") val roomId: String,
    @field:Json(name = "contractStatus") val contractStatus: String = "active",
    @field:Json(name = "joinedAt") val joinedAt: String = "",
    @field:Json(name = "leftAt") val leftAt: String? = null,
    @field:Json(name = "isCurrent") val isCurrent: Boolean = false,
    @field:Json(name = "tenantName") val tenantName: String? = null,
    @field:Json(name = "tenantPhone") val tenantPhone: String? = null
)

@JsonClass(generateAdapter = true)
data class ContractTenantDetailDto(
    @field:Json(name = "contractMemberId") val contractMemberId: String,
    @field:Json(name = "tenantName") val tenantName: String? = null,
    @field:Json(name = "isLinked") val isLinked: Boolean = false,
    @field:Json(name = "scope") val scope: String = "current",
    @field:Json(name = "contractCount") val contractCount: Int = 1,
    @field:Json(name = "memberships") val memberships: List<ContractTenantMembershipDto> = emptyList()
)
