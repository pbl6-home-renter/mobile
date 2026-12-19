package com.rentify.app.core.network.api

import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.statistics.RevenueStatisticsResponseDto
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

interface StatisticsApiService {

    @GET("statistics/revenue")
    suspend fun getRevenueStatistics(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
        @Query("buildingId") buildingId: String? = null,
        @Query("debtPeriod") debtPeriod: String? = null,
        @Query("debtPage") debtPage: Int = 1,
        @Query("debtPageSize") debtPageSize: Int = 20
    ): Response<ApiSingleResponse<RevenueStatisticsResponseDto>>
}
