package com.rentify.app.landlord.ui.contract

import android.app.Activity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.button.MaterialButton
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.network.dto.contract.ContractListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityLandlordContractsBinding

class LandlordContractsActivity : BaseActivity<ActivityLandlordContractsBinding>(
    ActivityLandlordContractsBinding::inflate
) {
    private val viewModel: ContractViewModel by viewModels {
        ContractViewModelFactory(this)
    }

    private lateinit var adapter: LandlordContractAdapter
    private var currentFilterStatus: String? = null
    private var currentFilterBuildingId: String? = null
    private var currentSearchQuery: String = ""
    private var buildingsList: List<BuildingMyListResponseDto> = emptyList()
    private var allContracts: List<ContractListResponseDto> = emptyList()
    private var hasLoadedOnce: Boolean = false

    private val createContractLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            reloadContracts()
        }
    }

    private val contractDetailLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            reloadContracts()
        }
    }

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        binding.layoutEmptyState.ivEmptyIcon.setImageResource(CoreUiR.drawable.ic_invoice_doc_regular)
        binding.layoutEmptyState.tvEmptyTitle.setText(R.string.contract_empty_title)
        binding.layoutEmptyState.tvEmptyMessage.setText(R.string.contract_empty_message)
        binding.layoutErrorState.btnRetry.setOnClickListener { reloadContracts() }

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        binding.btnCreateContract.setOnClickListener {
            val intent = Intent(this, CreateContractActivity::class.java)
            createContractLauncher.launch(intent)
        }

        setupRecyclerView()
        setupFilters()

        binding.swipeRefresh.setOnRefreshListener {
            reloadContracts()
        }

        viewModel.loadApprovedBuildings()
        reloadContracts()
    }

    private fun setupRecyclerView() {
        adapter = LandlordContractAdapter { contract ->
            val intent = LandlordContractDetailActivity.newIntent(this, contract.id, contract.roomName)
            contractDetailLauncher.launch(intent)
        }

        binding.rvContracts.apply {
            layoutManager = LinearLayoutManager(this@LandlordContractsActivity)
            adapter = this@LandlordContractsActivity.adapter
        }
    }

    private fun setupFilters() {
        binding.etSearchContract.doAfterTextChanged { editable ->
            currentSearchQuery = editable?.toString()?.trim().orEmpty()
            binding.ivClearSearchContract.isVisible = currentSearchQuery.isNotEmpty()
            applyLocalSearchFilter()
        }

        binding.ivClearSearchContract.setOnClickListener {
            binding.etSearchContract.text?.clear()
        }

        binding.btnFilterContractBuilding.setOnClickListener {
            showBuildingFilterDialog()
        }

        binding.chipGroupStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            currentFilterStatus = when {
                checkedIds.contains(R.id.chipDraft) -> "draft"
                checkedIds.contains(R.id.chipActive) -> "active"
                checkedIds.contains(R.id.chipEnded) -> "terminated"
                checkedIds.contains(R.id.chipExpired) -> "expired"
                else -> null
            }
            reloadContracts()
        }
    }

    private fun reloadContracts() {
        viewModel.loadContracts(
            status = currentFilterStatus,
            buildingId = currentFilterBuildingId
        )
    }

    private fun applyLocalSearchFilter() {
        val q = currentSearchQuery.lowercase()
        val filtered = if (q.isEmpty()) {
            allContracts
        } else {
            allContracts.filter { item ->
                val code = item.contractCode.ifEmpty { "HĐ-${item.id.take(6)}" }.lowercase()
                val room = item.roomName.lowercase()
                val tenant = item.tenantName.orEmpty().lowercase()
                val phone = item.tenantPhone.orEmpty().lowercase()
                code.contains(q) || room.contains(q) || tenant.contains(q) || phone.contains(q)
            }
        }
        adapter.submitList(filtered)
        binding.layoutEmptyState.root.isVisible = filtered.isEmpty()
    }

    private fun showBuildingFilterDialog() {
        val options = mutableListOf<Pair<String, String?>>("Tất cả tòa nhà" to null)
        buildingsList.forEach { options.add(it.name to it.id) }

        val density = resources.displayMetrics.density
        val pad = (20f * density).toInt()
        val fontMedium = ResourcesCompat.getFont(this, CoreUiR.font.be_vietnam_pro_medium)
        val fontBold = ResourcesCompat.getFont(this, CoreUiR.font.be_vietnam_pro_bold)
        val primaryColor = ContextCompat.getColor(this, CoreUiR.color.rentify_primary)
        val textPrimary = ContextCompat.getColor(this, CoreUiR.color.rentify_text_primary)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, (16f * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 20f * density
            }
        }

        val titleView = TextView(this).apply {
            text = "Lọc theo tòa nhà"
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = fontBold
            setPadding(0, 0, 0, (12f * density).toInt())
        }
        root.addView(titleView)

        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setView(root)
            .create()

        options.forEach { (label, bId) ->
            val isSelected = bId == currentFilterBuildingId
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    (12f * density).toInt(),
                    (11f * density).toInt(),
                    (12f * density).toInt(),
                    (11f * density).toInt()
                )
                background = GradientDrawable().apply {
                    setColor(if (isSelected) Color.parseColor("#EFF6FF") else Color.TRANSPARENT)
                    cornerRadius = 12f * density
                }
                setOnClickListener {
                    currentFilterBuildingId = bId
                    updateBuildingFilterButtonUi()
                    reloadContracts()
                    dialog.dismiss()
                }
            }

            val labelView = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = label
                setTextColor(if (isSelected) primaryColor else textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = if (isSelected) fontBold else fontMedium
            }
            row.addView(labelView)

            if (isSelected) {
                val checkView = TextView(this).apply {
                    text = "✓"
                    setTextColor(primaryColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = fontBold
                }
                row.addView(checkView)
            }

            listContainer.addView(row)
        }

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                val maxH = (300f * density).toInt()
                if (options.size > 6) height = maxH
            }
            addView(listContainer)
        }
        root.addView(scrollView)

        val closeBtn = MaterialButton(
            this,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (42f * density).toInt()
            ).apply {
                topMargin = (14f * density).toInt()
            }
            text = "Đóng"
            setTextColor(primaryColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = fontBold
            cornerRadius = (21f * density).toInt()
            strokeColor = ContextCompat.getColorStateList(this@LandlordContractsActivity, CoreUiR.color.rentify_primary)
            strokeWidth = (1f * density).toInt()
            insetTop = 0
            insetBottom = 0
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(closeBtn)

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    private fun updateBuildingFilterButtonUi() {
        val selectedBuilding = currentFilterBuildingId?.let { id ->
            buildingsList.firstOrNull { it.id == id }
        }
        val isFiltered = selectedBuilding != null
        binding.tvFilterBuildingLabel.text = selectedBuilding?.name ?: "Tòa nhà"
        val tintColor = ContextCompat.getColor(
            this,
            if (isFiltered) CoreUiR.color.rentify_primary else CoreUiR.color.rentify_text_secondary
        )
        val textColor = ContextCompat.getColor(
            this,
            if (isFiltered) CoreUiR.color.rentify_primary else CoreUiR.color.rentify_text_primary
        )
        binding.ivFilterBuildingIcon.setColorFilter(tintColor)
        binding.tvFilterBuildingLabel.setTextColor(textColor)
        binding.btnFilterContractBuilding.strokeColor = ContextCompat.getColor(
            this,
            if (isFiltered) CoreUiR.color.rentify_primary else CoreUiR.color.rentify_divider
        )
    }

    override fun observeData() {
        viewModel.approvedBuildings.collectWhenStarted { buildings ->
            buildingsList = buildings
            updateBuildingFilterButtonUi()
        }

        viewModel.contractListState.collectWhenStarted { state ->
            binding.swipeRefresh.isRefreshing = false
            when (state) {
                is ContractListUiState.Loading -> {
                    binding.layoutErrorState.root.isVisible = false
                    if (!hasLoadedOnce && !binding.swipeRefresh.isRefreshing) {
                        binding.progressBar.visibility = View.VISIBLE
                    }
                }
                is ContractListUiState.Success -> {
                    hasLoadedOnce = true
                    binding.progressBar.visibility = View.GONE
                    binding.layoutErrorState.root.isVisible = false
                    allContracts = state.contracts
                    applyLocalSearchFilter()
                }
                is ContractListUiState.Error -> {
                    binding.progressBar.visibility = View.GONE
                    if (adapter.itemCount == 0) {
                        binding.layoutEmptyState.root.isVisible = false
                        binding.layoutErrorState.tvErrorMessage.text = state.message
                        binding.layoutErrorState.root.isVisible = true
                    } else {
                        showError(state.message)
                    }
                }
            }
        }
    }
}
