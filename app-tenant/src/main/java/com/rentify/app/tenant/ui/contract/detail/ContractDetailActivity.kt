package com.rentify.app.tenant.ui.contract.detail

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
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
import com.rentify.app.core.network.dto.contract.ContractDetailResponseDto
import com.rentify.app.core.network.dto.contract.ContractMemberListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.tenant.databinding.ActivityContractDetailBinding
import com.rentify.app.tenant.ui.contract.ContractUiHelper
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.launch

class ContractDetailActivity :
    BaseActivity<ActivityContractDetailBinding>(ActivityContractDetailBinding::inflate) {

    private val contractId: String by lazy {
        intent.getStringExtra(EXTRA_CONTRACT_ID).orEmpty()
    }

    private val viewModel: ContractDetailViewModel by viewModels {
        ContractDetailViewModelFactory(this, contractId)
    }

    private var currentDetail: ContractDetailResponseDto? = null

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = true)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.swipeRefresh.setOnRefreshListener { viewModel.refresh() }
    }

    override fun observeData() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        when (state) {
                            is UiState.Loading -> {
                                if (!binding.swipeRefresh.isRefreshing) {
                                    binding.progressBar.isVisible = currentDetail == null
                                }
                                binding.scrollViewContent.isVisible = currentDetail != null
                            }
                            is UiState.Success -> {
                                binding.progressBar.isVisible = false
                                binding.swipeRefresh.isRefreshing = false
                                binding.scrollViewContent.isVisible = true
                                currentDetail = state.data
                                bindDetail(state.data)
                            }
                            is UiState.Error -> {
                                binding.progressBar.isVisible = false
                                binding.swipeRefresh.isRefreshing = false
                                showError(state.message)
                            }
                            is UiState.Idle -> {
                                binding.progressBar.isVisible = false
                                binding.swipeRefresh.isRefreshing = false
                            }
                        }
                    }
                }
                launch {
                    viewModel.roomLocationInfo.collect { info ->
                        currentDetail?.let { bindRoomLocation(it, info) }
                    }
                }
                launch {
                    viewModel.membersState.collect { state ->
                        renderMembersState(state)
                    }
                }
            }
        }
    }

    private fun bindDetail(detail: ContractDetailResponseDto) {
        binding.tvDetailContractCode.text = "HĐ-${detail.id.take(6).uppercase()}"
        ContractUiHelper.applyStatusBadge(binding.tvDetailStatusBadge, detail.status, detail.endDate)
        bindRoomLocation(detail, viewModel.roomLocationInfo.value)

        val fmt = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))
        binding.tvDetailRentPrice.text = "${fmt.format(detail.rentPrice.toLong())} đ"
        binding.tvDetailDepositAmount.text = "${fmt.format(detail.depositAmount.toLong())} đ"

        val startDate = ContractUiHelper.formatDate(detail.startDate)
        val endDate = ContractUiHelper.formatDate(detail.endDate)
        binding.tvDetailDuration.text = "$startDate → $endDate"
        binding.tvDetailVehicleCount.text = "${detail.vehicleCount ?: 0} xe"

        val noteText = detail.description?.trim().orEmpty()
        if (noteText.isNotEmpty()) {
            binding.tvDetailContractNote.isVisible = true
            binding.tvDetailContractNote.text = "Ghi chú: $noteText"
        } else {
            binding.tvDetailContractNote.isVisible = false
        }

        val isOverdue = ContractUiHelper.isContractOverdue(detail.status, detail.endDate)
        if (isOverdue) {
            binding.tvContractActiveNotice.isVisible = true
            binding.tvContractActiveNotice.text =
                "Hợp đồng đã quá hạn (${endDate}). Vui lòng liên hệ chủ trọ để gia hạn hoặc làm thủ tục trả phòng."
        } else {
            binding.tvContractActiveNotice.isVisible = false
        }

        binding.tvDetailTenantName.text = detail.tenantName?.takeIf { it.isNotBlank() } ?: "Chưa rõ tên"
        binding.tvDetailTenantPhone.text = detail.tenantPhone?.takeIf { it.isNotBlank() } ?: "Chưa có SĐT"
    }

    private fun bindRoomLocation(detail: ContractDetailResponseDto, info: Pair<String, String>?) {
        val roomText = info?.first?.takeIf { it.isNotBlank() }
            ?: "Phòng (Mã: ${detail.roomId.take(8)})"
        binding.tvDetailRoomName.text = roomText

        val buildingName = info?.second?.trim().orEmpty()
        if (buildingName.isNotEmpty()) {
            binding.tvDetailBuildingName.isVisible = true
            binding.tvDetailBuildingName.text = buildingName
        } else {
            binding.tvDetailBuildingName.isVisible = false
        }
    }

    private fun renderMembersState(state: UiState<List<ContractMemberListResponseDto>>) {
        when (state) {
            is UiState.Loading -> {
                binding.tvMembersTitleCount.text = "Đang tải..."
                binding.tvEmptyMembers.isVisible = false
            }
            is UiState.Error -> {
                binding.tvMembersTitleCount.text = "Không tải được danh sách"
                binding.layoutContractMembers.removeAllViews()
                binding.tvEmptyMembers.isVisible = true
                binding.tvEmptyMembers.text = state.message
            }
            is UiState.Success -> {
                val members = state.data
                val activeCount = members.count { it.status.equals("active", ignoreCase = true) }
                binding.tvMembersTitleCount.text = "Đang ở ($activeCount)"
                binding.layoutContractMembers.removeAllViews()

                if (members.isEmpty()) {
                    binding.tvEmptyMembers.isVisible = true
                    binding.tvEmptyMembers.text = "Chưa có thành viên ở ghép nào được đăng ký."
                    return
                }
                binding.tvEmptyMembers.isVisible = false

                members.forEachIndexed { idx, member ->
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, dpToPx(10), 0, dpToPx(10))
                    }

                    val infoCol = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val nameTv = TextView(this).apply {
                        text = member.tenantName?.takeIf { it.isNotBlank() } ?: "Thành viên"
                        textSize = 14f
                        setTextColor(ContextCompat.getColor(this@ContractDetailActivity, CoreUiR.color.rentify_text_primary))
                        paint.isFakeBoldText = true
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }

                    val phone = member.tenantPhone?.takeIf { it.isNotBlank() } ?: "Chưa có SĐT"
                    val joined = member.joinedAt.takeIf { it.isNotBlank() }?.let {
                        " · Vào ${ContractUiHelper.formatDate(it)}"
                    }.orEmpty()

                    val subTv = TextView(this).apply {
                        text = "$phone$joined"
                        textSize = 12f
                        setTextColor(ContextCompat.getColor(this@ContractDetailActivity, CoreUiR.color.rentify_text_secondary))
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dpToPx(2) }
                    }

                    infoCol.addView(nameTv)
                    infoCol.addView(subTv)

                    val isActive = member.status.equals("active", ignoreCase = true)
                    val statusBadge = TextView(this).apply {
                        text = if (isActive) "Đang ở" else "Đã rời"
                        textSize = 11f
                        paint.isFakeBoldText = true
                        setTextColor(
                            Color.parseColor(if (isActive) "#15803D" else "#475569")
                        )
                        setPadding(dpToPx(10), dpToPx(4), dpToPx(10), dpToPx(4))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dpToPx(999).toFloat()
                            setColor(Color.parseColor(if (isActive) "#DCFCE7" else "#F1F5F9"))
                        }
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = dpToPx(12) }
                    }

                    row.addView(infoCol)
                    row.addView(statusBadge)
                    binding.layoutContractMembers.addView(row)

                    if (idx < members.lastIndex) {
                        val divider = View(this).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                dpToPx(1)
                            )
                            setBackgroundColor(
                                ContextCompat.getColor(this@ContractDetailActivity, CoreUiR.color.rentify_divider)
                            )
                        }
                        binding.layoutContractMembers.addView(divider)
                    }
                }
            }
            is UiState.Idle -> Unit
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    companion object {
        private const val EXTRA_CONTRACT_ID = "EXTRA_CONTRACT_ID"

        fun start(context: Context, contractId: String) {
            val intent = Intent(context, ContractDetailActivity::class.java).apply {
                putExtra(EXTRA_CONTRACT_ID, contractId)
            }
            context.startActivity(intent)
        }
    }
}
