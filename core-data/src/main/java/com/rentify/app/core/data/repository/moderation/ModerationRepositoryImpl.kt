package com.rentify.app.core.data.repository.moderation

import com.rentify.app.core.data.repository.BaseRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.ModerationApiService
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.moderation.AppealCurrentResponseDto
import com.rentify.app.core.network.dto.moderation.AppealResponseDto
import com.rentify.app.core.network.dto.moderation.AppealSubmitRequestDto
import com.rentify.app.core.network.dto.moderation.ReportResponseDto
import com.rentify.app.core.network.dto.moderation.ReportSubmitRequestDto

class ModerationRepositoryImpl(
    private val moderationApiService: ModerationApiService
) : BaseRepository(), ModerationRepository {

    override suspend fun getMyCurrentAppeal(): NetworkResult<ApiSingleResponse<AppealCurrentResponseDto>> {
        return safeApiCall { moderationApiService.getMyCurrentAppeal() }
    }

    override suspend fun submitAppeal(
        request: AppealSubmitRequestDto
    ): NetworkResult<ApiSingleResponse<AppealResponseDto>> {
        return safeApiCall { moderationApiService.submitAppeal(request) }
    }

    override suspend fun submitReport(
        request: ReportSubmitRequestDto
    ): NetworkResult<ApiSingleResponse<ReportResponseDto>> {
        return safeApiCall { moderationApiService.submitReport(request) }
    }
}
