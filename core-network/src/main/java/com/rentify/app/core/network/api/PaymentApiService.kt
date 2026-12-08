package com.rentify.app.core.network.api

import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountDto
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountRequestDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT

interface PaymentApiService {

    @GET("payments/receiving-account")
    suspend fun getReceivingAccount(): Response<ApiSingleResponse<PaymentReceivingAccountDto>>

    @PUT("payments/receiving-account")
    suspend fun saveReceivingAccount(
        @Body request: PaymentReceivingAccountRequestDto
    ): Response<ApiSingleResponse<PaymentReceivingAccountDto>>
}
