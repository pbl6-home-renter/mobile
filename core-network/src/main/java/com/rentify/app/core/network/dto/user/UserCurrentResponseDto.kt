package com.rentify.app.core.network.dto.user

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class UserCurrentResponseDto(
    @field:Json(name = "id") val id: String = "",
    @field:Json(name = "name") val name: String = "",
    @field:Json(name = "email") val email: String = "",
    @field:Json(name = "phone") val phone: String = "",
    @field:Json(name = "role") val role: String = "tenant",
    @field:Json(name = "status") val status: String = "active",
    @field:Json(name = "lockReason") val lockReason: String? = null,
    @field:Json(name = "lockedAt") val lockedAt: String? = null,
    @field:Json(name = "avatarUrl") val avatarUrl: String? = null
)
