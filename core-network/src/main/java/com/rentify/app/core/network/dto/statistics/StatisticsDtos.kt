package com.rentify.app.core.network.dto.statistics

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class RevenueStatisticsResponseDto(
    @field:Json(name = "from") val from: String = "",
    @field:Json(name = "to") val to: String = "",
    @field:Json(name = "buildingId") val buildingId: String? = null,
    @field:Json(name = "debtPeriod") val debtPeriod: String = "",
    @field:Json(name = "collectionUnavailable") val collectionUnavailable: Boolean = false,
    @field:Json(name = "periods") val periods: List<RevenuePeriodResponseDto> = emptyList(),
    @field:Json(name = "debts") val debts: RevenueDebtPageResponseDto? = null
)

@JsonClass(generateAdapter = true)
data class RevenuePeriodResponseDto(
    @field:Json(name = "period") val period: String = "",
    @field:Json(name = "issuedTotal") val issuedTotal: String = "0",
    @field:Json(name = "invoiceCount") val invoiceCount: Int = 0,
    @field:Json(name = "collectedAmount") val collectedAmount: String? = null,
    @field:Json(name = "refundedAmount") val refundedAmount: String? = null,
    @field:Json(name = "netCollectedAmount") val netCollectedAmount: String? = null,
    @field:Json(name = "outstandingAmount") val outstandingAmount: String? = null,
    @field:Json(name = "excessAmount") val excessAmount: String? = null,
    @field:Json(name = "unpaidCount") val unpaidCount: Int? = null,
    @field:Json(name = "partialCount") val partialCount: Int? = null,
    @field:Json(name = "paidCount") val paidCount: Int? = null,
    @field:Json(name = "overpaidCount") val overpaidCount: Int? = null
)

@JsonClass(generateAdapter = true)
data class RevenueDebtPageResponseDto(
    @field:Json(name = "items") val items: List<RevenueDebtResponseDto> = emptyList(),
    @field:Json(name = "pagination") val pagination: RevenueDebtPaginationDto? = null
)

@JsonClass(generateAdapter = true)
data class RevenueDebtResponseDto(
    @field:Json(name = "invoiceId") val invoiceId: String,
    @field:Json(name = "buildingId") val buildingId: String,
    @field:Json(name = "roomId") val roomId: String,
    @field:Json(name = "invoiceCode") val invoiceCode: String = "",
    @field:Json(name = "buildingName") val buildingName: String = "",
    @field:Json(name = "roomName") val roomName: String = "",
    @field:Json(name = "period") val period: String = "",
    @field:Json(name = "totalAmount") val totalAmount: String = "0",
    @field:Json(name = "collectedAmount") val collectedAmount: String = "0",
    @field:Json(name = "outstandingAmount") val outstandingAmount: String = "0"
)

@JsonClass(generateAdapter = true)
data class RevenueDebtPaginationDto(
    @field:Json(name = "type") val type: String = "offset",
    @field:Json(name = "pageNo") val pageNo: Int = 1,
    @field:Json(name = "pageSize") val pageSize: Int = 20,
    @field:Json(name = "totalItems") val totalItems: Int = 0,
    @field:Json(name = "totalPages") val totalPages: Int = 0,
    @field:Json(name = "hasNextPage") val hasNextPage: Boolean = false,
    @field:Json(name = "hasPreviousPage") val hasPreviousPage: Boolean = false
)
