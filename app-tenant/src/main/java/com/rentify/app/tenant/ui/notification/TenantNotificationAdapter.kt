package com.rentify.app.tenant.ui.notification

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.notification.NotificationListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.tenant.databinding.ItemTenantNotificationBinding
import com.rentify.app.tenant.push.TenantNotificationTextResolver

class TenantNotificationAdapter(
    private val onItemClick: (NotificationListResponseDto) -> Unit
) : ListAdapter<NotificationListResponseDto, TenantNotificationAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemTenantNotificationBinding.inflate(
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
        private val binding: ItemTenantNotificationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: NotificationListResponseDto) {
            val ctx = binding.root.context
            val resolved = TenantNotificationTextResolver.resolve(
                ctx,
                item.title,
                item.body,
                item.data.orEmpty()
            )
            binding.tvNotificationTitle.text = resolved.title
            binding.tvNotificationBody.text = resolved.body
            binding.tvNotificationTime.text = formatDateTime(item.createdAt)

            val isUnread = item.readAt.isNullOrBlank()
            binding.viewUnreadDot.visibility = if (isUnread) View.VISIBLE else View.GONE
            binding.tvNotificationTitle.typeface = ResourcesCompat.getFont(
                ctx,
                if (isUnread) CoreUiR.font.be_vietnam_pro_semibold else CoreUiR.font.be_vietnam_pro_medium
            )
            binding.root.setBackgroundColor(
                if (isUnread) Color.parseColor("#F8FAFF") else ContextCompat.getColor(ctx, CoreUiR.color.rentify_surface)
            )

            val (iconRes, tintColor) = when (item.type.lowercase()) {
                "invoice" -> CoreUiR.drawable.ic_receipt to ContextCompat.getColor(ctx, CoreUiR.color.rentify_primary)
                "issue" -> CoreUiR.drawable.ic_alert_circle to ContextCompat.getColor(ctx, CoreUiR.color.rentify_warning_text)
                "contract" -> CoreUiR.drawable.ic_file_text to ContextCompat.getColor(ctx, CoreUiR.color.rentify_success)
                else -> CoreUiR.drawable.ic_notification to ContextCompat.getColor(ctx, CoreUiR.color.rentify_icon_action_slate)
            }
            binding.ivTypeIcon.setImageResource(iconRes)
            binding.ivTypeIcon.imageTintList = ColorStateList.valueOf(tintColor)

            binding.root.setOnClickListener {
                onItemClick(item)
            }
        }

        private fun formatDateTime(raw: String): String {
            if (raw.length < 10) return raw
            val dateParts = raw.substring(0, 10).split("-")
            val dateStr = if (dateParts.size == 3) "${dateParts[2]}/${dateParts[1]}/${dateParts[0]}" else raw.substring(0, 10)
            val timeStr = if (raw.length >= 16) " ${raw.substring(11, 16)}" else ""
            return "$dateStr$timeStr"
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<NotificationListResponseDto>() {
        override fun areItemsTheSame(oldItem: NotificationListResponseDto, newItem: NotificationListResponseDto): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: NotificationListResponseDto, newItem: NotificationListResponseDto): Boolean =
            oldItem == newItem
    }
}
