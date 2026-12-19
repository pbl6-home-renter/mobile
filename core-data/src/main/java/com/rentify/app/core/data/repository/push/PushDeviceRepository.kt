package com.rentify.app.core.data.repository.push

import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.notification.PushDeviceRegisterResponseDto

interface PushDeviceRepository {
    suspend fun registerDevice(token: String): NetworkResult<ApiSingleResponse<PushDeviceRegisterResponseDto>>
    suspend fun unregisterDevice(deviceId: String): NetworkResult<Unit>
}
