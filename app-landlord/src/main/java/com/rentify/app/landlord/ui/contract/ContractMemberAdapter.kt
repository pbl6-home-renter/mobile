package com.rentify.app.landlord.ui.contract

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.contract.ContractMemberListResponseDto
import com.rentify.app.core.ui.extension.toDisplayDate
import com.rentify.app.core.ui.view.RentifyAvatarView
import com.rentify.app.landlord.R
import com.rentify.app.landlord.ui.common.StatusPalette

class ContractMemberAdapter(
    private val onMemberLeaveClick: (ContractMemberListResponseDto) -> Unit
) : ListAdapter<ContractMemberListResponseDto, ContractMemberAdapter.MemberViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MemberViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_contract_member, parent, false)
        return MemberViewHolder(view, onMemberLeaveClick)
    }

    override fun onBindViewHolder(holder: MemberViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class MemberViewHolder(
        itemView: View,
        private val onMemberLeaveClick: (ContractMemberListResponseDto) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {
        private val avatarView: RentifyAvatarView = itemView.findViewById(R.id.avatarMember)
        private val tvName: TextView = itemView.findViewById(R.id.tvMemberName)
        private val tvStatusBadge: TextView = itemView.findViewById(R.id.tvMemberStatusBadge)
        private val tvPhone: TextView = itemView.findViewById(R.id.tvMemberPhone)
        private val tvJoinedAt: TextView = itemView.findViewById(R.id.tvMemberJoinedAt)
        private val btnLeave: Button = itemView.findViewById(R.id.btnMemberLeave)

        fun bind(item: ContractMemberListResponseDto) {
            val displayName = item.tenantName ?: "Thành viên"
            avatarView.bindPersonal(
                userId = item.tenantId ?: item.id,
                displayName = displayName,
                avatarUrl = null
            )
            tvName.text = displayName
            tvPhone.text = "SĐT: ${item.tenantPhone ?: "Chưa có"}"
            tvJoinedAt.text = "Vào ở: ${item.joinedAt.toDisplayDate()}"

            val isActive = item.status.equals("active", ignoreCase = true)
            val (badgeText, textColor, bgColor) = if (isActive) {
                Triple("Đang ở", StatusPalette.successText(itemView.context), StatusPalette.successBg(itemView.context))
            } else {
                Triple("Đã rời", StatusPalette.neutralText(itemView.context), StatusPalette.neutralBg(itemView.context))
            }

            tvStatusBadge.text = badgeText
            tvStatusBadge.setTextColor(textColor)
            tvStatusBadge.background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 24f
            }

            if (isActive) {
                btnLeave.visibility = View.VISIBLE
                btnLeave.setOnClickListener {
                    onMemberLeaveClick(item)
                }
            } else {
                btnLeave.visibility = View.GONE
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ContractMemberListResponseDto>() {
        override fun areItemsTheSame(
            oldItem: ContractMemberListResponseDto,
            newItem: ContractMemberListResponseDto
        ): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(
            oldItem: ContractMemberListResponseDto,
            newItem: ContractMemberListResponseDto
        ): Boolean {
            return oldItem == newItem
        }
    }
}

