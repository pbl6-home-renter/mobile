package com.rentify.app.tenant.ui.contract

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object ContractUiHelper {

    fun isContractOverdue(status: String?, endDateStr: String?): Boolean {
        if (!status.equals("active", ignoreCase = true)) return false
        if (endDateStr.isNullOrBlank()) return false
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val endDate = parser.parse(endDateStr.take(10)) ?: return false
            val todayCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            endDate.before(todayCal.time)
        } catch (_: Exception) {
            false
        }
    }

    fun applyStatusBadge(textView: TextView, status: String?, endDate: String? = null) {
        val isOverdue = isContractOverdue(status, endDate)
        val (label, textColor, bgColor) = when {
            isOverdue -> Triple("Quá hạn", Color.parseColor("#C2410C"), Color.parseColor("#FFF7ED"))
            status.equals("active", ignoreCase = true) ->
                Triple("Đang hiệu lực", Color.parseColor("#15803D"), Color.parseColor("#DCFCE7"))
            status.equals("signed", ignoreCase = true) ->
                Triple("Đã ký", Color.parseColor("#1D4ED8"), Color.parseColor("#DBEAFE"))
            status.equals("expired", ignoreCase = true) ->
                Triple("Hết hạn", Color.parseColor("#6D28D9"), Color.parseColor("#F3E8FF"))
            status.equals("terminated", ignoreCase = true) ->
                Triple("Đã chấm dứt", Color.parseColor("#B91C1C"), Color.parseColor("#FEE2E2"))
            status.equals("draft", ignoreCase = true) ->
                Triple("Bản nháp", Color.parseColor("#C2410C"), Color.parseColor("#FFF7ED"))
            status.equals("suspended", ignoreCase = true) ->
                Triple("Tạm dừng", Color.parseColor("#C2410C"), Color.parseColor("#FFF7ED"))
            else -> Triple(status ?: "Không rõ", Color.parseColor("#475569"), Color.parseColor("#F1F5F9"))
        }
        textView.text = label
        textView.setTextColor(textColor)
        textView.background = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = 16f
        }
    }

    fun formatDate(dateStr: String?): String {
        if (dateStr.isNullOrBlank()) return "--"
        return try {
            val input = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = input.parse(dateStr) ?: return dateStr
            val output = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            output.format(date)
        } catch (_: Exception) {
            dateStr
        }
    }

    fun getRentalTypeLabel(rentalType: String?): String {
        return when (rentalType?.uppercase()) {
            "MONTHLY" -> "Theo tháng"
            "DAILY" -> "Theo ngày"
            else -> "Theo tháng"
        }
    }
}

