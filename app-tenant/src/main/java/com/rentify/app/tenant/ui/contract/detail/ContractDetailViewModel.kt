package com.rentify.app.tenant.ui.contract.detail

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.contract.ContractDetailResponseDto
import com.rentify.app.core.network.dto.contract.ContractMemberListResponseDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.tenant.data.repository.TenantContractRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ContractDetailViewModel(
    private val contractId: String,
    private val contractRepository: TenantContractRepository
) : BaseViewModel() {

    private val _uiState = MutableStateFlow<UiState<ContractDetailResponseDto>>(UiState.Loading)
    val uiState: StateFlow<UiState<ContractDetailResponseDto>> = _uiState.asStateFlow()

    private val _roomLocationInfo = MutableStateFlow<Pair<String, String>?>(null)
    val roomLocationInfo: StateFlow<Pair<String, String>?> = _roomLocationInfo.asStateFlow()

    private val _membersState =
        MutableStateFlow<UiState<List<ContractMemberListResponseDto>>>(UiState.Loading)
    val membersState: StateFlow<UiState<List<ContractMemberListResponseDto>>> =
        _membersState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        loadContractDetail()
        loadRoomLocation()
        loadContractMembers()
    }

    fun loadContractDetail() {
        _uiState.value = UiState.Loading
        viewModelScope.launch {
            when (val result = contractRepository.getContractDetail(contractId)) {
                is NetworkResult.Success -> {
                    val detail = result.data.data
                    if (detail != null) {
                        _uiState.value = UiState.Success(detail)
                    } else {
                        _uiState.value = UiState.Error("Không tìm thấy thông tin hợp đồng")
                    }
                }
                is NetworkResult.ApiError -> {
                    _uiState.value = UiState.Error(
                        result.error?.message ?: "Lỗi khi tải chi tiết hợp đồng (${result.code})"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _uiState.value = UiState.Error("Không có kết nối mạng. Vui lòng thử lại.")
                }
                is NetworkResult.UnknownError -> {
                    _uiState.value = UiState.Error(
                        result.exception?.localizedMessage ?: "Đã xảy ra lỗi không xác định"
                    )
                }
            }
        }
    }

    private fun loadRoomLocation() {
        viewModelScope.launch {
            val result = contractRepository.getMyContracts(pageSize = 50)
            if (result is NetworkResult.Success) {
                val match = result.data.data.firstOrNull { it.id == contractId }
                if (match != null) {
                    val roomLabel = match.roomName.takeIf { it.isNotBlank() }?.let { "Phòng $it" }.orEmpty()
                    _roomLocationInfo.value = roomLabel to match.buildingName
                }
            }
        }
    }

    private fun loadContractMembers() {
        _membersState.value = UiState.Loading
        viewModelScope.launch {
            when (val result = contractRepository.getContractMembers(contractId)) {
                is NetworkResult.Success -> {
                    _membersState.value = UiState.Success(result.data.data)
                }
                is NetworkResult.ApiError -> {
                    _membersState.value = UiState.Error(
                        result.error?.message ?: "Không tải được danh sách thành viên"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _membersState.value = UiState.Error("Không có kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _membersState.value = UiState.Error("Lỗi không xác định")
                }
            }
        }
    }
}
