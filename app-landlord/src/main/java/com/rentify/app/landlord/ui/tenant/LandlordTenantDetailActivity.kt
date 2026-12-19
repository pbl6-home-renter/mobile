package com.rentify.app.landlord.ui.tenant

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityLandlordTenantDetailBinding
import com.rentify.app.landlord.ui.chat.ContextChatEvent
import com.rentify.app.landlord.ui.chat.ContextChatViewModel
import com.rentify.app.landlord.ui.chat.ContextChatViewModelFactory
import com.rentify.app.landlord.ui.chat.LandlordChatDetailActivity
import com.rentify.app.landlord.ui.common.LandlordAccountLockState
import com.rentify.app.landlord.ui.contract.LandlordContractDetailActivity
import com.rentify.app.landlord.ui.moderation.ReportUserBottomSheetHelper

class LandlordTenantDetailActivity : BaseActivity<ActivityLandlordTenantDetailBinding>(
    ActivityLandlordTenantDetailBinding::inflate
) {
    private val viewModel: TenantDetailViewModel by viewModels {
        TenantViewModelFactory(this)
    }

    private val contextChatViewModel: ContextChatViewModel by viewModels {
        ContextChatViewModelFactory(this)
    }

    private val membershipAdapter by lazy {
        TenantMembershipAdapter { item ->
            val roomName = item.roomName.orEmpty()
            startActivity(
                LandlordContractDetailActivity.newIntent(this, item.membership.contractId, roomName)
            )
        }
    }

    private var pendingReportImagesCallback: ((List<Pair<ByteArray, String>>) -> Unit)? = null

    private val pickReportImagesLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        val callback = pendingReportImagesCallback ?: return@registerForActivityResult
        pendingReportImagesCallback = null
        val loaded = uris.take(3).mapNotNull { uri ->
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@mapNotNull null
            val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "report_${System.currentTimeMillis()}.jpg"
            bytes to name
        }
        callback(loaded)
    }

    private val contractMemberId: String by lazy {
        intent.getStringExtra(EXTRA_CONTRACT_MEMBER_ID).orEmpty()
    }

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.rvMemberships.layoutManager = LinearLayoutManager(this)
        binding.rvMemberships.adapter = membershipAdapter

        binding.layoutErrorState.btnRetry.setOnClickListener { viewModel.loadDetail(contractMemberId) }

        viewModel.loadDetail(contractMemberId)
    }

    override fun observeData() {
        contextChatViewModel.events.collectWhenStarted { event ->
            when (event) {
                is ContextChatEvent.Open -> startActivity(
                    Intent(this, LandlordChatDetailActivity::class.java)
                        .putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_ID, event.conversationId)
                        .putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_TITLE, event.title)
                        .putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_KIND, event.kind)
                )
                is ContextChatEvent.Error -> showError(event.message)
            }
        }

        viewModel.uiState.collectWhenStarted { state ->
            binding.progressBar.isVisible = state is UiState.Loading
            binding.layoutErrorState.root.isVisible = state is UiState.Error
            binding.scrollContent.isVisible = state is UiState.Success
            when (state) {
                is UiState.Success -> bindDetail(state.data)
                is UiState.Error -> {
                    binding.layoutErrorState.tvErrorTitle.setText(R.string.tenant_error_title)
                    binding.layoutErrorState.tvErrorMessage.text = state.message
                }
                else -> Unit
            }
        }
    }

    private fun bindDetail(model: TenantDetailUiModel) {
        val detail = model.detail
        val name = detail.tenantName?.takeIf { it.isNotBlank() } ?: getString(R.string.tenant_unknown_name)
        binding.tvTenantName.text = name
        binding.avatarTenant.bindPersonal(detail.contractMemberId, name, null)
        TenantUiHelper.bindScopeBadge(binding.tvScopeBadge, detail.scope)
        TenantUiHelper.bindLinkBadge(binding.tvLinkBadge, detail.isLinked)
        binding.tvContractCount.text = getString(R.string.tenant_contract_count, detail.contractCount)

        val phone = model.phone
        binding.tvPhone.text = phone ?: getString(R.string.tenant_detail_phone_unknown)
        binding.btnCall.isEnabled = phone != null
        binding.btnCall.setOnClickListener {
            phone?.let { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$it"))) }
        }

        val reportUserId = model.reportTargetUserId
        val reportContractId = model.reportContextContractId
        val canDirectChat = detail.isLinked && !reportUserId.isNullOrBlank()
        binding.btnChatTenant.alpha = if (canDirectChat) 1f else 0.55f
        binding.btnChatTenant.setOnClickListener {
            if (canDirectChat) {
                contextChatViewModel.openDirectChat(reportUserId!!, name)
            } else {
                showMessage("Khách thuê chưa liên kết tài khoản trên ứng dụng nên chưa thể nhắn tin trực tiếp.")
            }
        }
        binding.btnReportTenant.isVisible = !reportUserId.isNullOrBlank() && !LandlordAccountLockState.isLocked
        binding.btnReportTenant.setOnClickListener {
            if (!reportUserId.isNullOrBlank()) {
                ReportUserBottomSheetHelper.show(
                    context = this,
                    lifecycleOwner = this,
                    reportedUserId = reportUserId,
                    targetName = name,
                    contextType = "contract",
                    contextId = reportContractId,
                    onPickEvidenceImages = { callback ->
                        pendingReportImagesCallback = callback
                        pickReportImagesLauncher.launch("image/*")
                    },
                    onSuccess = { showSuccess(it) },
                    onError = { showError(it) }
                )
            }
        }

        membershipAdapter.submitList(model.memberships)
    }

    companion object {
        private const val EXTRA_CONTRACT_MEMBER_ID = "extra_contract_member_id"

        fun newIntent(context: Context, contractMemberId: String): Intent {
            return Intent(context, LandlordTenantDetailActivity::class.java).apply {
                putExtra(EXTRA_CONTRACT_MEMBER_ID, contractMemberId)
            }
        }
    }
}
