package com.rentify.app.landlord.ui.property

import android.app.Activity
import android.content.Intent
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseFragment
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.FragmentPropertiesBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PropertiesFragment : BaseFragment<FragmentPropertiesBinding>(FragmentPropertiesBinding::inflate) {

    private val buildingViewModel: BuildingViewModel by viewModels {
        BuildingViewModelFactory(requireContext())
    }

    private lateinit var buildingAdapter: BuildingAdapter

    private var buildingSearchQuery: String? = null
    private var buildingFilter: BuildingListFilter = BuildingListFilter.NEED_SETUP
    private var searchDebounceJob: Job? = null
    private var hasLoadedOnce = false
    private var shouldScrollToTop = false
    private var isSyncingFilterChip = false

    private val createBuildingLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            reloadBuildings()
        }
    }

    private val buildingDetailLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            reloadBuildings()
        }
    }

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = false)

        setupRecyclerView()
        setupBuildingFilters()
        setupListeners()

        reloadBuildings()
    }

    private fun setupRecyclerView() {
        buildingAdapter = BuildingAdapter { building ->
            val intent = BuildingDetailActivity.newIntent(requireContext(), building.id)
            buildingDetailLauncher.launch(intent)
        }

        binding.rvPropertyItems.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = buildingAdapter
        }
    }

    private fun setupBuildingFilters() {
        binding.ivClearSearchBuilding.setOnClickListener {
            binding.etSearchBuilding.text?.clear()
        }

        binding.etSearchBuilding.doAfterTextChanged { editable ->
            val rawText = editable?.toString().orEmpty()
            binding.ivClearSearchBuilding.isVisible = rawText.isNotEmpty()
            val query = rawText.trim().takeIf { it.isNotEmpty() }
            if (query == buildingSearchQuery) return@doAfterTextChanged
            buildingSearchQuery = query
            searchDebounceJob?.cancel()
            searchDebounceJob = viewLifecycleOwner.lifecycleScope.launch {
                delay(300)
                reloadBuildings()
            }
        }

        binding.chipGroupBuildingStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isSyncingFilterChip) return@setOnCheckedStateChangeListener
            buildingFilter = when {
                checkedIds.contains(R.id.chipBuildingApproved) -> BuildingListFilter.ACTIVE
                checkedIds.contains(R.id.chipBuildingNeedSetup) -> BuildingListFilter.NEED_SETUP
                checkedIds.contains(R.id.chipBuildingPending) -> BuildingListFilter.PENDING
                checkedIds.contains(R.id.chipBuildingRejected) -> BuildingListFilter.REJECTED
                else -> BuildingListFilter.ALL
            }
            shouldScrollToTop = true
            reloadBuildings()
        }
    }

    private fun reloadBuildings() {
        buildingViewModel.loadBuildings(
            search = buildingSearchQuery,
            filter = buildingFilter
        )
    }

    private fun setupListeners() {
        binding.layoutErrorState.btnRetry.setOnSingleClickListener {
            reloadBuildings()
        }

        binding.swipeRefresh.setOnRefreshListener {
            reloadBuildings()
        }

        binding.btnCreateNew.setOnClickListener {
            if (com.rentify.app.landlord.ui.common.LandlordAccountLockState.isLocked) {
                showError("Tài khoản đang bị khóa, chỉ có quyền xem")
                return@setOnClickListener
            }
            val intent = Intent(requireContext(), CreateBuildingActivity::class.java)
            createBuildingLauncher.launch(intent)
        }
    }

    private fun showEmptyState(title: String, message: String) {
        binding.layoutErrorState.root.visibility = View.GONE
        binding.layoutEmptyState.ivEmptyIcon.setImageResource(CoreUiR.drawable.ic_nav_properties_regular)
        binding.layoutEmptyState.tvEmptyTitle.text = title
        binding.layoutEmptyState.tvEmptyMessage.text = message
        binding.layoutEmptyState.root.visibility = View.VISIBLE
    }

    private fun showLoadError(message: String) {
        binding.layoutEmptyState.root.visibility = View.GONE
        binding.layoutErrorState.tvErrorMessage.text = message
        binding.layoutErrorState.root.visibility = View.VISIBLE
    }

    private fun syncFilterChips(hasNeedSetup: Boolean, appliedFilter: BuildingListFilter) {
        binding.chipBuildingNeedSetup.isVisible = hasNeedSetup
        buildingFilter = appliedFilter
        val targetChipId = when (appliedFilter) {
            BuildingListFilter.NEED_SETUP -> R.id.chipBuildingNeedSetup
            BuildingListFilter.ACTIVE -> R.id.chipBuildingApproved
            BuildingListFilter.PENDING -> R.id.chipBuildingPending
            BuildingListFilter.REJECTED -> R.id.chipBuildingRejected
            BuildingListFilter.ALL, BuildingListFilter.ALL_APPROVED -> R.id.chipBuildingAll
        }
        if (binding.chipGroupBuildingStatus.checkedChipId != targetChipId) {
            isSyncingFilterChip = true
            binding.chipGroupBuildingStatus.check(targetChipId)
            isSyncingFilterChip = false
        }
    }

    private fun hideStateViews() {
        binding.layoutEmptyState.root.visibility = View.GONE
        binding.layoutErrorState.root.visibility = View.GONE
    }

    override fun observeData() {
        buildingViewModel.buildingListState.collectWhenStarted { state ->
            binding.swipeRefresh.isRefreshing = false
            when (state) {
                is BuildingListUiState.Loading -> {
                    if (!hasLoadedOnce && !binding.swipeRefresh.isRefreshing) {
                        binding.progressBar.visibility = View.VISIBLE
                    }
                }
                is BuildingListUiState.Success -> {
                    hasLoadedOnce = true
                    binding.progressBar.visibility = View.GONE
                    syncFilterChips(state.hasNeedSetup, state.appliedFilter)
                    val scrollToTop = shouldScrollToTop
                    shouldScrollToTop = false
                    buildingAdapter.submitList(state.buildings) {
                        if (scrollToTop && view != null) {
                            binding.rvPropertyItems.scrollToPosition(0)
                        }
                    }
                    if (state.buildings.isEmpty()) {
                        if (!buildingSearchQuery.isNullOrBlank()) {
                            showEmptyState("Không tìm thấy tòa nhà", "Thử tên hoặc địa chỉ khác")
                        } else {
                            showEmptyState("Chưa có tòa nhà nào", "Nhấn '+' bên dưới để gửi yêu cầu phê duyệt tòa nhà")
                        }
                    } else {
                        hideStateViews()
                    }
                }
                is BuildingListUiState.Error -> {
                    binding.progressBar.visibility = View.GONE
                    if (buildingAdapter.itemCount == 0) {
                        showLoadError(state.message)
                    } else {
                        showError(state.message)
                    }
                }
            }
        }
    }

    companion object {
        fun newInstance(): PropertiesFragment = PropertiesFragment()
    }
}
