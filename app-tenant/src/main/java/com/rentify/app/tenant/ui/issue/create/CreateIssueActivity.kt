package com.rentify.app.tenant.ui.issue.create

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.InputFilter
import android.view.LayoutInflater
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.tenant.R
import com.rentify.app.tenant.databinding.ActivityCreateIssueBinding
import com.rentify.app.tenant.databinding.ItemIssuePhotoBinding
import com.rentify.app.tenant.ui.chat.detail.PhotoViewerDialogFragment
import com.rentify.app.tenant.ui.issue.IssueUiHelper
import com.rentify.app.tenant.ui.issue.detail.IssueDetailActivity
import kotlinx.coroutines.launch

class CreateIssueActivity : BaseActivity<ActivityCreateIssueBinding>(ActivityCreateIssueBinding::inflate) {

    private val roomId: String by lazy {
        intent.getStringExtra(EXTRA_ROOM_ID).orEmpty()
    }

    private val roomName: String by lazy {
        intent.getStringExtra(EXTRA_ROOM_NAME).orEmpty()
    }

    private val viewModel: CreateIssueViewModel by viewModels {
        CreateIssueViewModelFactory(this, roomId)
    }

    private val pickMultiplePhotosLauncher = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(CreateIssueViewModel.MAX_PHOTOS)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.addPhotoUris(uris)
        }
    }

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = true)

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        binding.tvRoomName.text = if (roomName.isNotEmpty()) roomName else "Phòng của bạn"

        setupCategoryChips()
        setupUrgencyChips()
        setupListeners()
    }

    private fun setupCategoryChips() {
        binding.chipGroupCategory.setOnCheckedStateChangeListener { _, checkedIds ->
            val category = when (checkedIds.firstOrNull()) {
                R.id.chipPlumbing -> "PLUMBING"
                R.id.chipElectrical -> "ELECTRICAL"
                R.id.chipAppliance -> "APPLIANCE"
                R.id.chipStructural -> "STRUCTURAL"
                R.id.chipSecurity -> "SECURITY"
                else -> "OTHER"
            }
            viewModel.setCategory(category)
        }
    }

    private fun setupUrgencyChips() {
        binding.chipGroupUrgency.setOnCheckedStateChangeListener { _, checkedIds ->
            val urgency = when (checkedIds.firstOrNull()) {
                R.id.chipUrgencyLow -> "LOW"
                R.id.chipUrgencyMedium -> "MEDIUM"
                R.id.chipUrgencyHigh -> "HIGH"
                R.id.chipUrgencyEmergency -> "EMERGENCY"
                else -> "MEDIUM"
            }
            viewModel.setUrgency(urgency)
        }
    }

    private fun setupListeners() {
        binding.etTitle.editText.filters = arrayOf(InputFilter.LengthFilter(TITLE_MAX_LENGTH))

        binding.btnAddPhoto.setOnSingleClickListener {
            pickMultiplePhotosLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        binding.btnSubmitIssue.setOnSingleClickListener {
            binding.etTitle.setError(null)
            val title = binding.etTitle.text
            val description = binding.etDescription.text?.toString().orEmpty()
            viewModel.submitIssue(title, description) { uri ->
                IssueUiHelper.compressImageToJpegBytes(this@CreateIssueActivity, uri)
            }
        }
    }

    private fun renderSelectedPhotos(uris: List<Uri>) {
        binding.tvPhotoCount.text = "${uris.size}/${CreateIssueViewModel.MAX_PHOTOS} ảnh"
        binding.btnAddPhoto.isVisible = uris.size < CreateIssueViewModel.MAX_PHOTOS
        binding.containerSelectedPhotos.removeAllViews()

        val inflater = LayoutInflater.from(this)
        uris.forEach { uri ->
            val itemBinding = ItemIssuePhotoBinding.inflate(inflater, binding.containerSelectedPhotos, false)
            itemBinding.ivPhoto.load(uri) {
                crossfade(true)
            }
            itemBinding.btnRemovePhoto.isVisible = true
            itemBinding.btnRemovePhoto.setOnSingleClickListener {
                viewModel.removePhotoUri(uri)
            }
            itemBinding.cardPhoto.setOnSingleClickListener {
                PhotoViewerDialogFragment.newInstance(uri.toString())
                    .show(supportFragmentManager, "PhotoViewer")
            }
            binding.containerSelectedPhotos.addView(itemBinding.root)
        }
    }

    override fun observeData() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.isLoading.collect { isLoading ->
                        binding.pbLoading.visibility = if (isLoading) android.view.View.VISIBLE else android.view.View.GONE
                        binding.btnSubmitIssue.isEnabled = !isLoading
                        binding.btnAddPhoto.isEnabled = !isLoading
                        binding.btnSubmitIssue.text = if (isLoading) "Đang gửi báo cáo..." else "Gửi báo cáo sự cố"
                    }
                }

                launch {
                    viewModel.selectedPhotoUris.collect { uris ->
                        renderSelectedPhotos(uris)
                    }
                }

                launch {
                    viewModel.uiEvent.collect { event ->
                        when (event) {
                            is CreateIssueUiEvent.ValidationError -> {
                                binding.etTitle.setError(event.message)
                                showError(event.message)
                            }
                            is CreateIssueUiEvent.ShowError -> {
                                showError(event.message)
                            }
                            is CreateIssueUiEvent.Success -> {
                                showSuccess(event.message)
                                setResult(Activity.RESULT_OK)
                                if (event.issueId.isNotEmpty()) {
                                    IssueDetailActivity.start(this@CreateIssueActivity, event.issueId)
                                }
                                finish()
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val TITLE_MAX_LENGTH = 255
        private const val EXTRA_ROOM_ID = "EXTRA_ROOM_ID"
        private const val EXTRA_ROOM_NAME = "EXTRA_ROOM_NAME"

        fun start(context: Context, roomId: String, roomName: String) {
            val intent = Intent(context, CreateIssueActivity::class.java).apply {
                putExtra(EXTRA_ROOM_ID, roomId)
                putExtra(EXTRA_ROOM_NAME, roomName)
            }
            context.startActivity(intent)
        }
    }
}

