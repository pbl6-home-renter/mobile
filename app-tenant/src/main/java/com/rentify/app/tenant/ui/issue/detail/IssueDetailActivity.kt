package com.rentify.app.tenant.ui.issue.detail

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.rentify.app.core.network.client.NetworkConfig
import com.rentify.app.core.network.dto.issue.IssueReportDetailResponseDto
import com.rentify.app.core.ui.R as CoreR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.core.ui.extension.toVnd
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.tenant.databinding.ActivityIssueDetailBinding
import com.rentify.app.tenant.databinding.ItemIssuePhotoBinding
import com.rentify.app.tenant.ui.chat.detail.PhotoViewerDialogFragment
import com.rentify.app.tenant.ui.issue.IssueUiHelper
import kotlinx.coroutines.launch

class IssueDetailActivity : BaseActivity<ActivityIssueDetailBinding>(ActivityIssueDetailBinding::inflate) {

    private val issueId: String by lazy {
        intent.getStringExtra(EXTRA_ISSUE_ID).orEmpty()
    }

    private val viewModel: IssueDetailViewModel by viewModels {
        IssueDetailViewModelFactory(this, issueId)
    }

    private val pickPhotosLauncher = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(IssueDetailViewModel.MAX_PHOTOS)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.uploadPhotos(uris) { uri ->
                IssueUiHelper.compressImageToJpegBytes(this@IssueDetailActivity, uri)
            }
        }
    }

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = true)

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        binding.btnDetailAddPhoto.setOnSingleClickListener {
            pickPhotosLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        binding.btnCancelIssue.setOnSingleClickListener {
            showCancelConfirmationDialog()
        }
    }

    private fun showCancelConfirmationDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Hủy báo cáo sự cố")
            .setMessage("Bạn có chắc chắn muốn hủy báo cáo sự cố này không?")
            .setPositiveButton("Hủy sự cố") { _, _ ->
                viewModel.cancelIssue()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    override fun observeData() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        when (state) {
                            is UiState.Loading -> {
                                binding.progressBar.isVisible = true
                                binding.scrollViewContent.isVisible = false
                                binding.layoutBottomAction.isVisible = false
                            }
                            is UiState.Success -> {
                                binding.progressBar.isVisible = false
                                binding.scrollViewContent.isVisible = true
                                bindDetail(state.data)
                            }
                            is UiState.Error -> {
                                binding.progressBar.isVisible = false
                                showError(state.message)
                            }
                            is UiState.Idle -> {
                                binding.progressBar.isVisible = false
                            }
                        }
                    }
                }

                launch {
                    viewModel.isCancelling.collect { isCancelling ->
                        binding.btnCancelIssue.isEnabled = !isCancelling
                        binding.btnCancelIssue.text = if (isCancelling) "Đang hủy sự cố..." else "Hủy báo cáo sự cố"
                    }
                }

                launch {
                    viewModel.isUploadingPhotos.collect { isUploading ->
                        binding.progressBar.isVisible = isUploading || viewModel.uiState.value is UiState.Loading
                        binding.btnDetailAddPhoto.isEnabled = !isUploading
                    }
                }

                launch {
                    viewModel.uiEvent.collect { event ->
                        when (event) {
                            is IssueDetailUiEvent.ShowToast -> showError(event.message)
                            is IssueDetailUiEvent.ShowSuccess -> showSuccess(event.message)
                            is IssueDetailUiEvent.CancelSuccess -> showSuccess(event.message)
                        }
                    }
                }
            }
        }
    }

    private fun bindDetail(detail: IssueReportDetailResponseDto) {
        IssueUiHelper.applyNeutralStatusBadge(binding.tvStatusBadge, detail.status)
        IssueUiHelper.applyUrgencyText(binding.tvUrgencyBadge, detail.urgency)
        binding.tvTitle.text = detail.title
        binding.tvCreatedAt.text = "Gửi lúc: ${IssueUiHelper.formatDate(detail.createdAt).replaceFirst(" ", ", ")}"

        val location = buildString {
            if (!detail.roomName.isNullOrBlank()) append(detail.roomName)
            if (!detail.buildingName.isNullOrBlank()) {
                if (isNotEmpty()) append(" - ")
                append(detail.buildingName)
            }
        }
        binding.tvRoomLocation.text = if (location.isNotEmpty()) location else "Phòng của bạn"
        binding.tvCategory.text = IssueUiHelper.getCategoryLabel(detail.category)
        binding.ivCategoryIcon.setImageResource(IssueUiHelper.getCategoryIconResId(detail.category))

        if (!detail.reporterName.isNullOrBlank()) {
            binding.layoutReporter.isVisible = true
            binding.tvReporterName.text = detail.reporterName
        } else {
            binding.layoutReporter.isVisible = false
        }

        binding.tvDescription.text = if (!detail.description.isNullOrBlank()) {
            detail.description
        } else {
            "Không có mô tả chi tiết."
        }

        bindPhotos(detail)

        val hasResolutionInfo = !detail.assignedTo.isNullOrBlank() ||
                detail.repairCost != null ||
                !detail.resolutionNote.isNullOrBlank() ||
                !detail.closedAt.isNullOrBlank()

        binding.cardResolution.isVisible = hasResolutionInfo

        if (hasResolutionInfo) {
            if (!detail.assignedTo.isNullOrBlank()) {
                binding.layoutAssignedTo.isVisible = true
                binding.tvAssignedTo.text = detail.assignedTo
            } else {
                binding.layoutAssignedTo.isVisible = false
            }

            val cost = detail.repairCost
            if (cost != null) {
                binding.layoutRepairCost.isVisible = true
                binding.tvRepairCost.text = cost.toVnd()
            } else {
                binding.layoutRepairCost.isVisible = false
            }

            if (!detail.resolutionNote.isNullOrBlank()) {
                binding.layoutResolutionNote.isVisible = true
                binding.tvResolutionNote.text = detail.resolutionNote
            } else {
                binding.layoutResolutionNote.isVisible = false
            }

            if (!detail.closedAt.isNullOrBlank()) {
                binding.layoutClosedAt.isVisible = true
                binding.tvClosedAt.text = IssueUiHelper.formatDate(detail.closedAt)
            } else {
                binding.layoutClosedAt.isVisible = false
            }
        }

        val isOpen = detail.status.equals("open", ignoreCase = true) && detail.canCancel
        binding.layoutBottomAction.isVisible = isOpen
    }

    private fun bindPhotos(detail: IssueReportDetailResponseDto) {
        val photoIds = detail.issuePhotoMediaIds
        val statusLower = detail.status.lowercase()
        val canUpload = detail.canUploadPhotos &&
            photoIds.size < IssueDetailViewModel.MAX_PHOTOS &&
            (statusLower == "open" || statusLower == "in_progress")

        binding.cardPhotos.isVisible = photoIds.isNotEmpty() || canUpload
        binding.tvDetailPhotoCount.text = "${photoIds.size}/${IssueDetailViewModel.MAX_PHOTOS} ảnh"
        binding.btnDetailAddPhoto.isVisible = canUpload

        binding.containerDetailPhotos.removeAllViews()
        if (photoIds.isEmpty()) return

        val baseUrl = NetworkConfig().baseUrl
        val authToken = viewModel.getAuthToken()
        val inflater = LayoutInflater.from(this)

        photoIds.forEach { mediaId ->
            val mediaUrl = "${baseUrl}media/$mediaId"
            val itemBinding = ItemIssuePhotoBinding.inflate(inflater, binding.containerDetailPhotos, false)
            itemBinding.btnRemovePhoto.isVisible = false
            itemBinding.ivPhoto.load(mediaUrl) {
                crossfade(true)
                if (!authToken.isNullOrBlank()) {
                    addHeader("Authorization", "Bearer $authToken")
                }
                placeholder(CoreR.drawable.ic_image_outline)
                error(CoreR.drawable.ic_image_outline)
            }
            itemBinding.cardPhoto.setOnSingleClickListener {
                PhotoViewerDialogFragment.newInstance(mediaUrl, authToken)
                    .show(supportFragmentManager, "PhotoViewer")
            }
            binding.containerDetailPhotos.addView(itemBinding.root)
        }
    }

    companion object {
        private const val EXTRA_ISSUE_ID = "EXTRA_ISSUE_ID"

        fun start(context: Context, issueId: String) {
            val intent = Intent(context, IssueDetailActivity::class.java).apply {
                putExtra(EXTRA_ISSUE_ID, issueId)
            }
            context.startActivity(intent)
        }
    }
}
