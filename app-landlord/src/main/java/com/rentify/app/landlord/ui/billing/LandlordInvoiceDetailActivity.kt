package com.rentify.app.landlord.ui.billing

import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.viewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.RoomApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.core.network.dto.invoice.InvoiceDetailResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceOtherFeeItemDto
import com.rentify.app.core.network.dto.payment.PaymentHistoryItemDto
import com.rentify.app.core.network.dto.payment.PaymentManualReceiptRequestDto
import com.rentify.app.core.network.dto.payment.PaymentSummaryDto
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.landlord.data.repository.LandlordRoomRepositoryImpl
import com.rentify.app.landlord.databinding.ActivityLandlordInvoiceDetailBinding
import com.rentify.app.landlord.databinding.BottomSheetRecordReceiptBinding
import com.rentify.app.landlord.ui.common.LandlordAccountLockState
import com.rentify.app.landlord.ui.common.StatusPalette
import com.rentify.app.landlord.ui.property.RoomDetailUiState
import com.rentify.app.landlord.ui.property.RoomViewModel
import com.rentify.app.landlord.ui.property.RoomViewModelFactory
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class LandlordInvoiceDetailActivity : BaseActivity<ActivityLandlordInvoiceDetailBinding>(
    ActivityLandlordInvoiceDetailBinding::inflate
) {
    private val billingViewModel: BillingViewModel by viewModels {
        BillingViewModelFactory(this)
    }

    private val roomViewModel: RoomViewModel by viewModels {
        RoomViewModelFactory(this)
    }

    private var invoiceId: String? = null
    private var currentInvoiceDetail: InvoiceDetailResponseDto? = null
    private var loadedRoomIdForBuilding: String? = null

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

        binding.btnLoadMoreHistory.setOnClickListener {
            billingViewModel.loadMorePaymentHistory(invoiceId!!)
        }

        billingViewModel.loadInvoiceDetail(invoiceId!!)
        billingViewModel.loadPaymentInfo(invoiceId!!)
    }

    private fun renderDetail(detail: InvoiceDetailResponseDto) {
        currentInvoiceDetail = detail
        val context = this
        val numberFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))

        binding.tvInvoiceCode.text = detail.code.ifBlank { "HĐ-${detail.id.take(8)}" }
        binding.tvPeriod.text = detail.period
        binding.tvRoomName.text = detail.roomName.ifBlank { "Phòng" }
        binding.tvTenantName.text = detail.tenantName ?: "Chưa có tên"
        val phone = detail.tenantPhone?.trim().orEmpty()
        binding.tvTenantPhone.isVisible = phone.isNotEmpty()
        binding.tvTenantPhone.text = phone

        if (detail.roomId.isNotBlank() && loadedRoomIdForBuilding != detail.roomId) {
            loadedRoomIdForBuilding = detail.roomId
            roomViewModel.loadRoomDetail(detail.roomId)
        }

        // Status badge
        val (statusText, textColor, bgColor) = when (detail.invoiceStatus.lowercase()) {
            "pending" -> Triple("Chờ phát hành", StatusPalette.warningText(this@LandlordInvoiceDetailActivity), StatusPalette.warningBg(this@LandlordInvoiceDetailActivity))
            "issued" -> Triple("Đã phát hành", StatusPalette.infoText(this@LandlordInvoiceDetailActivity), StatusPalette.infoBg(this@LandlordInvoiceDetailActivity))
            "paid" -> Triple("Đã thanh toán", StatusPalette.successText(this@LandlordInvoiceDetailActivity), StatusPalette.successBg(this@LandlordInvoiceDetailActivity))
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

        val unitRent = detail.rentUnitPrice?.toDoubleOrNull()?.toLong()
        val rentRatio = detail.rentProrateRatio?.toDoubleOrNull()
        if (unitRent != null && rentRatio != null && rentRatio < 1.0) {
            val pct = Math.round(rentRatio * 100.0)
            binding.tvRentProrateInfo.isVisible = true
            binding.tvRentProrateInfo.text = "Đơn giá ${numberFormat.format(unitRent)} ₫ × $pct% thời gian ở"
        } else {
            binding.tvRentProrateInfo.isVisible = false
        }

        // Render Services / Breakdown
        binding.layoutServicesContainer.removeAllViews()
        if (detail.breakdown.isNotEmpty()) {
            detail.breakdown.forEach { item ->
                val itemBox = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 16 }
                }

                val topRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }
                val tvName = TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    text = if (item.unit.isNotBlank()) "${item.name} (${item.quantity} ${item.unit})" else item.name
                    setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_text_secondary))
                    textSize = 14f
                }
                val tvAmount = TextView(context).apply {
                    text = "${numberFormat.format(item.amountLong)} ₫"
                    setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_text_primary))
                    textSize = 14f
                }
                topRow.addView(tvName)
                topRow.addView(tvAmount)
                itemBox.addView(topRow)

                val metaParts = buildList {
                    if (!item.previousReading.isNullOrBlank() && !item.currentReading.isNullOrBlank()) {
                        add("Chỉ số: ${item.previousReading} → ${item.currentReading}")
                    }
                    if (!item.serviceStart.isNullOrBlank() && !item.serviceEnd.isNullOrBlank()) {
                        add("${item.serviceStart} ~ ${item.serviceEnd}")
                    }
                    val ratioVal = item.prorateRatio?.toDoubleOrNull()
                    if (ratioVal != null && ratioVal < 1.0) {
                        add("Tỷ lệ: ${Math.round(ratioVal * 100)}%")
                    }
                }
                if (metaParts.isNotEmpty()) {
                    val tvMeta = TextView(context).apply {
                        text = metaParts.joinToString(" · ")
                        setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_text_muted))
                        textSize = 12f
                    }
                    itemBox.addView(tvMeta)
                }

                if (item.tierDetail.isNotEmpty()) {
                    val tierText = item.tierDetail.joinToString("\n") { tier ->
                        val range = if (tier.to != null) "${tier.from}-${tier.to}" else "${tier.from}+"
                        val price = tier.price.toDoubleOrNull()?.toLong() ?: 0L
                        val amt = tier.amount.toDoubleOrNull()?.toLong() ?: 0L
                        "• Bậc ${tier.step} ($range): ${tier.quantity} × ${numberFormat.format(price)} ₫ = ${numberFormat.format(amt)} ₫"
                    }
                    val tvTier = TextView(context).apply {
                        text = tierText
                        setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_text_muted))
                        textSize = 11f
                        setPadding(0, 4, 0, 0)
                    }
                    itemBox.addView(tvTier)
                }

                if (item.evidenceMediaIds.isNotEmpty()) {
                    val btnEvidence = TextView(context).apply {
                        text = "Xem ảnh công tơ (${item.evidenceMediaIds.size})"
                        setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_primary))
                        textSize = 12f
                        setPadding(0, 6, 0, 0)
                        setOnClickListener {
                            billingViewModel.resolveMediaUrls(item.evidenceMediaIds) { urls ->
                                if (urls.isEmpty()) {
                                    showError("Không tải được ảnh công tơ")
                                } else {
                                    InvoiceDialogsHelper.showEvidenceImagesDialog(context, urls)
                                }
                            }
                        }
                    }
                    itemBox.addView(btnEvidence)
                }

                binding.layoutServicesContainer.addView(itemBox)
            }
        } else {
            detail.effectiveServices.forEach { service ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 16 }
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

        val isLocked = LandlordAccountLockState.isLocked

        // Void Reason & Replacement Reference
        val voidedId = detail.voidedInvoiceId
        binding.cardVoidedReference.isVisible = !voidedId.isNullOrBlank()
        if (!voidedId.isNullOrBlank()) {
            binding.cardVoidedReference.setOnClickListener {
                startActivity(Intent(this, LandlordInvoiceDetailActivity::class.java).putExtra(EXTRA_INVOICE_ID, voidedId))
            }
        }

        if (detail.invoiceStatus == "void") {
            binding.cardVoidReason.visibility = View.VISIBLE
            binding.tvVoidReason.text = detail.voidReason ?: "Không có lý do chi tiết"
            binding.btnRegenerateInvoice.isVisible = !isLocked
            binding.btnRegenerateInvoice.setOnClickListener {
                regenerateVoidedInvoice(detail)
            }
        } else {
            binding.cardVoidReason.visibility = View.GONE
            binding.btnRegenerateInvoice.isVisible = false
        }

        // Bottom Actions Setup
        if (isLocked) {
            binding.cardBottomActions.visibility = View.GONE
            binding.btnEditPendingExtras.visibility = View.GONE
        } else when (detail.invoiceStatus) {
            "pending" -> {
                binding.cardBottomActions.visibility = View.VISIBLE
                binding.btnIssueInvoice.visibility = View.VISIBLE
                binding.layoutActionRow.visibility = View.GONE
                binding.btnMarkPaid.visibility = View.GONE
                binding.btnEditPendingExtras.visibility = View.VISIBLE

                binding.btnIssueInvoice.setOnClickListener {
                    billingViewModel.issueInvoices(listOf(detail.id))
                }
                binding.btnEditPendingExtras.setOnClickListener {
                    showEditPendingExtrasDialog(detail)
                }
            }
            "issued" -> {
                binding.cardBottomActions.visibility = View.VISIBLE
                binding.btnIssueInvoice.visibility = View.GONE
                binding.layoutActionRow.visibility = View.VISIBLE
                binding.btnRecordCash.visibility = View.VISIBLE
                binding.btnCancelInvoice.visibility = View.VISIBLE
                binding.btnMarkPaid.visibility = View.VISIBLE
                binding.btnEditPendingExtras.visibility = View.GONE

                binding.btnRecordCash.setOnClickListener {
                    showRecordReceiptBottomSheet()
                }
                binding.btnMarkPaid.setOnClickListener {
                    showMarkPaidDialog(detail.id)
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

    private fun regenerateVoidedInvoice(detail: InvoiceDetailResponseDto) {
        lifecycleScope.launch {
            val tokenDataStore = TokenDataStore(applicationContext)
            val roomApi = NetworkClient.createService<RoomApiService>(
                tokenProvider = { runBlocking { tokenDataStore.accessToken.first() } }
            )
            val roomResult = LandlordRoomRepositoryImpl(roomApi).getRoomDetail(detail.roomId)
            val buildingId = (roomResult as? NetworkResult.Success)?.data?.data?.buildingId
            if (buildingId.isNullOrBlank()) {
                showError("Không xác định được tòa nhà của phòng này")
                return@launch
            }
            billingViewModel.regenerateVoidedInvoice(buildingId, detail.roomId, detail.contractId, detail.period)
        }
    }

    private fun renderPaymentSummary(summary: PaymentSummaryDto) {
        val numberFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))
        fun money(value: String) = "${numberFormat.format(value.toLongOrNull() ?: 0L)} ₫"
        binding.tvPaidAmount.text = money(summary.collectedAmount)
        binding.tvRemainingAmount.text = money(summary.remainingAmount)

        val excessLong = summary.excessAmount.toLongOrNull() ?: 0L
        val remainingLong = summary.remainingAmount.toLongOrNull() ?: 0L
        val extras = buildList {
            if (excessLong > 0L) add("Thu thừa: ${money(summary.excessAmount)}")
            if ((summary.refundedAmount.toLongOrNull() ?: 0L) > 0L) add("Đã hoàn: ${money(summary.refundedAmount)}")
        }
        binding.tvPaymentExtra.visibility = if (extras.isEmpty()) View.GONE else View.VISIBLE
        binding.tvPaymentExtra.text = extras.joinToString(" · ")

        val isLocked = LandlordAccountLockState.isLocked
        val status = currentInvoiceDetail?.invoiceStatus
        binding.btnShowQr.isVisible = !isLocked && status == "issued" && remainingLong > 0L
        binding.btnShowQr.setOnClickListener {
            invoiceId?.let { billingViewModel.loadInvoiceQr(it) }
        }

        binding.btnRecordRefund.isVisible = !isLocked && excessLong > 0L
        binding.btnRecordRefund.setOnClickListener {
            InvoiceDialogsHelper.showRefundDialog(this, summary.excessAmount) { amount, occurredAt, reason ->
                invoiceId?.let { billingViewModel.recordRefund(it, amount, occurredAt, reason) }
            }
        }
    }

    private fun renderPaymentHistory(items: List<PaymentHistoryItemDto>, hasMore: Boolean) {
        val numberFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))
        binding.layoutPaymentsContainer.removeAllViews()
        binding.cardPaymentHistory.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        binding.btnLoadMoreHistory.visibility = if (hasMore) View.VISIBLE else View.GONE

        items.forEach { item ->
            val amount = item.amount.toLongOrNull() ?: 0L
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 16 }
            }
            val tvLabel = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = "${historyLabel(item)} - ${item.occurredAt.take(10)}"
                setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_text_primary))
                textSize = 13f
            }
            val tvAmount = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                val sign = if (amount >= 0) "+" else "-"
                text = "$sign${numberFormat.format(kotlin.math.abs(amount))} ₫"
                setTextColor(
                    getColor(
                        if (amount >= 0) com.rentify.app.core.ui.R.color.rentify_success
                        else com.rentify.app.core.ui.R.color.rentify_error
                    )
                )
                textSize = 14f
            }
            row.addView(tvLabel)
            row.addView(tvAmount)
            val receiptId = item.receiptId ?: item.id.takeIf { item.kind == "receipt" }
            if (!LandlordAccountLockState.isLocked && item.kind == "receipt" && item.method != "sepay" && !receiptId.isNullOrBlank()) {
                val btnAdjust = TextView(this).apply {
                    text = "Điều chỉnh"
                    setTextColor(getColor(com.rentify.app.core.ui.R.color.rentify_primary))
                    textSize = 12f
                    setPadding(16, 0, 0, 0)
                    setOnClickListener {
                        InvoiceDialogsHelper.showAdjustReceiptDialog(this@LandlordInvoiceDetailActivity) { delta, reason ->
                            invoiceId?.let { invId ->
                                billingViewModel.adjustManualReceipt(invId, receiptId, delta, reason)
                            }
                        }
                    }
                }
                row.addView(btnAdjust)
            }
            binding.layoutPaymentsContainer.addView(row)
        }
    }

    private fun historyLabel(item: PaymentHistoryItemDto): String = when (item.kind) {
        "receipt" -> when (item.method) {
            "sepay" -> "Chuyển khoản SePay"
            "cash" -> "Tiền mặt"
            "external_transfer" -> "Chuyển khoản ngoài SePay"
            else -> "Khoản thu"
        }
        "adjustment" -> "Điều chỉnh"
        "refund" -> "Hoàn tiền"
        else -> item.kind
    }

    private fun showMarkPaidDialog(invoiceId: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Xác nhận thu đủ")
            .setMessage("Xác nhận hóa đơn này đã được thu đủ? Hóa đơn sẽ chuyển sang trạng thái Đã thanh toán.")
            .setPositiveButton("Xác nhận") { _, _ -> billingViewModel.markInvoicePaid(invoiceId) }
            .setNegativeButton("Đóng", null)
            .show()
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

        MaterialAlertDialogBuilder(this)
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

    private fun showRecordReceiptBottomSheet() {
        val invoiceId = invoiceId ?: return
        val bottomSheet = BottomSheetDialog(this)
        val sheetBinding = BottomSheetRecordReceiptBinding.inflate(LayoutInflater.from(this))
        bottomSheet.setContentView(sheetBinding.root)

        val methods = listOf("Tiền mặt" to "cash", "Chuyển khoản ngoài SePay" to "external_transfer")
        var selectedMethod = methods.first().second
        sheetBinding.ddReceiptMethod.setItems(methods.map { it.first })
        sheetBinding.ddReceiptMethod.setText(methods.first().first, false)
        sheetBinding.ddReceiptMethod.setOnItemClickListener { _, _, position, _ ->
            selectedMethod = methods[position].second
            sheetBinding.cbAcknowledgeOutsideSepay.visibility =
                if (selectedMethod == "external_transfer") View.VISIBLE else View.GONE
        }

        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sheetBinding.etReceiptAmount.text = billingViewModel.paymentSummary.value?.remainingAmount
            ?.takeIf { (it.toLongOrNull() ?: 0L) > 0L }.orEmpty()
        sheetBinding.etReceiptDate.text = dateFormat.format(Date())

        val idempotencyKey = UUID.randomUUID().toString()

        sheetBinding.btnConfirmReceipt.setOnClickListener {
            val amount = sheetBinding.etReceiptAmount.text.trim().toLongOrNull() ?: 0L
            val note = sheetBinding.etReceiptNote.text.trim()
            val occurredAt = parseOccurredAt(sheetBinding.etReceiptDate.text.trim(), dateFormat)

            if (amount <= 0) {
                bottomSheet.showMessage("Số tiền phải lớn hơn 0")
                return@setOnClickListener
            }
            if (occurredAt == null) {
                bottomSheet.showMessage("Ngày thu không hợp lệ (YYYY-MM-DD)")
                return@setOnClickListener
            }
            if (note.isBlank() || note.length > 500) {
                bottomSheet.showMessage("Vui lòng nhập ghi chú (tối đa 500 ký tự)")
                return@setOnClickListener
            }
            val isExternal = selectedMethod == "external_transfer"
            if (isExternal && !sheetBinding.cbAcknowledgeOutsideSepay.isChecked) {
                bottomSheet.showMessage("Vui lòng xác nhận khoản chuyển khoản không đi qua SePay")
                return@setOnClickListener
            }

            val request = PaymentManualReceiptRequestDto(
                amount = amount.toString(),
                method = selectedMethod,
                occurredAt = occurredAt,
                note = note,
                acknowledgedOutsideSepay = if (isExternal) true else null
            )

            bottomSheet.dismiss()
            billingViewModel.recordManualReceipt(invoiceId, request, idempotencyKey)
        }

        bottomSheet.show()
        bottomSheet.enableClearFocusOnTouchOutside()
    }

    private fun parseOccurredAt(dateText: String, dateFormat: SimpleDateFormat): String? {
        val date = runCatching { dateFormat.apply { isLenient = false }.parse(dateText) }.getOrNull() ?: return null
        val now = Calendar.getInstance()
        val calendar = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, now.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, now.get(Calendar.MINUTE))
            set(Calendar.SECOND, now.get(Calendar.SECOND))
        }
        if (calendar.after(now)) return null
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(calendar.time)
    }

    private fun showCancelInvoiceDialog(invoiceId: String) {
        val input = EditText(this).apply {
            hint = "Nhập lý do hủy hóa đơn..."
            setPadding(48, 32, 48, 32)
        }

        MaterialAlertDialogBuilder(this)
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
                    roomViewModel.roomDetailState.collect { state ->
                        if (state is RoomDetailUiState.Success) {
                            val bName = state.room.buildingName.trim()
                            binding.tvBuildingName.isVisible = bName.isNotEmpty()
                            binding.tvBuildingName.text = bName
                        }
                    }
                }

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
                    billingViewModel.paymentSummary.collect { summary ->
                        summary?.let { renderPaymentSummary(it) }
                    }
                }

                launch {
                    combine(
                        billingViewModel.paymentHistory,
                        billingViewModel.historyNextCursor
                    ) { items, cursor -> items to (cursor != null) }
                        .collect { (items, hasMore) -> renderPaymentHistory(items, hasMore) }
                }

                launch {
                    billingViewModel.invoiceQr.collect { qr ->
                        if (qr != null) {
                            InvoiceDialogsHelper.showQrBottomSheet(this@LandlordInvoiceDetailActivity, qr)
                            billingViewModel.clearInvoiceQr()
                        }
                    }
                }

                launch {
                    billingViewModel.regeneratedInvoiceId.collect { newId ->
                        if (!newId.isNullOrBlank()) {
                            billingViewModel.clearRegeneratedInvoiceId()
                            startActivity(
                                Intent(this@LandlordInvoiceDetailActivity, LandlordInvoiceDetailActivity::class.java)
                                    .putExtra(EXTRA_INVOICE_ID, newId)
                            )
                            finish()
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

