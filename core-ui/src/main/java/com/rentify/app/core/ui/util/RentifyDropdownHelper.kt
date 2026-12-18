package com.rentify.app.core.ui.util

import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import com.rentify.app.core.network.dto.administrative.AdministrativeProvinceDto
import com.rentify.app.core.network.dto.administrative.AdministrativeWardDto
import com.rentify.app.core.ui.R
import java.text.Collator
import java.util.Locale

object RentifyDropdownHelper {

    private val vietnameseCollator: Collator
        get() = Collator.getInstance(Locale.forLanguageTag("vi-VN")).apply {
            strength = Collator.PRIMARY
        }

    private val provincePrefixRegex = Regex("^(Thành phố|Tỉnh)\\s+", RegexOption.IGNORE_CASE)

    fun formatProvinceName(rawName: String): String =
        rawName.trim().replace(provincePrefixRegex, "").trim()

    fun sortProvinces(provinces: List<AdministrativeProvinceDto>): List<AdministrativeProvinceDto> {
        val collator = vietnameseCollator
        return provinces.sortedWith { a, b ->
            collator.compare(formatProvinceName(a.name), formatProvinceName(b.name))
        }
    }

    fun sortWards(wards: List<AdministrativeWardDto>): List<AdministrativeWardDto> {
        val collator = vietnameseCollator
        return wards.sortedWith { a, b ->
            collator.compare(a.name.trim(), b.name.trim())
        }
    }

    fun attachStyledDropdown(
        autoComplete: AutoCompleteTextView,
        labels: List<String>,
        maxHeightDp: Int = 280
    ) {
        val density = autoComplete.resources.displayMetrics.density
        autoComplete.setDropDownBackgroundResource(R.drawable.bg_dropdown_popup)
        autoComplete.dropDownVerticalOffset = (6f * density).toInt()
        autoComplete.dropDownHeight = if (labels.size <= 5) {
            ViewGroup.LayoutParams.WRAP_CONTENT
        } else {
            (maxHeightDp * density).toInt()
        }
        autoComplete.setAdapter(
            ArrayAdapter(autoComplete.context, R.layout.item_rentify_dropdown, labels)
        )
    }
}
