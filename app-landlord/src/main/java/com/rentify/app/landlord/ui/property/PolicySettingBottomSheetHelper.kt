package com.rentify.app.landlord.ui.property

import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.rentify.app.core.network.dto.billing.BillingSettingResponseDto
import com.rentify.app.core.network.dto.billing.RateItemDto
import com.rentify.app.core.ui.component.RentifyTextField
import com.rentify.app.landlord.R
import java.text.NumberFormat
import java.util.Locale

object PolicySettingBottomSheetHelper {

    data class Option(val label: String, val code: String)

    val SERVICE_TYPES = listOf(
        Option("Điện", "electricity"),
        Option("Nước", "water"),
        Option("Internet / Wifi", "wifi"),
        Option("Vệ sinh / Rác", "cleaning"),
        Option("Gửi xe", "parking"),
        Option("Bảo trì", "maintenance"),
        Option("Khác", "other")
    )

    val OPTIONAL_SERVICE_TYPES = listOf(
        Option("Internet / Wifi", "wifi"),
        Option("Vệ sinh / Rác", "cleaning"),
        Option("Gửi xe", "parking"),
        Option("Bảo trì", "maintenance"),
        Option("Dịch vụ khác", "other")
    )

    val RATE_KINDS = listOf(
        Option("Theo chỉ số", "flat"),
        Option("Trọn gói theo kỳ", "fixed_per_period"),
        Option("Theo người", "per_head"),
        Option("Theo diện tích (m²)", "per_area_m2"),
        Option("Theo số xe", "per_vehicle")
    )

    val BILLING_UNITS = listOf(
        Option("kWh", "kwh"),
        Option("m³", "m3"),
        Option("phòng", "room"),
        Option("người", "person"),
        Option("m²", "m2"),
        Option("xe", "vehicle"),
        Option("ngày", "day"),
        Option("lần", "occurrence")
    )

    val OTHER_FLEX_UNITS = listOf(
        Option("phòng", "room"),
        Option("người", "person"),
        Option("ngày", "day"),
        Option("lần", "occurrence")
    )

    fun normalizeServiceType(raw: String): String {
        return when (raw.lowercase()) {
            "trash" -> "cleaning"
            else -> raw.lowercase()
        }
    }

    fun allowedRateKindsForType(typeCode: String): List<Option> {
        val codes = when (normalizeServiceType(typeCode)) {
            "wifi", "cleaning" -> listOf("fixed_per_period", "per_head")
            "parking" -> listOf("per_vehicle", "fixed_per_period")
            "maintenance" -> listOf("fixed_per_period", "per_area_m2")
            else -> listOf("fixed_per_period", "per_head", "per_area_m2", "per_vehicle", "flat")
        }
        return codes.mapNotNull { code -> RATE_KINDS.firstOrNull { it.code == code } }
    }

    fun defaultRateKindForType(typeCode: String): String {
        return when (normalizeServiceType(typeCode)) {
            "electricity", "water" -> "flat"
            "parking" -> "per_vehicle"
            else -> "fixed_per_period"
        }
    }

    fun defaultBillingUnitFor(typeCode: String, rateKindCode: String): String {
        return when (rateKindCode) {
            "per_head" -> "person"
            "per_area_m2" -> "m2"
            "per_vehicle" -> "vehicle"
            "fixed_per_period" -> "room"
            "flat" -> when (normalizeServiceType(typeCode)) {
                "electricity" -> "kwh"
                "water" -> "m3"
                else -> "occurrence"
            }
            else -> "room"
        }
    }

    fun unitLabelFor(billingUnitCode: String): String {
        return BILLING_UNITS.firstOrNull { it.code == billingUnitCode }?.label ?: billingUnitCode
    }

    fun defaultNameForType(typeCode: String): String {
        return when (normalizeServiceType(typeCode)) {
            "electricity" -> "Tiền điện sinh hoạt"
            "water" -> "Tiền nước sinh hoạt"
            "wifi" -> "Internet / Wifi"
            "cleaning" -> "Phí vệ sinh / rác"
            "parking" -> "Phí gửi xe"
            "maintenance" -> "Phí bảo trì"
            else -> ""
        }
    }

    fun isDefaultServiceName(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return true
        return listOf("electricity", "water", "wifi", "cleaning", "parking", "maintenance")
            .any { defaultNameForType(it).equals(trimmed, ignoreCase = true) }
    }

    fun priceHintForType(typeCode: String): String? {
        return when (normalizeServiceType(typeCode)) {
            "electricity" -> "4.000"
            "water" -> "15.000"
            "wifi" -> "100.000"
            "cleaning" -> "30.000"
            "parking" -> "80.000"
            "maintenance" -> "50.000"
            else -> null
        }
    }

