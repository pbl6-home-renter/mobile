package com.rentify.app.core.network.dto.payment

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class PaymentReceivingAccountDto(
    @field:Json(name = "id") val id: String,
    @field:Json(name = "bankCode") val bankCode: String,
    @field:Json(name = "accountNumber") val accountNumber: String,
    @field:Json(name = "accountName") val accountName: String,
    @field:Json(name = "status") val status: String
)

@JsonClass(generateAdapter = true)
data class PaymentReceivingAccountRequestDto(
    @field:Json(name = "bankCode") val bankCode: String,
    @field:Json(name = "accountNumber") val accountNumber: String
)
