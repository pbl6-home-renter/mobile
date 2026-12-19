package com.rentify.app.landlord.ui.property

import androidx.lifecycle.viewModelScope
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.billing.BillingSettingCreateRequestDto
import com.rentify.app.core.network.dto.billing.BillingSettingResponseDto
import com.rentify.app.core.network.dto.billing.BillingSettingUpdateRequestDto
import com.rentify.app.core.network.dto.billing.RateItemDto
import com.rentify.app.core.network.dto.billing.RatePolicyCreateRequestDto
import com.rentify.app.core.network.dto.billing.RatePolicyResponseDto
import com.rentify.app.core.network.dto.billing.RatePolicyUpdateRequestDto
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.network.dto.room.RoomCreateRequestDto
import com.rentify.app.core.network.dto.room.RoomDetailResponseDto
import com.rentify.app.core.network.dto.room.RoomMyListResponseDto
import com.rentify.app.core.network.dto.room.RoomUpdateRequestDto
import com.rentify.app.core.ui.base.BaseViewModel
import com.rentify.app.landlord.data.repository.LandlordBuildingRepository
import com.rentify.app.landlord.data.repository.LandlordMediaRepository
import com.rentify.app.landlord.data.repository.LandlordPolicySettingRepository
import com.rentify.app.landlord.data.repository.LandlordRoomRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface RoomListUiState {
    object Loading : RoomListUiState
    data class Success(val rooms: List<RoomMyListResponseDto>) : RoomListUiState
    data class Error(val message: String) : RoomListUiState
}

sealed interface RoomDetailUiState {
    object Idle : RoomDetailUiState
    object Loading : RoomDetailUiState
    data class Success(val room: RoomDetailResponseDto) : RoomDetailUiState
    data class Error(val message: String) : RoomDetailUiState
}

sealed interface RoomActionUiState {
    object Idle : RoomActionUiState
    object Loading : RoomActionUiState
    data class Success(val message: String, val data: Any? = null) : RoomActionUiState
    data class Error(val message: String) : RoomActionUiState
}

