package com.rentify.app.landlord.ui.billing

import android.content.Intent
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.landlord.databinding.ActivityLandlordRevenueBinding
import com.rentify.app.landlord.ui.dashboard.RevenueUiState
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.launch

class LandlordRevenueActivity : BaseActivity<ActivityLandlordRevenueBinding>(
    ActivityLandlordRevenueBinding::inflate
) {
    private val viewModel: LandlordRevenueViewModel by viewModels {
        LandlordRevenueViewModelFactory(this)
    }

    private var currentBuildings: List<BuildingMyListResponseDto> = emptyList()

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.swipeRefresh.setOnRefreshListener { viewModel.refresh() }
        binding.btnFilterBuilding.setOnSingleClickListener { showBuildingFilterDialog() }
        binding.btnFilterPeriod.setOnSingleClickListener { showPeriodFilterDialog() }
    }

    override fun observeData() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.buildings.collect { list ->
                        currentBuildings = list
                        updateBuildingFilterLabel(viewModel.selectedBuildingId.value)
                    }
                }
                launch {
                    viewModel.selectedPeriod.collect { period ->
                        binding.btnFilterPeriod.text = "${formatPeriodLabel(period)} ▾"
                    }
                }
                launch {
                    viewModel.selectedBuildingId.collect { buildingId ->
                        updateBuildingFilterLabel(buildingId)
                    }
                }
                launch {
                    viewModel.revenueState.collect { state ->
                        renderRevenueState(state)
                    }
                }
            }
        }
    }

    private fun updateBuildingFilterLabel(buildingId: String?) {
        val label = if (buildingId.isNullOrBlank()) {
            "Tất cả tòa nhà"
        } else {
            currentBuildings.firstOrNull { it.id == buildingId }?.name ?: "Tòa nhà"
        }
        binding.btnFilterBuilding.text = "$label ▾"
    }

    private fun showBuildingFilterDialog() {
        val options = mutableListOf<Pair<String, String?>>("Tất cả tòa nhà" to null)
        currentBuildings.forEach { options.add(it.name to it.id) }
        val labels = options.map { it.first }.toTypedArray()
        val currentId = viewModel.selectedBuildingId.value
        val checkedIdx = options.indexOfFirst { it.second == currentId }.coerceAtLeast(0)

        MaterialAlertDialogBuilder(this)
            .setTitle("Chọn tòa nhà")
            .setSingleChoiceItems(labels, checkedIdx) { dialog, which ->
                viewModel.setFilter(viewModel.selectedPeriod.value, options[which].second)
                dialog.dismiss()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun showPeriodFilterDialog() {
        val apiFormat = SimpleDateFormat("yyyy-MM", Locale.US)
        val cal = Calendar.getInstance()
        val periods = mutableListOf<String>()
        repeat(12) {
            periods.add(apiFormat.format(cal.time))
            cal.add(Calendar.MONTH, -1)
        }
        val labels = periods.map { formatPeriodLabel(it) }.toTypedArray()
        val currentPeriod = viewModel.selectedPeriod.value
        val checkedIdx = periods.indexOf(currentPeriod).coerceAtLeast(0)

        MaterialAlertDialogBuilder(this)
            .setTitle("Chọn tháng thống kê")
            .setSingleChoiceItems(labels, checkedIdx) { dialog, which ->
                viewModel.setFilter(periods[which], viewModel.selectedBuildingId.value)
                dialog.dismiss()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun formatPeriodLabel(period: String): String {
        val parts = period.split("-")
        return if (parts.size == 2) "Tháng ${parts[1]}/${parts[0]}" else period
    }

    private fun renderRevenueState(state: RevenueUiState) {
        when (state) {
            is RevenueUiState.Loading -> {
                binding.tvIssuedTotal.text = "..."
                binding.tvNetCollected.text = "..."
                binding.tvOutstanding.text = "..."
                binding.tvInvoiceSummary.isVisible = false
                binding.tvNotice.isVisible = false
            }
            is RevenueUiState.Error -> {
                binding.swipeRefresh.isRefreshing = false
                binding.tvIssuedTotal.text = "---"
                binding.tvNetCollected.text = "---"
                binding.tvOutstanding.text = "---"
                binding.tvInvoiceSummary.isVisible = false
                binding.tvNotice.text = state.message
                binding.tvNotice.isVisible = true
                binding.tvDebtsCount.text = ""
                binding.layoutDebtsList.removeAllViews()
                binding.layoutDebtsList.isVisible = false
                binding.tvDebtsEmpty.isVisible = true
            }
            is RevenueUiState.Success -> {
                binding.swipeRefresh.isRefreshing = false
                val stats = state.statistics
                val periodStat = stats.periods.firstOrNull { it.period == stats.debtPeriod }
                    ?: stats.periods.lastOrNull()
                val fmt = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))

                fun formatMoney(raw: String?): String {
                    val value = raw?.toLongOrNull() ?: return "---"
                    return "${fmt.format(value)} đ"
                }

                binding.tvIssuedTotal.text = formatMoney(periodStat?.issuedTotal ?: "0")
                if (stats.collectionUnavailable) {
                    binding.tvNetCollected.text = "Tạm ẩn"
                    binding.tvOutstanding.text = "Tạm ẩn"
                    binding.tvNotice.text = "Số liệu thanh toán tạm thời chưa khả dụng."
                    binding.tvNotice.isVisible = true
                } else {
                    binding.tvNetCollected.text = formatMoney(periodStat?.netCollectedAmount ?: "0")
                    binding.tvOutstanding.text = formatMoney(periodStat?.outstandingAmount ?: "0")
                    binding.tvNotice.isVisible = false
                }

                if (periodStat != null && periodStat.invoiceCount > 0) {
                    val parts = mutableListOf("Tổng ${periodStat.invoiceCount} hóa đơn")
                    periodStat.paidCount?.let { if (it > 0) parts.add("$it đã thu") }
                    periodStat.partialCount?.let { if (it > 0) parts.add("$it thu một phần") }
                    periodStat.unpaidCount?.let { if (it > 0) parts.add("$it chưa thu") }
                    binding.tvInvoiceSummary.text = parts.joinToString(" · ")
                    binding.tvInvoiceSummary.isVisible = true
                } else {
                    binding.tvInvoiceSummary.isVisible = false
                }

                val debts = stats.debts?.items.orEmpty()
                binding.tvDebtsCount.text = if (debts.isEmpty()) "" else "${debts.size} phòng"
                binding.layoutDebtsList.removeAllViews()

                if (debts.isEmpty()) {
                    binding.tvDebtsEmpty.isVisible = true
                    binding.layoutDebtsList.isVisible = false
                } else {
                    binding.tvDebtsEmpty.isVisible = false
                    binding.layoutDebtsList.isVisible = true

                    val rippleOut = TypedValue()
                    theme.resolveAttribute(android.R.attr.selectableItemBackground, rippleOut, true)

                    debts.forEachIndexed { idx, debt ->
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(0, dpToPx(10), 0, dpToPx(10))
                            setBackgroundResource(rippleOut.resourceId)
                            isClickable = true
                            isFocusable = true
                            setOnClickListener {
                                startActivity(
                                    Intent(this@LandlordRevenueActivity, LandlordInvoiceDetailActivity::class.java).apply {
                                        putExtra(LandlordInvoiceDetailActivity.EXTRA_INVOICE_ID, debt.invoiceId)
                                    }
                                )
                            }
                        }

                        val leftCol = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        val roomTv = TextView(this).apply {
                            text = buildString {
                                append(debt.roomName.ifBlank { "Phòng" })
                                if (debt.buildingName.isNotBlank()) {
                                    append(" · ")
                                    append(debt.buildingName)
                                }
                            }
                            textSize = 14f
                            setTextColor(ContextCompat.getColor(this@LandlordRevenueActivity, CoreUiR.color.rentify_text_primary))
                            paint.isFakeBoldText = true
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        }
                        val codeTv = TextView(this).apply {
                            text = "${debt.invoiceCode} · Tổng ${formatMoney(debt.totalAmount)}"
                            textSize = 12f
                            setTextColor(ContextCompat.getColor(this@LandlordRevenueActivity, CoreUiR.color.rentify_text_secondary))
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { topMargin = dpToPx(2) }
                        }
                        leftCol.addView(roomTv)
                        leftCol.addView(codeTv)

                        val amountTv = TextView(this).apply {
                            text = formatMoney(debt.outstandingAmount)
                            textSize = 14f
                            setTextColor(ContextCompat.getColor(this@LandlordRevenueActivity, CoreUiR.color.rentify_error))
                            paint.isFakeBoldText = true
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { marginStart = dpToPx(12) }
                        }

                        row.addView(leftCol)
                        row.addView(amountTv)
                        binding.layoutDebtsList.addView(row)

                        if (idx < debts.size - 1) {
                            val divider = View(this).apply {
                                layoutParams = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    dpToPx(1)
                                )
                                setBackgroundColor(
                                    ContextCompat.getColor(this@LandlordRevenueActivity, CoreUiR.color.rentify_divider)
                                )
                            }
                            binding.layoutDebtsList.addView(divider)
                        }
                    }
                }
            }
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }
}
