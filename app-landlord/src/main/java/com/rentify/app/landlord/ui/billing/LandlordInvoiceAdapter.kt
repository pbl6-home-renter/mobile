package com.rentify.app.landlord.ui.billing

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.invoice.InvoiceListResponseDto
import com.rentify.app.landlord.databinding.ItemLandlordInvoiceBinding
import com.rentify.app.landlord.ui.common.LandlordAccountLockState
import java.text.NumberFormat
import java.util.Locale
import com.rentify.app.landlord.ui.common.StatusPalette

class LandlordInvoiceAdapter(
    private val onItemClick: (InvoiceListResponseDto) -> Unit,
    private val onQuickMarkPaidClick: ((InvoiceListResponseDto) -> Unit)? = null
) : ListAdapter<InvoiceListResponseDto, LandlordInvoiceAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemLandlordInvoiceBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemLandlordInvoiceBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: InvoiceListResponseDto) {
            binding.tvInvoiceCode.text = item.code.ifBlank { "HĐ-${item.id.take(8)}" }
            binding.tvRoomName.text = item.roomName.ifBlank { "Phòng" }
            binding.tvTenantName.text = item.tenantName ?: "Chưa có tên"
            binding.tvPeriod.text = "Kỳ: ${item.period}"

            val formattedAmount = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))
                .format(item.totalAmountLong)
            binding.tvTotalAmount.text = "$formattedAmount ₫"

            val (statusText, textColor, bgColor) = when (item.invoiceStatus.lowercase()) {
                "pending" -> Triple("Chờ phát hành", StatusPalette.warningText(itemView.context), StatusPalette.warningBg(itemView.context))
                "issued" -> Triple("Đã phát hành", StatusPalette.infoText(itemView.context), StatusPalette.infoBg(itemView.context))
                "paid" -> Triple("Đã thanh toán", StatusPalette.successText(itemView.context), StatusPalette.successBg(itemView.context))
                "partially_paid" -> Triple("Một phần", StatusPalette.warningText(itemView.context), StatusPalette.warningBg(itemView.context))
                "overdue" -> Triple("Quá hạn", StatusPalette.dangerText(itemView.context), StatusPalette.dangerBg(itemView.context))
                "void" -> Triple("Đã hủy", StatusPalette.neutralText(itemView.context), StatusPalette.neutralBg(itemView.context))
                else -> Triple(item.invoiceStatus, StatusPalette.neutralText(itemView.context), StatusPalette.neutralBg(itemView.context))
            }

            binding.tvInvoiceStatusBadge.text = statusText
            binding.tvInvoiceStatusBadge.setTextColor(textColor)
            binding.tvInvoiceStatusBadge.background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 16f
            }

            binding.btnQuickMarkPaid.isVisible =
                onQuickMarkPaidClick != null &&
                    !LandlordAccountLockState.isLocked &&
                    item.invoiceStatus.equals("issued", ignoreCase = true)
            binding.btnQuickMarkPaid.setOnClickListener {
                onQuickMarkPaidClick?.invoke(item)
            }

            binding.root.setOnClickListener {
                onItemClick(item)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<InvoiceListResponseDto>() {
        override fun areItemsTheSame(
            oldItem: InvoiceListResponseDto,
            newItem: InvoiceListResponseDto
        ): Boolean = oldItem.id == newItem.id

        override fun areContentsTheSame(
            oldItem: InvoiceListResponseDto,
            newItem: InvoiceListResponseDto
        ): Boolean = oldItem == newItem
    }
}
