package com.rentify.app.landlord.data.repository

import com.rentify.app.core.data.local.cache.LocalCacheStore
import com.rentify.app.core.data.repository.BaseRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.StatisticsApiService
import com.rentify.app.core.network.dto.statistics.RevenueStatisticsResponseDto
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

class LandlordDashboardRepositoryImpl(
    private val buildingRepository: LandlordBuildingRepository,
    private val contractRepository: LandlordContractRepository,
    private val issueRepository: LandlordIssueRepository,
    private val invoiceRepository: LandlordInvoiceRepository,
    private val notificationRepository: LandlordNotificationRepository,
    private val statisticsApiService: StatisticsApiService? = null,
    private val cacheStore: LocalCacheStore? = null,
    private val userIdProvider: suspend () -> String? = { null }
) : BaseRepository(), LandlordDashboardRepository {

    override suspend fun getCachedDashboard(): LandlordDashboardMetrics? {
        val store = cacheStore ?: return null
        val userId = userIdProvider()
        return store.get(
            key = CACHE_KEY_DASHBOARD,
            type = LandlordDashboardMetrics::class.java,
            scopeUserId = userId
        )
    }

    override suspend fun getDashboard(): NetworkResult<LandlordDashboardMetrics> = coroutineScope {
        val buildingsDeferred = async { buildingRepository.getMyBuildings(pageSize = BUILDING_PAGE_SIZE) }
        val contractsDeferred = async { contractRepository.getContracts(status = ACTIVE_STATUS, pageSize = 1) }
        val issuesDeferred = async { issueRepository.getIssues(pageSize = RECENT_PAGE_SIZE) }
        val invoicesDeferred = async { invoiceRepository.getInvoices(pageSize = 3) }
        val notificationsDeferred = async { notificationRepository.getNotifications(unreadOnly = true, pageSize = 20) }

        val buildingsResult = buildingsDeferred.await()
        val buildings = when (buildingsResult) {
            is NetworkResult.Success -> buildingsResult.data.data
            is NetworkResult.ApiError -> return@coroutineScope buildingsResult
            is NetworkResult.NetworkError -> return@coroutineScope buildingsResult
            is NetworkResult.UnknownError -> return@coroutineScope buildingsResult
        }

        val contractsResult = contractsDeferred.await()
        val activeContracts = when (contractsResult) {
            is NetworkResult.Success -> contractsResult.data.pagination?.totalItems ?: contractsResult.data.data.size
            is NetworkResult.ApiError -> return@coroutineScope contractsResult
            is NetworkResult.NetworkError -> return@coroutineScope contractsResult
            is NetworkResult.UnknownError -> return@coroutineScope contractsResult
        }

        val recentIssues = when (val issuesResult = issuesDeferred.await()) {
            is NetworkResult.Success -> issuesResult.data.data
                .filter { it.status.equals("open", ignoreCase = true) || it.status.equals("in_progress", ignoreCase = true) }
                .take(3)
            else -> null
        }

        val recentInvoices = when (val invoicesResult = invoicesDeferred.await()) {
            is NetworkResult.Success -> invoicesResult.data.data.take(3)
            else -> null
        }

        val totalRooms = buildings.sumOf { it.totalRooms }
        val occupiedRooms = buildings.sumOf { it.occupiedRooms }
        val occupancyPercent = if (totalRooms > 0) Math.round(occupiedRooms * 100f / totalRooms) else 0

        val unreadNotifications = when (val result = notificationsDeferred.await()) {
            is NetworkResult.Success -> result.data.data
            else -> emptyList()
        }
        val unreadUnlockId = unreadNotifications.firstOrNull { item ->
            (item.data?.get("messageKey") as? String) == "user.unlocked"
        }?.id

        val metrics = LandlordDashboardMetrics(
            totalBuildings = buildings.size,
            pendingApprovalBuildings = buildings.count { it.status.equals(PENDING_STATUS, ignoreCase = true) },
            totalRooms = totalRooms,
            occupancyRate = "$occupancyPercent%",
            activeContracts = activeContracts,
            recentIssues = recentIssues,
            recentInvoices = recentInvoices,
            buildings = buildings,
            hasUnreadNotifications = unreadNotifications.isNotEmpty(),
            unreadUnlockNotificationId = unreadUnlockId
        )

        cacheStore?.let { store ->
            val userId = userIdProvider()
            store.put(
                key = CACHE_KEY_DASHBOARD,
                value = metrics,
                type = LandlordDashboardMetrics::class.java,
                scopeUserId = userId
            )
        }

        NetworkResult.Success(metrics)
    }

    override suspend fun getRevenueStatistics(
        period: String,
        buildingId: String?,
        debtPageSize: Int
    ): NetworkResult<RevenueStatisticsResponseDto?> {
        val service = statisticsApiService ?: return NetworkResult.Success(null)
        return when (
            val result = safeApiCall {
                service.getRevenueStatistics(
                    from = period,
                    to = period,
                    buildingId = buildingId,
                    debtPeriod = period,
                    debtPage = 1,
                    debtPageSize = debtPageSize
                )
            }
        ) {
            is NetworkResult.Success -> NetworkResult.Success(result.data.data)
            is NetworkResult.ApiError -> result
            is NetworkResult.NetworkError -> result
            is NetworkResult.UnknownError -> result
        }
    }

    override suspend fun hasUnreadNotifications(): Boolean {
        return when (val result = notificationRepository.getNotifications(unreadOnly = true, pageSize = 1)) {
            is NetworkResult.Success -> result.data.data.isNotEmpty()
            else -> false
        }
    }

    override suspend fun markNotificationRead(notificationId: String): Boolean {
        return notificationRepository.markNotificationRead(notificationId) is NetworkResult.Success<*>
    }

    private companion object {
        const val CACHE_KEY_DASHBOARD = "landlord_dashboard_metrics"
        const val BUILDING_PAGE_SIZE = 100
        const val RECENT_PAGE_SIZE = 10
        const val ACTIVE_STATUS = "active"
        const val PENDING_STATUS = "pending"
    }
}