    fun formatRateSummary(rate: RateItemDto): String {
        val numberFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))
        val priceVal = rate.unitPrice?.toDoubleOrNull()?.toLong() ?: 0L
        val formattedPrice = if (rate.rateKind == "tiered") {
            "Theo bậc thang"
        } else {
            "${numberFormat.format(priceVal)} đ"
        }
        val unitLabel = BILLING_UNITS.firstOrNull { it.code == rate.billingUnit }?.label ?: rate.billingUnit
        val kindLabel = RATE_KINDS.firstOrNull { it.code == rate.rateKind }?.label ?: rate.rateKind
        return "${rate.name}: $formattedPrice / $unitLabel ($kindLabel)"
    }

    fun showBillingSettingsSheet(
        context: Context,
        currentSetting: BillingSettingResponseDto?,
        canInheritBuilding: Boolean = false,
        onInheritBuilding: (() -> Unit)? = null,
        onSave: (paymentDueDay: Int, remindDay: Int?, botEnabled: Boolean) -> Unit
    ) {
        val dialog = BottomSheetDialog(context)
        val sheetView = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_billing_settings, null)
        dialog.setContentView(sheetView)

        val etDueDay = sheetView.findViewById<RentifyTextField>(R.id.etPaymentDueDay)
        val etRemindDay = sheetView.findViewById<RentifyTextField>(R.id.etRemindDay)
        val chipGroupDueDay = sheetView.findViewById<ChipGroup>(R.id.chipGroupDueDayQuick)
        val chipDay1 = sheetView.findViewById<Chip>(R.id.chipDueDay1)
        val chipDay5 = sheetView.findViewById<Chip>(R.id.chipDueDay5)
        val chipDay10 = sheetView.findViewById<Chip>(R.id.chipDueDay10)
        val chipDay15 = sheetView.findViewById<Chip>(R.id.chipDueDay15)
        val cardBotReminder = sheetView.findViewById<View>(R.id.cardBotReminder)
        val switchBot = sheetView.findViewById<MaterialSwitch>(R.id.switchBotEnabled)
        val btnInherit = sheetView.findViewById<MaterialButton>(R.id.btnInheritBuildingBilling)
        val btnCancel = sheetView.findViewById<MaterialButton>(R.id.btnCancelBillingSetting)
        val btnSave = sheetView.findViewById<MaterialButton>(R.id.btnSaveBillingSetting)

        etDueDay.textInputLayout.isExpandedHintEnabled = false
        etDueDay.textInputLayout.placeholderText = "5"
        etDueDay.editText.setSelectAllOnFocus(true)

        etRemindDay.textInputLayout.isExpandedHintEnabled = false
        etRemindDay.textInputLayout.placeholderText = "Tùy chọn"
        etRemindDay.editText.setSelectAllOnFocus(true)

        fun syncQuickDueDayChips() {
            when (etDueDay.text.trim().toIntOrNull()) {
                1 -> chipDay1.isChecked = true
                5 -> chipDay5.isChecked = true
                10 -> chipDay10.isChecked = true
                15 -> chipDay15.isChecked = true
                else -> chipGroupDueDay.clearCheck()
            }
        }

        chipDay1.setOnClickListener { etDueDay.text = "1"; etDueDay.setError(null) }
        chipDay5.setOnClickListener { etDueDay.text = "5"; etDueDay.setError(null) }
        chipDay10.setOnClickListener { etDueDay.text = "10"; etDueDay.setError(null) }
        chipDay15.setOnClickListener { etDueDay.text = "15"; etDueDay.setError(null) }

        etDueDay.editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (!s.isNullOrBlank()) etDueDay.setError(null)
                syncQuickDueDayChips()
            }
        })
        etRemindDay.editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                etRemindDay.setError(null)
            }
        })

        etDueDay.text = (currentSetting?.paymentDueDay ?: 5).toString()
        etRemindDay.text = currentSetting?.remindDay?.toString() ?: ""
        syncQuickDueDayChips()
        switchBot.isChecked = currentSetting?.botEnabled ?: true
        cardBotReminder.setOnClickListener { switchBot.toggle() }

        if (canInheritBuilding && onInheritBuilding != null) {
            btnInherit.visibility = View.VISIBLE
            btnInherit.setOnClickListener {
                onInheritBuilding()
                dialog.dismiss()
            }
        } else {
            btnInherit.visibility = View.GONE
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val dueDay = etDueDay.text.trim().toIntOrNull()
            if (dueDay == null || dueDay !in 1..28) {
                etDueDay.setError("Ngày từ 1 đến 28")
                return@setOnClickListener
            } else {
                etDueDay.setError(null)
            }

            val remindRaw = etRemindDay.text.trim()
            val remindDay: Int? = if (remindRaw.isEmpty()) {
                null
            } else {
                val parsed = remindRaw.toIntOrNull()
                if (parsed == null || parsed !in 1..28) {
                    etRemindDay.setError("Ngày từ 1 đến 28")
                    return@setOnClickListener
                }
                parsed
            }
            etRemindDay.setError(null)

            onSave(dueDay, remindDay, switchBot.isChecked)
            dialog.dismiss()
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
    }
}
