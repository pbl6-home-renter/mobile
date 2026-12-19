package com.rentify.app.landlord.ui.dashboard

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceListResponseDto
import com.rentify.app.core.network.dto.issue.IssueReportListResponseDto
import com.rentify.app.core.network.dto.statistics.RevenueStatisticsResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseFragment
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.FragmentDashboardBinding
import com.rentify.app.landlord.ui.billing.LandlordInvoiceDetailActivity
import com.rentify.app.landlord.ui.billing.LandlordInvoicesActivity
import com.rentify.app.landlord.ui.billing.LandlordMeterReadingsActivity
import com.rentify.app.landlord.ui.billing.LandlordRevenueActivity
import com.rentify.app.landlord.ui.common.LandlordAccountLockState
import com.rentify.app.landlord.ui.contract.LandlordContractsActivity
import com.rentify.app.landlord.ui.moderation.LockedAccountBannerHelper
import com.rentify.app.landlord.ui.notification.LandlordNotificationsActivity
import com.rentify.app.landlord.ui.operations.LandlordIssueDetailActivity
import com.rentify.app.landlord.ui.operations.LandlordIssuesActivity
import com.rentify.app.landlord.ui.property.CreateBuildingActivity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.launch

class DashboardFragment : BaseFragment<FragmentDashboardBinding>(FragmentDashboardBinding::inflate) {

    interface DashboardListener {
        fun onNavigateToProperties()
        fun onNavigateToOperations(tabIndex: Int = 0)
    }

    private var listener: DashboardListener? = null
    private var wasOffline = false
    private var hasLoadedMetrics = false
    private var isFirstResume = true
    private var currentBuildings: List<BuildingMyListResponseDto> = emptyList()

    private val skeletonPulseAnimation by lazy {
        AlphaAnimation(0.45f, 1.0f).apply {
            duration = 750L
            repeatMode = Animation.REVERSE
            repeatCount = Animation.INFINITE
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val needsReload = wasOffline || viewModel.uiState.value is DashboardUiState.Error
            wasOffline = false
            if (needsReload) {
                view?.post { viewModel.loadDashboard() }
            }
        }

        override fun onLost(network: Network) {
            wasOffline = true
        }
    }

