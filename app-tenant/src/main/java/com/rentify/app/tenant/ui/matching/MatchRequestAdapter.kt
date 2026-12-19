package com.rentify.app.tenant.ui.matching

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.core.view.isVisible
import com.rentify.app.core.ui.base.BaseListAdapter
import com.rentify.app.core.ui.base.simpleDiff
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.toDisplayDateTime
import com.rentify.app.tenant.data.repository.MatchRequestItem
import com.rentify.app.tenant.databinding.ItemMatchRequestBinding

class MatchRequestAdapter(
    private var isIncoming: Boolean = true,
    private val onAcceptClick: (MatchRequestItem) -> Unit,
    private val onRejectClick: (MatchRequestItem) -> Unit,
    private val onWithdrawClick: (MatchRequestItem) -> Unit,
    private val onChatClick: (MatchRequestItem) -> Unit
) : BaseListAdapter<MatchRequestItem, ItemMatchRequestBinding>(
    inflate = ItemMatchRequestBinding::inflate,
    diffCallback = simpleDiff { oldItem, newItem -> oldItem.request.id == newItem.request.id && oldItem.request.status == newItem.request.status }
) {

    fun setDirection(isIncoming: Boolean) {
        this.isIncoming = isIncoming
        notifyDataSetChanged()
    }

    override fun bind(binding: ItemMatchRequestBinding, item: MatchRequestItem, position: Int) {
        val user = item.counterpart
        val request = item.request
        val context = binding.root.context

        binding.ivUserAvatar.bindPersonal(user.id, user.name, user.avatarUrl)

        binding.tvUserName.text = user.name
        binding.tvCreatedAt.text = request.createdAt.toDisplayDateTime()

        // Status Tag
        val (statusLabel, textColor, bgColor) = when (request.status.lowercase()) {
            "pending" -> Triple("Chờ phản hồi", Color.parseColor("#C2410C"), Color.parseColor("#FFF7ED"))
            "accepted" -> Triple("Đã ghép đôi", Color.parseColor("#15803D"), Color.parseColor("#DCFCE7"))
            "rejected" -> Triple("Đã từ chối", Color.parseColor("#B91C1C"), Color.parseColor("#FEE2E2"))
            "withdrawn" -> Triple("Đã rút", Color.parseColor("#475569"), Color.parseColor("#F1F5F9"))
            else -> Triple(request.status, Color.parseColor("#475569"), Color.parseColor("#F1F5F9"))
        }
        binding.tvRequestStatusBadge.text = statusLabel
        binding.tvRequestStatusBadge.setTextColor(textColor)
        binding.tvRequestStatusBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f
            setColor(bgColor)
        }

        // Actions visibility
        if (isIncoming) {
            binding.btnAccept.isVisible = request.status.equals("pending", ignoreCase = true)
            binding.btnReject.isVisible = request.status.equals("pending", ignoreCase = true)
            binding.btnWithdraw.isVisible = false
            binding.btnChat.isVisible = request.status.equals("accepted", ignoreCase = true)
        } else {
            binding.btnAccept.isVisible = false
            binding.btnReject.isVisible = false
            binding.btnWithdraw.isVisible = request.status.equals("pending", ignoreCase = true)
            binding.btnChat.isVisible = request.status.equals("accepted", ignoreCase = true)
        }

        binding.layoutActions.isVisible = binding.btnAccept.isVisible ||
                binding.btnReject.isVisible ||
                binding.btnWithdraw.isVisible ||
                binding.btnChat.isVisible

        // Click listeners
        binding.btnAccept.setOnSingleClickListener { onAcceptClick(item) }
        binding.btnReject.setOnSingleClickListener { onRejectClick(item) }
        binding.btnWithdraw.setOnSingleClickListener { onWithdrawClick(item) }
        binding.btnChat.setOnSingleClickListener { onChatClick(item) }
    }
}

