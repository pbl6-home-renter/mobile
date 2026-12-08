package com.rentify.app.landlord.data.repository

import com.rentify.app.core.data.repository.BaseRepository
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.PaymentApiService
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountDto
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountRequestDto

class LandlordPaymentRepositoryImpl(
    private val paymentApiService: PaymentApiService
) : BaseRepository(), LandlordPaymentRepository {

    override suspend fun getReceivingAccount(): NetworkResult<ApiSingleResponse<PaymentReceivingAccountDto>> {
        return safeApiCall { paymentApiService.getReceivingAccount() }
    }

    override suspend fun saveReceivingAccount(
        bankCode: String,
        accountNumber: String
    ): NetworkResult<ApiSingleResponse<PaymentReceivingAccountDto>> {
        return safeApiCall {
            paymentApiService.saveReceivingAccount(
                PaymentReceivingAccountRequestDto(bankCode = bankCode, accountNumber = accountNumber)
            )
        }
    }
}
