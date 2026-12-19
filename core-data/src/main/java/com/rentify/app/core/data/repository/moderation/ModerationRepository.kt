package com.rentify.app.core.data.repository.moderation

import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.moderation.AppealCurrentResponseDto
import com.rentify.app.core.network.dto.moderation.AppealResponseDto
import com.rentify.app.core.network.dto.moderation.AppealSubmitRequestDto
import com.rentify.app.core.network.dto.moderation.ReportResponseDto
import com.rentify.app.core.network.dto.moderation.ReportSubmitRequestDto

interface ModerationRepository {
    suspend fun getMyCurrentAppeal(): NetworkResult<ApiSingleResponse<AppealCurrentResponseDto>>
    suspend fun submitAppeal(request: AppealSubmitRequestDto): NetworkResult<ApiSingleResponse<AppealResponseDto>>
    suspend fun submitReport(request: ReportSubmitRequestDto): NetworkResult<ApiSingleResponse<ReportResponseDto>>
}
