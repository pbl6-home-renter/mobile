package com.rentify.app.landlord.ui.tenant

import android.content.Context
import android.content.Intent
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.rentify.app.core.network.dto.contract.ContractTenantListItemDto
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityLandlordTenantsBinding
import com.rentify.app.core.ui.R as CoreUiR

class LandlordTenantsActivity : BaseActivity<ActivityLandlordTenantsBinding>(
    ActivityLandlordTenantsBinding::inflate
) {
    private val viewModel: TenantListViewModel by viewModels {
        TenantViewModelFactory(this)
    }

    private val adapter by lazy {
        LandlordTenantAdapter { tenant ->
            startActivity(LandlordTenantDetailActivity.newIntent(this, tenant.contractMemberId))
        }
    }

    private var allTenants: List<ContractTenantListItemDto> = emptyList()
    private var searchQuery: String = ""

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.rvTenants.layoutManager = LinearLayoutManager(this)
        binding.rvTenants.adapter = adapter

        binding.etSearchTenant.doAfterTextChanged { editable ->
            val raw = editable?.toString().orEmpty()
            binding.ivClearSearchTenant.isVisible = raw.isNotEmpty()
            searchQuery = raw.trim()
            applySearch()
        }

        binding.ivClearSearchTenant.setOnClickListener {
            binding.etSearchTenant.text?.clear()
        }

        binding.chipGroupScope.setOnCheckedStateChangeListener { _, checkedIds ->
            val scope = when (checkedIds.firstOrNull()) {
                R.id.chipScopeCurrent -> TenantListViewModel.SCOPE_CURRENT
                R.id.chipScopeHistory -> TenantListViewModel.SCOPE_HISTORY
                else -> null
            }
            viewModel.setScope(scope)
        }

        binding.swipeRefresh.setOnRefreshListener { viewModel.loadTenants(isRefresh = true) }
        binding.layoutErrorState.btnRetry.setOnClickListener { viewModel.loadTenants() }
    }

    override fun observeData() {
        viewModel.uiState.collectWhenStarted { state ->
            binding.swipeRefresh.isRefreshing = false
            binding.progressBar.isVisible = state is UiState.Loading
            binding.layoutErrorState.root.isVisible = state is UiState.Error
            when (state) {
                is UiState.Success -> {
                    allTenants = state.data
                    applySearch()
                }
                is UiState.Error -> {
                    binding.layoutEmptyState.root.isVisible = false
                    binding.rvTenants.isVisible = false
                    binding.layoutErrorState.tvErrorTitle.setText(R.string.tenant_error_title)
                    binding.layoutErrorState.tvErrorMessage.text = state.message
                }
                is UiState.Loading -> {
                    binding.layoutEmptyState.root.isVisible = false
                    binding.rvTenants.isVisible = false
                }
                is UiState.Idle -> Unit
            }
        }
    }

    private fun applySearch() {
        if (viewModel.uiState.value !is UiState.Success) return
        val query = searchQuery.lowercase()
        val filtered = if (query.isEmpty()) {
            allTenants
        } else {
            allTenants.filter { it.tenantName.orEmpty().lowercase().contains(query) }
        }
        adapter.submitList(filtered)
        binding.rvTenants.isVisible = filtered.isNotEmpty()
        binding.layoutEmptyState.root.isVisible = filtered.isEmpty()
        if (filtered.isEmpty()) {
            val isSearching = query.isNotEmpty()
            binding.layoutEmptyState.ivEmptyIcon.setImageResource(
                if (isSearching) CoreUiR.drawable.ic_search else CoreUiR.drawable.ic_group
            )
            binding.layoutEmptyState.tvEmptyTitle.setText(
                if (isSearching) R.string.tenant_search_empty_title else R.string.tenant_empty_title
            )
            binding.layoutEmptyState.tvEmptyMessage.isVisible = !isSearching
            binding.layoutEmptyState.tvEmptyMessage.setText(R.string.tenant_empty_message)
        }
    }

    companion object {
        fun newIntent(context: Context): Intent = Intent(context, LandlordTenantsActivity::class.java)
    }
}
