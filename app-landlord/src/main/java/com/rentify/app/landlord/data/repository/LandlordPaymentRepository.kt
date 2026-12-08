package com.rentify.app.landlord.data.repository

import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountDto

interface LandlordPaymentRepository {
    suspend fun getReceivingAccount(): NetworkResult<ApiSingleResponse<PaymentReceivingAccountDto>>
    suspend fun saveReceivingAccount(
        bankCode: String,
        accountNumber: String
    ): NetworkResult<ApiSingleResponse<PaymentReceivingAccountDto>>
}
