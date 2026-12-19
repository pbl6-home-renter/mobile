package com.rentify.app.landlord.ui.contract

import com.rentify.app.core.ui.component.RentifyTextField
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.landlord.ui.chat.LandlordChatDetailActivity
import com.rentify.app.landlord.ui.chat.ContextChatViewModelFactory
import com.rentify.app.landlord.ui.chat.ContextChatViewModel
import com.rentify.app.landlord.ui.chat.ContextChatEvent
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.rentify.app.core.network.dto.contract.ContractDetailResponseDto
import com.rentify.app.core.network.dto.contract.ContractMemberAddRequestDto
import com.rentify.app.core.network.dto.contract.ContractMemberLeaveRequestDto
import com.rentify.app.core.network.dto.contract.ContractTemplateItemDto
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showErrorDialog
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.core.ui.extension.toDisplayDate
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityLandlordContractDetailBinding
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import com.rentify.app.landlord.ui.common.StatusPalette

class LandlordContractDetailActivity : BaseActivity<ActivityLandlordContractDetailBinding>(
    ActivityLandlordContractDetailBinding::inflate
) {
    private val viewModel: ContractViewModel by viewModels {
        ContractViewModelFactory(this)
    }

    private var contractId: String = ""
    private var roomName: String = ""
    private var currentContract: ContractDetailResponseDto? = null
    private var hasMutated: Boolean = false
    private lateinit var memberAdapter: ContractMemberAdapter

    private var templatesList: List<ContractTemplateItemDto> = emptyList()
    private var selectedTemplateKey: String? = null
    private var uploadedSignedContractMediaId: String? = null
    private var pendingDraftPdfBytes: ByteArray? = null
    private var isDocSectionExpanded: Boolean? = null

    private val pickSignedFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null && contractId.isNotEmpty()) {
            handleSelectedSignedFile(uri)
        }
    }

    private val saveDraftPdfLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val bytes = pendingDraftPdfBytes
        if (uri != null && bytes != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                }
                showSuccess("Đã lưu file bản nháp PDF thành công!")
            } catch (e: Exception) {
                showErrorDialog("Lỗi lưu file PDF: ${e.message}", title = "Không thể lưu file")
            }
        }
        pendingDraftPdfBytes = null
    }

    private val contextChatViewModel: ContextChatViewModel by viewModels {
        ContextChatViewModelFactory(this)
    }

    override fun initView() {
        binding.btnOpenContractChat.setOnClickListener {
            contextChatViewModel.openChat("contract", contractId)
        }

        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        contractId = intent.getStringExtra(EXTRA_CONTRACT_ID) ?: ""
        roomName = intent.getStringExtra(EXTRA_ROOM_NAME).orEmpty()
        if (contractId.isEmpty()) {
            showError("Không tìm thấy mã hợp đồng")
            finish()
            return
        }

        binding.toolbar.setNavigationOnClickListener {
            if (hasMutated) setResult(RESULT_OK)
            finish()
        }

        setupMembersRecyclerView()
        setupDocumentActions()

        binding.swipeRefresh.setOnRefreshListener {
            viewModel.loadContractDetail(contractId)
            viewModel.loadContractMembers(contractId)
            viewModel.loadContractTemplates()
        }

        binding.btnEditContractMeta.setOnClickListener {
            showEditContractBottomSheet()
        }

        binding.btnAddMember.setOnClickListener {
            showAddMemberBottomSheet()
        }

        binding.btnCheckoutAndSettle.setOnClickListener {
            showConfirmCheckoutDialog()
        }

        binding.layoutDocHeader.setOnClickListener {
            val next = !(isDocSectionExpanded ?: true)
            isDocSectionExpanded = next
            applyDocSectionExpanded(next)
        }

        viewModel.loadContractDetail(contractId)
        viewModel.loadContractMembers(contractId)
        viewModel.loadContractTemplates()
    }

    private fun setupDocumentActions() {
        binding.actvContractTemplate.setOnItemClickListener { _, _, position, _ ->
            selectedTemplateKey = templatesList.getOrNull(position)?.templateKey
        }

        binding.btnApplyTemplate.setOnClickListener {
            val key = selectedTemplateKey
            if (key.isNullOrBlank()) {
                showMessage(if (templatesList.isEmpty()) "Chưa có mẫu hợp đồng nào trên hệ thống" else "Vui lòng chọn một mẫu hợp đồng")
                return@setOnClickListener
            }
            viewModel.applyContractTemplate(contractId, key)
        }

        binding.btnGenerateDraftPdf.setOnClickListener {
            val appliedKey = currentContract?.templateKey
            if (appliedKey.isNullOrBlank()) {
                showMessage("Hãy áp dụng mẫu trước khi tạo bản nháp.")
                return@setOnClickListener
            }
            viewModel.generateDraftDocumentPdf(contractId) { pdfBytes ->
                pendingDraftPdfBytes = pdfBytes
                saveDraftPdfLauncher.launch("hop_dong_nhap_${contractId.take(6)}.pdf")
            }
        }

        binding.btnSelectSignedFile.setOnClickListener {
            pickSignedFileLauncher.launch(
                arrayOf("application/pdf", "image/jpeg", "image/png", "image/webp")
            )
        }

        binding.btnActivateContract.setOnClickListener {
            val mediaId = uploadedSignedContractMediaId
            if (mediaId.isNullOrBlank()) {
                showMessage("Vui lòng chọn và tải lên bản hợp đồng đã ký trước khi kích hoạt.")
                return@setOnClickListener
            }
            showActivateConfirmDialog(mediaId)
        }
    }

    private fun setupMembersRecyclerView() {
        memberAdapter = ContractMemberAdapter { member ->
            val leaveTargetId = member.tenantId?.takeIf { it.isNotBlank() } ?: member.id
            showConfirmLeaveDialog(leaveTargetId, member.tenantName ?: "thành viên", member.joinedAt)
        }

        binding.rvContractMembers.apply {
            layoutManager = LinearLayoutManager(this@LandlordContractDetailActivity)
            adapter = memberAdapter
        }
    }

    override fun observeData() {
        contextChatViewModel.isLoading.collectWhenStarted { loading ->
            if (loading) {
                binding.progressBar.visibility = View.VISIBLE
            } else if (viewModel.actionState.value !is ContractActionUiState.Loading) {
                binding.progressBar.visibility = View.GONE
            }
        }

        contextChatViewModel.events.collectWhenStarted { event ->
            when (event) {
                is ContextChatEvent.Open -> startActivity(
                    Intent(this, LandlordChatDetailActivity::class.java)
                        .putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_ID, event.conversationId)
                        .putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_TITLE, event.title)
                        .putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_KIND, event.kind)
                )
                is ContextChatEvent.Error -> showErrorDialog(event.message)
            }
        }

        viewModel.contractTemplates.collectWhenStarted { templates ->
            templatesList = templates
            val isDraftOrSigned = currentContract?.status?.lowercase() in listOf("draft", "signed")
            if (templates.isEmpty()) {
                selectedTemplateKey = null
                binding.layoutDocSteps12.visibility = View.GONE
                binding.tvNoTemplateNotice.visibility = if (isDraftOrSigned) View.VISIBLE else View.GONE
            } else {
                binding.tvNoTemplateNotice.visibility = View.GONE
                binding.layoutDocSteps12.visibility = if (isDraftOrSigned) View.VISIBLE else View.GONE
                val labels = templates.map { "${it.title} (${it.version})".trim() }
                val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, labels)
                binding.actvContractTemplate.setAdapter(adapter)
                val currentKey = currentContract?.templateKey
                val matchedIdx = templates.indexOfFirst { it.templateKey == currentKey }
                if (matchedIdx >= 0) {
                    binding.actvContractTemplate.setText(labels[matchedIdx], false)
                    selectedTemplateKey = templates[matchedIdx].templateKey
                } else if (selectedTemplateKey == null) {
                    binding.actvContractTemplate.setText(labels[0], false)
                    selectedTemplateKey = templates[0].templateKey
                }
            }
        }

        viewModel.roomLocationInfo.collectWhenStarted { info ->
            if (info != null) {
                val (rName, bName) = info
                if (!rName.isNullOrBlank()) {
                    binding.tvDetailRoomName.text = rName
                }
                if (!bName.isNullOrBlank()) {
                    binding.tvDetailBuildingName.visibility = View.VISIBLE
                    binding.tvDetailBuildingName.text = bName
                } else {
                    binding.tvDetailBuildingName.visibility = View.GONE
                }
            }
        }

        viewModel.contractDetailState.collectWhenStarted { state ->
            binding.swipeRefresh.isRefreshing = false
            when (state) {
                is ContractDetailUiState.Loading -> {
                    binding.progressBar.visibility = View.VISIBLE
                }
                is ContractDetailUiState.Success -> {
                    binding.progressBar.visibility = View.GONE
                    currentContract = state.contract
                    bindContractDetail(state.contract)
                }
                is ContractDetailUiState.Error -> {
                    binding.progressBar.visibility = View.GONE
                    showError(state.message)
                }
                is ContractDetailUiState.Idle -> {
                    binding.progressBar.visibility = View.GONE
                }
            }
        }

        viewModel.contractMembersState.collectWhenStarted { state ->
            when (state) {
                is ContractMembersUiState.Success -> {
                    memberAdapter.submitList(state.members)
                    val activeCount = state.members.count { it.status.equals("active", ignoreCase = true) }
                    binding.tvMembersTitleCount.text = "Đang ở ($activeCount)"
                    binding.tvEmptyMembers.visibility = if (state.members.isEmpty()) View.VISIBLE else View.GONE
                }
                else -> {}
            }
        }

        viewModel.actionState.collectWhenStarted { state ->
            when (state) {
                is ContractActionUiState.Loading -> {
                    binding.progressBar.visibility = View.VISIBLE
                }
                is ContractActionUiState.Success -> {
                    binding.progressBar.visibility = View.GONE
                    hasMutated = true
                    setResult(RESULT_OK)
                    showSuccess(state.message)
                    viewModel.resetActionState()
                }
                is ContractActionUiState.Error -> {
                    binding.progressBar.visibility = View.GONE
                    showErrorDialog(state.message)
                    viewModel.resetActionState()
                }
                is ContractActionUiState.Idle -> {
                    binding.progressBar.visibility = View.GONE
                }
            }
        }
    }

    private fun bindContractDetail(contract: ContractDetailResponseDto) {
        val codeText = "HĐ-${contract.id.take(6).uppercase()}"
        binding.toolbar.title = "Chi tiết hợp đồng"
        binding.tvDetailContractCode.text = codeText

        val isOverdue = ContractUiHelper.isContractOverdue(contract.status, contract.endDate)
        val (badgeText, textColor, bgColor) = when {
            isOverdue -> Triple("Quá hạn", StatusPalette.warningText(this@LandlordContractDetailActivity), StatusPalette.warningBg(this@LandlordContractDetailActivity))
            contract.status.equals("active", ignoreCase = true) -> Triple("Đang hiệu lực", StatusPalette.successText(this@LandlordContractDetailActivity), StatusPalette.successBg(this@LandlordContractDetailActivity))
            contract.status.equals("signed", ignoreCase = true) -> Triple("Đã ký", StatusPalette.infoText(this@LandlordContractDetailActivity), StatusPalette.infoBg(this@LandlordContractDetailActivity))
            contract.status.equals("draft", ignoreCase = true) -> Triple("Bản nháp", StatusPalette.warningText(this@LandlordContractDetailActivity), StatusPalette.warningBg(this@LandlordContractDetailActivity))
            contract.status.equals("suspended", ignoreCase = true) -> Triple("Tạm dừng", StatusPalette.warningText(this@LandlordContractDetailActivity), StatusPalette.warningBg(this@LandlordContractDetailActivity))
            contract.status.equals("expired", ignoreCase = true) -> Triple("Hết hạn", StatusPalette.purpleText(this@LandlordContractDetailActivity), StatusPalette.purpleBg(this@LandlordContractDetailActivity))
            contract.status.equals("terminated", ignoreCase = true) -> Triple("Đã chấm dứt", StatusPalette.dangerText(this@LandlordContractDetailActivity), StatusPalette.dangerBg(this@LandlordContractDetailActivity))
            else -> Triple(contract.status, StatusPalette.neutralText(this@LandlordContractDetailActivity), StatusPalette.neutralBg(this@LandlordContractDetailActivity))
        }

        binding.tvDetailStatusBadge.text = badgeText
        binding.tvDetailStatusBadge.setTextColor(textColor)
        binding.tvDetailStatusBadge.background = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = 16f
        }

        val info = viewModel.roomLocationInfo.value
        val fallbackRoom = roomName.takeIf { it.isNotBlank() }?.let { "Phòng $it" } ?: "Phòng (Mã: ${contract.roomId.take(8)})"
        binding.tvDetailRoomName.text = info?.first?.takeIf { it.isNotBlank() } ?: fallbackRoom
        val buildingName = info?.second
        if (!buildingName.isNullOrBlank()) {
            binding.tvDetailBuildingName.visibility = View.VISIBLE
            binding.tvDetailBuildingName.text = buildingName
        } else {
            binding.tvDetailBuildingName.visibility = View.GONE
        }

        val name = contract.tenantName?.takeIf { it.isNotBlank() } ?: "Chưa rõ tên"
        val phone = contract.tenantPhone?.takeIf { it.isNotBlank() } ?: "Chưa có SĐT"
        binding.tvDetailTenantName.text = name
        binding.tvDetailTenantPhone.text = phone

        val cleanPhone = contract.tenantPhone?.trim().orEmpty()
        if (cleanPhone.isNotEmpty()) {
            binding.btnCallRepresentative.visibility = View.VISIBLE
            binding.btnCallRepresentative.setOnClickListener {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanPhone")))
            }
        } else {
            binding.btnCallRepresentative.visibility = View.GONE
        }

        val repTenantId = contract.tenantId?.trim().orEmpty()
        binding.btnChatRepresentative.visibility = View.VISIBLE
        if (repTenantId.isNotEmpty()) {
            binding.btnChatRepresentative.alpha = 1f
            binding.btnChatRepresentative.setOnClickListener {
                contextChatViewModel.openDirectChat(repTenantId, contract.tenantName)
            }
        } else {
            binding.btnChatRepresentative.alpha = 0.45f
            binding.btnChatRepresentative.setOnClickListener {
                showMessage("Người đại diện chưa liên kết tài khoản trên ứng dụng nên chưa thể nhắn tin trực tiếp.")
            }
        }

        val priceStr = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(contract.rentPrice.toLong())
        val depositStr = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(contract.depositAmount.toLong())
        binding.tvDetailRentPrice.text = "$priceStr đ"
        binding.tvDetailDepositAmount.text = "$depositStr đ"

        binding.tvDetailDuration.text = "${contract.startDate.toDisplayDate()} → ${contract.endDate.toDisplayDate()}"
        binding.tvDetailVehicleCount.text = "${contract.vehicleCount ?: 0} xe"
        val noteText = contract.description?.trim().orEmpty()
        if (noteText.isNotEmpty()) {
            binding.tvDetailContractNote.visibility = View.VISIBLE
            binding.tvDetailContractNote.text = "Ghi chú: $noteText"
        } else {
            binding.tvDetailContractNote.visibility = View.GONE
        }

        val hasTemplate = !contract.templateKey.isNullOrBlank()
        binding.tvAppliedTemplateInfo.text = if (hasTemplate) {
            "Mẫu đã áp dụng: ${contract.templateKey}"
        } else {
            "Mẫu hiện tại: Chưa áp dụng mẫu hợp đồng"
        }
        binding.btnGenerateDraftPdf.isEnabled = hasTemplate
        binding.tvDraftPdfHint.text = if (hasTemplate) {
            "Bấm nút bên dưới để sinh và lưu file PDF bản nháp hợp đồng."
        } else {
            "Hãy áp dụng mẫu trước khi tạo bản nháp."
        }

        val isActive = contract.status.equals("active", ignoreCase = true)
        val isDraftOrSigned = contract.status.equals("draft", ignoreCase = true) ||
            contract.status.equals("signed", ignoreCase = true)

        val isDraft = contract.status.equals("draft", ignoreCase = true)
        binding.btnEditContractMeta.visibility = View.GONE
        binding.layoutContractChatActions.visibility = if (isActive) View.VISIBLE else View.GONE
        binding.btnOpenContractChat.visibility = if (isActive) View.VISIBLE else View.GONE
        binding.btnCheckoutAndSettle.visibility = if (isActive) View.VISIBLE else View.GONE
        val hasTemplates = templatesList.isNotEmpty()
        binding.layoutDocSteps12.visibility = if (isDraftOrSigned && hasTemplates) View.VISIBLE else View.GONE
        binding.tvNoTemplateNotice.visibility = if (isDraftOrSigned && !hasTemplates) View.VISIBLE else View.GONE

        if (isDocSectionExpanded == null) {
            isDocSectionExpanded = isDraftOrSigned
        }
        applyDocSectionExpanded(isDocSectionExpanded == true)

        if (isActive) {
            binding.tvContractActiveNotice.visibility = View.VISIBLE
            if (isOverdue) {
                binding.tvContractActiveNotice.text =
                    "Hợp đồng đã quá hạn (${contract.endDate.toDisplayDate()}). Vui lòng thực hiện Trả phòng nếu khách đã kết thúc thuê."
                binding.tvContractActiveNotice.setTextColor(StatusPalette.warningText(this))
            }
            binding.layoutUploadAndActivate.visibility = View.GONE
        } else if (isDraftOrSigned) {
            binding.tvContractActiveNotice.visibility = View.GONE
            binding.layoutUploadAndActivate.visibility = View.VISIBLE
        } else {
            binding.tvContractActiveNotice.visibility = View.GONE
            binding.layoutUploadAndActivate.visibility = View.GONE
        }
    }

    private fun applyDocSectionExpanded(expanded: Boolean) {
        binding.layoutDocBody.visibility = if (expanded) View.VISIBLE else View.GONE
        binding.ivDocChevron.rotation = if (expanded) 180f else 0f
    }

    private fun showEditContractBottomSheet() {
        val contract = currentContract ?: return
        val dialog = BottomSheetDialog(this)
        val sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_edit_contract, null)
        dialog.setContentView(sheetView)

        val etVehicle = sheetView.findViewById<RentifyTextField>(R.id.etEditVehicleCount)
        val etNote = sheetView.findViewById<RentifyTextField>(R.id.etEditContractNote)
        val btnCancel = sheetView.findViewById<MaterialButton>(R.id.btnCancelEditContract)
        val btnSave = sheetView.findViewById<MaterialButton>(R.id.btnSaveEditContract)

        val isDraft = contract.status.equals("draft", ignoreCase = true)
        etVehicle.visibility = if (isDraft) View.GONE else View.VISIBLE
        etVehicle.text = (contract.vehicleCount ?: 0).toString()
        etNote.text = contract.description ?: ""

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSave.setOnClickListener {
            val vehicleCount = if (isDraft) null else (etVehicle.text.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0)
            val description = etNote.text.trim().takeIf { it.isNotEmpty() }
            if (isDraft && description == null) {
                etNote.setError("Vui lòng nhập ghi chú cho hợp đồng nháp")
                return@setOnClickListener
            }
            etNote.setError(null)
            viewModel.updateContract(contractId, vehicleCount, description)
            dialog.dismiss()
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
    }

    private fun handleSelectedSignedFile(uri: Uri) {
        try {
            val contentType = contentResolver.getType(uri) ?: "application/pdf"
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null || bytes.isEmpty()) {
                showErrorDialog("Không thể đọc tệp hợp đồng đã chọn", title = "Tệp không hợp lệ")
                return
            }
            if (bytes.size > 10 * 1024 * 1024) {
                showErrorDialog("Tệp vượt quá giới hạn 10 MB", title = "Tệp quá lớn")
                return
            }
            val ext = when {
                contentType.contains("pdf") -> "pdf"
                contentType.contains("png") -> "png"
                contentType.contains("webp") -> "webp"
                else -> "jpg"
            }
            val fileName = "signed_contract_${contractId.take(6)}_${System.currentTimeMillis()}.$ext"
            viewModel.uploadSignedContractFile(
                contractId = contractId,
                fileBytes = bytes,
                fileName = fileName,
                contentType = contentType
            ) { mediaId ->
                uploadedSignedContractMediaId = mediaId
                binding.tvSignedFileStatus.text = "Đã tải lên tệp hợp đồng đã ký ($fileName)"
                binding.tvSignedFileStatus.setTextColor(StatusPalette.successText(this@LandlordContractDetailActivity))
                binding.btnSelectSignedFile.text = "Đổi file bản ký khác"
            }
        } catch (e: Exception) {
            showErrorDialog("Lỗi đọc tệp: ${e.message}", title = "Không thể đọc tệp")
        }
    }

    private fun showActivateConfirmDialog(mediaId: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Kích hoạt Hợp đồng")
            .setMessage("Xác nhận kích hoạt hợp đồng này với bản ký đã tải lên và chuyển phòng sang trạng thái Đang thuê?")
            .setPositiveButton("Kích hoạt") { _, _ ->
                viewModel.activateContract(contractId, signedContractMediaId = mediaId)
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showAddMemberBottomSheet() {
        val dialog = BottomSheetDialog(this)
        val sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_add_member, null)
        dialog.setContentView(sheetView)

        val etName = sheetView.findViewById<RentifyTextField>(R.id.etMemberName)
        val etPhone = sheetView.findViewById<RentifyTextField>(R.id.etMemberPhone)
        val etJoinedAt = sheetView.findViewById<RentifyTextField>(R.id.etMemberJoinedAt)
        val btnSubmit = sheetView.findViewById<Button>(R.id.btnSubmitAddMember)
        val pbLoading = sheetView.findViewById<ProgressBar>(R.id.pbAddMemberLoading)

        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        etJoinedAt.text = today
        etJoinedAt.editText.apply {
            isFocusable = false
            isCursorVisible = false
            setOnClickListener {
                val calendar = Calendar.getInstance()
                val parts = etJoinedAt.text.split("-")
                if (parts.size == 3) {
                    val y = parts[0].toIntOrNull()
                    val m = parts[1].toIntOrNull()
                    val d = parts[2].toIntOrNull()
                    if (y != null && m != null && d != null) {
                        calendar.set(y, m - 1, d)
                    }
                }
                DatePickerDialog(
                    this@LandlordContractDetailActivity,
                    { _, selectedYear, selectedMonth, selectedDay ->
                        etJoinedAt.text = String.format(
                            Locale.US,
                            "%04d-%02d-%02d",
                            selectedYear,
                            selectedMonth + 1,
                            selectedDay
                        )
                        etJoinedAt.setError(null)
                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH)
                ).show()
            }
        }

        btnSubmit.setOnClickListener {
            val name = etName.text.trim()
            val phone = etPhone.text.trim()
            val joinedAt = etJoinedAt.text.trim()

            if (name.isEmpty() || joinedAt.isEmpty()) {
                dialog.showMessage("Vui lòng nhập họ tên và ngày vào ở")
                return@setOnClickListener
            }

            btnSubmit.isEnabled = false
            pbLoading.visibility = View.VISIBLE

            val req = ContractMemberAddRequestDto(
                contractId = contractId,
                tenantName = name,
                tenantPhone = phone.ifEmpty { null },
                joinedAt = joinedAt
            )
            viewModel.addContractMember(req)
            dialog.dismiss()
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
    }

    private fun showConfirmLeaveDialog(tenantId: String, memberName: String, memberJoinedAt: String?) {
        val contract = currentContract
        val isOverdue = ContractUiHelper.isContractOverdue(contract?.status, contract?.endDate)
        val endDateApi = ContractUiHelper.normalizeDate(contract?.endDate)

        if (!isOverdue || endDateApi == null) {
            val today = ContractUiHelper.todayApiDate()
            MaterialAlertDialogBuilder(this)
                .setTitle("Xác nhận rời phòng")
                .setMessage("Bạn chắc chắn xóa thành viên $memberName khỏi phòng?")
                .setPositiveButton("Đồng ý") { _, _ ->
                    viewModel.leaveContract(tenantId, ContractMemberLeaveRequestDto(contractId, leftOn = today))
                }
                .setNegativeButton("Hủy", null)
                .show()
            return
        }

        val density = resources.displayMetrics.density
        val padH = (24 * density).toInt()
        val padTop = (12 * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padTop, padH, 0)
        }

        val hintText = android.widget.TextView(this).apply {
            text = "Hợp đồng đã hết hạn vào ${endDateApi.toDisplayDate()}. Vui lòng chọn ngày rời phòng của $memberName trong thời hạn hợp đồng:"
            textSize = 14f
        }
        container.addView(hintText)

        val dateField = RentifyTextField(this).apply {
            editText.hint = "Ngày rời phòng"
            text = endDateApi
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (12 * density).toInt()
            }
        }

        val minMillis = listOfNotNull(
            ContractUiHelper.parseDateToLocalMillis(contract?.startDate),
            ContractUiHelper.parseDateToLocalMillis(memberJoinedAt)
        ).maxOrNull()
        val maxMillis = ContractUiHelper.parseDateToLocalMillis(endDateApi)

        dateField.editText.apply {
            isFocusable = false
            isCursorVisible = false
            setOnClickListener {
                val cal = Calendar.getInstance()
                ContractUiHelper.parseDateToLocalMillis(dateField.text)?.let { cal.timeInMillis = it }
                DatePickerDialog(
                    this@LandlordContractDetailActivity,
                    { _, y, m, d ->
                        dateField.text = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
                ).apply {
                    minMillis?.let { datePicker.minDate = it }
                    maxMillis?.let { datePicker.maxDate = it }
                }.show()
            }
        }
        container.addView(dateField)

        MaterialAlertDialogBuilder(this)
            .setTitle("Xác nhận rời phòng")
            .setView(container)
            .setPositiveButton("Đồng ý") { _, _ ->
                val chosenDate = dateField.text.trim().ifEmpty { endDateApi }
                viewModel.leaveContract(tenantId, ContractMemberLeaveRequestDto(contractId, leftOn = chosenDate))
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showConfirmCheckoutDialog() {
        val now = Date()
        val todayApi = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(now)
        val todayDisplay = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(now)

        MaterialAlertDialogBuilder(this)
            .setTitle("Xác nhận trả phòng")
            .setMessage(
                "Xác nhận hoàn tất trả phòng cho hợp đồng này vào ngày $todayDisplay?\n\n" +
                    "Lưu ý: Hóa đơn tháng hiện tại cần được phát hành và thanh toán xong trước khi trả phòng. " +
                    "Sau khi hoàn tất, phòng sẽ chuyển sang trạng thái Bảo trì."
            )
            .setPositiveButton("Xác nhận") { _, _ ->
                viewModel.completeCheckout(contractId, completedOn = todayApi)
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    companion object {
        const val EXTRA_CONTRACT_ID = "extra_contract_id"
        const val EXTRA_ROOM_NAME = "extra_room_name"

        fun newIntent(context: Context, contractId: String, roomName: String): Intent {
            return Intent(context, LandlordContractDetailActivity::class.java).apply {
                putExtra(EXTRA_CONTRACT_ID, contractId)
                putExtra(EXTRA_ROOM_NAME, roomName)
            }
        }
    }
}
