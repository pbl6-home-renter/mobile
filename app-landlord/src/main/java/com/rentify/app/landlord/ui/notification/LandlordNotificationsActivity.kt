package com.rentify.app.landlord.ui.notification

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import androidx.activity.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.rentify.app.core.network.dto.notification.NotificationListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityLandlordNotificationsBinding
import com.rentify.app.landlord.databinding.BottomSheetNotificationSettingsBinding

class LandlordNotificationsActivity : BaseActivity<ActivityLandlordNotificationsBinding>(
    ActivityLandlordNotificationsBinding::inflate
) {

    private val viewModel: NotificationViewModel by viewModels {
        NotificationViewModelFactory(this)
    }

    private lateinit var adapter: LandlordNotificationAdapter
    private var unreadOnlyFilter: Boolean? = null

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = true)

        adapter = LandlordNotificationAdapter { item ->
            handleNotificationClicked(item)
        }
        binding.rvNotifications.layoutManager = LinearLayoutManager(this)
        binding.rvNotifications.adapter = adapter
        binding.rvNotifications.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0) return
                val layoutManager = recyclerView.layoutManager as? LinearLayoutManager ?: return
                if (layoutManager.findLastVisibleItemPosition() >= adapter.itemCount - LOAD_MORE_THRESHOLD) {
                    viewModel.loadMore()
                }
            }
        })

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        binding.btnMarkAllRead.setOnSingleClickListener {
            viewModel.markAllRead()
        }

        binding.btnNotificationSettings.setOnSingleClickListener {
            showSettingsBottomSheet()
        }

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            unreadOnlyFilter = if (checkedIds.contains(R.id.chipFilterUnread)) true else null
            viewModel.loadNotifications(unreadOnlyFilter)
        }

        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadNotifications(unreadOnlyFilter)
        }

        binding.layoutErrorState.btnRetry.setOnSingleClickListener {
            viewModel.loadNotifications(unreadOnlyFilter)
        }

        viewModel.loadNotifications(null)
        viewModel.loadPreferences()
    }

    private fun handleNotificationClicked(item: NotificationListResponseDto) {
        if (item.readAt.isNullOrBlank()) {
            viewModel.markRead(item.id)
        }
        NotificationNavigator.resolveIntent(this, item.type, item.deepLink, item.data.orEmpty())?.let { startActivity(it) }
    }

    private fun showSettingsBottomSheet() {
        val sheetBinding = BottomSheetNotificationSettingsBinding.inflate(LayoutInflater.from(this))
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(sheetBinding.root)

        val currentPrefs = viewModel.preferences.value
        val chatPref = currentPrefs.firstOrNull { it.type.equals("chat", ignoreCase = true) }?.pushEnabled ?: true
        val invoicePref = currentPrefs.firstOrNull { it.type.equals("invoice", ignoreCase = true) }?.pushEnabled ?: true
        val issuePref = currentPrefs.firstOrNull { it.type.equals("issue", ignoreCase = true) }?.pushEnabled ?: true
        val systemPref = currentPrefs.firstOrNull { it.type.equals("system", ignoreCase = true) }?.pushEnabled ?: true

        sheetBinding.switchPrefChat.isChecked = chatPref
        sheetBinding.switchPrefInvoice.isChecked = invoicePref
        sheetBinding.switchPrefIssue.isChecked = issuePref
        sheetBinding.switchPrefSystem.isChecked = systemPref

        sheetBinding.btnSavePreferences.setOnSingleClickListener {
            viewModel.updatePreferences(
                chatEnabled = sheetBinding.switchPrefChat.isChecked,
                invoiceEnabled = sheetBinding.switchPrefInvoice.isChecked,
                issueEnabled = sheetBinding.switchPrefIssue.isChecked,
                systemEnabled = sheetBinding.switchPrefSystem.isChecked
            )
            dialog.dismiss()
        }

        dialog.show()
    }

    override fun observeData() {
        viewModel.listState.collectWhenStarted { state ->
            binding.swipeRefresh.isRefreshing = false
            when (state) {
                is NotificationListUiState.Loading -> {
                    if (!binding.swipeRefresh.isRefreshing) {
                        binding.progressBar.visibility = View.VISIBLE
                    }
                }
                is NotificationListUiState.Success -> {
                    binding.progressBar.visibility = View.GONE
                    binding.layoutErrorState.root.visibility = View.GONE
                    adapter.submitList(state.items)
                    val isEmpty = state.items.isEmpty()
                    binding.layoutEmptyState.root.visibility = if (isEmpty) View.VISIBLE else View.GONE
                    if (isEmpty) {
                        binding.layoutEmptyState.ivEmptyIcon.setImageResource(CoreUiR.drawable.ic_notification_regular)
                        binding.layoutEmptyState.tvEmptyTitle.setText(
                            if (unreadOnlyFilter == true) R.string.notification_empty_unread else R.string.notification_empty_all
                        )
                        binding.layoutEmptyState.tvEmptyMessage.setText(R.string.notification_empty_message)
                    }
                }
                is NotificationListUiState.Error -> {
                    binding.progressBar.visibility = View.GONE
                    if (adapter.itemCount == 0) {
                        binding.layoutEmptyState.root.visibility = View.GONE
                        binding.layoutErrorState.tvErrorTitle.setText(R.string.notification_load_error)
                        binding.layoutErrorState.tvErrorMessage.text = state.message
                        binding.layoutErrorState.root.visibility = View.VISIBLE
                    } else {
                        showError(state.message)
                    }
                }
            }
        }

        viewModel.actionState.collectWhenStarted { state ->
            when (state) {
                is NotificationActionState.Loading -> {
                    binding.progressBar.visibility = View.VISIBLE
                }
                is NotificationActionState.Success -> {
                    binding.progressBar.visibility = View.GONE
                    showSuccess(state.message)
                    viewModel.resetActionState()
                }
                is NotificationActionState.Error -> {
                    binding.progressBar.visibility = View.GONE
                    showError(state.message)
                    viewModel.resetActionState()
                }
                is NotificationActionState.Idle -> {}
            }
        }
    }

    companion object {
        private const val LOAD_MORE_THRESHOLD = 5

        fun newIntent(context: Context): Intent {
            return Intent(context, LandlordNotificationsActivity::class.java)
        }
    }
}
