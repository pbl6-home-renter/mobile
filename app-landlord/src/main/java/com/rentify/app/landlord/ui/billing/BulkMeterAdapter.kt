package com.rentify.app.landlord.ui.billing

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.billing.RatePolicyResponseDto
import com.rentify.app.core.network.dto.meter.MeterReadingListResponseDto
import com.rentify.app.core.network.dto.room.RoomMyListResponseDto
import com.rentify.app.landlord.databinding.ItemLandlordMeterEntryBinding
import com.rentify.app.landlord.ui.common.StatusPalette

data class RoomMeterEntry(
    val roomId: String,
    val roomName: String,
    val status: String,
    var prevElectricityReading: String = "0",
    var prevWaterReading: String = "0",
    var electricityReading: String = "",
    var waterReading: String = "",
    var electricityReadingId: String? = null,
    var waterReadingId: String? = null,
    var initialElectricityReading: String = "",
    var initialWaterReading: String = "",
    var electricityEvidenceUrls: List<String> = emptyList(),
    var waterEvidenceUrls: List<String> = emptyList(),
    var electricityMetered: Boolean = true,
    var waterMetered: Boolean = true,
    var electricityNonMeteredLabel: String = "",
    var waterNonMeteredLabel: String = ""
)

class BulkMeterAdapter(
    private val onDetailedEntryClick: (RoomMeterEntry) -> Unit,
    private val onViewPhotosClick: ((RoomMeterEntry) -> Unit)? = null
) : RecyclerView.Adapter<BulkMeterAdapter.ViewHolder>() {

    private val items = mutableListOf<RoomMeterEntry>()
    private var isReadOnly: Boolean = false

    fun setReadOnly(readOnly: Boolean) {
        if (isReadOnly == readOnly) return
        isReadOnly = readOnly
        notifyDataSetChanged()
    }

    fun submitRooms(rooms: List<RoomMyListResponseDto>) {
        items.clear()
        items.addAll(rooms.map { room ->
            RoomMeterEntry(
                roomId = room.id,
                roomName = room.name,
                status = room.status
            )
        })
        notifyDataSetChanged()
    }

    fun applyExistingReadings(readings: List<MeterReadingListResponseDto>) {
        val byRoom = readings.groupBy { it.roomId }
        items.forEach { entry ->
            val roomReadings = byRoom[entry.roomId].orEmpty()
            val elec = roomReadings.firstOrNull { it.type.equals("electricity", ignoreCase = true) }
            val water = roomReadings.firstOrNull { it.type.equals("water", ignoreCase = true) }
            if (elec != null) {
                entry.prevElectricityReading = elec.previousReading.ifBlank { "0" }
                entry.electricityReading = elec.currentReading
                entry.initialElectricityReading = elec.currentReading
                entry.electricityReadingId = elec.id
                entry.electricityEvidenceUrls = elec.evidenceMediaUrls
            } else {
                entry.prevElectricityReading = "0"
                entry.electricityReading = ""
                entry.electricityReadingId = null
                entry.initialElectricityReading = ""
                entry.electricityEvidenceUrls = emptyList()
            }
            if (water != null) {
                entry.prevWaterReading = water.previousReading.ifBlank { "0" }
                entry.waterReading = water.currentReading
                entry.initialWaterReading = water.currentReading
                entry.waterReadingId = water.id
                entry.waterEvidenceUrls = water.evidenceMediaUrls
            } else {
                entry.prevWaterReading = "0"
                entry.waterReading = ""
                entry.waterReadingId = null
                entry.initialWaterReading = ""
                entry.waterEvidenceUrls = emptyList()
            }
        }
        notifyDataSetChanged()
    }

    fun applyRatePolicies(buildingId: String, policies: List<RatePolicyResponseDto>) {
        val buildingPolicy = policies.firstOrNull {
            it.scope.equals("building", ignoreCase = true) && it.buildingId == buildingId && it.isActive
        }
        items.forEach { entry ->
            val roomPolicy = policies.firstOrNull {
                it.scope.equals("room", ignoreCase = true) && it.roomId == entry.roomId && it.isActive
            }
            val elecRate = roomPolicy?.rates?.firstOrNull { it.type.equals("electricity", ignoreCase = true) }
                ?: buildingPolicy?.rates?.firstOrNull { it.type.equals("electricity", ignoreCase = true) }
            val waterRate = roomPolicy?.rates?.firstOrNull { it.type.equals("water", ignoreCase = true) }
                ?: buildingPolicy?.rates?.firstOrNull { it.type.equals("water", ignoreCase = true) }

            val isElecMetered = elecRate == null ||
                elecRate.billingUnit.equals("kwh", ignoreCase = true) ||
                elecRate.billingUnit.equals("per_kwh", ignoreCase = true)
            if (!isElecMetered && elecRate != null) {
                entry.electricityMetered = false
                entry.electricityNonMeteredLabel = "Điện: ${formatNonMeteredUnit(elecRate.billingUnit)}"
            } else {
                entry.electricityMetered = true
                entry.electricityNonMeteredLabel = ""
            }

            val isWaterMetered = waterRate == null ||
                waterRate.billingUnit.equals("m3", ignoreCase = true) ||
                waterRate.billingUnit.equals("per_m3", ignoreCase = true)
            if (!isWaterMetered && waterRate != null) {
                entry.waterMetered = false
                entry.waterNonMeteredLabel = "Nước: ${formatNonMeteredUnit(waterRate.billingUnit)}"
            } else {
                entry.waterMetered = true
                entry.waterNonMeteredLabel = ""
            }
        }
        notifyDataSetChanged()
    }

    private fun formatNonMeteredUnit(billingUnit: String): String {
        return when (billingUnit.lowercase()) {
            "person", "per_person" -> "Theo đầu người (không cần chốt)"
            "room", "per_room", "fixed" -> "Trọn gói phòng (không cần chốt)"
            "m2" -> "Theo diện tích (không cần chốt)"
            "vehicle" -> "Theo số xe (không cần chốt)"
            else -> "Không tính theo chỉ số"
        }
    }

    fun getEntries(): List<RoomMeterEntry> = items.toList()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemLandlordMeterEntryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(
        private val binding: ItemLandlordMeterEntryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.etElectricityReading.doAfterTextChanged { s ->
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION && pos < items.size) {
                    items[pos].electricityReading = s?.toString()?.trim() ?: ""
                }
            }

            binding.etWaterReading.doAfterTextChanged { s ->
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION && pos < items.size) {
                    items[pos].waterReading = s?.toString()?.trim() ?: ""
                }
            }
        }

        fun bind(entry: RoomMeterEntry) {
            binding.tvRoomName.text = entry.roomName

            val (statusText, textColor, bgColor) = when (entry.status.lowercase()) {
                "occupied", "rented" -> Triple("Đang thuê", StatusPalette.infoText(itemView.context), StatusPalette.infoBg(itemView.context))
                "available" -> Triple("Phòng trống", StatusPalette.successText(itemView.context), StatusPalette.successBg(itemView.context))
                "maintenance" -> Triple("Đang bảo trì", StatusPalette.warningText(itemView.context), StatusPalette.warningBg(itemView.context))
                else -> Triple(entry.status, StatusPalette.neutralText(itemView.context), StatusPalette.neutralBg(itemView.context))
            }

            binding.tvRoomStatus.text = statusText
            binding.tvRoomStatus.setTextColor(textColor)
            binding.tvRoomStatus.background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 16f
            }

            binding.tvPrevElectricity.text = "Chỉ số cũ: ${entry.prevElectricityReading} kWh"
            binding.tvPrevWater.text = "Chỉ số cũ: ${entry.prevWaterReading} m³"

            if (binding.etElectricityReading.text?.toString() != entry.electricityReading) {
                binding.etElectricityReading.setText(entry.electricityReading)
            }
            if (binding.etWaterReading.text?.toString() != entry.waterReading) {
                binding.etWaterReading.setText(entry.waterReading)
            }

            binding.tvPrevElectricity.isVisible = entry.electricityMetered
            binding.tilElectricity.isVisible = entry.electricityMetered
            binding.tvElectricityNonMetered.isVisible = !entry.electricityMetered
            binding.tvElectricityNonMetered.text = entry.electricityNonMeteredLabel

            binding.tvPrevWater.isVisible = entry.waterMetered
            binding.tilWater.isVisible = entry.waterMetered
            binding.tvWaterNonMetered.isVisible = !entry.waterMetered
            binding.tvWaterNonMetered.text = entry.waterNonMeteredLabel

            binding.etElectricityReading.isEnabled = !isReadOnly && entry.electricityMetered
            binding.etWaterReading.isEnabled = !isReadOnly && entry.waterMetered
            binding.btnDetailedEntry.isVisible = !isReadOnly && (entry.electricityMetered || entry.waterMetered)
            binding.btnDetailedEntry.setOnClickListener {
                onDetailedEntryClick(entry)
            }
            val allPhotos = entry.electricityEvidenceUrls + entry.waterEvidenceUrls
            binding.btnViewMeterPhotos.isVisible = allPhotos.isNotEmpty() && onViewPhotosClick != null
            binding.btnViewMeterPhotos.setOnClickListener {
                onViewPhotosClick?.invoke(entry)
            }
        }
    }
}
