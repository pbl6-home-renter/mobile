package com.rentify.app.landlord.ui.common

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountDto
import com.rentify.app.core.ui.component.RentifyDropdownField
import com.rentify.app.core.ui.component.RentifyTextField
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.landlord.R

object ReceivingAccountBottomSheetHelper {

    private val bankOptions = listOf(
        "MB - Ngân hàng Quân Đội" to "MB",
        "VCB - Vietcombank" to "VCB",
        "TCB - Techcombank" to "TCB",
        "ACB - Á Châu" to "ACB",
        "BIDV - Đầu tư & Phát triển" to "BIDV",
        "CTG - VietinBank" to "CTG",
        "VPB - VPBank" to "VPB",
        "TPB - TPBank" to "TPB",
        "STB - Sacombank" to "STB",
        "VIB - Quốc tế VIB" to "VIB",
        "HDB - HDBank" to "HDB",
        "MSB - Hàng Hải MSB" to "MSB",
        "OCB - Phương Đông" to "OCB",
        "SHB - Sài Gòn Hà Nội" to "SHB",
        "Khác (nhập mã ngân hàng)" to ""
    )

    private val accountRegex = Regex("^[0-9]{6,20}$")

    fun show(
        context: Context,
        currentAccount: PaymentReceivingAccountDto?,
        dismissOnSave: Boolean = true,
        onSave: (bankCode: String, accountNumber: String) -> Unit
    ): BottomSheetDialog {
        val dialog = BottomSheetDialog(context)
        val sheetView = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_vietqr_config, null)
        dialog.setContentView(sheetView)

        val layoutVerifiedCard = sheetView.findViewById<View>(R.id.layoutVerifiedAccountCard)
        val tvVerifiedInfo = sheetView.findViewById<TextView>(R.id.tvVerifiedAccountInfo)
        val tvVerifiedHolder = sheetView.findViewById<TextView>(R.id.tvVerifiedAccountHolder)
        val actvBank = sheetView.findViewById<RentifyDropdownField>(R.id.actvReceivingBank)
        val etCustomBankCode = sheetView.findViewById<RentifyTextField>(R.id.etCustomBankCode)
        val etAccountNumber = sheetView.findViewById<RentifyTextField>(R.id.etAccountNumber)
        val btnSave = sheetView.findViewById<Button>(R.id.btnSaveVietQr)

        etCustomBankCode.textInputLayout.isExpandedHintEnabled = false
        etCustomBankCode.textInputLayout.placeholderText = "MB"
        etAccountNumber.textInputLayout.isExpandedHintEnabled = false
        etAccountNumber.textInputLayout.placeholderText = "0987654321"

        var selectedBankCode = ""
        actvBank.setItems(bankOptions.map { it.first })
        actvBank.setOnItemClickListener { _, _, position, _ ->
            val code = bankOptions.getOrNull(position)?.second.orEmpty()
            selectedBankCode = code
            etCustomBankCode.visibility = if (code.isEmpty()) View.VISIBLE else View.GONE
            actvBank.setError(null)
            etCustomBankCode.setError(null)
        }

        if (currentAccount != null) {
            layoutVerifiedCard.visibility = View.VISIBLE
            tvVerifiedInfo.text = "${currentAccount.bankCode} - ${currentAccount.accountNumber}"
            tvVerifiedHolder.text = "Chủ tài khoản: ${currentAccount.accountName}"
            val matchedIndex = bankOptions.indexOfFirst {
                it.second.equals(currentAccount.bankCode, ignoreCase = true)
            }
            if (matchedIndex >= 0) {
                selectedBankCode = bankOptions[matchedIndex].second
                actvBank.setText(bankOptions[matchedIndex].first, false)
                etCustomBankCode.visibility = View.GONE
            } else {
                selectedBankCode = ""
                actvBank.setText(bankOptions.last().first, false)
                etCustomBankCode.visibility = View.VISIBLE
                etCustomBankCode.text = currentAccount.bankCode
            }
            etAccountNumber.text = currentAccount.accountNumber
        } else {
            selectedBankCode = bankOptions.first().second
            actvBank.setText(bankOptions.first().first, false)
        }

        btnSave.setOnClickListener {
            val bankCode = if (selectedBankCode.isNotEmpty()) {
                selectedBankCode
            } else {
                etCustomBankCode.text.trim().uppercase()
            }
            val accountNumber = etAccountNumber.text.trim()

            var hasError = false
            if (bankCode.length !in 2..20) {
                if (selectedBankCode.isEmpty()) {
                    etCustomBankCode.setError("Mã ngân hàng từ 2 đến 20 ký tự")
                } else {
                    actvBank.setError("Vui lòng chọn ngân hàng")
                }
                hasError = true
            } else {
                actvBank.setError(null)
                etCustomBankCode.setError(null)
            }

            if (!accountRegex.matches(accountNumber)) {
                etAccountNumber.setError("Số tài khoản gồm 6 đến 20 chữ số")
                hasError = true
            } else {
                etAccountNumber.setError(null)
            }

            if (hasError) return@setOnClickListener

            onSave(bankCode, accountNumber)
            if (dismissOnSave) {
                dialog.dismiss()
            }
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
        return dialog
    }
}
