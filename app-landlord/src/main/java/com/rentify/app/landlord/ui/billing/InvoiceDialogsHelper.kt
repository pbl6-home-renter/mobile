package com.rentify.app.landlord.ui.billing

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import coil.load
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.rentify.app.core.network.dto.invoice.InvoiceListResponseDto
import com.rentify.app.core.network.dto.payment.InvoicePaymentQrResponseDto
import com.rentify.app.core.network.dto.payment.PaymentReviewItemDto
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object InvoiceDialogsHelper {

    private val numberFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))

    fun showQrBottomSheet(context: Context, qr: InvoicePaymentQrResponseDto) {
        val dialog = BottomSheetDialog(context)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 48, 48, 64)
        }

        val title = TextView(context).apply {
            text = "Mã QR thanh toán"
            textSize = 18f
            setTextColor(context.getColor(com.rentify.app.core.ui.R.color.rentify_text_primary))
        }
        container.addView(title)

        val ivQr = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(520, 520).apply { topMargin = 32 }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        ivQr.load(qr.qrUrl)
        container.addView(ivQr)

        val info = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 24 }
            text = buildString {
                appendLine("Ngân hàng: ${qr.bankCode}")
                appendLine("Số tài khoản: ${qr.accountNumber}")
                appendLine("Chủ tài khoản: ${qr.accountName}")
                appendLine("Số tiền: ${numberFormat.format(qr.amountLong)} ₫")
                append("Nội dung: ${qr.code}")
            }
            textSize = 14f
            setTextColor(context.getColor(com.rentify.app.core.ui.R.color.rentify_text_secondary))
        }
        container.addView(info)

        val btnClose = MaterialButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 32 }
            text = "Đóng"
            setOnClickListener { dialog.dismiss() }
        }
        container.addView(btnClose)

        dialog.setContentView(container)
        dialog.show()
    }

    fun showEvidenceImagesDialog(context: Context, urls: List<String>, title: String = "Ảnh minh chứng công tơ") {
        if (urls.isEmpty()) return
        val scroll = ScrollView(context)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 24, 36, 24)
        }
        urls.forEach { url ->
            val iv = ImageView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    680
                ).apply { bottomMargin = 24 }
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            iv.load(url)
            container.addView(iv)
        }
        scroll.addView(container)
        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton("Đóng", null)
            .show()
    }

    fun showAdjustReceiptDialog(
        context: Context,
        onConfirm: (delta: String, reason: String) -> Unit
    ) {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val tilDelta = TextInputLayout(context).apply { hint = "Số tiền điều chỉnh (+/- VNĐ)" }
        val etDelta = TextInputEditText(context).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
        }
        tilDelta.addView(etDelta)

        val tilReason = TextInputLayout(context).apply {
            hint = "Lý do điều chỉnh *"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 24 }
        }
        val etReason = TextInputEditText(context)
        tilReason.addView(etReason)

        container.addView(tilDelta)
        container.addView(tilReason)

        MaterialAlertDialogBuilder(context)
            .setTitle("Điều chỉnh phiếu thu")
            .setView(container)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xác nhận") { _, _ ->
                val delta = etDelta.text?.toString()?.trim().orEmpty()
                val reason = etReason.text?.toString()?.trim().orEmpty()
                if (delta.isNotBlank() && delta != "0" && reason.isNotBlank()) {
                    onConfirm(delta, reason)
                }
            }
            .show()
    }

    fun showRefundDialog(
        context: Context,
        defaultAmount: String,
        onConfirm: (amount: String, occurredAtIso: String, reason: String) -> Unit
    ) {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val tilAmount = TextInputLayout(context).apply { hint = "Số tiền hoàn (VNĐ) *" }
        val etAmount = TextInputEditText(context).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(defaultAmount)
        }
        tilAmount.addView(etAmount)

        val tilReason = TextInputLayout(context).apply {
            hint = "Lý do hoàn tiền *"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 24 }
        }
        val etReason = TextInputEditText(context)
        tilReason.addView(etReason)

        container.addView(tilAmount)
        container.addView(tilReason)

        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        MaterialAlertDialogBuilder(context)
            .setTitle("Ghi nhận hoàn tiền thu thừa")
            .setView(container)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xác nhận") { _, _ ->
                val amount = etAmount.text?.toString()?.trim().orEmpty()
                val reason = etReason.text?.toString()?.trim().orEmpty()
                if ((amount.toLongOrNull() ?: 0L) > 0L && reason.isNotBlank()) {
                    onConfirm(amount, isoFormatter.format(Date()), reason)
                }
            }
            .show()
    }

    fun showReviewReceiptsBottomSheet(
        context: Context,
        reviewItems: List<PaymentReviewItemDto>,
        targetInvoices: List<InvoiceListResponseDto>,
        onAllocate: (receiptId: String, invoiceId: String, reason: String) -> Unit
    ) {
        val dialog = BottomSheetDialog(context)
        val scroll = ScrollView(context)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 64)
        }

        val title = TextView(context).apply {
            text = "Giao dịch SePay cần tra soát (${reviewItems.size})"
            textSize = 17f
            setTextColor(context.getColor(com.rentify.app.core.ui.R.color.rentify_text_primary))
        }
        container.addView(title)

        if (reviewItems.isEmpty()) {
            val empty = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 24 }
                text = "Không có giao dịch nào cần tra soát."
                textSize = 14f
                setTextColor(context.getColor(com.rentify.app.core.ui.R.color.rentify_text_secondary))
            }
            container.addView(empty)
        } else {
            reviewItems.forEach { item ->
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(24, 24, 24, 24)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 24 }
                    setBackgroundColor(0xFFF8FAFC.toInt())
                }
                val tvInfo = TextView(context).apply {
                    text = "${item.bankCode} · ${numberFormat.format(item.amountLong)} ₫\n" +
                        "Ngày: ${item.occurredAt.take(10)}\n" +
                        "Nội dung: ${item.content ?: "Không có"}"
                    textSize = 13f
                    setTextColor(context.getColor(com.rentify.app.core.ui.R.color.rentify_text_primary))
                }
                val btnAlloc = MaterialButton(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 16 }
                    text = "Phân bổ vào hóa đơn"
                    isEnabled = targetInvoices.isNotEmpty()
                    setOnClickListener {
                        showAllocateDialog(context, item, targetInvoices) { invId, reason ->
                            dialog.dismiss()
                            onAllocate(item.id, invId, reason)
                        }
                    }
                }
                card.addView(tvInfo)
                card.addView(btnAlloc)
                container.addView(card)
            }
        }

        scroll.addView(container)
        dialog.setContentView(scroll)
        dialog.enableClearFocusOnTouchOutside()
        dialog.show()
    }

    private fun showAllocateDialog(
        context: Context,
        item: PaymentReviewItemDto,
        invoices: List<InvoiceListResponseDto>,
        onConfirm: (invoiceId: String, reason: String) -> Unit
    ) {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val labels = invoices.map { "${it.code.ifBlank { it.id.take(8) }} · ${it.roomName} (${it.period})" }
        val actv = AutoCompleteTextView(context).apply {
            hint = "Chọn hóa đơn đích *"
            setAdapter(ArrayAdapter(context, android.R.layout.simple_dropdown_item_1line, labels))
            isFocusable = false
            setOnClickListener { showDropDown() }
        }
        var selectedInvoiceId = invoices.firstOrNull()?.id.orEmpty()
        if (labels.isNotEmpty()) {
            actv.setText(labels.first(), false)
        }
        actv.setOnItemClickListener { _, _, position, _ ->
            selectedInvoiceId = invoices[position].id
        }

        val tilReason = TextInputLayout(context).apply {
            hint = "Lý do phân bổ *"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 24 }
        }
        val etReason = TextInputEditText(context)
        tilReason.addView(etReason)

        container.addView(actv)
        container.addView(tilReason)

        MaterialAlertDialogBuilder(context)
            .setTitle("Phân bổ ${numberFormat.format(item.amountLong)} ₫")
            .setView(container)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Phân bổ") { _, _ ->
                val reason = etReason.text?.toString()?.trim().orEmpty()
                if (selectedInvoiceId.isNotBlank() && reason.isNotBlank()) {
                    onConfirm(selectedInvoiceId, reason)
                }
            }
            .show()
    }
}
