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
    val hasUnreadNotifications: Boolean = false,
    val unreadUnlockNotificationId: String? = null
)

interface LandlordDashboardRepository {
    suspend fun getCachedDashboard(): LandlordDashboardMetrics?
    suspend fun getDashboard(): NetworkResult<LandlordDashboardMetrics>
    suspend fun hasUnreadNotifications(): Boolean
    suspend fun markNotificationRead(notificationId: String): Boolean
}
