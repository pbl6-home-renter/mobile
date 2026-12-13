package com.rentify.app.core.network.api

import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.moderation.AppealCurrentResponseDto
import com.rentify.app.core.network.dto.moderation.AppealResponseDto
import com.rentify.app.core.network.dto.moderation.AppealSubmitRequestDto
import com.rentify.app.core.network.dto.moderation.ReportResponseDto
import com.rentify.app.core.network.dto.moderation.ReportSubmitRequestDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface ModerationApiService {

    @GET("me/appeals/current")
    suspend fun getMyCurrentAppeal(): Response<ApiSingleResponse<AppealCurrentResponseDto>>

    @POST("me/appeals")
    suspend fun submitAppeal(
        @Body request: AppealSubmitRequestDto
    ): Response<ApiSingleResponse<AppealResponseDto>>

    @POST("reports")
    suspend fun submitReport(
        @Body request: ReportSubmitRequestDto
    ): Response<ApiSingleResponse<ReportResponseDto>>
}
