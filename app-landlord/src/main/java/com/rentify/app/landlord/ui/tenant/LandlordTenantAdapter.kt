package com.rentify.app.landlord.ui.tenant

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.contract.ContractTenantListItemDto
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ItemLandlordTenantBinding

class LandlordTenantAdapter(
    private val onTenantClick: (ContractTenantListItemDto) -> Unit
) : ListAdapter<ContractTenantListItemDto, LandlordTenantAdapter.TenantViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TenantViewHolder {
        val binding = ItemLandlordTenantBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return TenantViewHolder(binding, onTenantClick)
    }

    override fun onBindViewHolder(holder: TenantViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class TenantViewHolder(
        private val binding: ItemLandlordTenantBinding,
        private val onTenantClick: (ContractTenantListItemDto) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ContractTenantListItemDto) {
            val name = TenantUiHelper.displayName(binding.tvTenantName, item)
            binding.tvTenantName.text = name
            binding.avatarTenant.bindPersonal(item.contractMemberId, name, null)
            binding.tvContractCount.text = itemView.context.getString(R.string.tenant_contract_count, item.contractCount)
            TenantUiHelper.bindScopeBadge(binding.tvScopeBadge, item.scope)
            TenantUiHelper.bindLinkBadge(binding.tvLinkBadge, item.isLinked)
            binding.root.setOnClickListener { onTenantClick(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<ContractTenantListItemDto>() {
        override fun areItemsTheSame(
            oldItem: ContractTenantListItemDto,
            newItem: ContractTenantListItemDto
        ) = oldItem.contractMemberId == newItem.contractMemberId

        override fun areContentsTheSame(
            oldItem: ContractTenantListItemDto,
            newItem: ContractTenantListItemDto
        ) = oldItem == newItem
    }
}
