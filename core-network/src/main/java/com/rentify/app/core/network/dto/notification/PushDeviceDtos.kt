package com.rentify.app.core.network.dto.notification

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class PushDeviceRegisterRequestDto(
    @field:Json(name = "platform") val platform: String = "android",
    @field:Json(name = "token") val token: String
)

@JsonClass(generateAdapter = true)
data class PushDeviceRegisterResponseDto(
    @field:Json(name = "id") val id: String,
    @field:Json(name = "platform") val platform: String = "android"
)