    private val viewModel: DashboardViewModel by viewModels {
        DashboardViewModelFactory(requireContext())
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        listener = parentFragment as? DashboardListener ?: context as? DashboardListener
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    override fun initView() {
        binding.layoutHeader.applySystemBarsPadding(top = true, bottom = false)

        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadDashboard(userInitiated = true)
        }

        binding.layoutErrorState.btnRetry.setOnSingleClickListener {
            viewModel.loadDashboard(userInitiated = true)
        }

        binding.btnNotifications.setOnSingleClickListener {
            startActivity(LandlordNotificationsActivity.newIntent(requireContext()))
        }

        val openRevenueDetail = {
            startActivity(Intent(requireContext(), LandlordRevenueActivity::class.java))
        }
        binding.btnViewAllRevenue.setOnSingleClickListener { openRevenueDetail() }
        binding.cardRevenueSummary.setOnSingleClickListener { openRevenueDetail() }

        binding.btnQuickAddBuilding.setOnSingleClickListener {
            if (LandlordAccountLockState.isLocked) {
                showError("Tài khoản đang bị khóa, chỉ có quyền xem")
                return@setOnSingleClickListener
            }
            startActivity(Intent(requireContext(), CreateBuildingActivity::class.java))
        }

        binding.btnQuickContracts.setOnSingleClickListener {
            startActivity(Intent(requireContext(), LandlordContractsActivity::class.java))
        }

        binding.btnQuickMeters.setOnSingleClickListener {
            if (LandlordAccountLockState.isLocked) {
                showError("Tài khoản đang bị khóa, không thể chốt chỉ số điện nước")
                return@setOnSingleClickListener
            }
            startActivity(Intent(requireContext(), LandlordMeterReadingsActivity::class.java))
        }

        binding.btnPostUnlockInvoices.setOnSingleClickListener {
            startActivity(Intent(requireContext(), LandlordInvoicesActivity::class.java))
        }

        binding.btnPostUnlockContracts.setOnSingleClickListener {
            startActivity(Intent(requireContext(), LandlordContractsActivity::class.java))
        }

        binding.btnQuickInvoices.setOnSingleClickListener {
            startActivity(Intent(requireContext(), LandlordInvoicesActivity::class.java))
        }

        binding.btnViewAllIssues.setOnSingleClickListener {
            startActivity(Intent(requireContext(), LandlordIssuesActivity::class.java))
        }

        binding.btnViewAllInvoices.setOnSingleClickListener {
            startActivity(Intent(requireContext(), LandlordInvoicesActivity::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        requireContext().getSystemService(ConnectivityManager::class.java)
            .registerDefaultNetworkCallback(networkCallback)
    }

    override fun onStop() {
        super.onStop()
        requireContext().getSystemService(ConnectivityManager::class.java)
            .unregisterNetworkCallback(networkCallback)
    }

    override fun onResume() {
        super.onResume()
        if (isFirstResume) {
            isFirstResume = false
        } else {
            viewModel.refreshUnreadBadge()
        }
    }

    override fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    LandlordAccountLockState.state.collect { snapshot ->
                        LockedAccountBannerHelper.bind(binding.layoutLockedBanner, snapshot, requireContext())
                        binding.btnQuickAddBuilding.alpha = if (snapshot.isLocked) 0.5f else 1f
                        binding.btnQuickMeters.alpha = if (snapshot.isLocked) 0.5f else 1f
                    }
                }
                launch {
                    viewModel.hasUnreadNotifications.collect { hasUnread ->
                        binding.viewNotificationBadge.visibility = if (hasUnread) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    viewModel.selectedRevenuePeriod.collect { period ->
                        binding.tvRevenueScope.text = "${formatPeriodLabel(period)} · Tất cả tòa nhà"
                    }
                }
                launch {
                    viewModel.revenueState.collect { state ->
                        renderRevenueState(state)
                    }
                }
                viewModel.uiState.collect { state ->
                    when (state) {
                        is DashboardUiState.Loading -> {
                            if (!hasLoadedMetrics) {
                                startKpiSkeleton()
                            }
                        }
                        is DashboardUiState.Success -> {
                            hasLoadedMetrics = true
                            stopKpiSkeleton()
                            binding.swipeRefresh.isRefreshing = false
                            binding.layoutErrorState.root.isVisible = false
                            setContentVisible(true)
                            val metrics = state.metrics
                            currentBuildings = metrics.buildings
                            binding.tvOccupancyRate.text = metrics.occupancyRate.ifBlank { "0%" }
                            binding.tvTotalBuildings.text = metrics.totalBuildings.toString()
                            binding.tvTotalRooms.text = metrics.totalRooms.toString()
                            binding.tvActiveContracts.text = metrics.activeContracts.toString()

                            if (metrics.pendingApprovalBuildings > 0) {
                                binding.tvPendingBuildingsSubtitle.text = "${metrics.pendingApprovalBuildings} tòa chờ duyệt"
                            } else {
                                binding.tvPendingBuildingsSubtitle.text = "Tất cả đã duyệt"
                            }

                            val unlockNotifId = metrics.unreadUnlockNotificationId
                            binding.cardPostUnlockBanner.isVisible = !unlockNotifId.isNullOrBlank()
                            if (!unlockNotifId.isNullOrBlank()) {
                                binding.btnPostUnlockDismiss.setOnSingleClickListener {
                                    viewModel.dismissPostUnlockBanner(unlockNotifId)
                                }
                            }

                            renderRecentIssues(metrics.recentIssues)
                            renderRecentInvoices(metrics.recentInvoices)
                        }
                        is DashboardUiState.Error -> {
                            stopKpiSkeleton()
                            binding.swipeRefresh.isRefreshing = false
                            if (state.hasData) {
                                showError(state.message)
                            } else {
                                setContentVisible(false)
                                binding.layoutErrorState.tvErrorMessage.text = state.message
                                binding.layoutErrorState.root.isVisible = true
                            }
                        }
                    }
                }
            }
        }
    }

    private fun setContentVisible(visible: Boolean) {
        val column = binding.layoutHeader.parent as ViewGroup
        for (i in 0 until column.childCount) {
            val child = column.getChildAt(i)
            if (child !== binding.layoutHeader && child !== binding.layoutErrorState.root) {
                child.isVisible = visible
            }
        }
    }

