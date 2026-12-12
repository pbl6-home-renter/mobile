package com.rentify.app.core.network.dto.payment

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class PaymentManualReceiptRequestDto(
    @field:Json(name = "amount") val amount: String,
    @field:Json(name = "method") val method: String,
    @field:Json(name = "occurredAt") val occurredAt: String,
    @field:Json(name = "note") val note: String,
    @field:Json(name = "acknowledgedOutsideSepay") val acknowledgedOutsideSepay: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class PaymentReceiptResponseDto(
    @field:Json(name = "id") val id: String,
    @field:Json(name = "invoiceId") val invoiceId: String? = null,
    @field:Json(name = "amount") val amount: String = "0",
    @field:Json(name = "method") val method: String = "",
    @field:Json(name = "occurredAt") val occurredAt: String = "",
    @field:Json(name = "status") val status: String = ""
)

@JsonClass(generateAdapter = true)
data class PaymentSummaryDto(
    @field:Json(name = "totalAmount") val totalAmount: String = "0",
    @field:Json(name = "collectedAmount") val collectedAmount: String = "0",
    @field:Json(name = "remainingAmount") val remainingAmount: String = "0",
    @field:Json(name = "excessAmount") val excessAmount: String = "0",
    @field:Json(name = "refundedAmount") val refundedAmount: String = "0",
    @field:Json(name = "collectionStatus") val collectionStatus: String = "unpaid"
)

@JsonClass(generateAdapter = true)
data class PaymentHistoryItemDto(
    @field:Json(name = "id") val id: String,
    @field:Json(name = "kind") val kind: String = "",
    @field:Json(name = "amount") val amount: String = "0",
    @field:Json(name = "method") val method: String? = null,
    @field:Json(name = "receiptId") val receiptId: String? = null,
    @field:Json(name = "reason") val reason: String? = null,
    @field:Json(name = "note") val note: String? = null,
    @field:Json(name = "occurredAt") val occurredAt: String = ""
)

@JsonClass(generateAdapter = true)
data class PaymentHistoryPageDto(
    @field:Json(name = "items") val items: List<PaymentHistoryItemDto> = emptyList(),
    @field:Json(name = "nextCursor") val nextCursor: String? = null
)

@JsonClass(generateAdapter = true)
data class InvoicePaymentQrResponseDto(
    @field:Json(name = "code") val code: String = "",
    @field:Json(name = "amount") val amount: String = "0",
    @field:Json(name = "bankCode") val bankCode: String = "",
    @field:Json(name = "accountNumber") val accountNumber: String = "",
    @field:Json(name = "accountName") val accountName: String = "",
    @field:Json(name = "qrUrl") val qrUrl: String = ""
) {
    val amountLong: Long
        get() = amount.toLongOrNull() ?: 0L
}
