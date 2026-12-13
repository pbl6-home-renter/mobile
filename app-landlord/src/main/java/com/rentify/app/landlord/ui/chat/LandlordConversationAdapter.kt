package com.rentify.app.landlord.ui.chat

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.chat.ConversationListResponseDto
import com.rentify.app.landlord.databinding.ItemLandlordConversationBinding

class LandlordConversationAdapter(
    private val onItemClick: (ConversationListResponseDto) -> Unit
) : ListAdapter<ConversationListResponseDto, LandlordConversationAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemLandlordConversationBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.contains(PAYLOAD_UNREAD)) {
            holder.bindUnread(getItem(position))
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    inner class ViewHolder(
        private val binding: ItemLandlordConversationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ConversationListResponseDto) {
            val contractFallback = if (item.contextType.equals("contract", ignoreCase = true) && !item.contextId.isNullOrBlank()) {
                "HD-${item.contextId!!.take(6).uppercase()}"
            } else {
                null
            }
            val title = item.displayName?.takeIf { it.isNotBlank() }
                ?: item.title?.takeIf { it.isNotBlank() }
                ?: contractFallback
                ?: "Cuộc trò chuyện"
            binding.tvConversationTitle.text = title

            if (item.kind.equals("group", ignoreCase = true)) {
                binding.avatarView.bindGroup(
                    groupId = item.id,
                    groupName = title,
                    avatarUrl = item.avatarUrl
                )
            } else {
                binding.avatarView.bindPersonal(
                    userId = item.id,
                    displayName = title,
                    avatarUrl = item.avatarUrl
                )
            }

            val lastMsg = item.lastMessage?.contentPreview
                ?: if (item.lastMessage?.type == "image") "[Hình ảnh]" else "Chưa có tin nhắn"
            binding.tvLastMessage.text = lastMsg

            val sentAt = item.lastMessage?.sentAt
            binding.tvLastMessageTime.text = if (!sentAt.isNullOrBlank() && sentAt.length >= 16) {
                sentAt.substring(11, 16)
            } else {
                ""
            }

            bindUnread(item)
        }

        fun bindUnread(item: ConversationListResponseDto) {
            if (item.unreadCount > 0) {
                binding.tvUnreadBadge.visibility = View.VISIBLE
                binding.tvUnreadBadge.text = if (item.unreadCount > 99) "99+" else item.unreadCount.toString()
            } else {
                binding.tvUnreadBadge.visibility = View.GONE
            }

            binding.root.setOnClickListener {
                onItemClick(item)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ConversationListResponseDto>() {
        private const val PAYLOAD_UNREAD = "unread"

        override fun areItemsTheSame(
            oldItem: ConversationListResponseDto,
            newItem: ConversationListResponseDto
        ): Boolean = oldItem.id == newItem.id

        override fun areContentsTheSame(
            oldItem: ConversationListResponseDto,
            newItem: ConversationListResponseDto
        ): Boolean = oldItem == newItem

        override fun getChangePayload(
            oldItem: ConversationListResponseDto,
            newItem: ConversationListResponseDto
        ): Any? {
            return if (oldItem.unreadCount != newItem.unreadCount &&
                oldItem.copy(unreadCount = newItem.unreadCount) == newItem
            ) {
                PAYLOAD_UNREAD
            } else {
                null
            }
        }
    }
}
