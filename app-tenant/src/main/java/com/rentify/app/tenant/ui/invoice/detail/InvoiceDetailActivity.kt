package com.rentify.app.tenant.ui.invoice.detail

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.client.NetworkConfig
import com.rentify.app.core.network.dto.invoice.InvoiceDetailResponseDto
import com.rentify.app.core.network.dto.payment.PaymentHistoryItemDto
import com.rentify.app.core.network.dto.payment.PaymentSummaryDto
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.toDisplayDate
import com.rentify.app.core.ui.extension.toVnd
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.core.ui.R as CoreR
import com.rentify.app.tenant.databinding.ActivityInvoiceDetailBinding
import com.rentify.app.tenant.ui.chat.detail.PhotoViewerDialogFragment
import com.rentify.app.tenant.ui.invoice.InvoiceUiHelper
import com.rentify.app.tenant.ui.myroom.VietQrBottomSheetDialog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.math.roundToInt

class InvoiceDetailActivity : BaseActivity<ActivityInvoiceDetailBinding>(ActivityInvoiceDetailBinding::inflate) {

    private val viewModel: InvoiceDetailViewModel by viewModels {
        InvoiceDetailViewModelFactory(this)
    }

    private lateinit var serviceAdapter: InvoiceServiceAdapter
    private var currentInvoiceId: String = ""
    private var currentDetail: InvoiceDetailResponseDto? = null

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = true)

        currentInvoiceId = intent.getStringExtra(EXTRA_INVOICE_ID).orEmpty()
        if (currentInvoiceId.isBlank()) {
            showError("Không tìm thấy mã hóa đơn")
            finish()
            return
        }

        setupToolbar()
        setupRecyclerView()
        observeViewModel()

        viewModel.loadInvoiceDetail(currentInvoiceId)
        viewModel.loadPaymentInfo(currentInvoiceId)
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun setupRecyclerView() {
        serviceAdapter = InvoiceServiceAdapter()
        binding.rvServices.apply {
            layoutManager = LinearLayoutManager(this@InvoiceDetailActivity)
            adapter = serviceAdapter
            isNestedScrollingEnabled = false
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.paymentSummary.collect { summary -> summary?.let { bindPaymentSummary(it) } }
                }
                launch {
                    viewModel.paymentHistory.collect { bindPaymentHistory(it) }
                }
                viewModel.uiState.collect { state ->
                    when (state) {
                        is UiState.Loading -> {
                            binding.pbLoading.isVisible = true
                            binding.layoutContent.isVisible = false
                            binding.layoutBottomPayBar.isVisible = false
                        }
                        is UiState.Error -> {
                            binding.pbLoading.isVisible = false
                            showError(state.message)
                        }
                        is UiState.Success -> {
                            binding.pbLoading.isVisible = false
                            binding.layoutContent.isVisible = true
                            bindData(state.data)
                        }
                        is UiState.Idle -> Unit
                    }
                }
            }
        }
    }

    private fun bindData(detail: InvoiceDetailResponseDto) {
        binding.tvPeriod.text = InvoiceUiHelper.formatPeriod(detail.period)
        binding.tvInvoiceCode.text = "Mã hóa đơn: ${detail.code}"

        val statusText = InvoiceUiHelper.getInvoiceStatusText(detail.invoiceStatus)
        val statusColor = InvoiceUiHelper.getInvoiceStatusColor(this, detail.invoiceStatus)
        binding.tvStatusBadge.text = statusText
        binding.tvStatusBadge.setTextColor(statusColor)

        binding.tvRoomName.text = if (detail.roomName.isNotEmpty()) detail.roomName else "Phòng trọ"
        binding.tvTenantName.text = if (!detail.tenantName.isNullOrBlank()) detail.tenantName else "--"
        (binding.tvDueDate.parent as View).isVisible = false

        // 1. Rent amount
        binding.tvRentAmount.text = detail.rentAmountLong.toVnd()

        // 2. Services list
        serviceAdapter.submitList(detail.effectiveServices)

        // 3. Other fees & meter evidence
        val evidenceEntries = detail.breakdown.flatMap { b ->
            b.evidenceMediaIds.map { mediaId -> b.name.ifBlank { "Công tơ" } to mediaId }
        }
        if (detail.otherFees.isNotEmpty() || evidenceEntries.isNotEmpty()) {
            binding.layoutOtherFees.isVisible = true
            binding.layoutOtherFeesContainer.removeAllViews()
            detail.otherFees.forEach { fee ->
                val feeTextView = TextView(this).apply {
                    val desc = if (!fee.description.isNullOrBlank()) " (${fee.description})" else ""
                    text = "${fee.name}$desc: ${fee.amountLong.toVnd()}"
                    setTextColor(ContextCompat.getColor(this@InvoiceDetailActivity, CoreR.color.rentify_text_primary))
                    textSize = 13f
                    setPadding(0, 4, 0, 4)
                }
                binding.layoutOtherFeesContainer.addView(feeTextView)
            }
            if (evidenceEntries.isNotEmpty()) {
                val density = resources.displayMetrics.density
                val baseUrl = NetworkConfig().baseUrl
                val authToken by lazy { runBlocking { TokenDataStore(applicationContext).accessToken.first() } }
                val chipRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, (6f * density).roundToInt(), 0, (4f * density).roundToInt())
                }
                evidenceEntries.forEachIndexed { idx, (serviceName, mediaId) ->
                    val btn = TextView(this).apply {
                        text = if (evidenceEntries.size == 1) "Xem ảnh $serviceName" else "Ảnh $serviceName (${idx + 1})"
                        textSize = 12f
                        setTextColor(ContextCompat.getColor(this@InvoiceDetailActivity, CoreR.color.rentify_primary))
                        setPadding((10f * density).roundToInt(), (5f * density).roundToInt(), (10f * density).roundToInt(), (5f * density).roundToInt())
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 999f
                            setColor(Color.parseColor("#EFF6FF"))
                        }
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = (6f * density).roundToInt() }
                        isClickable = true
                        isFocusable = true
                        setOnSingleClickListener {
                            val mediaUrl = "${baseUrl}media/$mediaId"
                            PhotoViewerDialogFragment.newInstance(mediaUrl, authToken)
                                .show(supportFragmentManager, "EvidencePhotoViewer")
                        }
                    }
                    chipRow.addView(btn)
                }
                binding.layoutOtherFeesContainer.addView(chipRow)
            }
        } else {
            binding.layoutOtherFees.isVisible = false
        }

        // 4. Financial summary
        binding.tvTotalAmount.text = detail.totalAmountLong.toVnd()

        currentDetail = detail
        updatePayBar()
    }

    private fun bindPaymentSummary(summary: PaymentSummaryDto) {
        binding.tvPaidAmount.text = (summary.collectedAmount.toLongOrNull() ?: 0L).toVnd()
        binding.tvRemainingAmount.text = (summary.remainingAmount.toLongOrNull() ?: 0L).toVnd()
        updatePayBar()
    }

    private fun bindPaymentHistory(items: List<PaymentHistoryItemDto>) {
        binding.layoutInvoicePayments.isVisible = items.isNotEmpty()
        binding.layoutInvoicePaymentsList.removeAllViews()
        items.forEach { item ->
            val amount = item.amount.toLongOrNull() ?: 0L
            val label = InvoiceUiHelper.getPaymentHistoryText(item.kind, item.method)
            val sign = if (amount >= 0) "+" else "-"
            val textView = TextView(this).apply {
                text = "• $label: $sign${kotlin.math.abs(amount).toVnd()} (${item.occurredAt.toDisplayDate()})"
                setTextColor(ContextCompat.getColor(this@InvoiceDetailActivity, CoreR.color.rentify_text_secondary))
                textSize = 13f
                setPadding(0, 4, 0, 4)
            }
            binding.layoutInvoicePaymentsList.addView(textView)
        }
    }

    private fun updatePayBar() {
        val detail = currentDetail ?: return
        val remaining = viewModel.paymentSummary.value?.remainingAmount?.toLongOrNull() ?: 0L
        val needPayment = detail.invoiceStatus.equals("issued", ignoreCase = true) && remaining > 0
        binding.layoutBottomPayBar.isVisible = needPayment
        if (needPayment) {
            binding.btnPayVietQr.setOnSingleClickListener {
                VietQrBottomSheetDialog.newInstance(
                    invoiceId = detail.id,
                    invoiceCode = detail.code,
                    period = detail.period
                ).show(supportFragmentManager, "VietQrBottomSheet")
            }
        }
    }

    companion object {
        private const val EXTRA_INVOICE_ID = "extra_invoice_id"

        fun start(context: Context, invoiceId: String) {
            val intent = Intent(context, InvoiceDetailActivity::class.java).apply {
                putExtra(EXTRA_INVOICE_ID, invoiceId)
            }
            context.startActivity(intent)
        }
    }
}
