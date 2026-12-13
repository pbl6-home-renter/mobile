package com.rentify.app.landlord.ui.tenant

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.contract.ContractTenantDetailDto
import com.rentify.app.core.network.dto.contract.ContractTenantMembershipDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.landlord.data.repository.LandlordContractRepository
import com.rentify.app.landlord.data.repository.LandlordRoomRepository
import com.rentify.app.landlord.data.repository.LandlordTenantRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TenantMembershipItem(
    val membership: ContractTenantMembershipDto,
    val roomName: String?,
    val buildingName: String?
)

data class TenantDetailUiModel(
    val detail: ContractTenantDetailDto,
    val phone: String?,
    val memberships: List<TenantMembershipItem>,
    val reportTargetUserId: String? = null,
    val reportContextContractId: String? = null
)

class TenantDetailViewModel(
    private val tenantRepository: LandlordTenantRepository,
    private val roomRepository: LandlordRoomRepository,
    private val contractRepository: LandlordContractRepository
) : BaseViewModel() {

    private val _uiState = MutableStateFlow<UiState<TenantDetailUiModel>>(UiState.Loading)
    val uiState: StateFlow<UiState<TenantDetailUiModel>> = _uiState.asStateFlow()

    fun loadDetail(contractMemberId: String) {
        _uiState.value = UiState.Loading
        viewModelScope.launch {
            when (val result = tenantRepository.getTenantDetail(contractMemberId)) {
                is NetworkResult.Success -> {
                    val detail = result.data.data
                    _uiState.value = if (detail == null) {
                        UiState.Error("Không tìm thấy thông tin khách thuê")
                    } else {
                        UiState.Success(buildUiModel(detail))
                    }
                }
                is NetworkResult.ApiError -> {
                    _uiState.value = UiState.Error(
                        result.error?.message ?: "Lỗi khi tải thông tin khách thuê (${result.code})"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _uiState.value = UiState.Error("Không có kết nối mạng. Vui lòng kiểm tra lại.")
                }
                is NetworkResult.UnknownError -> {
                    _uiState.value = UiState.Error(
                        result.exception?.localizedMessage ?: "Đã xảy ra lỗi không xác định"
                    )
                }
            }
        }
    }

    private suspend fun buildUiModel(detail: ContractTenantDetailDto): TenantDetailUiModel {
        val ordered = detail.memberships.sortedWith(
            compareByDescending<ContractTenantMembershipDto> { it.joinedAt }
                .thenByDescending { it.contractMemberId }
        )
        val roomInfo = coroutineScope {
            ordered.map { it.roomId }.distinct().map { roomId ->
                async {
                    val room = (roomRepository.getRoomDetail(roomId) as? NetworkResult.Success)?.data?.data
                    roomId to room
                }
            }.map { it.await() }.toMap()
        }
        val items = ordered.map { membership ->
            val room = roomInfo[membership.roomId]
            TenantMembershipItem(
                membership = membership,
                roomName = room?.name?.takeIf { it.isNotBlank() },
                buildingName = room?.buildingName?.takeIf { it.isNotBlank() }
            )
        }
        val phone = ordered.firstOrNull { !it.tenantPhone.isNullOrBlank() }?.tenantPhone
        var reportUserId: String? = null
        var reportContractId: String? = null
        if (detail.isLinked) {
            val targetMembership = ordered.firstOrNull { it.isCurrent } ?: ordered.firstOrNull()
            if (targetMembership != null) {
                val membersRes = contractRepository.getContractMembers(targetMembership.contractId)
                if (membersRes is NetworkResult.Success) {
                    val matched = membersRes.data.data.firstOrNull { it.id == targetMembership.contractMemberId }
                    if (!matched?.tenantId.isNullOrBlank()) {
                        reportUserId = matched?.tenantId
                        reportContractId = targetMembership.contractId
                    }
                }
            }
        }
        return TenantDetailUiModel(detail, phone, items, reportUserId, reportContractId)
    }
}
