package com.rentify.app.landlord.ui.property

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.landlord.R
import com.rentify.app.landlord.ui.common.StatusPalette

class BuildingAdapter(
    private val onItemClick: (BuildingMyListResponseDto) -> Unit
) : ListAdapter<BuildingMyListResponseDto, BuildingAdapter.BuildingViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BuildingViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_landlord_building, parent, false)
        return BuildingViewHolder(view, onItemClick)
    }

    override fun onBindViewHolder(holder: BuildingViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class BuildingViewHolder(
        itemView: View,
        private val onItemClick: (BuildingMyListResponseDto) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {
        private val tvName: TextView = itemView.findViewById(R.id.tvBuildingName)
        private val tvAddress: TextView = itemView.findViewById(R.id.tvBuildingAddress)
        private val layoutStatusBadge: FrameLayout = itemView.findViewById(R.id.layoutStatusBadge)
        private val ivStatusBadgeIcon: ImageView = itemView.findViewById(R.id.ivStatusBadgeIcon)
        private val tvOccupiedRooms: TextView = itemView.findViewById(R.id.tvOccupiedRooms)
        private val layoutOccupiedRoomsRow: LinearLayout = itemView.findViewById(R.id.layoutOccupiedRoomsRow)
        private val tvStatusNote: TextView = itemView.findViewById(R.id.tvStatusNote)
        private val layoutRejection: LinearLayout = itemView.findViewById(R.id.layoutRejection)
        private val tvRejectionReason: TextView = itemView.findViewById(R.id.tvRejectionReason)

        fun bind(item: BuildingMyListResponseDto) {
            tvName.text = item.name
            tvAddress.text = item.address

            val ctx = itemView.context
            val isNeedSetup = BuildingSetupPrefs.isNeedSetup(item.id, item.status, item.totalRooms)
            val (textColor, bgColor, iconRes) = when {
                isNeedSetup -> Triple(
                    ContextCompat.getColor(ctx, CoreUiR.color.rentify_primary),
                    android.graphics.Color.parseColor("#EFF6FF"),
                    CoreUiR.drawable.ic_clock
                )
                item.status.equals("approved", ignoreCase = true) -> Triple(
                    StatusPalette.successText(ctx),
                    StatusPalette.successBg(ctx),
                    CoreUiR.drawable.ic_check_circle
                )
                item.status.equals("rejected", ignoreCase = true) -> Triple(
                    StatusPalette.dangerText(ctx),
                    StatusPalette.dangerBg(ctx),
                    CoreUiR.drawable.ic_message_error
                )
                else -> Triple(
                    StatusPalette.warningText(ctx),
                    StatusPalette.warningBg(ctx),
                    CoreUiR.drawable.ic_clock
                )
            }

            ivStatusBadgeIcon.setImageResource(iconRes)
            ivStatusBadgeIcon.imageTintList = ColorStateList.valueOf(textColor)
            val strokePx = (1f * itemView.resources.displayMetrics.density).toInt()
            layoutStatusBadge.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(bgColor)
                setStroke(strokePx, android.graphics.Color.WHITE)
            }

            when {
                isNeedSetup -> {
                    layoutOccupiedRoomsRow.visibility = View.GONE
                    tvStatusNote.visibility = View.VISIBLE
                    tvStatusNote.text = "Đã duyệt, chạm để thiết lập"
                    tvStatusNote.setTextColor(ContextCompat.getColor(ctx, CoreUiR.color.rentify_primary))
                    layoutRejection.visibility = View.GONE
                }
                item.status.equals("approved", ignoreCase = true) -> {
                    layoutOccupiedRoomsRow.visibility = View.VISIBLE
                    tvOccupiedRooms.text = "${item.occupiedRooms}/${item.totalRooms} phòng đang thuê"
                    tvStatusNote.visibility = View.GONE
                    layoutRejection.visibility = View.GONE
                }
                item.status.equals("rejected", ignoreCase = true) -> {
                    layoutOccupiedRoomsRow.visibility = View.GONE
                    tvStatusNote.visibility = View.VISIBLE
                    tvStatusNote.text = "Chạm để xem lý do & gửi lại"
                    tvStatusNote.setTextColor(StatusPalette.dangerText(ctx))

                    if (!item.rejectionReason.isNullOrBlank()) {
                        layoutRejection.visibility = View.VISIBLE
                        tvRejectionReason.text = item.rejectionReason
                        layoutRejection.background = GradientDrawable().apply {
                            setColor(StatusPalette.dangerBg(ctx))
                            cornerRadius = 12f
                        }
                    } else {
                        layoutRejection.visibility = View.GONE
                    }
                }
                else -> {
                    layoutOccupiedRoomsRow.visibility = View.GONE
                    tvStatusNote.visibility = View.VISIBLE
                    tvStatusNote.text = "Đang chờ Admin duyệt"
                    tvStatusNote.setTextColor(StatusPalette.warningText(ctx))
                    layoutRejection.visibility = View.GONE
                }
            }

            itemView.setOnClickListener {
                onItemClick(item)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<BuildingMyListResponseDto>() {
        override fun areItemsTheSame(
            oldItem: BuildingMyListResponseDto,
            newItem: BuildingMyListResponseDto
        ): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(
            oldItem: BuildingMyListResponseDto,
            newItem: BuildingMyListResponseDto
        ): Boolean {
            return oldItem == newItem
        }
    }
}
