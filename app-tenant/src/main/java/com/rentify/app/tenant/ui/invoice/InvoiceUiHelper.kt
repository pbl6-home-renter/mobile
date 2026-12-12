package com.rentify.app.tenant.ui.invoice

import android.content.Context
import androidx.core.content.ContextCompat
import com.rentify.app.core.ui.R as CoreR

object InvoiceUiHelper {

    fun formatPeriod(period: String?): String {
        if (period.isNullOrBlank()) return "--"
        // Expected format: YYYY-MM
        val parts = period.split("-")
        return if (parts.size == 2) {
            "Kỳ tháng ${parts[1]}/${parts[0]}"
        } else {
            period
        }
    }

    fun getInvoiceStatusText(status: String?): String {
        return when (status?.lowercase()) {
            "issued" -> "Chờ thanh toán"
            "paid" -> "Đã thanh toán"
            "void" -> "Đã hủy"
            else -> status ?: "Chưa xác định"
        }
    }

    fun getInvoiceStatusColor(context: Context, status: String?): Int {
        return when (status?.lowercase()) {
            "issued" -> ContextCompat.getColor(context, CoreR.color.rentify_warning)
            "paid" -> ContextCompat.getColor(context, CoreR.color.rentify_success)
            "void" -> ContextCompat.getColor(context, CoreR.color.rentify_neutral)
            else -> ContextCompat.getColor(context, CoreR.color.rentify_text_secondary)
        }
    }

    fun getPaymentHistoryText(kind: String?, method: String?): String {
        return when (kind?.lowercase()) {
            "receipt" -> when (method?.lowercase()) {
                "sepay" -> "Chuyển khoản VietQR"
                "cash" -> "Tiền mặt"
                "external_transfer" -> "Chuyển khoản trực tiếp"
                else -> "Khoản thanh toán"
            }
            "adjustment" -> "Điều chỉnh"
            "refund" -> "Hoàn tiền"
            else -> "Khác"
        }
    }
}

