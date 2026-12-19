package com.rentify.app.landlord.ui.tenant

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.ui.extension.toDisplayDate
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ItemLandlordTenantMembershipBinding
import com.rentify.app.core.ui.R as CoreUiR

class TenantMembershipAdapter(
    private val onMembershipClick: (TenantMembershipItem) -> Unit
) : ListAdapter<TenantMembershipItem, TenantMembershipAdapter.MembershipViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MembershipViewHolder {
        val binding = ItemLandlordTenantMembershipBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return MembershipViewHolder(binding, onMembershipClick)
    }

    override fun onBindViewHolder(holder: MembershipViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class MembershipViewHolder(
        private val binding: ItemLandlordTenantMembershipBinding,
        private val onMembershipClick: (TenantMembershipItem) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: TenantMembershipItem) {
            val context = itemView.context
            val membership = item.membership

            binding.tvRoomName.text = item.roomName?.let { context.getString(R.string.tenant_membership_room, it) }
                ?: context.getString(R.string.tenant_membership_room_unknown)
            binding.tvBuildingName.text = item.buildingName.orEmpty()
            binding.tvBuildingName.isVisible = !item.buildingName.isNullOrBlank()

            val endText = membership.leftAt?.toDisplayDate()
                ?: context.getString(R.string.tenant_membership_present)
            binding.tvPeriod.text = context.getString(
                R.string.tenant_membership_period,
                membership.joinedAt.toDisplayDate(),
                endText
            )

            if (membership.isCurrent) {
                TenantUiHelper.bindBadge(
                    binding.tvStayBadge,
                    R.string.tenant_membership_in_residence,
                    CoreUiR.color.rentify_success,
                    CoreUiR.color.rentify_card_invoice_bg
                )
            } else {
                TenantUiHelper.bindBadge(
                    binding.tvStayBadge,
                    R.string.tenant_membership_left,
                    CoreUiR.color.rentify_text_muted,
                    CoreUiR.color.rentify_field_bg
                )
            }

            val statusLabel = TenantUiHelper.contractStatusLabel(membership.contractStatus)
            binding.tvContractStatus.isVisible = statusLabel != null
            if (statusLabel != null) {
                TenantUiHelper.bindBadge(
                    binding.tvContractStatus,
                    statusLabel,
                    CoreUiR.color.rentify_primary,
                    CoreUiR.color.rentify_card_near_bg
                )
            }

            binding.root.setOnClickListener { onMembershipClick(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<TenantMembershipItem>() {
        override fun areItemsTheSame(oldItem: TenantMembershipItem, newItem: TenantMembershipItem) =
            oldItem.membership.contractMemberId == newItem.membership.contractMemberId

        override fun areContentsTheSame(oldItem: TenantMembershipItem, newItem: TenantMembershipItem) =
            oldItem == newItem
    }
}
