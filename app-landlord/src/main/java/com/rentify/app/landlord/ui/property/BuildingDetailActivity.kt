package com.rentify.app.landlord.ui.property

import com.rentify.app.core.ui.component.RentifyTextField
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.landlord.ui.chat.LandlordChatDetailActivity
import com.rentify.app.landlord.ui.chat.ContextChatViewModelFactory
import com.rentify.app.landlord.ui.chat.ContextChatViewModel
import com.rentify.app.landlord.ui.chat.ContextChatEvent
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.client.NetworkConfig
import com.rentify.app.core.network.dto.billing.BillingSettingResponseDto
import com.rentify.app.core.network.dto.billing.RateItemDto
import com.rentify.app.core.network.dto.building.BuildingMyDetailResponseDto
import com.rentify.app.core.network.dto.room.RoomMyListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityBuildingDetailBinding
import kotlin.math.roundToInt
import com.rentify.app.landlord.ui.common.StatusPalette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class BuildingDetailActivity : BaseActivity<ActivityBuildingDetailBinding>(
    ActivityBuildingDetailBinding::inflate
) {
    private val viewModel: BuildingViewModel by viewModels {
        BuildingViewModelFactory(this)
    }

    private val roomViewModel: RoomViewModel by viewModels {
        RoomViewModelFactory(this)
    }

    private var buildingId: String = ""
    private var currentDetail: BuildingMyDetailResponseDto? = null
    private var hasMutated: Boolean = false
    private var hasLoadedApprovedResources: Boolean = false
    private var editBuildingDialog: BottomSheetDialog? = null
    private var editBuildingErrorView: TextView? = null
    private var editBuildingSaveBtn: MaterialButton? = null

    private lateinit var roomAdapter: LandlordRoomAdapter
    private var allBuildingRooms: List<RoomMyListResponseDto> = emptyList()
    private var selectedRoomStatus: String? = null
    private var selectedFloorFilter: Int? = null

    private val createRoomLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            hasMutated = true
            setResult(RESULT_OK)
            viewModel.loadBuildingDetail(buildingId)
            roomViewModel.loadRooms(buildingId = buildingId, status = selectedRoomStatus)
        }
    }

    private val roomDetailLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            hasMutated = true
            setResult(RESULT_OK)
            viewModel.loadBuildingDetail(buildingId)
            roomViewModel.loadRooms(buildingId = buildingId, status = selectedRoomStatus)
        }
    }

    private val pickOwnershipDocLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null && buildingId.isNotEmpty()) {
            uploadSelectedOwnershipDoc(uri)
        }
    }

    private val contextChatViewModel: ContextChatViewModel by viewModels {
        ContextChatViewModelFactory(this)
    }

    override fun initView() {
        binding.btnOpenBuildingChat.setOnClickListener {
            contextChatViewModel.openChat("building", buildingId)
        }

        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        buildingId = intent.getStringExtra(EXTRA_BUILDING_ID) ?: ""
        if (buildingId.isEmpty()) {
            showError("Không tìm thấy mã tòa nhà")
            finish()
            return
        }

        binding.toolbar.setNavigationOnClickListener {
            if (hasMutated) setResult(RESULT_OK)
            finish()
        }

        setupRoomsSection()

        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadBuildingDetail(buildingId)
            if (currentDetail?.status.equals("approved", ignoreCase = true)) {
                viewModel.loadBuildingPoliciesAndSettings(buildingId)
                roomViewModel.loadRooms(buildingId = buildingId, status = selectedRoomStatus)
            }
        }

        binding.rowBuildingVietQr.setOnClickListener {
            showVietQrConfigBottomSheet()
        }

        binding.rowBuildingRates.setOnClickListener {
            val activeRates = viewModel.ratePolicyState.value?.rates.orEmpty()
            val initialRates = if (activeRates.isNotEmpty()) {
                activeRates
            } else {
                currentDetail?.ratePolicies?.map {
                    RateItemDto(
                        type = it.category.ifBlank { "other" },
                        name = it.name.ifBlank { "Dịch vụ" },
                        rateKind = it.rateKind.ifBlank { "flat" },
                        unitPrice = (it.unitPrice ?: 0).toString(),
                        billingUnit = it.unit.ifBlank { "kwh" }
                    )
                }.orEmpty()
            }
            PolicySettingBottomSheetHelper.showRatePoliciesSheet(
                context = this,
                initialRates = initialRates,
                canInheritBuilding = false
            ) { rates ->
                viewModel.saveBuildingRatePolicies(buildingId, rates)
            }
        }

        binding.rowBuildingBilling.setOnClickListener {
            PolicySettingBottomSheetHelper.showBillingSettingsSheet(
                context = this,
                currentSetting = viewModel.billingSettingState.value,
                canInheritBuilding = false
            ) { dueDay, remindDay, botEnabled ->
                viewModel.saveBuildingBillingSetting(buildingId, dueDay, remindDay, botEnabled)
            }
        }

        binding.btnEditBuilding.setOnClickListener {
            showEditBuildingBottomSheet()
        }
        binding.btnPendingEdit.setOnClickListener {
            showEditBuildingBottomSheet()
        }

        binding.btnDeleteBuilding.setOnClickListener {
            showDeleteConfirmDialog()
        }
        binding.btnPendingDelete.setOnClickListener {
            showDeleteConfirmDialog()
        }

        binding.rowOwnershipDocs.setOnClickListener {
            showOwnershipDocsBottomSheet()
        }
        binding.btnPendingUploadDoc.setOnClickListener {
            pickOwnershipDocLauncher.launch("image/*")
        }

        binding.btnAddRoomInBuilding.setOnClickListener {
            val detail = currentDetail
            if (detail != null && !detail.status.equals("approved", ignoreCase = true)) {
                showMessage("Tòa nhà cần được phê duyệt trước khi thêm phòng mới.")
                return@setOnClickListener
            }
            val intent = CreateRoomActivity.newIntent(this, buildingId)
            createRoomLauncher.launch(intent)
        }

        viewModel.loadBuildingDetail(buildingId)
    }

    private fun setupRoomsSection() {
        roomAdapter = LandlordRoomAdapter(
            onRoomClick = { room ->
                val intent = LandlordRoomDetailActivity.newIntent(this, room.id)
                roomDetailLauncher.launch(intent)
            },
            onMarkReadyClick = { room ->
                hasMutated = true
                roomViewModel.markRoomReady(room.id)
            }
        )

        binding.rvBuildingRooms.apply {
            layoutManager = LinearLayoutManager(this@BuildingDetailActivity)
            adapter = roomAdapter
        }

        binding.chipGroupBuildingRoomStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedRoomStatus = when {
                checkedIds.contains(R.id.chipBldRoomAvailable) -> "available"
                checkedIds.contains(R.id.chipBldRoomOccupied) -> "occupied"
                checkedIds.contains(R.id.chipBldRoomMaintenance) -> "maintenance"
                else -> null
            }
            roomViewModel.loadRooms(buildingId = buildingId, status = selectedRoomStatus)
        }
    }

    override fun observeData() {
        contextChatViewModel.events.collectWhenStarted { event ->
            when (event) {
                is ContextChatEvent.Open -> startActivity(
                    Intent(this, LandlordChatDetailActivity::class.java)
                        .putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_ID, event.conversationId)
                        .putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_TITLE, event.title)
                        .putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_KIND, event.kind)
                )
                is ContextChatEvent.Error -> showError(event.message)
            }
        }

        viewModel.buildingDetailState.collectWhenStarted { state ->
            binding.swipeRefresh.isRefreshing = false
            when (state) {
                is BuildingDetailUiState.Loading -> {
                    binding.detailProgressBar.visibility = View.VISIBLE
                }
                is BuildingDetailUiState.Success -> {
                    binding.detailProgressBar.visibility = View.GONE
                    currentDetail = state.building
                    bindBuildingDetail(state.building)
                }
                is BuildingDetailUiState.Error -> {
                    binding.detailProgressBar.visibility = View.GONE
                    showError(state.message)
                }
                is BuildingDetailUiState.Idle -> {
                    binding.detailProgressBar.visibility = View.GONE
                }
            }
        }

        viewModel.ratePolicyState.collectWhenStarted { policy ->
            val rates = policy?.rates.orEmpty()
            bindBuildingRatesSection(rates)
        }

        viewModel.billingSettingState.collectWhenStarted { setting ->
            bindBuildingBillingSection(setting)
        }

        viewModel.actionState.collectWhenStarted { state ->
            when (state) {
                is BuildingActionUiState.Loading -> {
                    if (editBuildingDialog?.isShowing == true) {
                        editBuildingErrorView?.visibility = View.GONE
                        editBuildingSaveBtn?.isEnabled = false
                        editBuildingSaveBtn?.text = "Đang lưu..."
                    } else {
                        binding.detailProgressBar.visibility = View.VISIBLE
                    }
                }
                is BuildingActionUiState.Success -> {
                    binding.detailProgressBar.visibility = View.GONE
                    editBuildingSaveBtn?.text = "Lưu thay đổi"
                    editBuildingDialog?.dismiss()
                    hasMutated = true
                    setResult(RESULT_OK)
                    showSuccess(state.message)
                    viewModel.resetActionState()
                    if (state.message.contains("Xóa")) {
                        finish()
                    }
                }
                is BuildingActionUiState.Error -> {
                    binding.detailProgressBar.visibility = View.GONE
                    if (editBuildingDialog?.isShowing == true) {
                        editBuildingSaveBtn?.text = "Lưu thay đổi"
                        editBuildingSaveBtn?.isEnabled = false
                        editBuildingErrorView?.text = state.message
                        editBuildingErrorView?.visibility = View.VISIBLE
                    } else {
                        showError(state.message)
                    }
                    viewModel.resetActionState()
                }
                is BuildingActionUiState.Idle -> {
                    binding.detailProgressBar.visibility = View.GONE
                }
            }
        }

        roomViewModel.roomListState.collectWhenStarted { state ->
            when (state) {
                is RoomListUiState.Loading -> Unit
                is RoomListUiState.Success -> {
                    allBuildingRooms = state.rooms
                    if (state.rooms.isNotEmpty() && currentDetail?.status.equals("approved", ignoreCase = true)) {
                        binding.layoutBuildingStatusBanner.visibility = View.GONE
                    }
                    rebuildFloorChips(state.rooms)
                    applyFloorFilter()
                }
                is RoomListUiState.Error -> {
                    binding.tvEmptyBuildingRooms.visibility = View.VISIBLE
                    binding.tvEmptyBuildingRooms.text = state.message
                }
            }
        }

        roomViewModel.actionState.collectWhenStarted { state ->
            when (state) {
                is RoomActionUiState.Loading -> {
                    binding.detailProgressBar.visibility = View.VISIBLE
                }
                is RoomActionUiState.Success -> {
                    binding.detailProgressBar.visibility = View.GONE
                    showSuccess(state.message)
                    roomViewModel.resetActionState()
                    viewModel.loadBuildingDetail(buildingId)
                    roomViewModel.loadRooms(buildingId = buildingId, status = selectedRoomStatus)
                }
                is RoomActionUiState.Error -> {
                    binding.detailProgressBar.visibility = View.GONE
                    showError(state.message)
                    roomViewModel.resetActionState()
                }
                is RoomActionUiState.Idle -> Unit
            }
        }
    }

    private fun rebuildFloorChips(rooms: List<RoomMyListResponseDto>) {
        val floors = rooms.mapNotNull { it.floorNumber }.filter { it > 0 }.distinct().sorted()
        if (floors.isEmpty()) {
            binding.scrollBuildingRoomFloors.visibility = View.GONE
            selectedFloorFilter = null
            return
        }
        if (selectedFloorFilter != null && !floors.contains(selectedFloorFilter)) {
            selectedFloorFilter = null
        }

        binding.scrollBuildingRoomFloors.visibility = View.VISIBLE
        binding.chipGroupBuildingRoomFloor.setOnCheckedStateChangeListener(null)
        binding.chipGroupBuildingRoomFloor.removeAllViews()

        val density = resources.displayMetrics.density
        val buildCompactChip: (String, Boolean) -> Chip = { label, checked ->
            Chip(this).apply {
                id = View.generateViewId()
                text = label
                isCheckable = true
                isChecked = checked
                isChipIconVisible = false
                chipMinHeight = 32f * density
                chipCornerRadius = 16f * density
                setEnsureMinTouchTargetSize(false)
                textSize = 12f
            }
        }

        val allChip = buildCompactChip("Tất cả tầng", selectedFloorFilter == null)
        binding.chipGroupBuildingRoomFloor.addView(allChip)

        val floorIdMap = mutableMapOf<Int, Int>()
        for (floor in floors) {
            val chip = buildCompactChip("Tầng $floor", selectedFloorFilter == floor)
            floorIdMap[chip.id] = floor
            binding.chipGroupBuildingRoomFloor.addView(chip)
        }

        binding.chipGroupBuildingRoomFloor.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            selectedFloorFilter = if (checkedId != null) floorIdMap[checkedId] else null
            applyFloorFilter()
        }
    }

    private fun applyFloorFilter() {
        val filtered = if (selectedFloorFilter == null) {
            allBuildingRooms
        } else {
            allBuildingRooms.filter { it.floorNumber == selectedFloorFilter }
        }
        roomAdapter.submitList(filtered)
        binding.tvEmptyBuildingRooms.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.tvBuildingRoomsSubtitle.text = "${filtered.size} phòng được hiển thị"
    }

    private fun bindBuildingDetail(building: BuildingMyDetailResponseDto) {
        binding.tvDetailName.text = building.name

        val fullAddr = buildString {
            append(building.address)
            if (building.ward.isNotBlank()) append(", ${building.ward}")
            if (building.province.isNotBlank()) append(", ${building.province}")
        }
        binding.tvDetailFullAddress.text = fullAddr

        val status = building.status.lowercase()
        val isApproved = status == "approved"
        val isRejected = status == "rejected"
        val isPending = !isApproved && !isRejected

        val surfaceColor = ContextCompat.getColor(this, CoreUiR.color.rentify_surface)
        binding.swipeRefresh.setBackgroundColor(surfaceColor)
        binding.scrollDetailContent.setBackgroundColor(surfaceColor)

        if (isPending) {
            binding.layoutPendingDetailContainer.visibility = View.VISIBLE
            binding.layoutPendingFooter.visibility = View.VISIBLE
            binding.layoutApprovedDetailContainer.visibility = View.GONE
            bindPendingDetail(building, fullAddr)
            return
        }

        binding.layoutPendingDetailContainer.visibility = View.GONE
        binding.layoutPendingFooter.visibility = View.GONE
        binding.layoutApprovedDetailContainer.visibility = View.VISIBLE

        if (isApproved && !hasLoadedApprovedResources) {
            hasLoadedApprovedResources = true
            viewModel.loadBuildingPoliciesAndSettings(buildingId)
            roomViewModel.loadRooms(buildingId = buildingId, status = selectedRoomStatus)
        }

        val floorsCount = building.totalFloors ?: 1
        val totalRooms = if (building.totalRooms > 0) building.totalRooms else allBuildingRooms.size
        val createdDate = if (building.createdAt.length >= 10) building.createdAt.substring(0, 10) else building.createdAt
        binding.tvDetailSubMeta.text = if (isApproved) {
            listOfNotNull(
                "$floorsCount tầng lầu",
                "$totalRooms phòng độc lập",
                createdDate.takeIf { it.isNotBlank() }?.let { "Khởi tạo: $it" }
            ).joinToString(" • ")
        } else {
            createdDate.takeIf { it.isNotBlank() }?.let { "Ngày gửi hồ sơ: $it" }.orEmpty()
        }
        binding.tvDetailSubMeta.visibility = if (binding.tvDetailSubMeta.text.isNullOrBlank()) View.GONE else View.VISIBLE

        val approvedVis = if (isApproved) View.VISIBLE else View.GONE
        binding.layoutOccupancySection.visibility = approvedVis
        binding.rowBuildingRates.visibility = approvedVis
        binding.dividerBuildingRates.visibility = approvedVis
        binding.rowBuildingBilling.visibility = approvedVis
        binding.dividerBuildingBilling.visibility = approvedVis
        binding.rowBuildingVietQr.visibility = approvedVis
        binding.dividerBuildingVietQr.visibility = approvedVis
        binding.cardBuildingRooms.visibility = approvedVis
        binding.btnOpenBuildingChat.visibility = approvedVis

        binding.tvDetailOccupiedRooms.text = "${building.occupiedRooms} / $totalRooms phòng đang thuê"
        binding.tvDetailTotalFloors.text = "Số tầng: $floorsCount"
        binding.tvDetailOccupancyRate.text = building.occupancyRate

        val rateNumeric = building.occupancyRate.replace("%", "").trim().toDoubleOrNull()?.roundToInt() ?: 0
        binding.pbOccupancy.progress = rateNumeric.coerceIn(0, 100)

        val (badgeText, textColor, bgColor) = when (status) {
            "approved" -> Triple("Đã duyệt", StatusPalette.successText(this@BuildingDetailActivity), StatusPalette.successBg(this@BuildingDetailActivity))
            "rejected" -> Triple("Bị từ chối", StatusPalette.dangerText(this@BuildingDetailActivity), StatusPalette.dangerBg(this@BuildingDetailActivity))
            else -> Triple("Chờ duyệt", StatusPalette.warningText(this@BuildingDetailActivity), StatusPalette.warningBg(this@BuildingDetailActivity))
        }

        binding.tvDetailStatusBadge.text = badgeText
        binding.tvDetailStatusBadge.setTextColor(textColor)
        binding.tvDetailStatusBadge.background = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = 16f
        }

        if (isRejected && !building.reviewNote.isNullOrBlank()) {
            binding.layoutDetailReviewNote.visibility = View.VISIBLE
            binding.tvDetailReviewNote.text = building.reviewNote
            binding.layoutDetailReviewNote.background = GradientDrawable().apply {
                setColor(StatusPalette.dangerBg(this@BuildingDetailActivity))
                cornerRadius = 12f
            }
        } else {
            binding.layoutDetailReviewNote.visibility = View.GONE
        }

        when {
            isPending -> {
                binding.layoutBuildingStatusBanner.visibility = View.VISIBLE
                binding.tvBuildingStatusBanner.text =
                    "Hồ sơ đang chờ Admin xác minh. Sau khi được duyệt, bạn có thể thiết lập biểu giá và thêm phòng."
                binding.tvBuildingStatusBanner.setTextColor(StatusPalette.warningText(this@BuildingDetailActivity))
                binding.layoutBuildingStatusBanner.background = GradientDrawable().apply {
                    setColor(StatusPalette.warningBg(this@BuildingDetailActivity))
                    cornerRadius = 12f
                }
            }
            isApproved && totalRooms == 0 -> {
                binding.layoutBuildingStatusBanner.visibility = View.VISIBLE
                binding.tvBuildingStatusBanner.text =
                    "Tòa nhà đã được duyệt. Hãy thiết lập biểu giá dịch vụ và thêm phòng trọ để bắt đầu vận hành."
                binding.tvBuildingStatusBanner.setTextColor(
                    ContextCompat.getColor(this@BuildingDetailActivity, CoreUiR.color.rentify_primary)
                )
                binding.layoutBuildingStatusBanner.background = GradientDrawable().apply {
                    setColor(android.graphics.Color.parseColor("#EFF6FF"))
                    cornerRadius = 12f
                }
            }
            else -> {
                binding.layoutBuildingStatusBanner.visibility = View.GONE
            }
        }

        // Building Amenities
        val am = building.amenities
        val amenityNames = mutableListOf<String>()
        if (am?.elevator == true) amenityNames.add("Thang máy")
        if (am?.parking == true) amenityNames.add("Chỗ để xe")
        if (am?.securityCamera == true) amenityNames.add("Camera an ninh")
        if (am?.fingerprintLock == true) amenityNames.add("Khóa vân tay")

        binding.tvBuildingAmenitiesList.text = if (amenityNames.isEmpty()) {
            "Chưa thiết lập tiện ích"
        } else {
            amenityNames.joinToString(" • ")
        }

        // Ownership Documents
        bindOwnershipCertificates(building.ownershipCertificateUrls)

        // Fallback RatePolicies if ratePolicyState not yet populated
        if (viewModel.ratePolicyState.value == null) {
            val mappedRates = building.ratePolicies.map {
                RateItemDto(
                    type = it.category.ifBlank { "other" },
                    name = it.name.ifBlank { "Dịch vụ" },
                    rateKind = it.rateKind.ifBlank { "flat" },
                    unitPrice = (it.unitPrice ?: 0).toString(),
                    billingUnit = it.unit.ifBlank { "kwh" }
                )
            }
            bindBuildingRatesSection(mappedRates)
        }

        // VietQR
        if (building.vietQrConfigured) {
            binding.tvVietQrStatus.text = "Đã cấu hình tài khoản nhận tiền"
            binding.tvVietQrStatus.setTextColor(StatusPalette.successText(this@BuildingDetailActivity))
        } else {
            binding.tvVietQrStatus.text = "Chưa cấu hình tài khoản nhận tiền"
            binding.tvVietQrStatus.setTextColor(StatusPalette.secondaryText(this@BuildingDetailActivity))
        }
    }

    private fun bindBuildingRatesSection(rates: List<RateItemDto>) {
        val hasElectricity = rates.any { it.type.equals("electricity", ignoreCase = true) }
        val hasWater = rates.any { it.type.equals("water", ignoreCase = true) }

        if (rates.isEmpty() || !hasElectricity || !hasWater) {
            binding.tvBuildingRatesSummary.text = "Chưa đủ đơn giá điện/nước • Chạm để thiết lập"
            binding.tvBuildingRatesSummary.setTextColor(
                ContextCompat.getColor(this, CoreUiR.color.rentify_warning_text)
            )
        } else {
            binding.tvBuildingRatesSummary.text = rates.joinToString(" • ") {
                PolicySettingBottomSheetHelper.formatRateSummary(it)
            }
            binding.tvBuildingRatesSummary.setTextColor(
                ContextCompat.getColor(this, CoreUiR.color.rentify_text_secondary)
            )
        }
    }

    private fun bindBuildingBillingSection(setting: BillingSettingResponseDto?) {
        val dueDay = setting?.paymentDueDay ?: 5
        val remindDay = setting?.remindDay
        val botOn = setting?.botEnabled ?: true
        val remindText = if (remindDay != null) "Nhắc ngày $remindDay" else "Không nhắc"
        val botText = if (botOn) "Bot đang bật" else "Bot đang tắt"
        binding.tvBuildingBillingSummary.text = "Ngày thu: $dueDay hàng tháng • $remindText • $botText"
    }

    private fun bindOwnershipCertificates(urls: List<String>) {
        binding.tvOwnershipDocsCount.text = "${urls.size} tệp đính kèm"
    }

    private fun showOwnershipDocsBottomSheet() {
        val urls = currentDetail?.ownershipCertificateUrls.orEmpty()
        val dialog = BottomSheetDialog(this)
        val density = resources.displayMetrics.density
        val pad = (20f * density).roundToInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val tvTitle = TextView(this).apply {
            text = "Hồ sơ giấy tờ sở hữu"
            setTextColor(ContextCompat.getColor(this@BuildingDetailActivity, CoreUiR.color.rentify_text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = ResourcesCompat.getFont(this@BuildingDetailActivity, CoreUiR.font.be_vietnam_pro_semibold)
        }

        val tvCount = TextView(this).apply {
            text = "${urls.size} tệp đính kèm"
            setTextColor(ContextCompat.getColor(this@BuildingDetailActivity, CoreUiR.color.rentify_text_muted))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = ResourcesCompat.getFont(this@BuildingDetailActivity, CoreUiR.font.be_vietnam_pro)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2f * density).roundToInt() }
        }

        val docsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14f * density).roundToInt() }
        }
        renderOwnershipDocRows(docsContainer, urls)

        val btnUpload = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Đăng ảnh minh chứng"
            setTextColor(ContextCompat.getColor(this@BuildingDetailActivity, CoreUiR.color.rentify_primary))
            strokeColor = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(this@BuildingDetailActivity, CoreUiR.color.rentify_primary)
            )
            strokeWidth = (1f * density).roundToInt()
            cornerRadius = (23f * density).roundToInt()
            typeface = ResourcesCompat.getFont(this@BuildingDetailActivity, CoreUiR.font.be_vietnam_pro_semibold)
            textSize = 13f
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (46f * density).roundToInt()
            ).apply { topMargin = (14f * density).roundToInt() }
            setOnClickListener {
                dialog.dismiss()
                pickOwnershipDocLauncher.launch("image/*")
            }
        }

        root.addView(tvTitle)
        root.addView(tvCount)
        root.addView(docsContainer)
        root.addView(btnUpload)
        dialog.setContentView(root)
        dialog.show()
    }

    private fun bindPendingDetail(building: BuildingMyDetailResponseDto, fullAddr: String) {
        binding.tvPendingBuildingName.text = building.name
        binding.tvPendingAddress.text = fullAddr.ifBlank { "---" }

        val rawDate = if (building.createdAt.length >= 10) building.createdAt.substring(0, 10) else building.createdAt
        val parts = rawDate.split("-")
        binding.tvPendingCreatedAt.text = if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else rawDate.ifBlank { "---" }

        binding.tvPendingStatus.text = "Chờ duyệt"
        binding.tvPendingStatus.setTextColor(StatusPalette.warningText(this))

        binding.tvPendingBanner.setTextColor(StatusPalette.warningText(this))
        binding.layoutPendingBanner.background = GradientDrawable().apply {
            setColor(StatusPalette.warningBg(this@BuildingDetailActivity))
            cornerRadius = 12f * resources.displayMetrics.density
        }

        bindPendingOwnershipDocs(building.ownershipCertificateUrls)
    }

    private fun bindPendingOwnershipDocs(urls: List<String>) {
        binding.tvPendingDocsCount.text = "${urls.size} tệp đính kèm"
        renderOwnershipDocRows(binding.layoutPendingDocsList, urls)
    }

    private fun renderOwnershipDocRows(container: LinearLayout, urls: List<String>) {
        container.removeAllViews()
        if (urls.isEmpty()) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE

        val density = resources.displayMetrics.density
        val gatewayOrigin = NetworkConfig.DEFAULT_BASE_URL.substringBefore("/api/")
        val authToken = runBlocking { TokenDataStore(applicationContext).accessToken.first() }
        val padPx = (12f * density).roundToInt()
        val thumbSizePx = (48f * density).roundToInt()
        val thumbMarginPx = (12f * density).roundToInt()
        val strokeColor = android.graphics.Color.parseColor("#E2E8F0")
        val cardBgColor = android.graphics.Color.parseColor("#F8FAFC")
        val textColor = ContextCompat.getColor(this, CoreUiR.color.rentify_text_primary)
        val mutedColor = ContextCompat.getColor(this, CoreUiR.color.rentify_text_muted)
        val fontRegular = ResourcesCompat.getFont(this, CoreUiR.font.be_vietnam_pro)
        val fontMedium = ResourcesCompat.getFont(this, CoreUiR.font.be_vietnam_pro_medium)

        urls.forEachIndexed { index, rawUrl ->
            val resolvedUrl = when {
                rawUrl.startsWith("http", ignoreCase = true) -> rawUrl
                rawUrl.contains("/") -> "$gatewayOrigin/${rawUrl.trimStart('/')}"
                else -> "${NetworkConfig.DEFAULT_BASE_URL}media/$rawUrl"
            }
            val fileName = resolvedUrl.substringBefore("?").substringAfterLast("/").ifBlank { "Tệp ${index + 1}" }
            val isPdf = fileName.endsWith(".pdf", ignoreCase = true)

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(padPx, padPx, padPx, padPx)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (index < urls.lastIndex) bottomMargin = (8f * density).roundToInt()
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(cardBgColor)
                    setStroke((1f * density).roundToInt(), strokeColor)
                    cornerRadius = 12f * density
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resolvedUrl)))
                    }
                }
            }

            val previewView: View = if (isPdf) {
                TextView(this).apply {
                    text = "PDF"
                    textSize = 11f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    gravity = android.view.Gravity.CENTER
                    setTextColor(android.graphics.Color.parseColor("#DC2626"))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 8f * density
                        setColor(android.graphics.Color.parseColor("#FEF2F2"))
                        setStroke((1f * density).roundToInt(), android.graphics.Color.parseColor("#FECACA"))
                    }
                    layoutParams = LinearLayout.LayoutParams(thumbSizePx, thumbSizePx).apply {
                        marginEnd = thumbMarginPx
                    }
                }
            } else {
                ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    clipToOutline = true
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 8f * density
                        setColor(strokeColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(thumbSizePx, thumbSizePx).apply {
                        marginEnd = thumbMarginPx
                    }
                    load(resolvedUrl) {
                        crossfade(true)
                        if (!authToken.isNullOrBlank()) {
                            addHeader("Authorization", "Bearer $authToken")
                        }
                        placeholder(CoreUiR.drawable.ic_file_text)
                        error(CoreUiR.drawable.ic_file_text)
                    }
                }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvName = TextView(this).apply {
                text = fileName
                textSize = 13f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                setTextColor(textColor)
                typeface = fontMedium
            }

            val tvSub = TextView(this).apply {
                text = if (isPdf) "Tài liệu PDF" else "Hình ảnh"
                textSize = 11f
                setTextColor(mutedColor)
                typeface = fontRegular
            }

            textCol.addView(tvName)
            textCol.addView(tvSub)
            card.addView(previewView)
            card.addView(textCol)
            container.addView(card)
        }
    }

    private fun showVietQrConfigBottomSheet() {
        val dialog = BottomSheetDialog(this)
        val sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_vietqr_config, null)
        dialog.setContentView(sheetView)

        val etBankCode = sheetView.findViewById<RentifyTextField>(R.id.etBankCode)
        val etBankName = sheetView.findViewById<RentifyTextField>(R.id.etBankName)
        val etAccountNumber = sheetView.findViewById<RentifyTextField>(R.id.etAccountNumber)
        val etAccountHolderName = sheetView.findViewById<RentifyTextField>(R.id.etAccountHolderName)
        val etBranch = sheetView.findViewById<RentifyTextField>(R.id.etBranch)
        val btnSave = sheetView.findViewById<Button>(R.id.btnSaveVietQr)
        val pbLoading = sheetView.findViewById<ProgressBar>(R.id.pbVietQrLoading)

        btnSave.setOnClickListener {
            val bankCode = etBankCode.text.trim()
            val bankName = etBankName.text.trim()
            val accountNumber = etAccountNumber.text.trim()
            val accountHolderName = etAccountHolderName.text.trim().uppercase()
            val branch = etBranch.text.trim()

            if (bankCode.isEmpty() || bankName.isEmpty() || accountNumber.isEmpty() || accountHolderName.isEmpty()) {
                dialog.showMessage("Vui lòng điền đủ các trường bắt buộc (*)")
                return@setOnClickListener
            }

            btnSave.isEnabled = false
            pbLoading.visibility = View.VISIBLE

            viewModel.configureVietQr(
                buildingId = buildingId,
                bankCode = bankCode,
                bankName = bankName,
                accountNumber = accountNumber,
                accountHolderName = accountHolderName,
                branch = branch
            )
            dialog.dismiss()
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
    }

    private fun showEditBuildingBottomSheet() {
        val current = currentDetail ?: return
        val dialog = BottomSheetDialog(this)
        val sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_edit_building, null)
        dialog.setContentView(sheetView)

        val tvAreaFixed = sheetView.findViewById<TextView>(R.id.tvEditAreaFixed)
        val etName = sheetView.findViewById<android.widget.EditText>(R.id.etEditBuildingName)
        val etAddress = sheetView.findViewById<android.widget.EditText>(R.id.etEditBuildingAddress)
        val tvError = sheetView.findViewById<TextView>(R.id.tvEditBuildingError)
        val btnCancel = sheetView.findViewById<MaterialButton>(R.id.btnCancelEditBuilding)
        val btnSave = sheetView.findViewById<MaterialButton>(R.id.btnSaveEditBuilding)

        editBuildingDialog = dialog
        editBuildingErrorView = tvError
        editBuildingSaveBtn = btnSave

        dialog.setOnDismissListener {
            editBuildingDialog = null
            editBuildingErrorView = null
            editBuildingSaveBtn = null
        }

        val areaText = listOf(current.ward, current.province)
            .filter { it.isNotBlank() }
            .joinToString(", ")
        tvAreaFixed.visibility = if (areaText.isNotEmpty()) View.VISIBLE else View.GONE
        tvAreaFixed.text = areaText
        etName.setText(current.name)
        etAddress.setText(current.address)

        val isApproved = current.status.equals("approved", ignoreCase = true)
        if (isApproved) {
            etAddress.isEnabled = false
            etAddress.alpha = 0.6f
        }

        fun clearErrorAndEnableSave() {
            tvError.visibility = View.GONE
            btnSave.isEnabled = true
        }
        etName.doAfterTextChanged { clearErrorAndEnableSave() }
        etAddress.doAfterTextChanged { clearErrorAndEnableSave() }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val newName = etName.text?.toString()?.trim().orEmpty()
            val newAddress = etAddress.text?.toString()?.trim().orEmpty()

            if (newName.isEmpty()) {
                etName.error = "Vui lòng nhập tên tòa nhà"
                return@setOnClickListener
            }
            etName.error = null

            if (!isApproved && newAddress.isEmpty()) {
                etAddress.error = "Vui lòng nhập địa chỉ"
                return@setOnClickListener
            }
            etAddress.error = null

            if (newName == current.name && (isApproved || newAddress == current.address)) {
                dialog.dismiss()
                return@setOnClickListener
            }

            viewModel.updateBuilding(
                buildingId = buildingId,
                name = newName,
                address = if (isApproved) null else newAddress
            )
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
    }

    private fun showDeleteConfirmDialog() {
        AlertDialog.Builder(this)
            .setTitle("Xác nhận xóa tòa nhà")
            .setMessage("Bạn có chắc chắn muốn xóa tòa nhà này không? Hành động này không thể hoàn tác.")
            .setPositiveButton("Xóa") { _, _ ->
                viewModel.deleteBuilding(buildingId)
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun uploadSelectedOwnershipDoc(uri: Uri) {
        try {
            val contentType = contentResolver.getType(uri) ?: "image/jpeg"
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null || bytes.isEmpty()) {
                showError("Không thể đọc tệp ảnh minh chứng")
                return
            }
            val ext = when {
                contentType.contains("png") -> "png"
                contentType.contains("webp") -> "webp"
                else -> "jpg"
            }
            val fileName = "ownership_${buildingId.take(6)}_${System.currentTimeMillis()}.$ext"
            viewModel.uploadOwnershipProof(buildingId, bytes, fileName, contentType)
        } catch (e: Exception) {
            showError("Lỗi đọc tệp: ${e.message}")
        }
    }

    companion object {
        const val EXTRA_BUILDING_ID = "extra_building_id"

        fun newIntent(context: Context, buildingId: String): Intent {
            return Intent(context, BuildingDetailActivity::class.java).apply {
                putExtra(EXTRA_BUILDING_ID, buildingId)
            }
        }
    }
}
