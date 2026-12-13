package com.rentify.app.tenant.ui.moderation

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.data.repository.moderation.ModerationRepositoryImpl
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.ModerationApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.core.network.dto.moderation.AppealCurrentResponseDto
import com.rentify.app.core.network.dto.moderation.AppealSubmitRequestDto
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.tenant.databinding.ActivityTenantAccountLockedBinding
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class TenantAccountLockedActivity : BaseActivity<ActivityTenantAccountLockedBinding>(
    ActivityTenantAccountLockedBinding::inflate
) {
    private val moderationRepo: ModerationRepositoryImpl by lazy {
        val tokenDataStore = TokenDataStore(applicationContext)
        val api = NetworkClient.createService<ModerationApiService>(
            tokenProvider = { runBlocking { tokenDataStore.accessToken.first() } }
        )
        ModerationRepositoryImpl(api)
    }

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)
        binding.rootLayout.enableClearFocusOnTouchOutside()
        binding.btnBack.setOnClickListener { finish() }
        binding.layoutErrorState.btnRetry.setOnClickListener { loadCurrentAppeal() }

        intent.getStringExtra(EXTRA_EMAIL)?.let { binding.etAppealEmail.text = it }
        intent.getStringExtra(EXTRA_PHONE)?.let { binding.etAppealPhone.text = it }

        binding.btnSubmitAppeal.setOnClickListener { submitAppeal() }
        loadCurrentAppeal()
    }

    private fun loadCurrentAppeal() {
        binding.progressBar.visibility = View.VISIBLE
        binding.scrollContent.visibility = View.GONE
        binding.layoutErrorState.root.visibility = View.GONE

        lifecycleScope.launch {
            when (val res = moderationRepo.getMyCurrentAppeal()) {
                is NetworkResult.Success -> {
                    binding.progressBar.visibility = View.GONE
                    binding.scrollContent.visibility = View.VISIBLE
                    bindAppeal(res.data.data ?: AppealCurrentResponseDto())
                }
                is NetworkResult.ApiError -> {
                    binding.progressBar.visibility = View.GONE
                    binding.layoutErrorState.tvErrorMessage.text = res.error?.message ?: "Không thể tải trạng thái tài khoản"
                    binding.layoutErrorState.root.visibility = View.VISIBLE
                }
                else -> {
                    binding.progressBar.visibility = View.GONE
                    binding.layoutErrorState.tvErrorMessage.text = "Lỗi kết nối mạng"
                    binding.layoutErrorState.root.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun bindAppeal(data: AppealCurrentResponseDto) {
        val density = resources.displayMetrics.density
        binding.layoutLockStatusBox.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 14f * density
            setColor(Color.parseColor("#FEF2F2"))
        }

        val isLocked = data.lockReason != null || data.lockedAt != null
        binding.tvLockStatusTitle.text = if (isLocked) "Tài khoản đang bị khóa" else "Tài khoản đang hoạt động"
        binding.tvLockReason.text = if (!data.lockReason.isNullOrBlank()) {
            "Lý do: ${data.lockReason}"
        } else {
            "Tài khoản hiện không có lý do khóa."
        }
        binding.tvLockedAt.isVisible = !data.lockedAt.isNullOrBlank()
        if (!data.lockedAt.isNullOrBlank()) {
            val raw = data.lockedAt!!
            val dateStr = if (raw.length >= 10) {
                val p = raw.substring(0, 10).split("-")
                if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else raw.substring(0, 10)
            } else raw
            binding.tvLockedAt.text = "Thời điểm khóa: $dateStr"
        }

        val appeal = data.appeal
        if (appeal != null) {
            binding.layoutCurrentAppeal.isVisible = true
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
        } else {
            binding.layoutCurrentAppeal.isVisible = false
        }

        binding.layoutSubmitAppealForm.isVisible = data.canSubmit
        if (!data.canSubmit && !data.nextSubmitAt.isNullOrBlank()) {
            binding.tvAppealHint.text = "Bạn đã gửi đơn khiếu nại gần đây. Có thể gửi lại sau ${data.nextSubmitAt!!.take(10)}."
        }
    }

    private fun submitAppeal() {
        val content = binding.etAppealContent.text.trim()
        if (content.length < 10) {
            showError("Nội dung khiếu nại phải có ít nhất 10 ký tự")
            return
        }
        val email = binding.etAppealEmail.text.trim().takeIf { it.isNotEmpty() }
        val phone = binding.etAppealPhone.text.trim().takeIf { it.isNotEmpty() }

        binding.btnSubmitAppeal.isEnabled = false
        binding.progressBar.visibility = View.VISIBLE

        lifecycleScope.launch {
            val res = moderationRepo.submitAppeal(
                AppealSubmitRequestDto(
                    content = content,
                    contactEmail = email,
                    contactPhone = phone
                )
            )
            binding.btnSubmitAppeal.isEnabled = true
            binding.progressBar.visibility = View.GONE

            when (res) {
                is NetworkResult.Success -> {
                    binding.etAppealContent.text = ""
                    showSuccess("Đã gửi đơn khiếu nại thành công")
                    loadCurrentAppeal()
                }
                is NetworkResult.ApiError -> {
                    showError(res.error?.message ?: "Không thể gửi đơn khiếu nại")
                }
                else -> showError("Lỗi kết nối mạng")
            }
        }
    }

    companion object {
        private const val EXTRA_EMAIL = "extra_email"
        private const val EXTRA_PHONE = "extra_phone"

        fun newIntent(context: Context, email: String? = null, phone: String? = null): Intent {
            return Intent(context, TenantAccountLockedActivity::class.java).apply {
                putExtra(EXTRA_EMAIL, email)
                putExtra(EXTRA_PHONE, phone)
            }
        }
    }
}
