package com.rentify.app.landlord.ui.moderation

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.rentify.app.core.network.dto.moderation.AppealCurrentResponseDto
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.landlord.databinding.ActivityAccountLockedBinding
import com.rentify.app.landlord.ui.common.LandlordAccountLockState
import kotlinx.coroutines.launch

class AccountLockedActivity : BaseActivity<ActivityAccountLockedBinding>(
    ActivityAccountLockedBinding::inflate
) {

    private val viewModel: AccountLockedViewModel by viewModels {
        AccountLockedViewModelFactory(this)
    }

    private var selectedAttachments: List<Pair<ByteArray, String>> = emptyList()

    private val pickAttachmentsLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@registerForActivityResult
        val loaded = uris.take(3).mapNotNull { uri ->
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@mapNotNull null
            val name = resolveFileName(uri) ?: "appeal_${System.currentTimeMillis()}.jpg"
            bytes to name
        }
        selectedAttachments = loaded
        binding.tvAppealAttachmentCount.text = if (loaded.isEmpty()) {
            "Chưa chọn ảnh"
        } else {
            "Đã chọn ${loaded.size} ảnh"
        }
    }

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.layoutErrorState.btnRetry.setOnSingleClickListener { viewModel.loadCurrentAppeal() }

        val snapshot = LandlordAccountLockState.state.value
        binding.etAppealEmail.text = snapshot.email.orEmpty()
        binding.etAppealPhone.text = snapshot.phone.orEmpty()

        binding.btnPickAppealImages.setOnSingleClickListener {
            pickAttachmentsLauncher.launch("image/*")
        }

        binding.btnSubmitAppeal.setOnSingleClickListener {
            viewModel.submitAppeal(
                content = binding.etAppealContent.text,
                contactEmail = binding.etAppealEmail.text,
                contactPhone = binding.etAppealPhone.text,
                attachments = selectedAttachments
            )
        }
    }

    override fun observeData() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.appealState.collect { state ->
                        when (state) {
                            is UiState.Loading -> {
                                binding.loadingOverlay.isVisible = true
                                binding.scrollContent.isVisible = false
                                binding.layoutErrorState.root.isVisible = false
                            }
                            is UiState.Success -> {
                                binding.loadingOverlay.isVisible = false
                                binding.scrollContent.isVisible = true
                                binding.layoutErrorState.root.isVisible = false
                                bindAppeal(state.data)
                            }
                            is UiState.Error -> {
                                binding.loadingOverlay.isVisible = false
                                binding.scrollContent.isVisible = false
                                binding.layoutErrorState.root.isVisible = true
                                binding.layoutErrorState.tvErrorMessage.text = state.message
                            }
                            else -> Unit
                        }
                    }
                }
                launch {
                    viewModel.isSubmitting.collect { submitting ->
                        binding.loadingOverlay.isVisible = submitting
                        binding.btnSubmitAppeal.isEnabled = !submitting
                    }
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            is AccountLockedEvent.Success -> {
                                selectedAttachments = emptyList()
                                binding.etAppealContent.text = ""
                                binding.tvAppealAttachmentCount.text = "Chưa chọn ảnh"
                                showSuccess(event.message)
                            }
                            is AccountLockedEvent.Error -> showError(event.message)
                        }
                    }
                }
            }
        }
    }

    private fun bindAppeal(data: AppealCurrentResponseDto) {
        val isLocked = LandlordAccountLockState.isLocked || data.lockReason != null || data.lockedAt != null
        binding.tvLockStatusTitle.text = if (isLocked) "Tài khoản đang bị khóa" else "Tài khoản đang hoạt động"
        binding.tvLockReason.text = if (!data.lockReason.isNullOrBlank()) {
            "Lý do: ${data.lockReason}"
        } else {
            "Tài khoản hiện không có lý do khóa."
        }
        binding.tvLockedAt.isVisible = !data.lockedAt.isNullOrBlank()
        binding.tvLockedAt.text = "Thời điểm khóa: ${formatIsoDate(data.lockedAt)}"

        val appeal = data.appeal
        if (appeal != null) {
            binding.cardCurrentAppeal.isVisible = true
            binding.tvAppealContent.text = appeal.content
            val (label, textColor, bgColor) = when (appeal.status) {
                "accepted" -> Triple("Đã chấp nhận", Color.parseColor("#047857"), Color.parseColor("#ECFDF5"))
                "rejected" -> Triple("Bị từ chối", Color.parseColor("#B91C1C"), Color.parseColor("#FEF2F2"))
                else -> Triple("Đang chờ duyệt", Color.parseColor("#B45309"), Color.parseColor("#FFFBEB"))
            }
            binding.tvAppealStatusBadge.text = label
            binding.tvAppealStatusBadge.setTextColor(textColor)
            binding.tvAppealStatusBadge.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f
                setColor(bgColor)
            }

            if (!appeal.rejectReason.isNullOrBlank()) {
                binding.tvAppealRejectReason.isVisible = true
                binding.tvAppealRejectReason.text = "Lý do từ chối: ${appeal.rejectReason}"
            } else {
                binding.tvAppealRejectReason.isVisible = false
            }

            if (!data.nextSubmitAt.isNullOrBlank()) {
                binding.tvNextSubmitAt.isVisible = true
                binding.tvNextSubmitAt.text = "Có thể gửi lại sau: ${formatIsoDate(data.nextSubmitAt)}"
            } else {
                binding.tvNextSubmitAt.isVisible = false
            }
        } else {
            binding.cardCurrentAppeal.isVisible = false
        }

        binding.cardSubmitAppeal.isVisible = data.canSubmit
    }

    private fun resolveFileName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun formatIsoDate(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        return iso.replace("T", " ").substringBefore(".").removeSuffix("Z")
    }

    companion object {
        fun newIntent(context: Context): Intent = Intent(context, AccountLockedActivity::class.java)
    }
}
