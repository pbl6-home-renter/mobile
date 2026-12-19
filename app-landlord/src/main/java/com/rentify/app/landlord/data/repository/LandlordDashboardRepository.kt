package com.rentify.app.landlord.data.repository

import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceListResponseDto
import com.rentify.app.core.network.dto.issue.IssueReportListResponseDto
import com.rentify.app.core.network.dto.statistics.RevenueStatisticsResponseDto

data class LandlordDashboardMetrics(
    val totalBuildings: Int,
    val pendingApprovalBuildings: Int,
    val totalRooms: Int,
    val occupancyRate: String,
    val activeContracts: Int,
    val recentIssues: List<IssueReportListResponseDto>?,
    val recentInvoices: List<InvoiceListResponseDto>?,
    val buildings: List<BuildingMyListResponseDto> = emptyList(),
    val hasUnreadNotifications: Boolean = false,
    val unreadUnlockNotificationId: String? = null
)

interface LandlordDashboardRepository {
    suspend fun getCachedDashboard(): LandlordDashboardMetrics?
    suspend fun getDashboard(): NetworkResult<LandlordDashboardMetrics>
    suspend fun getRevenueStatistics(
        period: String,
        buildingId: String? = null,
        debtPageSize: Int = 5
    ): NetworkResult<RevenueStatisticsResponseDto?>
    suspend fun hasUnreadNotifications(): Boolean
    suspend fun markNotificationRead(notificationId: String): Boolean
}
