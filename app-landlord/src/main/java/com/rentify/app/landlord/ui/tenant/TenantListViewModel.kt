package com.rentify.app.landlord.ui.tenant

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.contract.ContractTenantListItemDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.landlord.data.repository.LandlordTenantRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TenantListViewModel(
    private val tenantRepository: LandlordTenantRepository
) : BaseViewModel() {

    private val _uiState = MutableStateFlow<UiState<List<ContractTenantListItemDto>>>(UiState.Loading)
    val uiState: StateFlow<UiState<List<ContractTenantListItemDto>>> = _uiState.asStateFlow()

    private var selectedScope: String? = null

    init {
        loadTenants()
    }

    fun setScope(scope: String?) {
        if (selectedScope == scope) return
        selectedScope = scope
        loadTenants()
    }

    fun loadTenants(isRefresh: Boolean = false) {
        if (!isRefresh) {
            _uiState.value = UiState.Loading
        }
        val scopes = selectedScope?.let { listOf(it) } ?: listOf(SCOPE_CURRENT, SCOPE_HISTORY)
        viewModelScope.launch {
            val results = coroutineScope {
                scopes.map { scope -> async { fetchAll(scope) } }.map { it.await() }
            }
            val failure = results.firstOrNull { it !is NetworkResult.Success }
            if (failure != null) {
                _uiState.value = UiState.Error(failure.toMessage())
                return@launch
            }
            val merged = results
                .filterIsInstance<NetworkResult.Success<List<ContractTenantListItemDto>>>()
                .flatMap { it.data }
                .sortedBy { it.tenantName.orEmpty().lowercase() }
            _uiState.value = UiState.Success(merged)
        }
    }

    private suspend fun fetchAll(scope: String): NetworkResult<List<ContractTenantListItemDto>> {
        val items = mutableListOf<ContractTenantListItemDto>()
        var pageNo = 1
        while (pageNo <= MAX_PAGES) {
            when (val result = tenantRepository.getTenants(scope = scope, pageNo = pageNo)) {
                is NetworkResult.Success -> {
                    items += result.data.data
                    if (result.data.pagination?.hasNextPage != true) {
                        return NetworkResult.Success(items)
                    }
                    pageNo++
                }
                is NetworkResult.ApiError -> return result
                is NetworkResult.NetworkError -> return result
                is NetworkResult.UnknownError -> return result
            }
        }
        return NetworkResult.Success(items)
    }

    private fun NetworkResult<*>.toMessage(): String = when (this) {
        is NetworkResult.ApiError -> error?.message ?: "Lỗi khi tải danh sách khách thuê ($code)"
        is NetworkResult.NetworkError -> "Không có kết nối mạng. Vui lòng kiểm tra lại."
        is NetworkResult.UnknownError -> exception?.localizedMessage ?: "Đã xảy ra lỗi không xác định"
        is NetworkResult.Success -> ""
    }

    companion object {
        const val SCOPE_CURRENT = "current"
        const val SCOPE_HISTORY = "history"
        private const val MAX_PAGES = 10
    }
}
