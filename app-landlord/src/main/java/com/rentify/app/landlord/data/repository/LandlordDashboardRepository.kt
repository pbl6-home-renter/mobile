package com.rentify.app.landlord.data.repository

import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.invoice.InvoiceListResponseDto
import com.rentify.app.core.network.dto.issue.IssueReportListResponseDto

data class LandlordDashboardMetrics(
    val totalBuildings: Int,
    val pendingApprovalBuildings: Int,
    val totalRooms: Int,
    val occupancyRate: String,
    val activeContracts: Int,
    val recentIssues: List<IssueReportListResponseDto>?,
    val recentInvoices: List<InvoiceListResponseDto>?,
    val hasUnreadNotifications: Boolean = false
)

interface LandlordDashboardRepository {
    suspend fun getDashboard(): NetworkResult<LandlordDashboardMetrics>
    suspend fun hasUnreadNotifications(): Boolean
}
