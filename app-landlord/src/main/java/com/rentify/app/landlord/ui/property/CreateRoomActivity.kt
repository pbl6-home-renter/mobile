package com.rentify.app.landlord.ui.property

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.rentify.app.core.network.dto.billing.RateItemDto
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.network.dto.room.RoomAmenitiesDto
import com.rentify.app.core.network.dto.room.RoomCreateRequestDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.component.RentifyTextField
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityCreateRoomBinding
import com.rentify.app.landlord.ui.common.MoneyInputHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CreateRoomActivity : BaseActivity<ActivityCreateRoomBinding>(
    ActivityCreateRoomBinding::inflate
) {
    private val viewModel: RoomViewModel by viewModels {
        RoomViewModelFactory(this)
    }

    private var buildingsList: List<BuildingMyListResponseDto> = emptyList()
    private var selectedBuildingId: String? = null
    private var preselectedBuildingId: String? = null

    private val genderPolicyOptions = listOf(
        "Nam & Nữ" to "any",
        "Chỉ Nam" to "male",
        "Chỉ Nữ" to "female"
    )
    private var selectedGenderPolicy: String = "any"

    private val selectedPhotoUris = mutableListOf<Uri>()
    private lateinit var photoAdapter: SelectedPhotoAdapter
    private var customRoomRates: List<RateItemDto>? = null

    private var isBatchMode = false
    private var keepOpenAfterSingleCreate = false
    private var hasCreatedAnyRoom = false
    private var isSubmitting = false

    private val ratePolicyLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        when (val parsed = RatePolicyActivity.parseResult(result.data)) {
            is RatePolicyActivity.Result.Save -> {
                customRoomRates = parsed.rates
                refreshServiceRatesCard()
            }
            is RatePolicyActivity.Result.InheritBuilding -> {
                customRoomRates = null
                refreshServiceRatesCard()
            }
            null -> Unit
        }
    }

    private val pickRoomPhotosLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@registerForActivityResult
        selectedPhotoUris.clear()
        selectedPhotoUris.addAll(uris.distinct())
        refreshPhotoPreview()
    }

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)
        binding.rootLayout.enableClearFocusOnTouchOutside()

        preselectedBuildingId = intent.getStringExtra(EXTRA_BUILDING_ID)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!isSubmitting) finishWithResult()
            }
        })
        binding.toolbar.setNavigationOnClickListener {
            if (!isSubmitting) finishWithResult()
        }

        setupInputs()
        setupDropdowns()
        setupPhotoPreview()
        setupModeSwitch()
        setupActions()

        viewModel.loadApprovedBuildings()
    }

    private fun setupInputs() {
        listOf(
            binding.etRoomName,
            binding.etBatchPrefix,
            binding.etBatchStartNumber,
            binding.etBatchCount,
            binding.etFloorNumber,
            binding.etArea,
            binding.etMaxOccupancy,
            binding.etRentPrice,
            binding.etDepositAmount,
            binding.etRoomDescription
        ).forEach { field ->
            field.textInputLayout.isExpandedHintEnabled = false
            field.editText.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (!s.isNullOrBlank()) {
                        field.setError(null)
                    }
                }
            })
        }
        binding.etRoomDescription.textInputLayout.apply {
            isCounterEnabled = true
            counterMaxLength = 500
        }
        binding.etRoomDescription.editText.apply {
            filters = arrayOf(InputFilter.LengthFilter(500))
            isSingleLine = false
            setHorizontallyScrolling(false)
            minLines = 3
            maxLines = Int.MAX_VALUE
        }

        listOf(
            binding.etBatchStartNumber,
            binding.etBatchCount,
            binding.etFloorNumber,
            binding.etArea,
            binding.etMaxOccupancy,
            binding.etRentPrice,
            binding.etDepositAmount
        ).forEach { field ->
            field.editText.setSelectAllOnFocus(true)
        }

        MoneyInputHelper.attachThousandsFormatter(binding.etRentPrice)
        MoneyInputHelper.attachThousandsFormatter(binding.etDepositAmount)

        // Chừa khoảng trống bên phải cho đơn vị đặt ở góc phải
        applyRightUnitPadding(binding.etArea, 38)
        applyRightUnitPadding(binding.etMaxOccupancy, 56)
        applyRightUnitPadding(binding.etRentPrice, 84)
        applyRightUnitPadding(binding.etDepositAmount, 36)

        binding.etRoomName.textInputLayout.placeholderText = "P.201"
        binding.etBatchPrefix.textInputLayout.placeholderText = "P."
        binding.etBatchStartNumber.textInputLayout.placeholderText = "101"
        binding.etBatchCount.textInputLayout.placeholderText = "5"
        binding.etFloorNumber.textInputLayout.placeholderText = "1"
        binding.etArea.textInputLayout.placeholderText = "25"
        binding.etMaxOccupancy.textInputLayout.placeholderText = "2"
        binding.etRentPrice.textInputLayout.placeholderText = "3.500.000"
        binding.etDepositAmount.textInputLayout.placeholderText = "3.500.000"

        binding.etFloorNumber.text = "1"
    }

    private fun applyRightUnitPadding(field: RentifyTextField, endDp: Int) {
        val et = field.editText
        et.setPaddingRelative(et.paddingStart, et.paddingTop, dp(endDp), et.paddingBottom)
    }

    private fun setupDropdowns() {
        binding.actvGenderPolicy.setItems(genderPolicyOptions.map { it.first })
        binding.actvGenderPolicy.setText(genderPolicyOptions[0].first, false)
        binding.actvGenderPolicy.setOnItemClickListener { _, _, position, _ ->
            selectedGenderPolicy = genderPolicyOptions.getOrNull(position)?.second ?: "any"
        }

        binding.actvBuilding.setOnItemClickListener { _, _, position, _ ->
            val nextId = buildingsList.getOrNull(position)?.id
            if (nextId != selectedBuildingId) {
                selectedBuildingId = nextId
                customRoomRates = null
                if (!nextId.isNullOrEmpty()) {
                    viewModel.loadBuildingDefaultRates(nextId)
                }
                refreshServiceRatesCard()
            }
            binding.actvBuilding.setError(null)
        }
    }

    private fun setupPhotoPreview() {
        photoAdapter = SelectedPhotoAdapter(selectedPhotoUris) { position ->
            selectedPhotoUris.removeAt(position)
            refreshPhotoPreview()
        }
        binding.rvSelectedPhotos.apply {
            layoutManager = LinearLayoutManager(this@CreateRoomActivity, LinearLayoutManager.HORIZONTAL, false)
            adapter = photoAdapter
        }
    }

    private fun refreshPhotoPreview() {
        photoAdapter.notifyDataSetChanged()
        val hasPhotos = selectedPhotoUris.isNotEmpty()
        binding.rvSelectedPhotos.isVisible = hasPhotos
        binding.tvRoomPhotosCount.text = if (hasPhotos) {
            "Đã chọn ${selectedPhotoUris.size} ảnh"
        } else {
            "Tối thiểu 1 ảnh"
        }
        binding.tvRoomPhotosCount.setTextColor(
            if (hasPhotos) {
                android.graphics.Color.parseColor("#3978E8")
            } else {
                ContextCompat.getColor(this, CoreUiR.color.rentify_text_muted)
            }
        )
    }

    private fun setupModeSwitch() {
        binding.btnModeSingle.setOnClickListener {
            if (isBatchMode) applyCreationMode(batch = false)
        }
        binding.btnModeBatch.setOnClickListener {
            if (!isBatchMode) applyCreationMode(batch = true)
        }
        applyCreationMode(batch = false)
    }

    private fun applyCreationMode(batch: Boolean) {
        isBatchMode = batch
        styleSegment(binding.btnModeSingle, selected = !batch)
        styleSegment(binding.btnModeBatch, selected = batch)

        binding.etRoomName.isVisible = !batch
        binding.layoutBatchGenerator.isVisible = batch
        binding.btnSaveAndContinue.isVisible = !batch
        binding.btnSubmitRoom.text = if (batch) "Kiểm tra danh sách" else "Tạo phòng"
    }

    private fun styleSegment(view: TextView, selected: Boolean) {
        if (selected) {
            view.setBackgroundResource(R.drawable.bg_pill_white)
            view.setTextColor(android.graphics.Color.parseColor("#3978E8"))
            view.typeface = ResourcesCompat.getFont(this, CoreUiR.font.be_vietnam_pro_semibold)
        } else {
            view.background = null
            view.setTextColor(ContextCompat.getColor(this, CoreUiR.color.rentify_text_secondary))
            view.typeface = ResourcesCompat.getFont(this, CoreUiR.font.be_vietnam_pro_medium)
        }
    }

    private fun setupDepositQuickChips() {
        binding.chipDepositZero.setOnClickListener { applyDepositMultiplier(0) }
        binding.chipDepositOneMonth.setOnClickListener { applyDepositMultiplier(1) }
        binding.chipDepositTwoMonths.setOnClickListener { applyDepositMultiplier(2) }

        val syncWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                syncDepositQuickChips()
            }
        }
        binding.etRentPrice.textInputLayout.editText?.addTextChangedListener(syncWatcher)
        binding.etDepositAmount.textInputLayout.editText?.addTextChangedListener(syncWatcher)
        syncDepositQuickChips()
    }

    private fun applyDepositMultiplier(multiplier: Int) {
        if (multiplier == 0) {
            binding.etDepositAmount.text = "0"
            binding.etDepositAmount.setError(null)
            return
        }
        val rentPrice = MoneyInputHelper.parseDigitsToLong(binding.etRentPrice.text)
        if (rentPrice != null && rentPrice > 0L) {
            binding.etDepositAmount.text = (rentPrice * multiplier).toString()
            binding.etDepositAmount.setError(null)
        } else {
            syncDepositQuickChips()
            showMessage("Vui lòng nhập giá thuê trước")
        }
    }

    private fun syncDepositQuickChips() {
        val deposit = MoneyInputHelper.parseDigitsToLong(binding.etDepositAmount.text)
        val rent = MoneyInputHelper.parseDigitsToLong(binding.etRentPrice.text)
        when {
            deposit == 0L -> binding.chipDepositZero.isChecked = true
            rent != null && rent > 0L && deposit == rent -> binding.chipDepositOneMonth.isChecked = true
            rent != null && rent > 0L && deposit == rent * 2L -> binding.chipDepositTwoMonths.isChecked = true
            else -> binding.chipGroupDepositQuick.clearCheck()
        }
    }

    private fun setupActions() {
        setupDepositQuickChips()

        binding.btnPickRoomPhotos.setOnSingleClickListener {
            pickRoomPhotosLauncher.launch("image/*")
        }

        binding.btnCustomizeRoomRates.setOnSingleClickListener {
            val buildingRates = viewModel.buildingRatePolicyState.value?.rates.orEmpty()
            val initialRates = customRoomRates ?: buildingRates
            ratePolicyLauncher.launch(
                RatePolicyActivity.newIntent(
                    context = this,
                    title = "Giá dịch vụ riêng cho phòng",
                    subtitle = "Chỉ áp dụng cho phòng này, không đổi giá mặc định của tòa nhà.",
                    initialRates = initialRates,
                    canInheritBuilding = customRoomRates != null
                )
            )
        }

        binding.btnResetDefaultRates.setOnClickListener {
            customRoomRates = null
            refreshServiceRatesCard()
        }

        binding.btnSaveAndContinue.setOnSingleClickListener {
            keepOpenAfterSingleCreate = true
            submitSingleRoom()
        }

        binding.btnSubmitRoom.setOnSingleClickListener {
            if (isBatchMode) {
                openBatchPreview()
            } else {
                keepOpenAfterSingleCreate = false
                submitSingleRoom()
            }
        }
    }

    override fun observeData() {
        viewModel.approvedBuildings.collectWhenStarted { buildings ->
            buildingsList = buildings
            binding.actvBuilding.setItems(buildings.map { it.name })
            val lockBuilding = !preselectedBuildingId.isNullOrBlank() || buildings.size <= 1
            binding.cardSelectedBuilding.isVisible = buildings.isNotEmpty() && lockBuilding
            binding.actvBuilding.isVisible = !lockBuilding
            if (buildings.isNotEmpty() && selectedBuildingId == null) {
                val target = preselectedBuildingId?.let { id ->
                    buildings.firstOrNull { it.id == id }
                } ?: buildings[0]
                binding.actvBuilding.setText(target.name, false)
                binding.tvSelectedBuildingName.text = target.name
                selectedBuildingId = target.id
                viewModel.loadBuildingDefaultRates(target.id)
            }
        }

        viewModel.buildingRatePolicyState.collectWhenStarted {
            refreshServiceRatesCard()
        }

        viewModel.batchProgress.collectWhenStarted { progress ->
            binding.tvBatchProgressStatus.isVisible = false
            if (progress != null) {
                binding.tvLoadingOverlayTitle.text = "Đang tạo phòng ${progress.first}/${progress.second}..."
            }
        }

        viewModel.actionState.collectWhenStarted { state ->
            when (state) {
                is RoomActionUiState.Loading -> {
                    setSubmittingState(true)
                }
                is RoomActionUiState.Success -> {
                    setSubmittingState(false)
                    hasCreatedAnyRoom = true
                    showSuccess(state.message)
                    viewModel.resetActionState()

                    if (!isBatchMode && keepOpenAfterSingleCreate) {
                        val nextSuggested = RoomBatchPreviewHelper.incrementRoomName(binding.etRoomName.text)
                        binding.etRoomName.text = nextSuggested
                        binding.etRoomName.setError(null)
                        binding.scrollCreateRoom.smoothScrollTo(0, 0)
                        binding.etRoomName.requestFocus()
                    } else {
                        setResult(RESULT_OK)
                        finish()
                    }
                }
                is RoomActionUiState.Error -> {
                    setSubmittingState(false)
                    if (!isBatchMode && state.message.contains("đã tồn tại", ignoreCase = true)) {
                        binding.etRoomName.setError("Tên phòng đã tồn tại")
                        binding.scrollCreateRoom.smoothScrollTo(0, binding.etRoomName.top)
                        binding.etRoomName.requestFocus()
                    }
                    showError(state.message)
                    viewModel.resetActionState()
                }
                is RoomActionUiState.Idle -> {
                    setSubmittingState(false)
                }
            }
        }
    }

    private fun refreshServiceRatesCard() {
        val custom = customRoomRates
        val buildingRates = viewModel.buildingRatePolicyState.value?.rates.orEmpty()

        if (!custom.isNullOrEmpty()) {
            binding.tvRoomServiceRatesBadge.text = "Riêng phòng này"
            binding.tvRoomServiceRatesBadge.setBackgroundResource(R.drawable.bg_tag_active)
            binding.tvRoomServiceRatesBadge.setTextColor(android.graphics.Color.WHITE)
            binding.btnResetDefaultRates.isVisible = true
            binding.tvRoomServiceRatesSummary.text = formatCompactRoomRateSummary(custom)
            binding.tvRoomServiceRatesSummary.setTextColor(
                ContextCompat.getColor(this, CoreUiR.color.rentify_text_primary)
            )
        } else {
            binding.tvRoomServiceRatesBadge.text = "Theo tòa nhà"
            binding.tvRoomServiceRatesBadge.setBackgroundResource(R.drawable.bg_tag_neutral)
            binding.tvRoomServiceRatesBadge.setTextColor(android.graphics.Color.parseColor("#475569"))
            binding.btnResetDefaultRates.isVisible = false
            if (buildingRates.isEmpty()) {
                binding.tvRoomServiceRatesSummary.text = "Chưa có giá mặc định của tòa nhà."
                binding.tvRoomServiceRatesSummary.setTextColor(
                    ContextCompat.getColor(this, CoreUiR.color.rentify_warning_text)
                )
            } else {
                binding.tvRoomServiceRatesSummary.text = formatCompactRoomRateSummary(buildingRates)
                binding.tvRoomServiceRatesSummary.setTextColor(
                    ContextCompat.getColor(this, CoreUiR.color.rentify_text_secondary)
                )
            }
        }
    }

    private fun formatCompactRoomRateSummary(rates: List<RateItemDto>): String {
        return rates.joinToString("\n") { rate ->
            val label = when (rate.type.lowercase()) {
                "electricity" -> "Điện"
                "water" -> "Nước"
                "wifi" -> "Wifi"
                "trash" -> "Vệ sinh"
                "parking" -> "Gửi xe"
                "maintenance" -> "Bảo trì"
                else -> rate.name.ifBlank { "Dịch vụ" }
            }
            val unitLabel = formatCompactUnit(rate.billingUnit)
            if (rate.rateKind.equals("tiered", ignoreCase = true)) {
                val firstPrice = rate.steps?.firstOrNull()?.price
                if (!firstPrice.isNullOrBlank()) {
                    "$label: từ ${formatCompactPrice(firstPrice)} đ/${unitLabel.ifBlank { "kWh" }}"
                } else {
                    "$label: theo bậc"
                }
            } else {
                val unitSuffix = unitLabel.takeIf { it.isNotEmpty() }?.let { "/$it" }.orEmpty()
                "$label: ${formatCompactPrice(rate.unitPrice)} đ$unitSuffix"
            }
        }
    }

    private fun formatCompactUnit(rawUnit: String): String {
        return when (rawUnit.trim().lowercase()) {
            "kwh" -> "kWh"
            "m3" -> "m³"
            "m2" -> "m²"
            "room" -> "phòng"
            "person" -> "người"
            "vehicle" -> "xe"
            "month" -> "tháng"
            "day" -> "ngày"
            "time" -> "lần"
            else -> rawUnit.trim()
        }
    }

    private fun formatCompactPrice(raw: String?): String {
        val value = raw?.trim()?.toDoubleOrNull()?.toLong() ?: return "0"
        return java.text.NumberFormat.getIntegerInstance(java.util.Locale("vi", "VN")).format(value)
    }

    private fun setSubmittingState(loading: Boolean) {
        isSubmitting = loading
        binding.viewLoadingBlocker.isVisible = loading
        binding.btnSubmitRoom.isEnabled = !loading
        binding.btnSaveAndContinue.isEnabled = !loading
        if (loading) {
            binding.tvLoadingOverlayTitle.text = if (isBatchMode) {
                "Đang tạo danh sách phòng..."
            } else {
                "Đang lưu thông tin phòng..."
            }
            currentFocus?.let { focused ->
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                imm?.hideSoftInputFromWindow(focused.windowToken, 0)
                focused.clearFocus()
            }
            if (keepOpenAfterSingleCreate) {
                binding.btnSaveAndContinue.text = "Đang lưu..."
            } else {
                binding.btnSubmitRoom.text = if (isBatchMode) "Đang tạo..." else "Đang lưu..."
            }
        } else {
            binding.btnSaveAndContinue.text = "Lưu & tạo tiếp"
            binding.btnSubmitRoom.text = if (isBatchMode) "Kiểm tra danh sách" else "Tạo phòng"
        }
    }

    private data class CommonRoomTemplate(
        val buildingId: String,
        val buildingName: String,
        val floorNumber: Int,
        val areaStr: String,
        val rentPrice: Long,
        val depositAmount: Long,
        val maxOccupancy: Int?,
        val genderPolicy: String,
        val amenities: RoomAmenitiesDto
    )

    private fun validateCommonFields(): CommonRoomTemplate? {
        var firstError: View? = null

        val buildingId = selectedBuildingId
        val buildingName = buildingsList.firstOrNull { it.id == buildingId }?.name.orEmpty()
        if (buildingId.isNullOrEmpty()) {
            binding.actvBuilding.setError("Vui lòng chọn tòa nhà")
            if (firstError == null) firstError = binding.actvBuilding
        } else {
            binding.actvBuilding.setError(null)
        }

        val floor = binding.etFloorNumber.text.trim().toIntOrNull()
        if (floor == null || floor < 0) {
            binding.etFloorNumber.setError("Nhập tầng hợp lệ")
            if (firstError == null) firstError = binding.etFloorNumber
        } else {
            binding.etFloorNumber.setError(null)
        }

        val areaText = binding.etArea.text.trim()
        val areaVal = areaText.toDoubleOrNull()
        if (areaVal == null || areaVal <= 0.0) {
            binding.etArea.setError("Nhập diện tích > 0")
            if (firstError == null) firstError = binding.etArea
        } else {
            binding.etArea.setError(null)
        }

        val rentPrice = MoneyInputHelper.parseDigitsToLong(binding.etRentPrice.text)
        if (rentPrice == null || rentPrice <= 0L) {
            binding.etRentPrice.setError("Nhập giá thuê > 0")
            if (firstError == null) firstError = binding.etRentPrice
        } else {
            binding.etRentPrice.setError(null)
        }

        val depositAmount = MoneyInputHelper.parseDigitsToLong(binding.etDepositAmount.text)
        if (depositAmount == null || depositAmount < 0L) {
            binding.etDepositAmount.setError("Nhập tiền cọc hợp lệ")
            if (firstError == null) firstError = binding.etDepositAmount
        } else {
            binding.etDepositAmount.setError(null)
        }

        val maxOccupancyStr = binding.etMaxOccupancy.text.trim()
        val maxOccupancy = if (maxOccupancyStr.isEmpty()) null else maxOccupancyStr.toIntOrNull()
        if (maxOccupancyStr.isNotEmpty() && (maxOccupancy == null || maxOccupancy < 1)) {
            binding.etMaxOccupancy.setError("Số người phải ≥ 1")
            if (firstError == null) firstError = binding.etMaxOccupancy
        } else {
            binding.etMaxOccupancy.setError(null)
        }

        if (selectedPhotoUris.isEmpty()) {
            showError("Vui lòng chọn ít nhất 1 ảnh phòng")
            if (firstError == null) firstError = binding.btnPickRoomPhotos
        }

        if (firstError != null) {
            scrollToView(firstError)
            return null
        }

        return CommonRoomTemplate(
            buildingId = buildingId!!,
            buildingName = buildingName,
            floorNumber = floor!!,
            areaStr = areaText,
            rentPrice = rentPrice!!,
            depositAmount = depositAmount!!,
            maxOccupancy = maxOccupancy,
            genderPolicy = selectedGenderPolicy,
            amenities = RoomAmenitiesDto(
                aircon = binding.chipAircon.isChecked,
                fridge = binding.chipFridge.isChecked,
                wcInside = binding.chipWcInside.isChecked,
                waterHeater = binding.chipWaterHeater.isChecked,
                mezzanine = binding.chipMezzanine.isChecked,
                table = binding.chipDesk.isChecked,
                chair = binding.chipChair.isChecked
            )
        )
    }

    private fun submitSingleRoom() {
        val roomName = binding.etRoomName.text.trim()
        if (roomName.isEmpty()) {
            binding.etRoomName.setError("Vui lòng nhập tên hoặc số phòng")
            scrollToView(binding.etRoomName)
            return
        }
        binding.etRoomName.setError(null)

        val common = validateCommonFields() ?: return
        val request = buildRequest(common, roomName, common.floorNumber)
        val description = binding.etRoomDescription.text.trim().takeIf { it.isNotEmpty() }

        lifecycleScope.launch {
            setSubmittingState(true)
            val photos = readSelectedPhotosOnIo()
            if (photos.isEmpty()) {
                setSubmittingState(false)
                showError("Không thể đọc ảnh đã chọn")
                return@launch
            }
            viewModel.createRoom(request, photos, customRoomRates, description)
        }
    }

    private fun openBatchPreview() {
        val prefix = binding.etBatchPrefix.text.trim()
        val startNum = binding.etBatchStartNumber.text.trim().toIntOrNull()
        val count = binding.etBatchCount.text.trim().toIntOrNull()

        var batchError: View? = null
        if (startNum == null || startNum < 0) {
            binding.etBatchStartNumber.setError("Nhập số >= 0")
            batchError = binding.etBatchStartNumber
        } else {
            binding.etBatchStartNumber.setError(null)
        }

        if (count == null || count < 1 || count > RoomBatchPreviewHelper.MAX_BATCH_ROOMS) {
            binding.etBatchCount.setError("Từ 1 đến ${RoomBatchPreviewHelper.MAX_BATCH_ROOMS}")
            if (batchError == null) batchError = binding.etBatchCount
        } else {
            binding.etBatchCount.setError(null)
        }

        if (batchError != null) {
            scrollToView(batchError)
            return
        }

        val common = validateCommonFields() ?: return
        val initialDrafts = (0 until count!!).map { offset ->
            BatchRoomDraftItem(
                name = "$prefix${startNum!! + offset}",
                floorNumber = common.floorNumber
            )
        }
        RoomBatchPreviewHelper.showBatchPreviewSheet(
            context = this,
            buildingName = common.buildingName,
            rentText = "${MoneyInputHelper.formatThousands(common.rentPrice)} đ/tháng",
            areaText = "${common.areaStr} m²",
            photoText = if (selectedPhotoUris.isEmpty()) "Chưa có ảnh" else "${selectedPhotoUris.size} ảnh",
            initialItems = initialDrafts
        ) { confirmedItems ->
            val requests = confirmedItems.map { item ->
                buildRequest(common, item.name, item.floorNumber)
            }
            val description = binding.etRoomDescription.text.trim().takeIf { it.isNotEmpty() }
            lifecycleScope.launch {
                setSubmittingState(true)
                val photos = readSelectedPhotosOnIo()
                if (photos.isEmpty()) {
                    setSubmittingState(false)
                    showError("Không thể đọc ảnh đã chọn")
                    return@launch
                }
                viewModel.createRoomsBatch(requests, photos, customRoomRates, description)
            }
        }
    }

    private fun buildRequest(
        common: CommonRoomTemplate,
        roomName: String,
        floorNumber: Int
    ): RoomCreateRequestDto {
        return RoomCreateRequestDto(
            buildingId = common.buildingId,
            name = roomName,
            floorNumber = floorNumber,
            area = common.areaStr,
            rentPrice = common.rentPrice,
            depositAmount = common.depositAmount,
            maxOccupancy = common.maxOccupancy,
            genderPolicy = common.genderPolicy,
            amenities = common.amenities
        )
    }

    private suspend fun readSelectedPhotosOnIo(): List<Triple<ByteArray, String, String>> = withContext(Dispatchers.IO) {
        selectedPhotoUris.mapNotNull { uri ->
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@mapNotNull null
            val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "room_${System.currentTimeMillis()}.jpg"
            val mime = contentResolver.getType(uri) ?: "image/jpeg"
            Triple(bytes, name, mime)
        }
    }

    private fun scrollToView(target: View) {
        binding.scrollCreateRoom.post {
            val rect = Rect()
            target.getDrawingRect(rect)
            binding.scrollCreateRoom.offsetDescendantRectToMyCoords(target, rect)
            binding.scrollCreateRoom.smoothScrollTo(0, (rect.top - dp(16)).coerceAtLeast(0))
            target.requestFocus()
        }
    }

    private fun finishWithResult() {
        if (hasCreatedAnyRoom) {
            setResult(RESULT_OK)
        }
        finish()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private class SelectedPhotoAdapter(
        private val uris: List<Uri>,
        private val onRemove: (Int) -> Unit
    ) : RecyclerView.Adapter<SelectedPhotoAdapter.ViewHolder>() {

        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val ivPhoto: ImageView = view.findViewById(R.id.ivPhotoPreview)
            val btnRemove: View = view.findViewById(R.id.btnRemovePhoto)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_room_photo_preview, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.ivPhoto.load(uris[position]) {
                crossfade(true)
                size(160)
            }
            holder.btnRemove.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    onRemove(pos)
                }
            }
        }

        override fun getItemCount(): Int = uris.size
    }

    companion object {
        private const val EXTRA_BUILDING_ID = "extra_building_id"

        fun newIntent(context: Context, buildingId: String? = null): Intent {
            return Intent(context, CreateRoomActivity::class.java).apply {
                if (!buildingId.isNullOrBlank()) {
                    putExtra(EXTRA_BUILDING_ID, buildingId)
                }
            }
        }
    }
}
