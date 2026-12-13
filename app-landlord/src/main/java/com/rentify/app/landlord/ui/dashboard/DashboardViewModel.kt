package com.rentify.app.landlord.ui.dashboard

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.landlord.data.repository.LandlordDashboardMetrics
import com.rentify.app.landlord.data.repository.LandlordDashboardRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface DashboardUiState {
    object Loading : DashboardUiState
    data class Success(val metrics: LandlordDashboardMetrics) : DashboardUiState
    data class Error(val message: String, val hasData: Boolean) : DashboardUiState
}

class DashboardViewModel(
    private val dashboardRepository: LandlordDashboardRepository
) : BaseViewModel() {

    private val _uiState = MutableStateFlow<DashboardUiState>(DashboardUiState.Loading)
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var hasLoadedData = false

    private val _hasUnreadNotifications = MutableStateFlow(false)
    val hasUnreadNotifications: StateFlow<Boolean> = _hasUnreadNotifications.asStateFlow()

    init {
        loadDashboard()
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

    fun loadDashboard() {
        _uiState.value = DashboardUiState.Loading
        viewModelScope.launch {
            when (val result = dashboardRepository.getDashboard()) {
                is NetworkResult.Success -> {
                    _hasUnreadNotifications.value = result.data.hasUnreadNotifications
                    hasLoadedData = true
                    _uiState.value = DashboardUiState.Success(result.data)
                }
                is NetworkResult.ApiError -> {
                    _uiState.value = DashboardUiState.Error(result.error?.message ?: "Lỗi tải số liệu tổng quan", hasLoadedData)
                }
                is NetworkResult.NetworkError -> {
                    _uiState.value = DashboardUiState.Error("Lỗi kết nối mạng", hasLoadedData)
                }
                is NetworkResult.UnknownError -> {
                    _uiState.value = DashboardUiState.Error("Không thể tải thông tin bảng điều khiển", hasLoadedData)
                }
            }
        }
    }
}

