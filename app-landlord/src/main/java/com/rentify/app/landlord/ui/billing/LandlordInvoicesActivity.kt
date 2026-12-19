package com.rentify.app.landlord.ui.billing

import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import androidx.activity.viewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.network.dto.invoice.InvoiceListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityLandlordInvoicesBinding
import com.rentify.app.landlord.databinding.DialogGenerateInvoicesBinding
import com.rentify.app.landlord.ui.common.LandlordAccountLockState
import com.rentify.app.landlord.ui.property.BuildingListUiState
import com.rentify.app.landlord.ui.property.BuildingViewModel
import com.rentify.app.landlord.ui.property.BuildingViewModelFactory
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LandlordInvoicesActivity : BaseActivity<ActivityLandlordInvoicesBinding>(
    ActivityLandlordInvoicesBinding::inflate
) {
    private val billingViewModel: BillingViewModel by viewModels {
        BillingViewModelFactory(this)
    }

    private val buildingViewModel: BuildingViewModel by viewModels {
        BuildingViewModelFactory(this)
    }

    private lateinit var adapter: LandlordInvoiceAdapter
    private var currentStatusFilter: String? = null
    private var currentBuildingFilter: String? = null
    private var currentPeriodFilter: String? = null
    private var buildingsList: List<BuildingMyListResponseDto> = emptyList()
    private var periodsList: List<String> = emptyList()
    private var allLoadedInvoices: List<InvoiceListResponseDto> = emptyList()

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        binding.layoutEmptyState.ivEmptyIcon.setImageResource(CoreUiR.drawable.ic_invoice_doc_regular)
        binding.layoutEmptyState.tvEmptyTitle.setText(R.string.invoice_empty_title)
        binding.layoutEmptyState.tvEmptyMessage.isVisible = false
        binding.layoutErrorState.btnRetry.setOnClickListener { loadInvoices() }

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        adapter = LandlordInvoiceAdapter(
            onItemClick = { invoice ->
                val intent = Intent(this, LandlordInvoiceDetailActivity::class.java).apply {
                    putExtra(LandlordInvoiceDetailActivity.EXTRA_INVOICE_ID, invoice.id)
                }
                startActivity(intent)
            },
            onQuickMarkPaidClick = { invoice ->
                MaterialAlertDialogBuilder(this)
                    .setTitle("Xác nhận thu đủ")
                    .setMessage("Đánh dấu hóa đơn ${invoice.code.ifBlank { invoice.roomName }} đã thanh toán đủ?")
                    .setPositiveButton("Xác nhận") { _, _ ->
                        billingViewModel.markInvoicePaid(invoice.id, reloadListAfter = true)
                    }
                    .setNegativeButton("Hủy", null)
                    .show()
            }
        )

        binding.rvInvoices.layoutManager = LinearLayoutManager(this)
        binding.rvInvoices.adapter = adapter

        binding.swipeRefresh.setOnRefreshListener {
            loadInvoices()
            billingViewModel.loadReceiptsForReview()
        }

        setupFilterChips()

        val isLocked = LandlordAccountLockState.isLocked
        binding.btnGenerateInvoices.isVisible = !isLocked
        binding.btnIssueAll.isVisible = !isLocked

        binding.btnGenerateInvoices.setOnClickListener {
            showGenerateInvoicesDialog()
        }

        binding.btnIssueAll.setOnClickListener {
            issueAllPendingInvoices()
        }

        binding.btnReviewReceipts.setOnClickListener {
            val reviewItems = billingViewModel.reviewReceipts.value
            val targetInvoices = allLoadedInvoices.filter { it.invoiceStatus.equals("issued", ignoreCase = true) }
            InvoiceDialogsHelper.showReviewReceiptsBottomSheet(
                context = this,
                reviewItems = reviewItems,
                targetInvoices = targetInvoices
            ) { receiptId, invoiceId, reason ->
                billingViewModel.allocateReceipt(receiptId, invoiceId, reason)
            }
        }

        buildingViewModel.loadBuildings(status = "approved")
        loadInvoices()
        if (!isLocked) {
            billingViewModel.loadReceiptsForReview()
        }
    }

    private fun setupFilterChips() {
        val cal = java.util.Calendar.getInstance()
        val fmt = SimpleDateFormat("yyyy-MM", Locale.getDefault())
        val pList = mutableListOf<String>()
        for (offset in 1 downTo -5) {
            val c = cal.clone() as java.util.Calendar
            c.add(java.util.Calendar.MONTH, offset)
            pList.add(fmt.format(c.time))
        }
        periodsList = pList
        binding.tvFilterPeriodLabel.text = "Tất cả kỳ"

        binding.btnFilterInvoicePeriod.setOnClickListener {
            val labels = (listOf("Tất cả kỳ") + periodsList).toTypedArray()
            val selectedIdx = if (currentPeriodFilter == null) 0 else (periodsList.indexOf(currentPeriodFilter) + 1).coerceAtLeast(0)
            MaterialAlertDialogBuilder(this)
                .setTitle("Chọn kỳ hóa đơn")
                .setSingleChoiceItems(labels, selectedIdx) { dialog, which ->
                    currentPeriodFilter = if (which == 0) null else periodsList.getOrNull(which - 1)
                    binding.tvFilterPeriodLabel.text = labels.getOrNull(which) ?: "Tất cả kỳ"
                    dialog.dismiss()
                    loadInvoices()
                }
                .setNegativeButton("Đóng", null)
                .show()
        }

        binding.btnFilterInvoiceBuilding.setOnClickListener {
            val labels = (listOf("Tất cả tòa nhà") + buildingsList.map { it.name }).toTypedArray()
            val selectedIdx = if (currentBuildingFilter == null) 0 else (buildingsList.indexOfFirst { it.id == currentBuildingFilter } + 1).coerceAtLeast(0)
            MaterialAlertDialogBuilder(this)
                .setTitle("Lọc theo tòa nhà")
                .setSingleChoiceItems(labels, selectedIdx) { dialog, which ->
                    val building = if (which == 0) null else buildingsList.getOrNull(which - 1)
                    currentBuildingFilter = building?.id
                    binding.tvFilterBuildingLabel.text = building?.name ?: "Tất cả tòa nhà"
                    dialog.dismiss()
                    loadInvoices()
                }
                .setNegativeButton("Đóng", null)
                .show()
        }

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: R.id.chipAll
            currentStatusFilter = when (checkedId) {
                R.id.chipPending -> "pending"
                R.id.chipIssued -> "issued"
                R.id.chipPaid -> "paid"
                R.id.chipVoid -> "void"
                else -> null
            }
            loadInvoices()
        }
    }

    private fun loadInvoices() {
        binding.progressBar.visibility = View.VISIBLE
        binding.layoutEmptyState.root.isVisible = false
        binding.layoutErrorState.root.isVisible = false
        billingViewModel.loadInvoices(
            status = currentStatusFilter,
            buildingId = currentBuildingFilter,
            period = currentPeriodFilter
        )
    }

    private fun issueAllPendingInvoices() {
        val pendingInvoices = allLoadedInvoices.filter { it.invoiceStatus == "pending" }
        if (pendingInvoices.isEmpty()) {
            showMessage("Không có hóa đơn nào đang chờ phát hành")
            return
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Phát hành hóa đơn")
            .setMessage("Bạn có chắc chắn muốn phát hành ${pendingInvoices.size} hóa đơn đang chờ?")
            .setPositiveButton("Phát hành") { _, _ ->
                billingViewModel.issueInvoices(pendingInvoices.map { it.id })
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showGenerateInvoicesDialog() {
        val dialogBinding = DialogGenerateInvoicesBinding.inflate(LayoutInflater.from(this))
        val currentPeriod = SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date())
        dialogBinding.etDialogPeriod.text = currentPeriod

        var selectedBuildingId: String? = null
        val buildingNames = buildingsList.map { it.name }
        val arrayAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            buildingNames
        )
        dialogBinding.actvDialogBuilding.setAdapter(arrayAdapter)
        dialogBinding.actvDialogBuilding.setOnItemClickListener { _, _, position, _ ->
            selectedBuildingId = buildingsList.getOrNull(position)?.id
        }

        MaterialAlertDialogBuilder(this)
            .setView(dialogBinding.root)
            .setPositiveButton("Lập hóa đơn") { _, _ ->
                val buildingId = selectedBuildingId
                val period = dialogBinding.etDialogPeriod.text.trim()

                if (buildingId.isNullOrBlank()) {
                    showMessage("Vui lòng chọn tòa nhà")
                    return@setPositiveButton
                }
                if (period.isBlank()) {
                    showMessage("Vui lòng nhập kỳ lập hóa đơn")
                    return@setPositiveButton
                }

                billingViewModel.generateInvoices(buildingId = buildingId, period = period)
            }
            .setNegativeButton("Đóng", null)
            .show().enableClearFocusOnTouchOutside()
    }

    override fun observeData() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    buildingViewModel.buildingListState.collect { state ->
                        if (state is BuildingListUiState.Success) {
                            buildingsList = state.buildings
                            val matchedName = buildingsList.firstOrNull { it.id == currentBuildingFilter }?.name
                            binding.tvFilterBuildingLabel.text = matchedName ?: "Tất cả tòa nhà"
                        }
                    }
                }

                launch {
                    billingViewModel.invoicesState.collect { state ->
                        binding.swipeRefresh.isRefreshing = false
                        binding.progressBar.visibility = View.GONE

                        when (state) {
                            is InvoicesUiState.Success -> {
                                allLoadedInvoices = state.invoices
                                val pendingCount = state.invoices.count { it.invoiceStatus == "pending" }
                                binding.chipPending.text = if (pendingCount > 0) {
                                    "Chờ phát hành ($pendingCount)"
                                } else {
                                    "Chờ phát hành"
                                }
                                binding.btnIssueAll.isVisible = pendingCount > 0
                                binding.btnIssueAll.isEnabled = pendingCount > 0
                                binding.batchActionBar.isVisible =
                                    binding.btnReviewReceipts.isVisible || binding.btnIssueAll.isVisible

                                adapter.submitList(state.invoices)
                                binding.layoutErrorState.root.isVisible = false
                                binding.layoutEmptyState.root.isVisible = state.invoices.isEmpty()
                                binding.rvInvoices.isVisible = state.invoices.isNotEmpty()
                            }
                            is InvoicesUiState.Error -> {
                                if (adapter.itemCount == 0) {
                                    binding.layoutEmptyState.root.isVisible = false
                                    binding.rvInvoices.isVisible = false
                                    binding.layoutErrorState.tvErrorMessage.text = state.message
                                    binding.layoutErrorState.root.isVisible = true
                                } else {
                                    showError(state.message)
                                }
                            }
                            InvoicesUiState.Loading -> {
                                binding.progressBar.visibility = View.VISIBLE
                            }
                        }
                    }
                }

                launch {
                    billingViewModel.reviewReceipts.collect { items ->
                        binding.btnReviewReceipts.isVisible = !LandlordAccountLockState.isLocked && items.isNotEmpty()
                        binding.btnReviewReceipts.text = "Tra soát (${items.size})"
                        binding.batchActionBar.isVisible =
                            binding.btnReviewReceipts.isVisible || binding.btnIssueAll.isVisible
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
                                loadInvoices()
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

    override fun onResume() {
        super.onResume()
        loadInvoices()
    }
}

