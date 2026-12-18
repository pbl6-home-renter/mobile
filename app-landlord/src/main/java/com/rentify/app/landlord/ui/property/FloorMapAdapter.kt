package com.rentify.app.landlord.ui.property

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.room.RoomMyListResponseDto
import com.rentify.app.landlord.ui.common.StatusPalette
import com.rentify.app.landlord.databinding.ItemFloorSectionBinding
import com.rentify.app.landlord.databinding.ItemRoomChipBinding
import kotlin.math.roundToInt

data class FloorSectionItem(
    val floorNumber: Int,
    val title: String,
    val rooms: List<RoomMyListResponseDto>
)

class FloorSectionAdapter(
    private val onRoomClick: (RoomMyListResponseDto) -> Unit
) : RecyclerView.Adapter<FloorSectionAdapter.FloorViewHolder>() {

    private val sections = mutableListOf<FloorSectionItem>()
    private var activeStatusFilter: String? = null
    private val sharedPool = RecyclerView.RecycledViewPool()

    fun submitSections(newSections: List<FloorSectionItem>, statusFilter: String?) {
        sections.clear()
        sections.addAll(newSections)
        activeStatusFilter = statusFilter
        notifyDataSetChanged()
    }

    fun updateFilter(statusFilter: String?) {
        if (activeStatusFilter == statusFilter) return
        activeStatusFilter = statusFilter
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FloorViewHolder {
        val binding = ItemFloorSectionBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        binding.rvFloorRooms.setRecycledViewPool(sharedPool)
        return FloorViewHolder(binding)
    }

    override fun onBindViewHolder(holder: FloorViewHolder, position: Int) {
        holder.bind(sections[position], activeStatusFilter)
    }

    override fun getItemCount(): Int = sections.size

    inner class FloorViewHolder(
        private val binding: ItemFloorSectionBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private val roomChipAdapter = RoomChipAdapter(onRoomClick)

        init {
            binding.rvFloorRooms.adapter = roomChipAdapter
        }

        fun bind(item: FloorSectionItem, statusFilter: String?) {
            binding.tvFloorTitle.text = item.title
            binding.tvFloorRoomCount.text = "${item.rooms.size} phòng"

            val spanCount = when {
                item.rooms.size <= 3 -> 1
                item.rooms.size <= 8 -> 2
                else -> 3
            }
            val currentLm = binding.rvFloorRooms.layoutManager as? GridLayoutManager
            if (currentLm == null || currentLm.spanCount != spanCount) {
                binding.rvFloorRooms.layoutManager = GridLayoutManager(
                    binding.root.context,
                    spanCount,
                    RecyclerView.HORIZONTAL,
                    false
                )
            }
            roomChipAdapter.submitRooms(item.rooms, statusFilter)
        }
    }
}

private class RoomChipAdapter(
    private val onRoomClick: (RoomMyListResponseDto) -> Unit
) : RecyclerView.Adapter<RoomChipAdapter.ChipViewHolder>() {

    private val rooms = mutableListOf<RoomMyListResponseDto>()
    private var activeStatusFilter: String? = null

    fun submitRooms(newRooms: List<RoomMyListResponseDto>, statusFilter: String?) {
        rooms.clear()
        rooms.addAll(newRooms)
        activeStatusFilter = statusFilter
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChipViewHolder {
        val binding = ItemRoomChipBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ChipViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ChipViewHolder, position: Int) {
        holder.bind(rooms[position], activeStatusFilter)
    }

    override fun getItemCount(): Int = rooms.size

    inner class ChipViewHolder(
        private val binding: ItemRoomChipBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(room: RoomMyListResponseDto, statusFilter: String?) {
            val ctx = binding.root.context
            val density = ctx.resources.displayMetrics.density
            val normalizedStatus = room.status.lowercase()
            val isEnabled = statusFilter == null || normalizedStatus == statusFilter

            binding.tvChipRoomName.text = room.name
            val shortPrice = formatShortPrice(room.rentPrice)
            if (shortPrice != null) {
                binding.tvChipRoomMeta.visibility = View.VISIBLE
                binding.tvChipRoomMeta.text = shortPrice
            } else {
                binding.tvChipRoomMeta.visibility = View.GONE
            }

            val (bgColor, strokeColor, textColor) = if (!isEnabled) {
                Triple(
                    Color.parseColor("#F1F5F9"),
                    Color.parseColor("#E2E8F0"),
                    Color.parseColor("#94A3B8")
                )
            } else {
                when (normalizedStatus) {
                    "occupied" -> Triple(
                        Color.parseColor("#EFF6FF"),
                        Color.parseColor("#93C5FD"),
                        Color.parseColor("#1D4ED8")
                    )
                    "available" -> Triple(
                        StatusPalette.successBg(ctx),
                        Color.parseColor("#86EFAC"),
                        StatusPalette.successText(ctx)
                    )
                    else -> Triple(
                        StatusPalette.warningBg(ctx),
                        Color.parseColor("#FCD34D"),
                        StatusPalette.warningText(ctx)
                    )
                }
            }

            binding.layoutRoomChip.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12f * density
                setColor(bgColor)
                setStroke((1.2f * density).roundToInt().coerceAtLeast(1), strokeColor)
            }
            binding.tvChipRoomName.setTextColor(textColor)
            binding.tvChipRoomMeta.setTextColor(textColor)
            binding.layoutRoomChip.alpha = if (isEnabled) 1f else 0.35f
            binding.layoutRoomChip.isEnabled = isEnabled
            binding.layoutRoomChip.isClickable = isEnabled
            binding.layoutRoomChip.setOnClickListener(
                if (isEnabled) {
                    { onRoomClick(room) }
                } else {
                    null
                }
            )
        }

        private fun formatShortPrice(rentPrice: Long): String? {
            if (rentPrice <= 0L) return null
            val millions = rentPrice / 1_000_000.0
            return if (millions >= 1.0) {
                val rounded = (millions * 10.0).roundToInt() / 10.0
                if (rounded % 1.0 == 0.0) "${rounded.toInt()}tr" else "${rounded}tr"
            } else {
                "${rentPrice / 1_000}k"
            }
        }
    }
}
