package com.rentify.app.landlord.ui.billing

import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.rentify.app.core.network.dto.invoice.InvoiceDetailResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceOtherFeeItemDto
import com.rentify.app.core.network.dto.invoice.PaymentRecordCashRequestDto
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.landlord.databinding.ActivityLandlordInvoiceDetailBinding
import com.rentify.app.landlord.databinding.BottomSheetRecordCashBinding
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import com.rentify.app.landlord.ui.common.StatusPalette

class LandlordInvoiceDetailActivity : BaseActivity<ActivityLandlordInvoiceDetailBinding>(
    ActivityLandlordInvoiceDetailBinding::inflate
) {
    private val billingViewModel: BillingViewModel by viewModels {
        BillingViewModelFactory(this)
    }

    private var invoiceId: String? = null
    private var currentInvoiceDetail: InvoiceDetailResponseDto? = null

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        invoiceId = intent.getStringExtra(EXTRA_INVOICE_ID)
        if (invoiceId.isNullOrBlank()) {
            showError("Không tìm thấy mã hóa đơn")
            finish()
            return
        }

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        billingViewModel.loadInvoiceDetail(invoiceId!!)
    }

    private fun renderDetail(detail: InvoiceDetailResponseDto) {
        currentInvoiceDetail = detail
        val context = this
        val numberFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))

        binding.tvInvoiceCode.text = detail.code.ifBlank { "HĐ-${detail.id.take(8)}" }
        binding.tvPeriod.text = "Kỳ thanh toán: ${detail.period}"
        binding.tvRoomName.text = detail.roomName.ifBlank { "Phòng" }
        binding.tvTenantName.text = detail.tenantName ?: "Chưa có tên"
        binding.tvDueDate.text = detail.dueDate.ifBlank { "Chưa cập nhật" }

        // Status badge
        val (statusText, textColor, bgColor) = when (detail.invoiceStatus.lowercase()) {
            "pending" -> Triple("Chờ phát hành", StatusPalette.warningText(this@LandlordInvoiceDetailActivity), StatusPalette.warningBg(this@LandlordInvoiceDetailActivity))
            "issued" -> Triple("Đã phát hành", StatusPalette.infoText(this@LandlordInvoiceDetailActivity), StatusPalette.infoBg(this@LandlordInvoiceDetailActivity))
            "paid" -> Triple("Đã thanh toán", StatusPalette.successText(this@LandlordInvoiceDetailActivity), StatusPalette.successBg(this@LandlordInvoiceDetailActivity))
            "partially_paid" -> Triple("Một phần", StatusPalette.warningText(this@LandlordInvoiceDetailActivity), StatusPalette.warningBg(this@LandlordInvoiceDetailActivity))
            "overdue" -> Triple("Quá hạn", StatusPalette.dangerText(this@LandlordInvoiceDetailActivity), StatusPalette.dangerBg(this@LandlordInvoiceDetailActivity))
            "void" -> Triple("Đã hủy", StatusPalette.neutralText(this@LandlordInvoiceDetailActivity), StatusPalette.neutralBg(this@LandlordInvoiceDetailActivity))
            else -> Triple(detail.invoiceStatus, StatusPalette.neutralText(this@LandlordInvoiceDetailActivity), StatusPalette.neutralBg(this@LandlordInvoiceDetailActivity))
        }

        binding.tvStatusBadge.text = statusText
        binding.tvStatusBadge.setTextColor(textColor)
        binding.tvStatusBadge.background = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = 16f
        }

        // Financials
        binding.tvRentAmount.text = "${numberFormat.format(detail.rentAmountLong)} ₫"
        binding.tvTotalAmount.text = "${numberFormat.format(detail.totalAmountLong)} ₫"
        binding.tvPaidAmount.text = "${numberFormat.format(detail.paidAmount)} ₫"
        binding.tvRemainingAmount.text = "${numberFormat.format(detail.remainingAmount)} ₫"

        // Render Services
        binding.layoutServicesContainer.removeAllViews()
        detail.effectiveServices.forEach { service ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 16
                }
            }

            val tvName = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = if (!service.usage.isNullOrBlank() && service.unit.isNotBlank()) {
                    "${service.name} (${service.usage} ${service.unit})"
                } else {
                    service.name
                }
                setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_text_secondary))
                textSize = 14f
            }

            val tvAmount = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                text = "${numberFormat.format(service.amount)} ₫"
                setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_text_primary))
                textSize = 14f
            }

            row.addView(tvName)
            row.addView(tvAmount)
            binding.layoutServicesContainer.addView(row)
        }

        // Render Other Fees
        binding.layoutOtherFeesContainer.removeAllViews()
        detail.otherFees.forEach { fee ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 16
                }
            }

            val tvName = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = fee.name
                setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_text_secondary))
                textSize = 14f
            }

            val tvAmount = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                text = "${numberFormat.format(fee.amountLong)} ₫"
                setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_text_primary))
                textSize = 14f
            }

            row.addView(tvName)
            row.addView(tvAmount)
            binding.layoutOtherFeesContainer.addView(row)
        }

        // Payment History
        binding.layoutPaymentsContainer.removeAllViews()
        if (detail.payments.isNotEmpty()) {
            binding.cardPaymentHistory.visibility = View.VISIBLE
            detail.payments.forEach { payment ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = 16
                    }
                }

                val headerRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }

                val tvMethod = TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    text = "${payment.paymentMethod.uppercase()} - ${payment.paidAt.take(10)}"
                    setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_text_primary))
                    textSize = 13f
                }

                val tvAmount = TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    text = "+${numberFormat.format(payment.amount)} ₫"
                    setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_success))
                    textSize = 14f
                }

                headerRow.addView(tvMethod)
                headerRow.addView(tvAmount)
                row.addView(headerRow)
                binding.layoutPaymentsContainer.addView(row)
            }
        } else {
            binding.cardPaymentHistory.visibility = View.GONE
        }

        // Void Reason
        if (detail.invoiceStatus == "void") {
            binding.cardVoidReason.visibility = View.VISIBLE
            binding.tvVoidReason.text = detail.voidReason ?: "Không có lý do chi tiết"
        } else {
            binding.cardVoidReason.visibility = View.GONE
        }

        // Bottom Actions Setup
        when (detail.invoiceStatus) {
            "pending" -> {
                binding.cardBottomActions.visibility = View.VISIBLE
                binding.btnIssueInvoice.visibility = View.VISIBLE
                binding.btnRecordCash.visibility = View.GONE
                binding.btnCancelInvoice.visibility = View.GONE
                binding.btnEditPendingExtras.visibility = View.VISIBLE

                binding.btnIssueInvoice.setOnClickListener {
                    billingViewModel.issueInvoices(listOf(detail.id))
                }
                binding.btnEditPendingExtras.setOnClickListener {
                    showEditPendingExtrasDialog(detail)
                }
            }
            "issued", "partially_paid", "overdue" -> {
                binding.cardBottomActions.visibility = View.VISIBLE
                binding.btnIssueInvoice.visibility = View.GONE
                binding.btnRecordCash.visibility = View.VISIBLE
                binding.btnCancelInvoice.visibility = View.VISIBLE
                binding.btnEditPendingExtras.visibility = View.GONE

                binding.btnRecordCash.setOnClickListener {
                    showRecordCashBottomSheet(detail)
                }
                binding.btnCancelInvoice.setOnClickListener {
                    showCancelInvoiceDialog(detail.id)
                }
            }
            else -> {
                binding.cardBottomActions.visibility = View.GONE
                binding.btnEditPendingExtras.visibility = View.GONE
            }
        }
    }

    private fun showEditPendingExtrasDialog(detail: InvoiceDetailResponseDto) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 16)
        }
        val firstFee = detail.otherFees.firstOrNull()
        val etFeeName = EditText(this).apply {
            hint = "Tên khoản phí phát sinh (VD: Đền bù / Phí khác)"
            setText(firstFee?.name ?: "")
        }
        val etFeeAmount = EditText(this).apply {
            hint = "Số tiền phí khác (VNĐ)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(firstFee?.amountLong?.toString() ?: "")
        }
        val etNote = EditText(this).apply {
            hint = "Ghi chú hóa đơn (tùy chọn)"
            setText(detail.note ?: "")
        }
        container.addView(etFeeName)
        container.addView(etFeeAmount)
        container.addView(etNote)

        AlertDialog.Builder(this)
            .setTitle("Cập nhật phí khác & ghi chú")
            .setView(container)
            .setPositiveButton("Lưu") { _, _ ->
                val fName = etFeeName.text?.toString()?.trim().orEmpty()
                val fAmount = etFeeAmount.text?.toString()?.trim()?.toLongOrNull() ?: 0L
                val note = etNote.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                val fees = if (fName.isNotEmpty() && fAmount > 0L) {
                    listOf(InvoiceOtherFeeItemDto(name = fName, amount = fAmount.toString()))
                } else {
                    emptyList()
                }
                billingViewModel.updatePendingInvoiceExtras(detail.id, fees, note)
            }
            .setNegativeButton("Hủy", null)
            .show().enableClearFocusOnTouchOutside()
    }

    private fun showRecordCashBottomSheet(detail: InvoiceDetailResponseDto) {
        val bottomSheet = BottomSheetDialog(this)
        val sheetBinding = BottomSheetRecordCashBinding.inflate(LayoutInflater.from(this))
        bottomSheet.setContentView(sheetBinding.root)

        val currentDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        sheetBinding.etCashAmount.setText(detail.remainingAmount.toString())
        sheetBinding.etCashPayerName.setText(detail.tenantName ?: "")
        sheetBinding.etCashPaymentDate.setText(currentDate)

        sheetBinding.btnConfirmCash.setOnClickListener {
            val amountStr = sheetBinding.etCashAmount.text?.toString()?.trim() ?: ""
            val amount = amountStr.toLongOrNull() ?: 0L
            val payerName = sheetBinding.etCashPayerName.text?.toString()?.trim() ?: ""
            val paymentDate = sheetBinding.etCashPaymentDate.text?.toString()?.trim() ?: ""
            val note = sheetBinding.etCashNote.text?.toString()?.trim()

            if (amount <= 0) {
                bottomSheet.showMessage("Số tiền thanh toán phải lớn hơn 0")
                return@setOnClickListener
            }
            if (payerName.isBlank()) {
                bottomSheet.showMessage("Vui lòng nhập tên người nộp")
                return@setOnClickListener
            }
            if (paymentDate.isBlank()) {
                bottomSheet.showMessage("Vui lòng nhập ngày thu tiền")
                return@setOnClickListener
            }

            val request = PaymentRecordCashRequestDto(
                invoiceId = detail.id,
                amount = amount,
                paymentDate = paymentDate,
                payerName = payerName,
                transactionId = "CASH-${UUID.randomUUID().toString().take(8)}",
                note = note
            )

            bottomSheet.dismiss()
            billingViewModel.recordCashPayment(request)
        }

        bottomSheet.show()
        bottomSheet.enableClearFocusOnTouchOutside()
    }

    private fun showCancelInvoiceDialog(invoiceId: String) {
        val input = EditText(this).apply {
            hint = "Nhập lý do hủy hóa đơn..."
            setPadding(48, 32, 48, 32)
        }

        AlertDialog.Builder(this)
            .setTitle("Hủy hóa đơn")
            .setMessage("Hóa đơn sau khi hủy sẽ không thể hoàn tác. Bạn có chắc chắn muốn hủy?")
            .setView(input)
            .setPositiveButton("Hủy hóa đơn") { _, _ ->
                val reason = input.text.toString().trim()
                if (reason.isBlank()) {
                    showMessage("Vui lòng nhập lý do hủy")
                    return@setPositiveButton
                }
                billingViewModel.cancelInvoice(invoiceId, reason)
            }
            .setNegativeButton("Đóng", null)
            .show().enableClearFocusOnTouchOutside()
    }

    override fun observeData() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    billingViewModel.invoiceDetailState.collect { state ->
                        binding.progressBar.visibility = View.GONE
                        when (state) {
                            is InvoiceDetailUiState.Success -> {
                                renderDetail(state.detail)
                            }
                            is InvoiceDetailUiState.Error -> {
                                showError(state.message)
                            }
                            InvoiceDetailUiState.Loading -> {
                                binding.progressBar.visibility = View.VISIBLE
                            }
                        }
                    }
                }

                launch {
                    billingViewModel.actionState.collect { state ->
                        when (state) {
                            is BillingActionUiState.Loading -> {
                                binding.progressBar.visibility = View.VISIBLE
                            }
                            is BillingActionUiState.Success -> {
                                binding.progressBar.visibility = View.GONE
                                showSuccess(state.message)
                                billingViewModel.resetActionState()
                                invoiceId?.let { billingViewModel.loadInvoiceDetail(it) }
                            }
                            is BillingActionUiState.Error -> {
                                binding.progressBar.visibility = View.GONE
                                showError(state.message)
                                billingViewModel.resetActionState()
                            }
                            BillingActionUiState.Idle -> {}
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_INVOICE_ID = "extra_invoice_id"
    }
}

