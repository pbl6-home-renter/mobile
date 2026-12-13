package com.rentify.app.core.network.dto.moderation

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AppealCurrentResponseDto(
    @field:Json(name = "lockReason") val lockReason: String? = null,
    @field:Json(name = "lockedAt") val lockedAt: String? = null,
    @field:Json(name = "appeal") val appeal: AppealResponseDto? = null,
    @field:Json(name = "canSubmit") val canSubmit: Boolean = false,
    @field:Json(name = "nextSubmitAt") val nextSubmitAt: String? = null
)

@JsonClass(generateAdapter = true)
data class AppealResponseDto(
    @field:Json(name = "id") val id: String = "",
    @field:Json(name = "status") val status: String = "pending",
    @field:Json(name = "content") val content: String = "",
    @field:Json(name = "attachmentMediaIds") val attachmentMediaIds: List<String> = emptyList(),
    @field:Json(name = "contactEmail") val contactEmail: String? = null,
    @field:Json(name = "contactPhone") val contactPhone: String? = null,
    @field:Json(name = "rejectReason") val rejectReason: String? = null,
    @field:Json(name = "createdAt") val createdAt: String = "",
    @field:Json(name = "reviewedAt") val reviewedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class AppealSubmitRequestDto(
    @field:Json(name = "content") val content: String,
    @field:Json(name = "attachmentMediaIds") val attachmentMediaIds: List<String>? = null,
    @field:Json(name = "contactEmail") val contactEmail: String? = null,
    @field:Json(name = "contactPhone") val contactPhone: String? = null
)

@JsonClass(generateAdapter = true)
data class ReportSubmitRequestDto(
    @field:Json(name = "reportedUserId") val reportedUserId: String,
    @field:Json(name = "category") val category: String,
    @field:Json(name = "description") val description: String,
    @field:Json(name = "evidenceMediaIds") val evidenceMediaIds: List<String>? = null,
    @field:Json(name = "contextType") val contextType: String? = null,
    @field:Json(name = "contextId") val contextId: String? = null
)

@JsonClass(generateAdapter = true)
data class ReportResponseDto(
    @field:Json(name = "id") val id: String = "",
    @field:Json(name = "reportedUserId") val reportedUserId: String = "",
    @field:Json(name = "category") val category: String = "",
    @field:Json(name = "status") val status: String = "pending",
    @field:Json(name = "createdAt") val createdAt: String = ""
)
