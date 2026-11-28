package com.rentify.app.landlord.ui.notification

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.notification.NotificationListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ItemLandlordNotificationBinding

class LandlordNotificationAdapter(
    private val onItemClick: (NotificationListResponseDto) -> Unit
) : ListAdapter<NotificationListResponseDto, LandlordNotificationAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemLandlordNotificationBinding.inflate(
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
        private val binding: ItemLandlordNotificationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: NotificationListResponseDto) {
            val ctx = binding.root.context
            val isUnread = item.readAt.isNullOrBlank()

            binding.tvNotificationTitle.text = translateKey(ctx, item.title)
                ?: item.title.ifBlank { ctx.getString(R.string.notification_title_default) }
            binding.tvNotificationBody.text = translateKey(ctx, item.body) ?: item.body
            binding.tvNotificationTime.text = formatDateTime(item.createdAt)
            binding.viewUnreadDot.visibility = if (isUnread) View.VISIBLE else View.GONE

            val cardBgColor = if (isUnread) {
                ContextCompat.getColor(ctx, CoreUiR.color.rentify_soft_surface)
            } else {
                ContextCompat.getColor(ctx, CoreUiR.color.rentify_surface)
            }
            binding.cardNotification.setCardBackgroundColor(cardBgColor)

            when (item.type.lowercase()) {
                "invoice" -> {
                    binding.tvNotificationBadge.setText(R.string.notification_badge_invoice)
                    binding.ivNotificationType.setImageResource(CoreUiR.drawable.ic_receipt_text)
                }
                "issue" -> {
                    binding.tvNotificationBadge.setText(R.string.notification_badge_issue)
                    binding.ivNotificationType.setImageResource(CoreUiR.drawable.ic_wrench_tool)
                }
                else -> {
                    binding.tvNotificationBadge.setText(R.string.notification_badge_system)
                    binding.ivNotificationType.setImageResource(CoreUiR.drawable.ic_shield_info)
                }
            }

            binding.cardNotification.setOnClickListener {
                onItemClick(item)
            }
        }

        private fun translateKey(ctx: Context, raw: String): String? {
            val resId = when (raw) {
                "USER_ACCOUNT_LOCKED_TITLE" -> R.string.notification_USER_ACCOUNT_LOCKED_TITLE
                "USER_ACCOUNT_LOCKED_BODY" -> R.string.notification_USER_ACCOUNT_LOCKED_BODY
                "USER_ACCOUNT_UNLOCKED_TITLE" -> R.string.notification_USER_ACCOUNT_UNLOCKED_TITLE
                "USER_ACCOUNT_UNLOCKED_BODY" -> R.string.notification_USER_ACCOUNT_UNLOCKED_BODY
                "CONTRACT_SUSPENDED_TITLE" -> R.string.notification_CONTRACT_SUSPENDED_TITLE
                "CONTRACT_SUSPENDED_BODY" -> R.string.notification_CONTRACT_SUSPENDED_BODY
                "CONTRACT_LOCK_DECISION_REQUIRED_TITLE" -> R.string.notification_CONTRACT_LOCK_DECISION_REQUIRED_TITLE
                "CONTRACT_LOCK_DECISION_REQUIRED_BODY" -> R.string.notification_CONTRACT_LOCK_DECISION_REQUIRED_BODY
                "CONTRACT_RESTORED_TITLE" -> R.string.notification_CONTRACT_RESTORED_TITLE
                "CONTRACT_RESTORED_BODY" -> R.string.notification_CONTRACT_RESTORED_BODY
                "CONTRACT_TERMINATED_TITLE" -> R.string.notification_CONTRACT_TERMINATED_TITLE
                "CONTRACT_TERMINATED_BODY" -> R.string.notification_CONTRACT_TERMINATED_BODY
                else -> return null
            }
            return ctx.getString(resId)
        }

        private fun formatDateTime(iso: String): String {
            if (iso.length >= 16) {
                val datePart = iso.substring(0, 10)
                val timePart = iso.substring(11, 16)
                val parts = datePart.split("-")
                if (parts.size == 3) {
                    return "${parts[2]}/${parts[1]}/${parts[0]} $timePart"
                }
            }
            return iso
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<NotificationListResponseDto>() {
        override fun areItemsTheSame(
            oldItem: NotificationListResponseDto,
            newItem: NotificationListResponseDto
        ): Boolean = oldItem.id == newItem.id

        override fun areContentsTheSame(
            oldItem: NotificationListResponseDto,
            newItem: NotificationListResponseDto
        ): Boolean = oldItem == newItem
    }
}
