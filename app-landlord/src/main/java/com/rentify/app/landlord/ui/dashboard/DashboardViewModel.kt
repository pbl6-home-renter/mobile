package com.rentify.app.landlord.ui.dashboard

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.statistics.RevenueStatisticsResponseDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.landlord.data.repository.LandlordDashboardMetrics
import com.rentify.app.landlord.data.repository.LandlordDashboardRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface DashboardUiState {
    object Loading : DashboardUiState
    data class Success(val metrics: LandlordDashboardMetrics) : DashboardUiState
    data class Error(val message: String, val hasData: Boolean) : DashboardUiState
}

sealed interface RevenueUiState {
    object Loading : RevenueUiState
    data class Success(val statistics: RevenueStatisticsResponseDto) : RevenueUiState
    data class Error(val message: String) : RevenueUiState
}

class DashboardViewModel(
    private val dashboardRepository: LandlordDashboardRepository
) : BaseViewModel() {

    private val _uiState = MutableStateFlow<DashboardUiState>(DashboardUiState.Loading)
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var hasLoadedData = false

    private val _hasUnreadNotifications = MutableStateFlow(false)
    val hasUnreadNotifications: StateFlow<Boolean> = _hasUnreadNotifications.asStateFlow()

    private val _selectedRevenuePeriod = MutableStateFlow(
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    )
    val selectedRevenuePeriod: StateFlow<String> = _selectedRevenuePeriod.asStateFlow()

    private val _selectedRevenueBuildingId = MutableStateFlow<String?>(null)
    val selectedRevenueBuildingId: StateFlow<String?> = _selectedRevenueBuildingId.asStateFlow()

    private val _revenueState = MutableStateFlow<RevenueUiState>(RevenueUiState.Loading)
    val revenueState: StateFlow<RevenueUiState> = _revenueState.asStateFlow()

    init {
        loadInitialDashboard()
    }

    fun refreshUnreadBadge() {
        viewModelScope.launch {
            _hasUnreadNotifications.value = dashboardRepository.hasUnreadNotifications()
        }
    }

    fun dismissPostUnlockBanner(notificationId: String) {
        val current = (_uiState.value as? DashboardUiState.Success)?.metrics ?: return
        _uiState.value = DashboardUiState.Success(current.copy(unreadUnlockNotificationId = null))
        viewModelScope.launch {
            dashboardRepository.markNotificationRead(notificationId)
            _hasUnreadNotifications.value = dashboardRepository.hasUnreadNotifications()
        }
    }

    private fun loadInitialDashboard() {
        viewModelScope.launch {
            val cached = dashboardRepository.getCachedDashboard()
            if (cached != null) {
                _hasUnreadNotifications.value = cached.hasUnreadNotifications
                hasLoadedData = true
                _uiState.value = DashboardUiState.Success(cached)
            }
            fetchDashboard(userInitiated = false)
            loadRevenueStatisticsInternal()
        }
    }

    fun loadDashboard(userInitiated: Boolean = false) {
        if (!hasLoadedData) {
            _uiState.value = DashboardUiState.Loading
        }
        viewModelScope.launch {
            fetchDashboard(userInitiated = userInitiated)
            loadRevenueStatisticsInternal()
        }
    }

    fun setRevenueFilter(period: String, buildingId: String?) {
        _selectedRevenuePeriod.value = period
        _selectedRevenueBuildingId.value = buildingId
        viewModelScope.launch {
            loadRevenueStatisticsInternal()
        }
    }

    private suspend fun loadRevenueStatisticsInternal() {
        _revenueState.value = RevenueUiState.Loading
        when (
            val result = dashboardRepository.getRevenueStatistics(
                period = _selectedRevenuePeriod.value,
                buildingId = _selectedRevenueBuildingId.value
            )
        ) {
            is NetworkResult.Success -> {
                val stats = result.data
                if (stats != null) {
                    _revenueState.value = RevenueUiState.Success(stats)
                } else {
                    _revenueState.value = RevenueUiState.Error("Chưa có dữ liệu thống kê")
                }
            }
            is NetworkResult.ApiError -> {
                _revenueState.value = RevenueUiState.Error(
                    result.error?.message ?: "Không thể tải thống kê doanh thu"
                )
            }
            is NetworkResult.NetworkError -> {
                _revenueState.value = RevenueUiState.Error("Lỗi kết nối mạng")
            }
            is NetworkResult.UnknownError -> {
                _revenueState.value = RevenueUiState.Error("Lỗi không xác định")
            }
        }
    }

    private suspend fun fetchDashboard(userInitiated: Boolean) {
        when (val result = dashboardRepository.getDashboard()) {
            is NetworkResult.Success -> {
                _hasUnreadNotifications.value = result.data.hasUnreadNotifications
                hasLoadedData = true
                _uiState.value = DashboardUiState.Success(result.data)
            }
            is NetworkResult.ApiError -> {
                if (userInitiated || !hasLoadedData) {
                    _uiState.value = DashboardUiState.Error(
                        result.error?.message ?: "Lỗi tải số liệu tổng quan",
                        hasLoadedData
                    )
                }
            }
            is NetworkResult.NetworkError -> {
                if (userInitiated || !hasLoadedData) {
                    _uiState.value = DashboardUiState.Error("Lỗi kết nối mạng", hasLoadedData)
                }
            }
            is NetworkResult.UnknownError -> {
                if (userInitiated || !hasLoadedData) {
                    _uiState.value = DashboardUiState.Error(
                        "Không thể tải thông tin bảng điều khiển",
                        hasLoadedData
                    )
                }
            }
        }
    }
}

