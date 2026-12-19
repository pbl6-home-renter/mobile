package com.rentify.app.landlord.ui.common

import android.text.Editable
import android.text.TextWatcher
import com.rentify.app.core.ui.component.RentifyTextField
import java.text.NumberFormat
import java.util.Locale

object MoneyInputHelper {

    private val viNumberFormat: NumberFormat
        get() = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))

    fun formatThousands(value: Long): String = viNumberFormat.format(value)

    fun parseDigitsToLong(raw: String): Long? = raw.filter { it.isDigit() }.toLongOrNull()

    fun attachThousandsFormatter(field: RentifyTextField) {
        val editText = field.editText
        var isFormatting = false
        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (isFormatting) return
                val raw = s?.toString().orEmpty()
                val digits = raw.filter { it.isDigit() }
                if (digits.isEmpty()) {
                    if (raw.isNotEmpty()) {
                        isFormatting = true
                        s?.clear()
                        isFormatting = false
                    }
                    return
                }
                val parsed = digits.toLongOrNull() ?: return
                val formatted = formatThousands(parsed)
                if (formatted != raw) {
                    isFormatting = true
                    editText.setText(formatted)
                    editText.setSelection(formatted.length)
                    isFormatting = false
                }
            }
        })
    }
}
