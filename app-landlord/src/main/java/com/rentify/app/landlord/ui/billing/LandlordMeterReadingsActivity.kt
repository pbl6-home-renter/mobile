package com.rentify.app.landlord.ui.billing

import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.ChipGroup
import com.rentify.app.core.network.dto.billing.RatePolicyResponseDto
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.network.dto.meter.BulkMeterReadingCreateRequestDto
import com.rentify.app.core.network.dto.meter.BulkMeterReadingItemDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showErrorDialog
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityLandlordMeterReadingsBinding
import com.rentify.app.landlord.ui.property.BuildingListUiState
import com.rentify.app.landlord.ui.property.BuildingViewModel
import com.rentify.app.landlord.ui.property.BuildingViewModelFactory
import com.rentify.app.landlord.ui.property.RoomListUiState
import com.rentify.app.landlord.ui.property.RoomViewModel
import com.rentify.app.landlord.ui.property.RoomViewModelFactory
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import com.rentify.app.landlord.ui.common.StatusPalette
import com.rentify.app.core.ui.component.RentifyTextField

class LandlordMeterReadingsActivity : BaseActivity<ActivityLandlordMeterReadingsBinding>(
    ActivityLandlordMeterReadingsBinding::inflate
) {
    private val billingViewModel: BillingViewModel by viewModels {
        BillingViewModelFactory(this)
    }

    private val buildingViewModel: BuildingViewModel by viewModels {
        BuildingViewModelFactory(this)
    }

    private val roomViewModel: RoomViewModel by viewModels {
        RoomViewModelFactory(this)
    }

    private lateinit var adapter: BulkMeterAdapter
    private var buildingsList: List<BuildingMyListResponseDto> = emptyList()
    private var selectedBuildingId: String? = null
    private var currentRatePolicies: List<RatePolicyResponseDto> = emptyList()

    private val calendar: Calendar = Calendar.getInstance()
    private var currentPeriod: String = formatCalendarPeriod(calendar)

    // Photo state for currently open Detailed Meter BottomSheet
    private var pendingPhotoBytes: ByteArray? = null
    private var pendingPhotoFileName: String? = null
    private var pendingPhotoContentType: String? = null
    private var onPhotoPickedCallback: ((String) -> Unit)? = null

    private val pickMeterPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val contentType = contentResolver.getType(uri) ?: "image/jpeg"
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.isNotEmpty()) {
                    pendingPhotoBytes = bytes
                    pendingPhotoContentType = contentType
                    val ext = when {
                        contentType.contains("png") -> "png"
                        contentType.contains("webp") -> "webp"
                        else -> "jpg"
                    }
                    val fileName = "meter_${System.currentTimeMillis()}.$ext"
                    pendingPhotoFileName = fileName
                    onPhotoPickedCallback?.invoke(fileName)
                }
            } catch (e: Exception) {
                showError("Lỗi đọc ảnh: ${e.message}")
            }
        }
    }

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        updatePeriodLabel()

        binding.btnPrevMonth.setOnClickListener {
            calendar.add(Calendar.MONTH, -1)
            currentPeriod = formatCalendarPeriod(calendar)
            updatePeriodLabel()
            reloadPeriodReadings()
        }

        binding.btnNextMonth.setOnClickListener {
            if (currentPeriod >= todayPeriod()) return@setOnClickListener
            calendar.add(Calendar.MONTH, 1)
            currentPeriod = formatCalendarPeriod(calendar)
            updatePeriodLabel()
            reloadPeriodReadings()
        }

        adapter = BulkMeterAdapter(
            onDetailedEntryClick = { entry ->
                showDetailedMeterBottomSheet(entry)
            },
            onViewPhotosClick = { entry ->
                val urls = entry.electricityEvidenceUrls + entry.waterEvidenceUrls
                InvoiceDialogsHelper.showEvidenceImagesDialog(
                    this,
                    urls,
                    title = "Ảnh công tơ - ${entry.roomName}"
                )
            }
        )
        binding.rvMeterEntries.layoutManager = LinearLayoutManager(this)
        binding.rvMeterEntries.adapter = adapter

        setupBuildingDropdown()

        binding.layoutErrorState.btnRetry.setOnClickListener {
            reloadBuildingMeters()
        }

        binding.btnSubmitBulkMeters.setOnClickListener {
            submitBulkMeters()
        }

        buildingViewModel.loadBuildings(status = "approved")
        showEmptyState(true, "Vui lòng chọn tòa nhà để ghi chỉ số")
    }

    private fun todayPeriod(): String {
        return SimpleDateFormat("yyyy-MM", Locale.US).format(Calendar.getInstance().time)
    }

    private fun formatCalendarPeriod(cal: Calendar): String {
        return SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time)
    }

    private fun updatePeriodLabel() {
        binding.tvPeriod.text = currentPeriod
        val today = todayPeriod()
        val isAtOrAfterCurrent = currentPeriod >= today
        binding.btnNextMonth.isEnabled = !isAtOrAfterCurrent
        binding.btnNextMonth.alpha = if (isAtOrAfterCurrent) 0.35f else 1f
        val isPastPeriod = currentPeriod < today
        binding.layoutBottomActionBar.visibility = if (isPastPeriod) View.GONE else View.VISIBLE
        if (::adapter.isInitialized) {
            adapter.setReadOnly(isPastPeriod)
        }
    }

    private fun setupBuildingDropdown() {
        binding.btnSelectBuilding.setOnClickListener {
            if (buildingsList.isEmpty()) return@setOnClickListener
            val names = buildingsList.map { it.name }.toTypedArray()
            val currentIdx = buildingsList.indexOfFirst { it.id == selectedBuildingId }.coerceAtLeast(0)
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Chọn tòa nhà")
                .setSingleChoiceItems(names, currentIdx) { dialog, which ->
                    val building = buildingsList.getOrNull(which)
                    if (building != null) {
                        binding.tvSelectedBuilding.text = building.name
                        selectedBuildingId = building.id
                        reloadBuildingMeters()
                    }
                    dialog.dismiss()
                }
                .setNegativeButton("Đóng", null)
                .show()
        }
    }

    private fun reloadPeriodReadings() {
        if (selectedBuildingId == null) return
        if (adapter.itemCount > 0) {
            billingViewModel.loadMeterReadings(period = currentPeriod)
        } else {
            reloadBuildingMeters()
        }
    }

    private fun reloadBuildingMeters() {
        val bId = selectedBuildingId ?: return
        showEmptyState(false)
        binding.progressBar.visibility = View.VISIBLE
        roomViewModel.loadRooms(buildingId = bId)
        roomViewModel.loadRatePoliciesForBuilding(bId)
        billingViewModel.loadMeterReadings(period = currentPeriod)
    }

    private fun showEmptyState(show: Boolean, message: String = "") {
        binding.layoutErrorState.root.visibility = View.GONE
        binding.layoutEmptyState.root.visibility = if (show) View.VISIBLE else View.GONE
        binding.rvMeterEntries.visibility = if (show) View.GONE else View.VISIBLE
        if (message.isNotEmpty()) {
            binding.layoutEmptyState.ivEmptyIcon.setImageResource(CoreUiR.drawable.ic_issue_electrical_regular)
            binding.layoutEmptyState.tvEmptyTitle.text = message
            binding.layoutEmptyState.tvEmptyMessage.visibility = View.GONE
        }
    }

    private fun showLoadError(message: String) {
        binding.layoutEmptyState.root.visibility = View.GONE
        binding.rvMeterEntries.visibility = View.GONE
        binding.layoutErrorState.tvErrorMessage.text = message
        binding.layoutErrorState.root.visibility = View.VISIBLE
    }

    private fun showDetailedMeterBottomSheet(entry: RoomMeterEntry) {
        val dialog = BottomSheetDialog(this)
        val sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_detailed_meter, null)
        dialog.setContentView(sheetView)

        val tvTitle = sheetView.findViewById<TextView>(R.id.tvDetailedMeterTitle)
        val chipGroupType = sheetView.findViewById<ChipGroup>(R.id.chipGroupMeterType)
        val tvContextPeriod = sheetView.findViewById<TextView>(R.id.tvMeterContextPeriod)
        val etPrevReading = sheetView.findViewById<RentifyTextField>(R.id.etDetailedPrevReading)
        val etReading = sheetView.findViewById<RentifyTextField>(R.id.etDetailedCurrentReading)
        val tvConsumption = sheetView.findViewById<TextView>(R.id.tvDetailedConsumption)
        val cbBaseline = sheetView.findViewById<MaterialCheckBox>(R.id.cbIsBaseline)
        val tvPhotoStatus = sheetView.findViewById<TextView>(R.id.tvMeterPhotoStatus)
        val ivPhotoPlaceholder = sheetView.findViewById<android.widget.ImageView>(R.id.ivMeterPhotoPlaceholder)
        val ivPhotoPreview = sheetView.findViewById<android.widget.ImageView>(R.id.ivMeterPhotoPreview)
        val tvPhotoActionTitle = sheetView.findViewById<TextView>(R.id.tvMeterPhotoActionTitle)
        val btnSelectPhoto = sheetView.findViewById<View>(R.id.btnSelectMeterPhoto)
        val btnCancel = sheetView.findViewById<MaterialButton>(R.id.btnCancelDetailedMeter)
        val btnSave = sheetView.findViewById<MaterialButton>(R.id.btnSaveDetailedMeter)

        pendingPhotoBytes = null
        pendingPhotoFileName = null
        pendingPhotoContentType = null

        tvTitle.text = "Nhập chỉ số - ${entry.roomName}"
        tvContextPeriod.text = "Kỳ ghi nhận: $currentPeriod"

        etPrevReading.editText.apply {
            isFocusable = false
            isClickable = false
            isCursorVisible = false
        }
        etPrevReading.alpha = 0.78f

        var selectedType = if (!entry.electricityMetered && entry.waterMetered) "water" else "electricity"
        val chipElec = sheetView.findViewById<View>(R.id.chipTypeElectricity)
        val chipWater = sheetView.findViewById<View>(R.id.chipTypeWater)
        chipElec.visibility = if (entry.electricityMetered) View.VISIBLE else View.GONE
        chipWater.visibility = if (entry.waterMetered) View.VISIBLE else View.GONE
        chipGroupType.check(if (selectedType == "water") R.id.chipTypeWater else R.id.chipTypeElectricity)

        fun updateConsumptionHint() {
            val unit = if (selectedType == "electricity") "kWh" else "m³"
            if (cbBaseline.isChecked) {
                tvConsumption.visibility = View.VISIBLE
                tvConsumption.text = "Đặt mốc đầu kỳ mới (không tính tiêu thụ)"
                tvConsumption.setTextColor(StatusPalette.infoText(this@LandlordMeterReadingsActivity))
                return
            }
            val prevNum = etPrevReading.text.trim().toDoubleOrNull()
            val currNum = etReading.text.trim().toDoubleOrNull()
            if (prevNum != null && currNum != null) {
                val diff = currNum - prevNum
                tvConsumption.visibility = View.VISIBLE
                if (diff >= 0) {
                    val diffStr = if (diff % 1.0 == 0.0) diff.toLong().toString() else String.format(Locale.US, "%.2f", diff)
                    tvConsumption.text = "Tiêu thụ dự kiến: $diffStr $unit"
                    tvConsumption.setTextColor(StatusPalette.successText(this@LandlordMeterReadingsActivity))
                } else {
                    tvConsumption.text = "Chỉ số mới đang nhỏ hơn chỉ số cũ"
                    tvConsumption.setTextColor(StatusPalette.dangerText(this@LandlordMeterReadingsActivity))
                }
            } else {
                tvConsumption.visibility = View.GONE
            }
        }

        fun syncTypeUi() {
            val unit = if (selectedType == "electricity") "kWh" else "m³"
            etPrevReading.textInputLayout.suffixText = unit
            etReading.textInputLayout.suffixText = unit
            etReading.textInputLayout.hint = "Chỉ số mới *"
            if (selectedType == "electricity") {
                etPrevReading.text = entry.prevElectricityReading
                etReading.text = entry.electricityReading
            } else {
                etPrevReading.text = entry.prevWaterReading
                etReading.text = entry.waterReading
            }
            updateConsumptionHint()
        }

        syncTypeUi()

        etReading.editText.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) = updateConsumptionHint()
        })
        cbBaseline.setOnCheckedChangeListener { _, _ -> updateConsumptionHint() }

        chipGroupType.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedType = if (checkedIds.contains(R.id.chipTypeWater)) "water" else "electricity"
            syncTypeUi()
        }

        onPhotoPickedCallback = { fileName ->
            tvPhotoStatus.text = fileName
            tvPhotoStatus.setTextColor(StatusPalette.successText(this@LandlordMeterReadingsActivity))
            tvPhotoActionTitle.text = "Chạm để đổi ảnh công tơ"
            pendingPhotoBytes?.let { bytes ->
                val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) {
                    ivPhotoPlaceholder.visibility = View.GONE
                    ivPhotoPreview.visibility = View.VISIBLE
                    ivPhotoPreview.setImageBitmap(bmp)
                }
            }
        }

        btnSelectPhoto.setOnClickListener {
            pickMeterPhotoLauncher.launch("image/*")
        }

        btnCancel.setOnClickListener {
            onPhotoPickedCallback = null
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val currentVal = etReading.text.trim()
            val num = currentVal.toDoubleOrNull()
            if (num == null || num < 0.0) {
                etReading.setError("Vui lòng nhập chỉ số hợp lệ")
                return@setOnClickListener
            }
            etReading.setError(null)

            val prevVal = if (selectedType == "electricity") entry.prevElectricityReading else entry.prevWaterReading
            if (selectedType == "electricity") {
                entry.electricityReading = currentVal
            } else {
                entry.waterReading = currentVal
            }
            adapter.notifyDataSetChanged()

            val existingId = if (selectedType == "electricity") entry.electricityReadingId else entry.waterReadingId
            billingViewModel.saveDetailedMeterReading(
                roomId = entry.roomId,
                type = selectedType,
                period = currentPeriod,
                currentReading = currentVal,
                previousReading = prevVal,
                isBaseline = cbBaseline.isChecked,
                photoBytes = pendingPhotoBytes,
                photoFileName = pendingPhotoFileName,
                photoContentType = pendingPhotoContentType,
                existingReadingId = existingId,
                buildingId = selectedBuildingId
            )
            onPhotoPickedCallback = null
            dialog.dismiss()
        }

        dialog.setOnDismissListener {
            onPhotoPickedCallback = null
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
    }

    private fun submitBulkMeters() {
        val buildingId = selectedBuildingId
        if (buildingId.isNullOrBlank()) {
            showMessage("Vui lòng chọn tòa nhà")
            return
        }

        val entries = adapter.getEntries()
        val newReadings = mutableListOf<BulkMeterReadingItemDto>()
        val updates = mutableListOf<Pair<String, String>>()

        entries.forEach { entry ->
            if (entry.electricityMetered && entry.electricityReading.isNotBlank()) {
                val existingElecId = entry.electricityReadingId
                if (existingElecId == null) {
                    newReadings.add(
                        BulkMeterReadingItemDto(
                            roomId = entry.roomId,
                            type = "electricity",
                            currentReading = entry.electricityReading
                        )
                    )
                } else if (entry.electricityReading != entry.initialElectricityReading) {
                    updates.add(existingElecId to entry.electricityReading)
                }
            }
            if (entry.waterMetered && entry.waterReading.isNotBlank()) {
                val existingWaterId = entry.waterReadingId
                if (existingWaterId == null) {
                    newReadings.add(
                        BulkMeterReadingItemDto(
                            roomId = entry.roomId,
                            type = "water",
                            currentReading = entry.waterReading
                        )
                    )
                } else if (entry.waterReading != entry.initialWaterReading) {
                    updates.add(existingWaterId to entry.waterReading)
                }
            }
        }

        if (newReadings.isEmpty() && updates.isEmpty()) {
            showMessage("Không có chỉ số mới hoặc thay đổi nào cần lưu")
            return
        }

        if (newReadings.isNotEmpty()) {
            billingViewModel.bulkRecordMeters(
                BulkMeterReadingCreateRequestDto(
                    buildingId = buildingId,
                    recordedMonth = currentPeriod,
                    readings = newReadings
                )
            )
        }
        if (updates.isNotEmpty()) {
            billingViewModel.updateExistingReadings(updates, buildingId, currentPeriod)
        }
    }

    override fun observeData() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    billingViewModel.hasPendingDraftInvoiceWarning.collect { hasWarning ->
                        if (hasWarning) {
                            billingViewModel.clearPendingDraftInvoiceWarning()
                            com.google.android.material.dialog.MaterialAlertDialogBuilder(this@LandlordMeterReadingsActivity)
                                .setTitle("Cần tính lại hóa đơn nháp")
                                .setMessage("Kỳ $currentPeriod đã có hóa đơn chờ phát hành. Bạn nên mở Danh sách Hóa đơn và lập lại hóa đơn để cập nhật số điện nước mới.")
                                .setPositiveButton("Mở Hóa đơn") { _, _ ->
                                    startActivity(android.content.Intent(this@LandlordMeterReadingsActivity, LandlordInvoicesActivity::class.java))
                                }
                                .setNegativeButton("Đóng", null)
                                .show()
                        }
                    }
                }

                launch {
                    buildingViewModel.buildingListState.collect { state ->
                        when (state) {
                            is BuildingListUiState.Success -> {
                                buildingsList = state.buildings
                                if (buildingsList.isNotEmpty() && selectedBuildingId == null) {
                                    binding.tvSelectedBuilding.text = buildingsList[0].name
                                    selectedBuildingId = buildingsList[0].id
                                    reloadBuildingMeters()
                                }
                            }
                            else -> {}
                        }
                    }
                }

                launch {
                    roomViewModel.roomListState.collect { state ->
                        binding.progressBar.visibility = View.GONE
                        when (state) {
                            is RoomListUiState.Success -> {
                                if (state.rooms.isEmpty()) {
                                    showEmptyState(true, "Tòa nhà này chưa có phòng nào")
                                } else {
                                    showEmptyState(false)
                                    adapter.submitRooms(state.rooms)
                                    val bId = selectedBuildingId
                                    if (bId != null && currentRatePolicies.isNotEmpty()) {
                                        adapter.applyRatePolicies(bId, currentRatePolicies)
                                    }
                                    val currentReadings = (billingViewModel.meterReadingsState.value as? MeterReadingsUiState.Success)?.readings
                                    if (currentReadings != null) {
                                        adapter.applyExistingReadings(currentReadings)
                                    }
                                }
                            }
                            is RoomListUiState.Error -> {
                                if (adapter.itemCount == 0) {
                                    showLoadError(state.message)
                                } else {
                                    showError(state.message)
                                }
                            }
                            RoomListUiState.Loading -> {
                                binding.progressBar.visibility = View.VISIBLE
                            }
                        }
                    }
                }

                launch {
                    roomViewModel.buildingAndRoomRatePolicies.collect { policies ->
                        currentRatePolicies = policies
                        val bId = selectedBuildingId
                        if (bId != null && adapter.itemCount > 0) {
                            adapter.applyRatePolicies(bId, policies)
                        }
                    }
                }

                launch {
                    billingViewModel.meterReadingsState.collect { state ->
                        if (state is MeterReadingsUiState.Success) {
                            adapter.applyExistingReadings(state.readings)
                        }
                    }
                }

                launch {
                    billingViewModel.actionState.collect { state ->
                        when (state) {
                            is BillingActionUiState.Loading -> {
                                binding.progressBar.visibility = View.VISIBLE
                            }
                            is BillingActionUiState.Success -> {
                                binding.progressBar.visibility = View.GONE
                                showSuccess(state.message)
                                billingViewModel.resetActionState()
                            }
                            is BillingActionUiState.Error -> {
                                binding.progressBar.visibility = View.GONE
                                showErrorDialog(state.message)
                                billingViewModel.resetActionState()
                            }
                            BillingActionUiState.Idle -> {}
                        }
                    }
                }

                launch {
                    billingViewModel.bulkMeterState.collect { state ->
                        when (state) {
                            is BulkMeterUiState.Loading -> {
                                binding.btnSubmitBulkMeters.isEnabled = false
                                binding.btnSubmitBulkMeters.text = "Đang lưu chỉ số..."
                            }
                            is BulkMeterUiState.Success -> {
                                binding.btnSubmitBulkMeters.isEnabled = true
                                binding.btnSubmitBulkMeters.text = "Lưu tất cả"
                                com.google.android.material.dialog.MaterialAlertDialogBuilder(this@LandlordMeterReadingsActivity)
                                    .setTitle("Thành công")
                                    .setMessage("Đã ghi nhận chỉ số cho ${state.response.totalRoomsRecorded} phòng (Kỳ ${state.response.recordedMonth}).\nTổng điện: ${state.response.totalElectricityUsage} kWh\nTổng nước: ${state.response.totalWaterUsage} m³")
                                    .setPositiveButton("Đóng") { _, _ ->
                                        billingViewModel.resetBulkMeterState()
                                        reloadBuildingMeters()
                                    }
                                    .setCancelable(false)
                                    .show()
                            }
                            is BulkMeterUiState.Error -> {
                                binding.btnSubmitBulkMeters.isEnabled = true
                                binding.btnSubmitBulkMeters.text = "Lưu tất cả"
                                showErrorDialog(state.message)
                                billingViewModel.resetBulkMeterState()
                            }
                            BulkMeterUiState.Idle -> {
                                binding.btnSubmitBulkMeters.isEnabled = true
                                binding.btnSubmitBulkMeters.text = "Lưu tất cả"
                            }
                        }
                    }
                }
            }
        }
    }
}
