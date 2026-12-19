package com.rentify.app.landlord.ui.contract

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.contract.ContractListResponseDto
import com.rentify.app.core.ui.extension.toDisplayDate
import com.rentify.app.landlord.R
import java.text.NumberFormat
import java.util.Locale
import com.rentify.app.landlord.ui.common.StatusPalette

class LandlordContractAdapter(
    private val onContractClick: (ContractListResponseDto) -> Unit
) : ListAdapter<ContractListResponseDto, LandlordContractAdapter.ContractViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContractViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_landlord_contract, parent, false)
        return ContractViewHolder(view, onContractClick)
    }

    override fun onBindViewHolder(holder: ContractViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ContractViewHolder(
        itemView: View,
        private val onContractClick: (ContractListResponseDto) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {
        private val tvCode: TextView = itemView.findViewById(R.id.tvContractCode)
        private val tvStatusBadge: TextView = itemView.findViewById(R.id.tvContractStatusBadge)
        private val tvRoomName: TextView = itemView.findViewById(R.id.tvContractRoomName)
        private val tvTenantInfo: TextView = itemView.findViewById(R.id.tvContractTenantInfo)
        private val tvPrice: TextView = itemView.findViewById(R.id.tvContractPrice)
        private val tvDuration: TextView = itemView.findViewById(R.id.tvContractDuration)

        fun bind(item: ContractListResponseDto) {
            tvCode.text = item.contractCode.ifEmpty { "HĐ-${item.id.take(6)}" }
            tvRoomName.text = "Phòng ${item.roomName}"

            val tenantName = item.tenantName?.takeIf { it.isNotBlank() } ?: "Chưa có khách thuê"
            tvTenantInfo.text = tenantName

            val priceFormatted = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(item.rentPrice.toLong())
            tvPrice.text = "$priceFormatted đ/tháng"

            tvDuration.text = "${item.startDate.toDisplayDate()} → ${item.endDate.toDisplayDate()}"

            val (badgeText, textColor, bgColor) = when {
                ContractUiHelper.isContractOverdue(item.status, item.endDate) ->
                    Triple("Quá hạn", StatusPalette.warningText(itemView.context), StatusPalette.warningBg(itemView.context))
                item.status.equals("active", ignoreCase = true) ->
                    Triple("Đang hiệu lực", StatusPalette.successText(itemView.context), StatusPalette.successBg(itemView.context))
                item.status.equals("signed", ignoreCase = true) ->
                    Triple("Đã ký", StatusPalette.infoText(itemView.context), StatusPalette.infoBg(itemView.context))
                item.status.equals("draft", ignoreCase = true) ->
                    Triple("Nháp", StatusPalette.neutralText(itemView.context), StatusPalette.neutralBg(itemView.context))
                item.status.equals("suspended", ignoreCase = true) ->
                    Triple("Tạm dừng", StatusPalette.warningText(itemView.context), StatusPalette.warningBg(itemView.context))
                item.status.equals("expired", ignoreCase = true) ->
                    Triple("Hết hạn", StatusPalette.purpleText(itemView.context), StatusPalette.purpleBg(itemView.context))
                item.status.equals("terminated", ignoreCase = true) ->
                    Triple("Đã chấm dứt", StatusPalette.dangerText(itemView.context), StatusPalette.dangerBg(itemView.context))
                else -> Triple(item.status, StatusPalette.neutralText(itemView.context), StatusPalette.neutralBg(itemView.context))
            }

            tvStatusBadge.text = badgeText
            tvStatusBadge.setTextColor(textColor)
            tvStatusBadge.background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 16f
            }

            itemView.setOnClickListener {
                onContractClick(item)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ContractListResponseDto>() {
        override fun areItemsTheSame(
            oldItem: ContractListResponseDto,
            newItem: ContractListResponseDto
        ): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(
            oldItem: ContractListResponseDto,
            newItem: ContractListResponseDto
        ): Boolean {
            return oldItem == newItem
        }
    }
}

