package com.rentify.app.landlord.ui.contract

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal object ContractUiHelper {

    fun todayApiDate(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    fun isContractOverdue(status: String?, endDate: String?): Boolean {
        if (!status.equals("active", ignoreCase = true)) return false
        val normalizedEnd = normalizeDate(endDate) ?: return false
        return normalizedEnd < todayApiDate()
    }

    fun normalizeDate(dateStr: String?): String? {
        val raw = dateStr?.trim()?.take(10) ?: return null
        return if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(raw)) raw else null
    }

    fun parseDateToLocalMillis(dateStr: String?): Long? {
        val normalized = normalizeDate(dateStr) ?: return null
        val parts = normalized.split("-")
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return Calendar.getInstance().apply {
            set(y, m - 1, d, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
