package com.rentify.app.core.ui.util

object AddressFormatter {

    private val WARD_PREFIXES = listOf("Phường ", "Xã ", "Thị trấn ")
    private val PROVINCE_PREFIXES = listOf("Thành phố ", "Tỉnh ", "TP. ", "TP ")

    fun formatCompactAddress(address: String, ward: String, province: String): String {
        return listOf(
            address.trim(),
            stripWardPrefix(ward),
            stripProvincePrefix(province)
        ).filter { it.isNotBlank() }.joinToString(", ")
    }

    private fun stripWardPrefix(raw: String): String {
        val trimmed = raw.trim()
        for (prefix in WARD_PREFIXES) {
            if (trimmed.startsWith(prefix, ignoreCase = true)) {
                val remainder = trimmed.substring(prefix.length).trim()
                if (remainder.isNotEmpty() && !remainder.all { it.isDigit() }) {
                    return remainder
                }
            }
        }
        return trimmed
    }

    private fun stripProvincePrefix(raw: String): String {
        val trimmed = raw.trim()
        for (prefix in PROVINCE_PREFIXES) {
            if (trimmed.startsWith(prefix, ignoreCase = true)) {
                val remainder = trimmed.substring(prefix.length).trim()
                if (remainder.isNotEmpty()) {
                    return remainder
                }
            }
        }
        return trimmed
    }
}