class RoomViewModel(
    private val roomRepository: LandlordRoomRepository,
    private val buildingRepository: LandlordBuildingRepository,
    private val mediaRepository: LandlordMediaRepository? = null,
    private val policySettingRepository: LandlordPolicySettingRepository? = null
) : BaseViewModel() {

    private val _roomListState = MutableStateFlow<RoomListUiState>(RoomListUiState.Loading)
    val roomListState: StateFlow<RoomListUiState> = _roomListState.asStateFlow()

    private val _roomDetailState = MutableStateFlow<RoomDetailUiState>(RoomDetailUiState.Idle)
    val roomDetailState: StateFlow<RoomDetailUiState> = _roomDetailState.asStateFlow()

    private val _roomRatePolicyState = MutableStateFlow<RatePolicyResponseDto?>(null)
    val roomRatePolicyState: StateFlow<RatePolicyResponseDto?> = _roomRatePolicyState.asStateFlow()

    private val _buildingRatePolicyState = MutableStateFlow<RatePolicyResponseDto?>(null)
    val buildingRatePolicyState: StateFlow<RatePolicyResponseDto?> = _buildingRatePolicyState.asStateFlow()

    private val _buildingAndRoomRatePolicies = MutableStateFlow<List<RatePolicyResponseDto>>(emptyList())
    val buildingAndRoomRatePolicies: StateFlow<List<RatePolicyResponseDto>> = _buildingAndRoomRatePolicies.asStateFlow()

    private val _roomBillingSettingState = MutableStateFlow<BillingSettingResponseDto?>(null)
    val roomBillingSettingState: StateFlow<BillingSettingResponseDto?> = _roomBillingSettingState.asStateFlow()

    private val _buildingBillingSettingState = MutableStateFlow<BillingSettingResponseDto?>(null)
    val buildingBillingSettingState: StateFlow<BillingSettingResponseDto?> = _buildingBillingSettingState.asStateFlow()

    private val _approvedBuildings = MutableStateFlow<List<BuildingMyListResponseDto>>(emptyList())
    val approvedBuildings: StateFlow<List<BuildingMyListResponseDto>> = _approvedBuildings.asStateFlow()

    private val _actionState = MutableStateFlow<RoomActionUiState>(RoomActionUiState.Idle)
    val actionState: StateFlow<RoomActionUiState> = _actionState.asStateFlow()

    private val _batchProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val batchProgress: StateFlow<Pair<Int, Int>?> = _batchProgress.asStateFlow()

    private var lastLoadedBuildingId: String? = null
    private var lastLoadedStatus: String? = null

    fun loadRooms(buildingId: String? = lastLoadedBuildingId, status: String? = lastLoadedStatus) {
        lastLoadedBuildingId = buildingId
        lastLoadedStatus = status
        _roomListState.value = RoomListUiState.Loading
        viewModelScope.launch {
            when (val result = roomRepository.getMyRooms(buildingId = buildingId, status = status)) {
                is NetworkResult.Success -> {
                    _roomListState.value = RoomListUiState.Success(result.data.data)
                }
                is NetworkResult.ApiError -> {
                    _roomListState.value = RoomListUiState.Error(result.error?.message ?: "Lỗi tải danh sách phòng")
                }
                is NetworkResult.NetworkError -> {
                    _roomListState.value = RoomListUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _roomListState.value = RoomListUiState.Error("Không thể tải danh sách phòng")
                }
            }
        }
    }

    fun loadRoomDetail(roomId: String) {
        _roomDetailState.value = RoomDetailUiState.Loading
        viewModelScope.launch {
            when (val result = roomRepository.getRoomDetail(roomId)) {
                is NetworkResult.Success -> {
                    val room = result.data.data
                    if (room != null) {
                        _roomDetailState.value = RoomDetailUiState.Success(room)
                    } else {
                        _roomDetailState.value = RoomDetailUiState.Error("Không tìm thấy thông tin phòng")
                    }
                }
                is NetworkResult.ApiError -> {
                    _roomDetailState.value = RoomDetailUiState.Error(result.error?.message ?: "Lỗi tải chi tiết phòng")
                }
                is NetworkResult.NetworkError -> {
                    _roomDetailState.value = RoomDetailUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _roomDetailState.value = RoomDetailUiState.Error("Không thể tải chi tiết phòng")
                }
            }
        }
    }

    fun loadApprovedBuildings() {
        viewModelScope.launch {
            when (val result = buildingRepository.getMyBuildings(status = "approved")) {
                is NetworkResult.Success -> {
                    _approvedBuildings.value = result.data.data
                }
                else -> {
                    _approvedBuildings.value = emptyList()
                }
            }
        }
    }

    fun loadBuildingDefaultRates(buildingId: String) {
        val repo = policySettingRepository ?: return
        viewModelScope.launch {
            when (val res = repo.getRatePolicies(scope = "building", buildingId = buildingId)) {
                is NetworkResult.Success -> {
                    _buildingRatePolicyState.value = res.data.data.firstOrNull { it.isActive }
                        ?: res.data.data.firstOrNull()
                }
                else -> _buildingRatePolicyState.value = null
            }
        }
    }

    fun loadRatePoliciesForBuilding(buildingId: String) {
        val repo = policySettingRepository ?: return
        viewModelScope.launch {
            when (val res = repo.getRatePolicies(buildingId = buildingId)) {
                is NetworkResult.Success -> {
                    _buildingAndRoomRatePolicies.value = res.data.data.filter { it.isActive }
                }
                else -> _buildingAndRoomRatePolicies.value = emptyList()
            }
        }
    }

    private suspend fun createSingleRoomWithPhotos(
        request: RoomCreateRequestDto,
        photos: List<Triple<ByteArray, String, String>>,
        customRates: List<RateItemDto>? = null,
        description: String? = null
    ): NetworkResult<com.rentify.app.core.network.dto.room.RoomCreateResponseDto?> {
        return when (val result = roomRepository.createRoom(request)) {
            is NetworkResult.Success -> {
                val created = result.data.data
                val mediaRepo = mediaRepository
                val policyRepo = policySettingRepository
                if (created != null) {
                    val cleanDescription = description?.trim()?.takeIf { it.isNotEmpty() }
                    coroutineScope {
                        val photoAndDescDeferred = async {
                            val uploadedIds = if (photos.isNotEmpty() && mediaRepo != null) {
                                photos.map { (bytes, fileName, contentType) ->
                                    async {
                                        val upRes = mediaRepo.uploadMedia(
                                            ownerType = "room",
                                            ownerId = created.id,
                                            purpose = "gallery_photo",
                                            fileBytes = bytes,
                                            fileName = fileName,
                                            contentType = contentType
                                        )
                                        (upRes as? NetworkResult.Success)?.data?.id
                                    }
                                }.awaitAll().filterNotNull()
                            } else {
                                emptyList()
                            }
                            if (uploadedIds.isNotEmpty() || cleanDescription != null) {
                                roomRepository.updateRoom(
                                    created.id,
                                    RoomUpdateRequestDto(
                                        photoMediaIds = uploadedIds.takeIf { it.isNotEmpty() },
                                        description = cleanDescription
                                    )
                                )
                            }
                        }

                        val ratesDeferred = if (!customRates.isNullOrEmpty() && policyRepo != null) {
                            async {
                                policyRepo.createRatePolicy(
                                    RatePolicyCreateRequestDto(
                                        scope = "room",
                                        buildingId = request.buildingId,
                                        roomId = created.id,
                                        rates = customRates
                                    )
                                )
                            }
                        } else {
                            null
                        }

                        photoAndDescDeferred.await()
                        ratesDeferred?.await()
                    }
                }
                NetworkResult.Success(created)
            }
            is NetworkResult.ApiError -> result
            is NetworkResult.NetworkError -> result
            is NetworkResult.UnknownError -> result
        }
    }

    fun createRoom(
        request: RoomCreateRequestDto,
        photos: List<Triple<ByteArray, String, String>> = emptyList(),
        customRates: List<RateItemDto>? = null,
        description: String? = null
    ) {
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            when (val result = createSingleRoomWithPhotos(request, photos, customRates, description)) {
                is NetworkResult.Success -> {
                    _actionState.value = RoomActionUiState.Success("Tạo phòng ${request.name} thành công!", result.data)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = RoomActionUiState.Error(formatCreateRoomError(result, request.name))
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = RoomActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = RoomActionUiState.Error("Đã xảy ra lỗi khi tạo phòng")
                }
            }
        }
    }

    fun createRoomsBatch(
        requests: List<RoomCreateRequestDto>,
        photos: List<Triple<ByteArray, String, String>> = emptyList(),
        customRates: List<RateItemDto>? = null,
        description: String? = null
    ) {
        if (requests.isEmpty()) return
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            var successCount = 0
            val failedRooms = mutableListOf<String>()
            requests.forEachIndexed { index, request ->
                _batchProgress.value = (index + 1) to requests.size
                when (val result = createSingleRoomWithPhotos(request, photos, customRates, description)) {
                    is NetworkResult.Success -> successCount++
                    is NetworkResult.ApiError -> {
                        val reason = formatCreateRoomError(result, request.name)
                        failedRooms.add(reason)
                    }
                    is NetworkResult.NetworkError -> failedRooms.add("${request.name} (Mất mạng)")
                    is NetworkResult.UnknownError -> failedRooms.add(request.name)
                }
            }
            _batchProgress.value = null
            if (failedRooms.isEmpty()) {
                _actionState.value = RoomActionUiState.Success(
                    message = "Đã tạo thành công $successCount/${requests.size} phòng!",
                    data = successCount
                )
            } else if (successCount > 0) {
                _actionState.value = RoomActionUiState.Success(
                    message = "Đã tạo $successCount/${requests.size} phòng. Lỗi: ${failedRooms.joinToString(", ")}",
                    data = successCount
                )
            } else {
                _actionState.value = RoomActionUiState.Error(
                    "Tạo phòng thất bại: ${failedRooms.firstOrNull().orEmpty()}"
                )
            }
        }
    }

    private fun formatCreateRoomError(result: NetworkResult.ApiError, roomName: String): String {
        val rawMessage = result.error?.message?.trim().orEmpty()
        val errorCode = result.error?.code?.trim().orEmpty()
        val firstFieldMsg = result.error?.errors?.firstOrNull()?.message?.trim().orEmpty()

        val isDuplicate = result.code == 409 ||
            errorCode.contains("EXIST", ignoreCase = true) ||
            errorCode.contains("DUPLICATE", ignoreCase = true) ||
            errorCode.equals("CONFLICT", ignoreCase = true) ||
            rawMessage.contains("already exists", ignoreCase = true) ||
            rawMessage.contains("duplicate", ignoreCase = true) ||
            rawMessage.contains("tồn tại", ignoreCase = true)

        if (isDuplicate) {
            return "Phòng $roomName đã tồn tại trong tòa nhà này"
        }
        if (firstFieldMsg.isNotEmpty()) {
            return firstFieldMsg
        }
        if (rawMessage.isNotEmpty()) {
            return rawMessage
        }
        return if (result.code == 400 || result.code == 422) {
            "Thông tin phòng $roomName chưa hợp lệ (mã ${result.code})"
        } else {
            "Tạo phòng $roomName thất bại (mã ${result.code})"
        }
    }

    fun updateRoom(roomId: String, request: RoomUpdateRequestDto) {
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            when (val result = roomRepository.updateRoom(roomId, request)) {
                is NetworkResult.Success -> {
                    _actionState.value = RoomActionUiState.Success("Cập nhật thông tin phòng thành công!", result.data.data)
                    loadRoomDetail(roomId)
                }
                is NetworkResult.ApiError -> {
                    val errorMsg = when (result.error?.code) {
                        "ROOM_HAS_ACTIVE_CONTRACT" -> "Phòng đang có hợp đồng hiệu lực, một số thông tin không thể chỉnh sửa."
                        else -> result.error?.message ?: "Cập nhật phòng thất bại"
                    }
                    _actionState.value = RoomActionUiState.Error(errorMsg)
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = RoomActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = RoomActionUiState.Error("Đã xảy ra lỗi khi cập nhật phòng")
                }
            }
        }
    }

    fun deleteRoom(roomId: String) {
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            when (val result = roomRepository.deleteRoom(roomId)) {
                is NetworkResult.Success -> {
                    _actionState.value = RoomActionUiState.Success("Xóa phòng thành công!")
                }
                is NetworkResult.ApiError -> {
                    val errorMsg = when (result.error?.code) {
                        "ROOM_HAS_ACTIVE_CONTRACT" -> "Không thể xóa phòng đang có hợp đồng hiệu lực hoặc chờ bàn giao."
                        else -> result.error?.message ?: "Xóa phòng thất bại"
                    }
                    _actionState.value = RoomActionUiState.Error(errorMsg)
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = RoomActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = RoomActionUiState.Error("Đã xảy ra lỗi khi xóa phòng")
                }
            }
        }
    }

    fun markRoomReady(roomId: String, reloadDetail: Boolean = false) {
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            when (val result = roomRepository.markRoomReady(roomId)) {
                is NetworkResult.Success -> {
                    _actionState.value = RoomActionUiState.Success("Đã chuyển phòng sang trạng thái sẵn sàng cho thuê!")
                    if (reloadDetail) {
                        loadRoomDetail(roomId)
                    } else {
                        loadRooms()
                    }
                }
                is NetworkResult.ApiError -> {
                    val errorMsg = when (result.error?.code) {
                        "ROOM_HAS_ACTIVE_CONTRACT" -> "Phòng đang có hợp đồng hiệu lực hoặc chờ bàn giao, không thể chuyển trạng thái."
                        "INVALID_ROOM_TRANSITION" -> "Chỉ có thể đánh dấu sẵn sàng đối với phòng đang bảo trì."
                        else -> result.error?.message ?: "Cập nhật trạng thái thất bại"
                    }
                    _actionState.value = RoomActionUiState.Error(errorMsg)
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = RoomActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = RoomActionUiState.Error("Đã xảy ra lỗi khi cập nhật trạng thái phòng")
                }
            }
        }
    }

    fun uploadRoomPhoto(
        roomId: String,
        currentPhotoIds: List<String>,
        fileBytes: ByteArray,
        fileName: String,
        contentType: String
    ) {
        val repo = mediaRepository
        if (repo == null) {
            _actionState.value = RoomActionUiState.Error("Dịch vụ tải ảnh chưa sẵn sàng")
            return
        }
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            val result = repo.uploadMedia(
                ownerType = "room",
                ownerId = roomId,
                purpose = "gallery_photo",
                fileBytes = fileBytes,
                fileName = fileName,
                contentType = contentType
            )
            when (result) {
                is NetworkResult.Success -> {
                    val newMediaId = result.data.id
                    val updatedIds = (currentPhotoIds + newMediaId).distinct()
                    when (val updateRes = roomRepository.updateRoom(
                        roomId,
                        RoomUpdateRequestDto(photoMediaIds = updatedIds)
                    )) {
                        is NetworkResult.Success -> {
                            _actionState.value = RoomActionUiState.Success("Tải ảnh phòng thành công!", result.data)
                            loadRoomDetail(roomId)
                        }
                        is NetworkResult.ApiError -> {
                            _actionState.value = RoomActionUiState.Error(
                                updateRes.error?.message ?: "Đã tải ảnh nhưng không thể gắn vào phòng"
                            )
                        }
                        is NetworkResult.NetworkError -> {
                            _actionState.value = RoomActionUiState.Error("Lỗi kết nối mạng khi cập nhật ảnh phòng")
                        }
                        is NetworkResult.UnknownError -> {
                            _actionState.value = RoomActionUiState.Error("Không thể cập nhật danh sách ảnh phòng")
                        }
                    }
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = RoomActionUiState.Error(result.error?.message ?: "Tải ảnh phòng thất bại")
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = RoomActionUiState.Error("Lỗi kết nối mạng khi tải ảnh")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = RoomActionUiState.Error("Đã xảy ra lỗi khi tải ảnh phòng")
                }
            }
        }
    }

    fun deleteRoomPhoto(
        roomId: String,
        currentPhotoIds: List<String>,
        targetMediaId: String
    ) {
        if (currentPhotoIds.size <= 1) {
            _actionState.value = RoomActionUiState.Error("Mỗi phòng cần có ít nhất 1 ảnh")
            return
        }
        val remainingIds = currentPhotoIds.filter { it != targetMediaId }
        if (remainingIds.isEmpty()) {
            _actionState.value = RoomActionUiState.Error("Mỗi phòng cần có ít nhất 1 ảnh")
            return
        }
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            when (val updateRes = roomRepository.updateRoom(
                roomId,
                RoomUpdateRequestDto(photoMediaIds = remainingIds)
            )) {
                is NetworkResult.Success -> {
                    mediaRepository?.deleteMedia(targetMediaId)
                    _actionState.value = RoomActionUiState.Success("Đã xóa ảnh phòng")
                    loadRoomDetail(roomId)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = RoomActionUiState.Error(
                        updateRes.error?.message ?: "Không thể xóa ảnh phòng"
                    )
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = RoomActionUiState.Error("Lỗi kết nối mạng khi xóa ảnh")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = RoomActionUiState.Error("Đã xảy ra lỗi khi xóa ảnh phòng")
                }
            }
        }
    }

    fun loadRoomPoliciesAndSettings(roomId: String, buildingId: String) {
        val repo = policySettingRepository ?: return
        viewModelScope.launch {
            when (val roomRate = repo.getRatePolicies(scope = "room", roomId = roomId)) {
                is NetworkResult.Success -> {
                    _roomRatePolicyState.value = roomRate.data.data.firstOrNull { it.isActive }
                        ?: roomRate.data.data.firstOrNull()
                }
                else -> _roomRatePolicyState.value = null
            }
            if (buildingId.isNotBlank()) {
                when (val bldRate = repo.getRatePolicies(scope = "building", buildingId = buildingId)) {
                    is NetworkResult.Success -> {
                        _buildingRatePolicyState.value = bldRate.data.data.firstOrNull { it.isActive }
                    }
                    else -> _buildingRatePolicyState.value = null
                }
            }

            when (val roomBill = repo.getBillingSettings(scope = "room", roomId = roomId)) {
                is NetworkResult.Success -> {
                    _roomBillingSettingState.value = roomBill.data.data.firstOrNull { it.isActive }
                        ?: roomBill.data.data.firstOrNull()
                }
                else -> _roomBillingSettingState.value = null
            }
            if (buildingId.isNotBlank()) {
                when (val bldBill = repo.getBillingSettings(scope = "building", buildingId = buildingId)) {
                    is NetworkResult.Success -> {
                        _buildingBillingSettingState.value = bldBill.data.data.firstOrNull { it.isActive }
                    }
                    else -> _buildingBillingSettingState.value = null
                }
            }
        }
    }

    fun saveRoomRatePolicies(roomId: String, buildingId: String, rates: List<RateItemDto>) {
        val repo = policySettingRepository ?: return
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            val existing = _roomRatePolicyState.value
            val result = if (existing != null) {
                repo.updateRatePolicy(existing.id, RatePolicyUpdateRequestDto(rates = rates, isActive = true))
            } else {
                repo.createRatePolicy(
                    RatePolicyCreateRequestDto(
                        scope = "room",
                        roomId = roomId,
                        rates = rates
                    )
                )
            }
            when (result) {
                is NetworkResult.Success -> {
                    _roomRatePolicyState.value = result.data.data
                    _actionState.value = RoomActionUiState.Success("Thiết lập biểu giá riêng cho phòng thành công!")
                    loadRoomDetail(roomId)
                    loadRoomPoliciesAndSettings(roomId, buildingId)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = RoomActionUiState.Error(result.error?.message ?: "Lưu biểu giá phòng thất bại")
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = RoomActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = RoomActionUiState.Error("Đã xảy ra lỗi khi lưu biểu giá phòng")
                }
            }
        }
    }

    fun inheritBuildingRatePolicies(roomId: String, buildingId: String) {
        val repo = policySettingRepository ?: return
        val existing = _roomRatePolicyState.value ?: return
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            when (val result = repo.updateRatePolicy(existing.id, RatePolicyUpdateRequestDto(isActive = false))) {
                is NetworkResult.Success -> {
                    _roomRatePolicyState.value = result.data.data
                    _actionState.value = RoomActionUiState.Success("Đã chuyển về kế thừa biểu giá của tòa nhà!")
                    loadRoomDetail(roomId)
                    loadRoomPoliciesAndSettings(roomId, buildingId)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = RoomActionUiState.Error(result.error?.message ?: "Cập nhật thất bại")
                }
                else -> {
                    _actionState.value = RoomActionUiState.Error("Lỗi khi chuyển về kế thừa tòa nhà")
                }
            }
        }
    }

    fun saveRoomBillingSetting(
        roomId: String,
        buildingId: String,
        paymentDueDay: Int,
        remindDay: Int?,
        botEnabled: Boolean
    ) {
        val repo = policySettingRepository ?: return
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            val existing = _roomBillingSettingState.value
            val result = if (existing != null) {
                repo.updateBillingSetting(
                    billingSettingId = existing.id,
                    request = BillingSettingUpdateRequestDto(
                        paymentDueDay = paymentDueDay,
                        remindDay = remindDay,
                        botEnabled = botEnabled,
                        isActive = true
                    )
                )
            } else {
                repo.createBillingSetting(
                    request = BillingSettingCreateRequestDto(
                        scope = "room",
                        roomId = roomId,
                        paymentDueDay = paymentDueDay,
                        remindDay = remindDay,
                        botEnabled = botEnabled
                    )
                )
            }
            when (result) {
                is NetworkResult.Success -> {
                    _roomBillingSettingState.value = result.data.data
                    _actionState.value = RoomActionUiState.Success("Thiết lập thanh toán riêng cho phòng thành công!")
                    loadRoomPoliciesAndSettings(roomId, buildingId)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = RoomActionUiState.Error(result.error?.message ?: "Lưu cài đặt thanh toán thất bại")
                }
                is NetworkResult.NetworkError -> {
                    _actionState.value = RoomActionUiState.Error("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    _actionState.value = RoomActionUiState.Error("Đã xảy ra lỗi khi lưu cài đặt thanh toán")
                }
            }
        }
    }

    fun inheritBuildingBillingSetting(roomId: String, buildingId: String) {
        val repo = policySettingRepository ?: return
        val existing = _roomBillingSettingState.value ?: return
        _actionState.value = RoomActionUiState.Loading
        viewModelScope.launch {
            when (val result = repo.updateBillingSetting(existing.id, BillingSettingUpdateRequestDto(isActive = false))) {
                is NetworkResult.Success -> {
                    _roomBillingSettingState.value = result.data.data
                    _actionState.value = RoomActionUiState.Success("Đã chuyển về kế thừa cài đặt thanh toán của tòa nhà!")
                    loadRoomPoliciesAndSettings(roomId, buildingId)
                }
                is NetworkResult.ApiError -> {
                    _actionState.value = RoomActionUiState.Error(result.error?.message ?: "Cập nhật thất bại")
                }
                else -> {
                    _actionState.value = RoomActionUiState.Error("Lỗi khi chuyển về kế thừa tòa nhà")
                }
            }
        }
    }

    fun resetActionState() {
        _actionState.value = RoomActionUiState.Idle
    }
}

