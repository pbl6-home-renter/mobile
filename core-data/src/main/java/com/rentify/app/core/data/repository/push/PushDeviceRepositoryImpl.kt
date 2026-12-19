package com.rentify.app.core.data.repository.push

import com.rentify.app.core.data.repository.BaseRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.NotificationApiService
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.notification.PushDeviceRegisterRequestDto
import com.rentify.app.core.network.dto.notification.PushDeviceRegisterResponseDto

class PushDeviceRepositoryImpl(
    private val notificationApiService: NotificationApiService
) : BaseRepository(), PushDeviceRepository {

    override suspend fun registerDevice(
        token: String
    ): NetworkResult<ApiSingleResponse<PushDeviceRegisterResponseDto>> {
        return safeApiCall {
            notificationApiService.registerPushDevice(PushDeviceRegisterRequestDto(token = token))
        }
    }

    override suspend fun unregisterDevice(deviceId: String): NetworkResult<Unit> {
        return safeApiCall {
            notificationApiService.unregisterPushDevice(deviceId)
        }
    }
}
