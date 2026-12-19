package com.rentify.app.landlord.ui.property

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.rentify.app.core.ui.component.RentifyTextField
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.landlord.R

data class BatchRoomDraftItem(
    var name: String,
    var floorNumber: Int
)

object RoomBatchPreviewHelper {

    fun incrementRoomName(rawName: String): String {
        val trimmed = rawName.trim()
        val match = Regex("^(.*?)(\\d+)$").find(trimmed)
        return if (match != null) {
            val prefix = match.groupValues[1]
            val numberStr = match.groupValues[2]
            val nextNumber = (numberStr.toLongOrNull() ?: 0L) + 1L
            val padded = nextNumber.toString().padStart(numberStr.length, '0')
            "$prefix$padded"
        } else {
            ""
        }
    }

    fun showBatchPreviewSheet(
        context: Context,
        buildingName: String,
        rentText: String,
        areaText: String,
        photoText: String,
        initialItems: List<BatchRoomDraftItem>,
        onConfirm: (List<BatchRoomDraftItem>) -> Unit
    ) {
        val items = initialItems.map { it.copy() }.toMutableList()
        val dialog = BottomSheetDialog(context)
        val sheetView = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_room_batch_preview, null)
        dialog.setContentView(sheetView)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true

        val tvBuilding = sheetView.findViewById<TextView>(R.id.tvBatchSummaryBuilding)
        val tvRent = sheetView.findViewById<TextView>(R.id.tvBatchSummaryRent)
        val tvArea = sheetView.findViewById<TextView>(R.id.tvBatchSummaryArea)
        val tvPhotos = sheetView.findViewById<TextView>(R.id.tvBatchSummaryPhotos)
        val rvRooms = sheetView.findViewById<RecyclerView>(R.id.rvBatchPreviewRooms)
        val btnAddRow = sheetView.findViewById<MaterialButton>(R.id.btnAddBatchRow)
        val btnConfirm = sheetView.findViewById<MaterialButton>(R.id.btnConfirmBatchCreate)

        tvBuilding.text = buildingName
        tvRent.text = rentText
        tvArea.text = areaText
        tvPhotos.text = photoText

        fun refreshConfirmButton() {
            btnConfirm.text = "Xác nhận tạo ${items.size} phòng"
            btnConfirm.isEnabled = items.isNotEmpty()
        }

        lateinit var adapter: BatchRoomAdapter
        adapter = BatchRoomAdapter(
            items = items,
            onRemove = { position ->
                if (items.size <= 1) {
                    dialog.showError("Cần ít nhất 1 phòng để tạo")
                    return@BatchRoomAdapter
                }
                items.removeAt(position)
                adapter.notifyItemRemoved(position)
                adapter.notifyItemRangeChanged(position, items.size - position)
                refreshConfirmButton()
            }
        )

        rvRooms.layoutManager = LinearLayoutManager(context)
        rvRooms.adapter = adapter
        refreshConfirmButton()

        btnAddRow.setOnClickListener {
            if (items.size >= MAX_BATCH_ROOMS) {
                dialog.showError("Tối đa $MAX_BATCH_ROOMS phòng mỗi lần")
                return@setOnClickListener
            }
            val last = items.lastOrNull()
            val nextName = last?.let { incrementRoomName(it.name) }.orEmpty().ifBlank { "P.${items.size + 1}" }
            val nextFloor = last?.floorNumber ?: 1
            items.add(BatchRoomDraftItem(name = nextName, floorNumber = nextFloor))
            adapter.notifyItemInserted(items.lastIndex)
            rvRooms.scrollToPosition(items.lastIndex)
            refreshConfirmButton()
        }

        btnConfirm.setOnSingleClickListener {
            val invalidIndex = items.indexOfFirst { it.name.trim().isEmpty() || it.floorNumber < 0 }
            if (invalidIndex >= 0) {
                rvRooms.scrollToPosition(invalidIndex)
                dialog.showError("Kiểm tra tên hoặc tầng ở dòng ${invalidIndex + 1}")
                return@setOnSingleClickListener
            }
            val distinctNames = items.map { it.name.trim().lowercase() }.toSet()
            if (distinctNames.size < items.size) {
                dialog.showError("Có tên phòng bị trùng trong danh sách")
                return@setOnSingleClickListener
            }
            dialog.dismiss()
            onConfirm(items.map { it.copy(name = it.name.trim()) })
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
    }

    private class BatchRoomAdapter(
        private val items: MutableList<BatchRoomDraftItem>,
        private val onRemove: (Int) -> Unit
    ) : RecyclerView.Adapter<BatchRoomAdapter.ViewHolder>() {

        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val etName: RentifyTextField = view.findViewById(R.id.etBatchRowName)
            val etFloor: RentifyTextField = view.findViewById(R.id.etBatchRowFloor)
            val btnRemove: ImageButton = view.findViewById(R.id.btnRemoveBatchRow)
            var nameWatcher: TextWatcher? = null
            var floorWatcher: TextWatcher? = null

            init {
                etName.textInputLayout.isExpandedHintEnabled = false
                etFloor.textInputLayout.isExpandedHintEnabled = false
                etFloor.editText.setSelectAllOnFocus(true)
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_room_batch_preview_row, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]

            holder.nameWatcher?.let { holder.etName.editText.removeTextChangedListener(it) }
            holder.floorWatcher?.let { holder.etFloor.editText.removeTextChangedListener(it) }

            holder.etName.text = item.name
            holder.etFloor.text = item.floorNumber.toString()

            val newNameWatcher = object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    val pos = holder.bindingAdapterPosition
                    if (pos != RecyclerView.NO_POSITION) {
                        items[pos].name = s?.toString().orEmpty()
                    }
                }
            }
            val newFloorWatcher = object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    val pos = holder.bindingAdapterPosition
                    if (pos != RecyclerView.NO_POSITION) {
                        items[pos].floorNumber = s?.toString()?.trim()?.toIntOrNull() ?: -1
                    }
                }
            }

            holder.nameWatcher = newNameWatcher
            holder.floorWatcher = newFloorWatcher
            holder.etName.editText.addTextChangedListener(newNameWatcher)
            holder.etFloor.editText.addTextChangedListener(newFloorWatcher)

            holder.btnRemove.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    onRemove(pos)
                }
            }
        }

        override fun getItemCount(): Int = items.size
    }

    const val MAX_BATCH_ROOMS = 20
}
