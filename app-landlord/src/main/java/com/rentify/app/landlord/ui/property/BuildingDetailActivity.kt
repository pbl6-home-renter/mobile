package com.rentify.app.landlord.ui.property

import com.rentify.app.core.ui.component.RentifyTextField
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.util.AddressFormatter
import com.rentify.app.core.ui.util.RentifyDropdownHelper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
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
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountDto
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

    private var buildingId: String = ""
    private var currentDetail: BuildingMyDetailResponseDto? = null
    private var hasMutated: Boolean = false
    private var hasLoadedApprovedResources: Boolean = false
    private var hasConfiguredBasicRates: Boolean = false
    private var editBuildingDialog: BottomSheetDialog? = null
    private var editBuildingErrorView: TextView? = null
    private var editBuildingSaveBtn: MaterialButton? = null

    private val createRoomLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            hasMutated = true
            setResult(RESULT_OK)
            viewModel.loadBuildingDetail(buildingId)
        }
    }

    private val roomsOverviewLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            hasMutated = true
            setResult(RESULT_OK)
            viewModel.loadBuildingDetail(buildingId)
        }
    }

    private val ratePolicyLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val parsed = RatePolicyActivity.parseResult(result.data) ?: return@registerForActivityResult
        if (parsed is RatePolicyActivity.Result.Save) {
            viewModel.saveBuildingRatePolicies(buildingId, parsed.rates)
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

        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadBuildingDetail(buildingId)
            if (currentDetail?.status.equals("approved", ignoreCase = true)) {
                viewModel.loadBuildingPoliciesAndSettings(buildingId)
            }
        }

        binding.rowBuildingVietQr.setOnSingleClickListener {
            showVietQrConfigBottomSheet()
        }

        binding.rowBuildingRates.setOnSingleClickListener {
            val activeRates = viewModel.ratePolicyState.value?.rates.orEmpty()
            val initialRates = if (activeRates.isNotEmpty()) {
                activeRates
            } else {
                currentDetail?.ratePolicies?.map {
                    RateItemDto(
                        type = it.category.ifBlank { "other" },
                        name = it.name.ifBlank { "Dịch vụ" },
                        rateKind = it.rateKind.ifBlank { "flat" },
                        unitPrice = it.unitPrice?.toString(),
                        billingUnit = it.unit.ifBlank { "kwh" }
                    )
                }.orEmpty()
            }
            ratePolicyLauncher.launch(
                RatePolicyActivity.newIntent(
                    context = this,
                    title = "Thiết lập dịch vụ",
                    subtitle = "Thiết lập giá điện, nước và dịch vụ tự động áp dụng cho các phòng mới.",
                    initialRates = initialRates,
                    canInheritBuilding = false
                )
            )
        }

        binding.rowBuildingBilling.setOnSingleClickListener {
            PolicySettingBottomSheetHelper.showBillingSettingsSheet(
                context = this,
                currentSetting = viewModel.billingSettingState.value,
                canInheritBuilding = false
            ) { dueDay, remindDay, botEnabled ->
                viewModel.saveBuildingBillingSetting(buildingId, dueDay, remindDay, botEnabled)
            }
        }

        binding.btnPendingEdit.setOnSingleClickListener {
            showEditBuildingBottomSheet()
        }

        binding.btnDeleteBuilding.setOnSingleClickListener {
            showDeleteConfirmDialog()
        }
        binding.btnPendingDelete.setOnSingleClickListener {
            showDeleteConfirmDialog()
        }

        binding.rowOwnershipDocs.setOnSingleClickListener {
            showOwnershipDocsBottomSheet()
        }
        binding.btnPendingUploadDoc.setOnSingleClickListener {
            pickOwnershipDocLauncher.launch("image/*")
        }

        binding.btnOpenRoomsOverview.setOnSingleClickListener {
            val detail = currentDetail
            val intent = BuildingRoomsOverviewActivity.newIntent(
                context = this,
                buildingId = buildingId,
                buildingName = detail?.name.orEmpty()
            )
            roomsOverviewLauncher.launch(intent)
        }

        binding.btnSetupRates.setOnSingleClickListener { binding.rowBuildingRates.performClick() }
        binding.btnSetupAddRoom.setOnSingleClickListener {
            createRoomLauncher.launch(CreateRoomActivity.newIntent(this, buildingId))
        }
        binding.rowSetupVietQr.setOnSingleClickListener { binding.rowBuildingVietQr.performClick() }
        binding.rowSetupBilling.setOnSingleClickListener { binding.rowBuildingBilling.performClick() }
        binding.rowSetupDocs.setOnSingleClickListener { showOwnershipDocsBottomSheet() }
        binding.btnSetupComplete.setOnSingleClickListener { completeBuildingSetup() }
        binding.btnSetupDeleteBuilding.setOnSingleClickListener { showDeleteConfirmDialog() }

        viewModel.loadBuildingDetail(buildingId)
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

        viewModel.receivingAccountState.collectWhenStarted { account ->
            bindReceivingAccountStatus(account)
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
                        BuildingSetupPrefs.markSetupCompleted(buildingId)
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
    }

    private fun bindBuildingDetail(building: BuildingMyDetailResponseDto) {
        binding.tvDetailName.text = building.name

        val fullAddr = buildString {
            append(building.address)
            if (building.ward.isNotBlank()) append(", ${building.ward}")
            if (building.province.isNotBlank()) append(", ${building.province}")
        }
        binding.tvDetailFullAddress.text = AddressFormatter.formatCompactAddress(
            address = building.address,
            ward = building.ward,
            province = building.province
        )
        val rawCreatedDate = if (building.createdAt.length >= 10) building.createdAt.substring(0, 10) else building.createdAt
        val createdParts = rawCreatedDate.split("-")
        val formattedCreatedDate = if (createdParts.size == 3) {
            "${createdParts[2]}/${createdParts[1]}/${createdParts[0]}"
        } else {
            rawCreatedDate
        }
        if (formattedCreatedDate.isNotBlank()) {
            binding.layoutDetailCreatedAt.visibility = View.VISIBLE
            binding.tvDetailCreatedAt.text = "Ngày tạo: $formattedCreatedDate"
        } else {
            binding.layoutDetailCreatedAt.visibility = View.GONE
        }

        val status = building.status.lowercase()
        val isApproved = status == "approved"
        val isRejected = status == "rejected"
        val isPending = !isApproved && !isRejected

        val surfaceColor = ContextCompat.getColor(this, CoreUiR.color.rentify_surface)
        binding.swipeRefresh.setBackgroundColor(surfaceColor)
        binding.scrollDetailContent.setBackgroundColor(surfaceColor)

        if (isPending || isRejected) {
            binding.toolbar.title = "Chi tiết Tòa nhà"
            binding.layoutPendingDetailContainer.visibility = View.VISIBLE
            binding.layoutPendingFooter.visibility = View.VISIBLE
            binding.layoutSetupContainer.visibility = View.GONE
            binding.layoutApprovedDetailContainer.visibility = View.GONE
            bindPendingDetail(building, fullAddr)
            return
        }

        if (isApproved && !hasLoadedApprovedResources) {
            hasLoadedApprovedResources = true
            viewModel.loadBuildingPoliciesAndSettings(buildingId)
        }

        val am = building.amenities
        val amenityNames = mutableListOf<String>()
        if (am?.elevator == true) amenityNames.add("Thang máy")
        if (am?.parking == true) amenityNames.add("Chỗ để xe")
        if (am?.securityCamera == true) amenityNames.add("Camera an ninh")
        if (am?.fingerprintLock == true) amenityNames.add("Khóa vân tay")
        val amenitiesSummary = if (amenityNames.isEmpty()) {
            "Chưa thiết lập tiện ích"
        } else {
            amenityNames.joinToString(", ")
        }

        val isNeedSetup = BuildingSetupPrefs.isNeedSetup(building.id, building.status, building.totalRooms)
        if (isNeedSetup) {
            binding.toolbar.title = "Thiết lập tòa nhà"
            binding.layoutPendingDetailContainer.visibility = View.GONE
            binding.layoutPendingFooter.visibility = View.GONE
            binding.layoutApprovedDetailContainer.visibility = View.GONE
            binding.layoutSetupContainer.visibility = View.VISIBLE

            binding.tvSetupBuildingName.text = building.name
            binding.tvSetupBuildingAddress.text = AddressFormatter.formatCompactAddress(
                address = building.address,
                ward = building.ward,
                province = building.province
            )
            if (formattedCreatedDate.isNotBlank()) {
                binding.layoutSetupCreatedAt.visibility = View.VISIBLE
                binding.tvSetupBuildingCreatedAt.text = "Ngày tạo: $formattedCreatedDate"
            } else {
                binding.layoutSetupCreatedAt.visibility = View.GONE
            }

            binding.tvBuildingAmenitiesList.text = amenitiesSummary

            bindSetupRoomsCard(building.totalRooms)
            if (viewModel.ratePolicyState.value == null) {
                val mappedRates = building.ratePolicies.map {
                    RateItemDto(
                        type = it.category.ifBlank { "other" },
                        name = it.name.ifBlank { "Dịch vụ" },
                        rateKind = it.rateKind.ifBlank { "flat" },
                        unitPrice = it.unitPrice?.toString(),
                        billingUnit = it.unit.ifBlank { "kwh" }
                    )
                }
                bindBuildingRatesSection(mappedRates)
            } else {
                updateSetupProgressAndFinishButton(building.totalRooms)
            }
            return
        }

        binding.toolbar.title = "Chi tiết Tòa nhà"
        binding.layoutPendingDetailContainer.visibility = View.GONE
        binding.layoutPendingFooter.visibility = View.GONE
        binding.layoutSetupContainer.visibility = View.GONE
        binding.layoutApprovedDetailContainer.visibility = View.VISIBLE

        val floorsCount = building.totalFloors ?: 1
        val totalRooms = building.totalRooms

        val approvedVis = if (isApproved) View.VISIBLE else View.GONE
        binding.layoutOccupancySection.visibility = approvedVis
        binding.layoutSettingsHeader.visibility = approvedVis
        binding.rowBuildingRates.visibility = approvedVis
        binding.dividerBuildingRates.visibility = approvedVis
        binding.rowBuildingBilling.visibility = approvedVis
        binding.dividerBuildingBilling.visibility = approvedVis
        binding.rowBuildingVietQr.visibility = approvedVis
        binding.dividerBuildingVietQr.visibility = approvedVis
        binding.cardBuildingRooms.visibility = approvedVis
        binding.btnOpenBuildingChat.visibility = approvedVis

        binding.tvDetailOccupiedRooms.text = "${building.occupiedRooms} / $totalRooms"
        binding.tvDetailTotalFloors.text = "$floorsCount tầng"
        binding.tvDetailOccupancyRate.text = building.occupancyRate

        binding.layoutDetailReviewNote.visibility = View.GONE
        binding.layoutBuildingStatusBanner.visibility = View.GONE

        binding.tvBuildingAmenitiesList.text = amenitiesSummary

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

        // Tài khoản nhận tiền
        bindReceivingAccountStatus(viewModel.receivingAccountState.value)
    }

    private fun bindSetupRoomsCard(totalRooms: Int) {
        if (totalRooms > 0) {
            binding.tvSetupRoomsStep.text = "✓"
            binding.tvSetupRoomsStep.backgroundTintList =
                android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#16A34A"))
            binding.tvSetupRoomsDesc.text = "Đã tạo $totalRooms phòng trong tòa nhà."
            binding.btnSetupAddRoom.text = "Thêm phòng khác"
            binding.btnSetupAddRoom.setBackgroundResource(R.drawable.bg_setup_rates_configured)
            binding.btnSetupAddRoom.setTextColor(android.graphics.Color.parseColor("#3978E8"))
        } else {
            binding.tvSetupRoomsStep.text = "2"
            binding.tvSetupRoomsStep.backgroundTintList =
                android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#3978E8"))
            binding.tvSetupRoomsDesc.text = "Tạo phòng đầu tiên để bắt đầu quản lý và cho thuê tòa nhà."
            binding.btnSetupAddRoom.text = "Thêm phòng"
            binding.btnSetupAddRoom.setBackgroundResource(CoreUiR.drawable.bg_pill_button)
            binding.btnSetupAddRoom.setTextColor(
                ContextCompat.getColor(this, CoreUiR.color.rentify_on_primary)
            )
        }
    }

    private fun updateSetupProgressAndFinishButton(totalRooms: Int) {
        val hasRooms = totalRooms > 0
        val completedSteps = (if (hasConfiguredBasicRates) 1 else 0) + (if (hasRooms) 1 else 0)
        binding.tvSetupProgressCount.text = "$completedSteps / 2"
        binding.pbSetupProgress.progress = completedSteps
        binding.btnSetupComplete.alpha = if (hasRooms) 1f else 0.55f
    }

    private fun completeBuildingSetup() {
        val current = currentDetail ?: return
        if (current.totalRooms <= 0) {
            showMessage("Vui lòng thêm ít nhất 1 phòng trước khi hoàn tất thiết lập")
            return
        }
        BuildingSetupPrefs.markSetupCompleted(current.id)
        hasMutated = true
        setResult(RESULT_OK)
        showSuccess("Đã hoàn tất thiết lập tòa nhà")
        bindBuildingDetail(current)
    }

    private fun bindBuildingRatesSection(rates: List<RateItemDto>) {
        val hasElectricity = rates.any { it.type.equals("electricity", ignoreCase = true) }
        val hasWater = rates.any { it.type.equals("water", ignoreCase = true) }
        val hasBasicRates = rates.isNotEmpty() && hasElectricity && hasWater
        hasConfiguredBasicRates = hasBasicRates
        updateSetupProgressAndFinishButton(currentDetail?.totalRooms ?: 0)

        if (!hasBasicRates) {
            binding.tvSetupRatesStep.text = "1"
            binding.tvSetupRatesStep.backgroundTintList =
                android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#3978E8"))
            binding.btnSetupRates.text = "Thiết lập"
            binding.btnSetupRates.setBackgroundResource(CoreUiR.drawable.bg_pill_button)
            binding.btnSetupRates.setTextColor(
                ContextCompat.getColor(this, CoreUiR.color.rentify_on_primary)
            )
        } else {
            binding.tvSetupRatesStep.text = "✓"
            binding.tvSetupRatesStep.backgroundTintList =
                android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#16A34A"))
            binding.btnSetupRates.text = "Chỉnh sửa giá"
            binding.btnSetupRates.setBackgroundResource(R.drawable.bg_setup_rates_configured)
            binding.btnSetupRates.setTextColor(android.graphics.Color.parseColor("#3978E8"))
        }
    }

    private fun bindBuildingBillingSection(@Suppress("UNUSED_PARAMETER") setting: BillingSettingResponseDto?) = Unit

    private fun bindOwnershipCertificates(@Suppress("UNUSED_PARAMETER") urls: List<String>) = Unit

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

        val isRejected = building.status.equals("rejected", ignoreCase = true)
        if (isRejected) {
            binding.tvPendingStatus.text = "Bị từ chối"
            binding.tvPendingStatus.setTextColor(StatusPalette.dangerText(this))
            binding.tvPendingBanner.text = if (!building.reviewNote.isNullOrBlank()) {
                "Lý do từ chối: ${building.reviewNote}"
            } else {
                "Hồ sơ bị từ chối. Vui lòng cập nhật lại thông tin hoặc bổ sung ảnh minh chứng."
            }
            binding.tvPendingBanner.setTextColor(StatusPalette.dangerText(this))
            binding.layoutPendingBanner.background = GradientDrawable().apply {
                setColor(StatusPalette.dangerBg(this@BuildingDetailActivity))
                cornerRadius = 12f * resources.displayMetrics.density
            }
        } else {
            binding.tvPendingStatus.text = "Chờ duyệt"
            binding.tvPendingStatus.setTextColor(StatusPalette.warningText(this))
            binding.tvPendingBanner.text =
                "Hồ sơ đang chờ Admin xác minh. Sau khi được duyệt, bạn có thể thiết lập biểu giá và thêm phòng."
            binding.tvPendingBanner.setTextColor(StatusPalette.warningText(this))
            binding.layoutPendingBanner.background = GradientDrawable().apply {
                setColor(StatusPalette.warningBg(this@BuildingDetailActivity))
                cornerRadius = 12f * resources.displayMetrics.density
            }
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
        val rowVerticalPadPx = (8f * density).roundToInt()
        val thumbSizePx = (48f * density).roundToInt()
        val thumbMarginPx = (12f * density).roundToInt()
        val strokeColor = android.graphics.Color.parseColor("#E2E8F0")
        val dividerColor = ContextCompat.getColor(this, CoreUiR.color.rentify_divider)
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

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, rowVerticalPadPx, 0, rowVerticalPadPx)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                val outValue = TypedValue()
                if (theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)) {
                    setBackgroundResource(outValue.resourceId)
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
                    val pulseAnim = android.view.animation.AlphaAnimation(0.45f, 1.0f).apply {
                        duration = 750L
                        repeatMode = android.view.animation.Animation.REVERSE
                        repeatCount = android.view.animation.Animation.INFINITE
                    }
                    startAnimation(pulseAnim)
                    load(resolvedUrl) {
                        crossfade(true)
                        if (!authToken.isNullOrBlank()) {
                            addHeader("Authorization", "Bearer $authToken")
                        }
                        error(CoreUiR.drawable.ic_file_text)
                        listener(
                            onSuccess = { _, _ ->
                                clearAnimation()
                                alpha = 1f
                            },
                            onError = { _, _ ->
                                clearAnimation()
                                alpha = 1f
                            }
                        )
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
            row.addView(previewView)
            row.addView(textCol)
            container.addView(row)

            if (index < urls.lastIndex) {
                container.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        (1f * density).roundToInt().coerceAtLeast(1)
                    )
                    setBackgroundColor(dividerColor)
                })
            }
        }
    }

    private fun bindReceivingAccountStatus(@Suppress("UNUSED_PARAMETER") account: PaymentReceivingAccountDto?) = Unit

    private fun showVietQrConfigBottomSheet() {
        val dialog = BottomSheetDialog(this)
        val sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_vietqr_config, null)
        dialog.setContentView(sheetView)

        val layoutVerifiedCard = sheetView.findViewById<View>(R.id.layoutVerifiedAccountCard)
        val tvVerifiedInfo = sheetView.findViewById<TextView>(R.id.tvVerifiedAccountInfo)
        val tvVerifiedHolder = sheetView.findViewById<TextView>(R.id.tvVerifiedAccountHolder)
        val actvBank = sheetView.findViewById<com.rentify.app.core.ui.component.RentifyDropdownField>(R.id.actvReceivingBank)
        val etCustomBankCode = sheetView.findViewById<RentifyTextField>(R.id.etCustomBankCode)
        val etAccountNumber = sheetView.findViewById<RentifyTextField>(R.id.etAccountNumber)
        val btnSave = sheetView.findViewById<Button>(R.id.btnSaveVietQr)

        val bankOptions = listOf(
            "MB - Ngân hàng Quân Đội" to "MB",
            "VCB - Vietcombank" to "VCB",
            "TCB - Techcombank" to "TCB",
            "ACB - Á Châu" to "ACB",
            "BIDV - Đầu tư & Phát triển" to "BIDV",
            "CTG - VietinBank" to "CTG",
            "VPB - VPBank" to "VPB",
            "TPB - TPBank" to "TPB",
            "STB - Sacombank" to "STB",
            "VIB - Quốc tế VIB" to "VIB",
            "HDB - HDBank" to "HDB",
            "MSB - Hàng Hải MSB" to "MSB",
            "OCB - Phương Đông" to "OCB",
            "SHB - Sài Gòn Hà Nội" to "SHB",
            "Khác (nhập mã ngân hàng)" to ""
        )

        etCustomBankCode.textInputLayout.isExpandedHintEnabled = false
        etCustomBankCode.textInputLayout.placeholderText = "MB"
        etAccountNumber.textInputLayout.isExpandedHintEnabled = false
        etAccountNumber.textInputLayout.placeholderText = "0987654321"

        var selectedBankCode = ""
        actvBank.setItems(bankOptions.map { it.first })
        actvBank.setOnItemClickListener { _, _, position, _ ->
            val code = bankOptions.getOrNull(position)?.second.orEmpty()
            selectedBankCode = code
            etCustomBankCode.visibility = if (code.isEmpty()) View.VISIBLE else View.GONE
            actvBank.setError(null)
            etCustomBankCode.setError(null)
        }

        val currentAccount = viewModel.receivingAccountState.value
        if (currentAccount != null) {
            layoutVerifiedCard.visibility = View.VISIBLE
            tvVerifiedInfo.text = "${currentAccount.bankCode} - ${currentAccount.accountNumber}"
            tvVerifiedHolder.text = "Chủ tài khoản: ${currentAccount.accountName}"
            val matchedIndex = bankOptions.indexOfFirst { it.second.equals(currentAccount.bankCode, ignoreCase = true) }
            if (matchedIndex >= 0) {
                selectedBankCode = bankOptions[matchedIndex].second
                actvBank.setText(bankOptions[matchedIndex].first, false)
                etCustomBankCode.visibility = View.GONE
            } else {
                selectedBankCode = ""
                actvBank.setText(bankOptions.last().first, false)
                etCustomBankCode.visibility = View.VISIBLE
                etCustomBankCode.text = currentAccount.bankCode
            }
            etAccountNumber.text = currentAccount.accountNumber
        } else {
            selectedBankCode = bankOptions.first().second
            actvBank.setText(bankOptions.first().first, false)
        }

        val accountRegex = Regex("^[0-9]{6,20}$")
        btnSave.setOnClickListener {
            val bankCode = if (selectedBankCode.isNotEmpty()) {
                selectedBankCode
            } else {
                etCustomBankCode.text.trim().uppercase()
            }
            val accountNumber = etAccountNumber.text.trim()

            var hasError = false
            if (bankCode.length !in 2..20) {
                if (selectedBankCode.isEmpty()) {
                    etCustomBankCode.setError("Mã ngân hàng từ 2 đến 20 ký tự")
                } else {
                    actvBank.setError("Vui lòng chọn ngân hàng")
                }
                hasError = true
            } else {
                actvBank.setError(null)
                etCustomBankCode.setError(null)
            }

            if (!accountRegex.matches(accountNumber)) {
                etAccountNumber.setError("Số tài khoản gồm 6 đến 20 chữ số")
                hasError = true
            } else {
                etAccountNumber.setError(null)
            }

            if (hasError) return@setOnClickListener

            viewModel.saveReceivingAccount(bankCode = bankCode, accountNumber = accountNumber)
            dialog.dismiss()
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
    }

    private fun showEditBuildingBottomSheet() {
        val current = currentDetail ?: return
        if (current.status.equals("approved", ignoreCase = true)) {
            showError("Tòa nhà đã duyệt không thể chỉnh sửa thông tin.")
            return
        }

        val dialog = BottomSheetDialog(this)
        val sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_edit_building, null)
        dialog.setContentView(sheetView)

        val etName = sheetView.findViewById<android.widget.EditText>(R.id.etEditBuildingName)
        val actvProvince = sheetView.findViewById<android.widget.AutoCompleteTextView>(R.id.actvEditProvince)
        val actvWard = sheetView.findViewById<android.widget.AutoCompleteTextView>(R.id.actvEditWard)
        val etAddress = sheetView.findViewById<android.widget.EditText>(R.id.etEditBuildingAddress)
        val tvError = sheetView.findViewById<TextView>(R.id.tvEditBuildingError)
        val btnCancel = sheetView.findViewById<MaterialButton>(R.id.btnCancelEditBuilding)
        val btnSave = sheetView.findViewById<MaterialButton>(R.id.btnSaveEditBuilding)

        editBuildingDialog = dialog
        editBuildingErrorView = tvError
        editBuildingSaveBtn = btnSave

        var provincesList: List<com.rentify.app.core.network.dto.administrative.AdministrativeProvinceDto> = emptyList()
        var wardsList: List<com.rentify.app.core.network.dto.administrative.AdministrativeWardDto> = emptyList()
        var selectedProvinceName = current.province
        var selectedWardName = current.ward
        var isInitializingProvince = true

        fun clearErrorAndEnableSave() {
            tvError.visibility = View.GONE
            btnSave.isEnabled = true
        }

        etName.setText(current.name)
        actvProvince.setText(RentifyDropdownHelper.formatProvinceName(current.province), false)
        actvWard.setText(current.ward, false)
        etAddress.setText(current.address)

        etName.doAfterTextChanged { clearErrorAndEnableSave() }
        etAddress.doAfterTextChanged { clearErrorAndEnableSave() }

        val provincesJob = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.provincesState.collect { provinces ->
                    provincesList = RentifyDropdownHelper.sortProvinces(provinces)
                    RentifyDropdownHelper.attachStyledDropdown(
                        actvProvince,
                        provincesList.map { RentifyDropdownHelper.formatProvinceName(it.name) }
                    )
                    if (isInitializingProvince && provincesList.isNotEmpty()) {
                        isInitializingProvince = false
                        val matched = provincesList.firstOrNull {
                            it.name.equals(current.province, ignoreCase = true) ||
                                RentifyDropdownHelper.formatProvinceName(it.name)
                                    .equals(RentifyDropdownHelper.formatProvinceName(current.province), ignoreCase = true)
                        }
                        if (matched != null) {
                            selectedProvinceName = matched.name
                            actvProvince.setText(RentifyDropdownHelper.formatProvinceName(matched.name), false)
                            viewModel.loadWards(matched.code)
                        }
                    }
                }
            }
        }

        val wardsJob = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.wardsState.collect { wards ->
                    wardsList = RentifyDropdownHelper.sortWards(wards)
                    RentifyDropdownHelper.attachStyledDropdown(
                        actvWard,
                        wardsList.map { it.name }
                    )
                }
            }
        }

        actvProvince.setOnItemClickListener { _, _, position, _ ->
            val chosen = provincesList.getOrNull(position) ?: return@setOnItemClickListener
            selectedProvinceName = chosen.name
            selectedWardName = ""
            actvWard.setText("", false)
            clearErrorAndEnableSave()
            viewModel.loadWards(chosen.code)
        }

        actvWard.setOnItemClickListener { _, _, position, _ ->
            val chosen = wardsList.getOrNull(position) ?: return@setOnItemClickListener
            selectedWardName = chosen.name
            clearErrorAndEnableSave()
        }

        dialog.setOnDismissListener {
            provincesJob.cancel()
            wardsJob.cancel()
            editBuildingDialog = null
            editBuildingErrorView = null
            editBuildingSaveBtn = null
        }

        if (viewModel.provincesState.value.isEmpty()) {
            viewModel.loadProvinces()
        }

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

            if (selectedProvinceName.isBlank()) {
                tvError.text = "Vui lòng chọn Tỉnh/Thành phố"
                tvError.visibility = View.VISIBLE
                return@setOnClickListener
            }

            if (selectedWardName.isBlank()) {
                tvError.text = "Vui lòng chọn Phường/Xã"
                tvError.visibility = View.VISIBLE
                return@setOnClickListener
            }

            if (newAddress.isEmpty()) {
                etAddress.error = "Vui lòng nhập địa chỉ"
                return@setOnClickListener
            }
            etAddress.error = null

            if (newName == current.name &&
                selectedProvinceName == current.province &&
                selectedWardName == current.ward &&
                newAddress == current.address
            ) {
                dialog.dismiss()
                return@setOnClickListener
            }

            viewModel.updateBuilding(
                buildingId = buildingId,
                name = newName,
                province = selectedProvinceName,
                ward = selectedWardName,
                address = newAddress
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