    private fun createDashboardRow(ctx: Context, onClick: () -> Unit): LinearLayout {
        val outValue = TypedValue()
        ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpToPx(10), 0, dpToPx(10))
            setBackgroundResource(outValue.resourceId)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun renderRecentIssues(issues: List<IssueReportListResponseDto>?) {
        binding.layoutRecentIssuesList.removeAllViews()
        if (issues.isNullOrEmpty()) {
            binding.tvEmptyRecentIssues.setText(
                if (issues == null) R.string.dashboard_issues_error else R.string.dashboard_issues_empty
            )
            binding.tvEmptyRecentIssues.visibility = View.VISIBLE
            binding.layoutRecentIssuesList.visibility = View.GONE
            return
        }

        binding.tvEmptyRecentIssues.visibility = View.GONE
        binding.layoutRecentIssuesList.visibility = View.VISIBLE
        val ctx = requireContext()

        issues.forEachIndexed { index, issue ->
            val row = createDashboardRow(ctx) {
                val intent = Intent(ctx, LandlordIssueDetailActivity::class.java).apply {
                    putExtra(LandlordIssueDetailActivity.EXTRA_ISSUE_ID, issue.id)
                }
                startActivity(intent)
            }

            val textContainer = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val titleTv = TextView(ctx).apply {
                text = issue.title.ifBlank { "Sự cố phòng ${issue.roomName}" }
                textSize = 14f
                setTextColor(ContextCompat.getColor(ctx, CoreUiR.color.rentify_text_primary))
                paint.isFakeBoldText = true
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            val roomLabel = if (issue.roomName.isNotBlank()) "Phòng ${issue.roomName}" else "Cần kiểm tra"

            val subTv = TextView(ctx).apply {
                text = roomLabel
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, CoreUiR.color.rentify_text_secondary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpToPx(2) }
            }

            textContainer.addView(titleTv)
            textContainer.addView(subTv)

            val isInProgress = issue.status.equals("in_progress", ignoreCase = true)
            val statusLabel = if (isInProgress) "Đang xử lý" else "Mới tiếp nhận"
            val statusTextColor = if (isInProgress) CoreUiR.color.rentify_primary else CoreUiR.color.rentify_warning_text
            val statusBgColor = if (isInProgress) CoreUiR.color.rentify_primary_container else CoreUiR.color.rentify_warning_surface

            val statusTv = TextView(ctx).apply {
                text = statusLabel
                textSize = 11f
                setTextColor(ContextCompat.getColor(ctx, statusTextColor))
                paint.isFakeBoldText = true
                setPadding(dpToPx(10), dpToPx(4), dpToPx(10), dpToPx(4))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpToPx(999).toFloat()
                    setColor(ContextCompat.getColor(ctx, statusBgColor))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dpToPx(12) }
            }

            row.addView(textContainer)
            row.addView(statusTv)
            binding.layoutRecentIssuesList.addView(row)

            if (index < issues.size - 1) {
                val divider = View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(1))
                    setBackgroundColor(ContextCompat.getColor(ctx, CoreUiR.color.rentify_divider))
                }
                binding.layoutRecentIssuesList.addView(divider)
            }
        }
    }

    private fun renderRecentInvoices(invoices: List<InvoiceListResponseDto>?) {
        binding.layoutRecentInvoicesList.removeAllViews()
        if (invoices.isNullOrEmpty()) {
            binding.tvEmptyRecentInvoices.setText(
                if (invoices == null) R.string.dashboard_invoices_error else R.string.dashboard_invoices_empty
            )
            binding.tvEmptyRecentInvoices.visibility = View.VISIBLE
            binding.layoutRecentInvoicesList.visibility = View.GONE
            return
        }

        binding.tvEmptyRecentInvoices.visibility = View.GONE
        binding.layoutRecentInvoicesList.visibility = View.VISIBLE
        val ctx = requireContext()
        val nf = NumberFormat.getNumberInstance(Locale("vi", "VN"))

        invoices.forEachIndexed { index, invoice ->
            val row = createDashboardRow(ctx) {
                val intent = Intent(ctx, LandlordInvoiceDetailActivity::class.java).apply {
                    putExtra(LandlordInvoiceDetailActivity.EXTRA_INVOICE_ID, invoice.id)
                }
                startActivity(intent)
            }

            val textContainer = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val titleTv = TextView(ctx).apply {
                text = if (invoice.roomName.isNotBlank()) "Phòng ${invoice.roomName}" else "Hóa đơn"
                textSize = 14f
                setTextColor(ContextCompat.getColor(ctx, CoreUiR.color.rentify_text_primary))
                paint.isFakeBoldText = true
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            val normalizedStatus = invoice.invoiceStatus.lowercase()
            val statusText = when (normalizedStatus) {
                "paid" -> "Đã thanh toán"
                "issued" -> "Đã phát hành"
                "overdue" -> "Quá hạn"
                "void", "cancelled" -> "Đã hủy"
                else -> "Chờ phát hành"
            }

            val subTv = TextView(ctx).apply {
                text = "Kỳ ${invoice.period} · $statusText"
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, CoreUiR.color.rentify_text_secondary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpToPx(2) }
            }

            textContainer.addView(titleTv)
            textContainer.addView(subTv)

            val amountColor = when (normalizedStatus) {
                "paid" -> CoreUiR.color.rentify_success
                "overdue" -> CoreUiR.color.rentify_error
                else -> CoreUiR.color.rentify_primary
            }

            val amountTv = TextView(ctx).apply {
                text = "${nf.format(invoice.totalAmountLong)} đ"
                textSize = 14f
                setTextColor(ContextCompat.getColor(ctx, amountColor))
                paint.isFakeBoldText = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dpToPx(12) }
            }

            row.addView(textContainer)
            row.addView(amountTv)
            binding.layoutRecentInvoicesList.addView(row)

            if (index < invoices.size - 1) {
                val divider = View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(1))
                    setBackgroundColor(ContextCompat.getColor(ctx, CoreUiR.color.rentify_divider))
                }
                binding.layoutRecentInvoicesList.addView(divider)
            }
        }
    }

    private fun startKpiSkeleton() {
        val pairs = listOf(
            binding.layoutKpi1Content to binding.layoutKpi1Skeleton,
            binding.layoutKpi2Content to binding.layoutKpi2Skeleton,
            binding.layoutKpi3Content to binding.layoutKpi3Skeleton,
            binding.layoutKpi4Content to binding.layoutKpi4Skeleton
        )
        pairs.forEach { (content, skeleton) ->
            content.isVisible = false
            if (!skeleton.isVisible) {
                skeleton.isVisible = true
                skeleton.startAnimation(skeletonPulseAnimation)
            }
        }
    }

    private fun stopKpiSkeleton() {
        val pairs = listOf(
            binding.layoutKpi1Content to binding.layoutKpi1Skeleton,
            binding.layoutKpi2Content to binding.layoutKpi2Skeleton,
            binding.layoutKpi3Content to binding.layoutKpi3Skeleton,
            binding.layoutKpi4Content to binding.layoutKpi4Skeleton
        )
        pairs.forEach { (content, skeleton) ->
            if (skeleton.isVisible) {
                skeleton.clearAnimation()
                skeleton.isVisible = false
            }
            content.isVisible = true
        }
    }

    override fun onDestroyView() {
        binding.layoutKpi1Skeleton.clearAnimation()
        binding.layoutKpi2Skeleton.clearAnimation()
        binding.layoutKpi3Skeleton.clearAnimation()
        binding.layoutKpi4Skeleton.clearAnimation()
        super.onDestroyView()
    }

    private fun formatPeriodLabel(period: String): String {
        val parts = period.split("-")
        return if (parts.size == 2) "Tháng ${parts[1]}/${parts[0]}" else period
    }

    private fun renderRevenueState(state: RevenueUiState) {
        when (state) {
            is RevenueUiState.Loading -> {
                binding.tvRevenueIssuedTotal.text = "..."
                binding.tvRevenueNetCollected.text = "..."
                binding.tvRevenueOutstanding.text = "..."
                binding.tvRevenueNotice.isVisible = false
            }
            is RevenueUiState.Error -> {
                binding.tvRevenueIssuedTotal.text = "---"
                binding.tvRevenueNetCollected.text = "---"
                binding.tvRevenueOutstanding.text = "---"
                binding.tvRevenueNotice.text = state.message
                binding.tvRevenueNotice.isVisible = true
            }
            is RevenueUiState.Success -> {
                val stats = state.statistics
                val periodStat = stats.periods.firstOrNull { it.period == stats.debtPeriod }
                    ?: stats.periods.lastOrNull()
                val fmt = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))

                fun formatMoney(raw: String?): String {
                    val value = raw?.toLongOrNull() ?: return "---"
                    return "${fmt.format(value)} đ"
                }

                binding.tvRevenueIssuedTotal.text = formatMoney(periodStat?.issuedTotal ?: "0")
                if (stats.collectionUnavailable) {
                    binding.tvRevenueNetCollected.text = "Tạm ẩn"
                    binding.tvRevenueOutstanding.text = "Tạm ẩn"
                    binding.tvRevenueNotice.text = "Số liệu thanh toán tạm thời chưa khả dụng."
                    binding.tvRevenueNotice.isVisible = true
                } else {
                    binding.tvRevenueNetCollected.text = formatMoney(periodStat?.netCollectedAmount ?: "0")
                    binding.tvRevenueOutstanding.text = formatMoney(periodStat?.outstandingAmount ?: "0")
                    binding.tvRevenueNotice.isVisible = false
                }
            }
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    companion object {
        fun newInstance(): DashboardFragment = DashboardFragment()
    }
}
