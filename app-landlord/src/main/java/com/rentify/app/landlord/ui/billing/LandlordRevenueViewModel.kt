package com.rentify.app.landlord.ui.billing

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rentify.app.core.data.local.cache.LocalCacheStore
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.BuildingApiService
import com.rentify.app.core.network.api.ContractApiService
import com.rentify.app.core.network.api.InvoiceApiService
import com.rentify.app.core.network.api.IssueApiService
import com.rentify.app.core.network.api.NotificationApiService
import com.rentify.app.core.network.api.StatisticsApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.landlord.data.repository.LandlordBuildingRepository
import com.rentify.app.landlord.data.repository.LandlordBuildingRepositoryImpl
import com.rentify.app.landlord.data.repository.LandlordContractRepositoryImpl
import com.rentify.app.landlord.data.repository.LandlordDashboardRepository
import com.rentify.app.landlord.data.repository.LandlordDashboardRepositoryImpl
import com.rentify.app.landlord.data.repository.LandlordInvoiceRepositoryImpl
import com.rentify.app.landlord.data.repository.LandlordIssueRepositoryImpl
import com.rentify.app.landlord.data.repository.LandlordNotificationRepositoryImpl
import com.rentify.app.landlord.ui.dashboard.RevenueUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class LandlordRevenueViewModel(
    private val dashboardRepository: LandlordDashboardRepository,
    private val buildingRepository: LandlordBuildingRepository
) : BaseViewModel() {

    private val _buildings = MutableStateFlow<List<BuildingMyListResponseDto>>(emptyList())
    val buildings: StateFlow<List<BuildingMyListResponseDto>> = _buildings.asStateFlow()

    private val _selectedPeriod = MutableStateFlow(
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    )
    val selectedPeriod: StateFlow<String> = _selectedPeriod.asStateFlow()

    private val _selectedBuildingId = MutableStateFlow<String?>(null)
    val selectedBuildingId: StateFlow<String?> = _selectedBuildingId.asStateFlow()

    private val _revenueState = MutableStateFlow<RevenueUiState>(RevenueUiState.Loading)
    val revenueState: StateFlow<RevenueUiState> = _revenueState.asStateFlow()

    init {
        loadBuildings()
        loadStatistics()
    }

    fun refresh() {
        loadStatistics()
    }

    fun setFilter(period: String, buildingId: String?) {
        _selectedPeriod.value = period
        _selectedBuildingId.value = buildingId
        loadStatistics()
    }

    private fun loadBuildings() {
        viewModelScope.launch {
            val result = buildingRepository.getMyBuildings(pageSize = 50)
            if (result is NetworkResult.Success) {
                _buildings.value = result.data.data
            }
        }
    }

    private fun loadStatistics() {
        viewModelScope.launch {
            _revenueState.value = RevenueUiState.Loading
            when (
                val result = dashboardRepository.getRevenueStatistics(
                    period = _selectedPeriod.value,
                    buildingId = _selectedBuildingId.value,
                    debtPageSize = 50
                )
            ) {
                is NetworkResult.Success -> {
                    val stats = result.data
                    _revenueState.value = if (stats != null) {
                        RevenueUiState.Success(stats)
                    } else {
                        RevenueUiState.Error("Chưa có dữ liệu thống kê")
                    }
                }
                is NetworkResult.ApiError -> {
                    _revenueState.value = RevenueUiState.Error(
                        result.error?.message ?: "Không tải được thống kê doanh thu"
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
    }
}

class LandlordRevenueViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LandlordRevenueViewModel::class.java)) {
            val tokenDataStore = TokenDataStore(context.applicationContext)
            val tokenProvider: () -> String? = { runBlocking { tokenDataStore.accessToken.first() } }
            val buildingRepository = LandlordBuildingRepositoryImpl(
                NetworkClient.createService<BuildingApiService>(tokenProvider = tokenProvider)
            )
            val dashboardRepository = LandlordDashboardRepositoryImpl(
                buildingRepository = buildingRepository,
                contractRepository = LandlordContractRepositoryImpl(
                    NetworkClient.createService<ContractApiService>(tokenProvider = tokenProvider)
                ),
                issueRepository = LandlordIssueRepositoryImpl(
                    NetworkClient.createService<IssueApiService>(tokenProvider = tokenProvider)
                ),
                invoiceRepository = LandlordInvoiceRepositoryImpl(
                    NetworkClient.createService<InvoiceApiService>(tokenProvider = tokenProvider)
                ),
                notificationRepository = LandlordNotificationRepositoryImpl(
                    NetworkClient.createService<NotificationApiService>(tokenProvider = tokenProvider)
                ),
                statisticsApiService = NetworkClient.createService<StatisticsApiService>(tokenProvider = tokenProvider),
                cacheStore = LocalCacheStore(context.applicationContext),
                userIdProvider = { tokenDataStore.userId.first() }
            )
            return LandlordRevenueViewModel(dashboardRepository, buildingRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
