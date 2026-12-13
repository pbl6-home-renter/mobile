package com.rentify.app.landlord.ui.moderation

import android.content.Context
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.data.repository.moderation.ModerationRepositoryImpl
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.MediaApiService
import com.rentify.app.core.network.api.ModerationApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.core.network.dto.moderation.ReportSubmitRequestDto
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.landlord.data.repository.LandlordMediaRepositoryImpl
import com.rentify.app.landlord.databinding.BottomSheetReportUserBinding
import com.rentify.app.landlord.ui.common.LandlordAccountLockState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

object ReportUserBottomSheetHelper {

    private val categories = listOf(
        "fraud" to "Lừa đảo",
        "fake_listing" to "Tin đăng giả",
        "harassment" to "Quấy rối",
        "spam" to "Spam, quảng cáo",
        "impersonation" to "Mạo danh",
        "inappropriate_content" to "Nội dung không phù hợp",
        "other" to "Khác"
    )

    fun show(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        reportedUserId: String,
        targetName: String?,
        contextType: String?,
        contextId: String?,
        onPickEvidenceImages: ((onImagesPicked: (List<Pair<ByteArray, String>>) -> Unit) -> Unit)? = null,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (LandlordAccountLockState.isLocked) {
            onError("Tài khoản đang bị khóa, không thể gửi báo cáo vi phạm")
            return
        }

        val sheetBinding = BottomSheetReportUserBinding.inflate(LayoutInflater.from(context))
        val dialog = BottomSheetDialog(context)
        dialog.setContentView(sheetBinding.root)
        dialog.enableClearFocusOnTouchOutside()

        if (!targetName.isNullOrBlank()) {
            sheetBinding.tvReportTargetSubtitle.text = "Báo cáo tài khoản: $targetName"
        }

        val labels = categories.map { it.second }
        val adapter = ArrayAdapter(context, android.R.layout.simple_dropdown_item_1line, labels)
        sheetBinding.actvReportCategory.setAdapter(adapter)
        var selectedCategory = categories.last().first
        sheetBinding.actvReportCategory.setText(categories.last().second, false)
        sheetBinding.actvReportCategory.setOnItemClickListener { _, _, position, _ ->
            selectedCategory = categories[position].first
        }

        var selectedEvidences: List<Pair<ByteArray, String>> = emptyList()
        if (onPickEvidenceImages == null) {
            sheetBinding.btnPickReportImages.isEnabled = false
        } else {
            sheetBinding.btnPickReportImages.setOnSingleClickListener {
                onPickEvidenceImages { picked ->
                    selectedEvidences = picked.take(3)
                    sheetBinding.tvReportEvidenceCount.text = if (selectedEvidences.isEmpty()) {
                        "Chưa chọn ảnh"
                    } else {
                        "Đã chọn ${selectedEvidences.size} ảnh"
                    }
                }
            }
        }

        sheetBinding.btnCancelReport.setOnSingleClickListener { dialog.dismiss() }
        sheetBinding.btnSubmitReport.setOnSingleClickListener {
            val description = sheetBinding.etReportDescription.text.trim()
            if (description.length < 10 || description.length > 1000) {
                onError("Mô tả vi phạm phải từ 10 đến 1000 ký tự")
                return@setOnSingleClickListener
            }

            val currentUserId = LandlordAccountLockState.state.value.userId
            if (selectedEvidences.isNotEmpty() && currentUserId.isNullOrBlank()) {
                onError("Không xác định được tài khoản để tải ảnh bằng chứng")
                return@setOnSingleClickListener
            }

            sheetBinding.btnSubmitReport.isEnabled = false
            lifecycleOwner.lifecycleScope.launch {
                val tokenDataStore = TokenDataStore(context.applicationContext)
                val tokenProvider: () -> String? = { runBlocking { tokenDataStore.accessToken.first() } }
                val mediaApi = NetworkClient.createService<MediaApiService>(tokenProvider = tokenProvider)
                val moderationApi = NetworkClient.createService<ModerationApiService>(tokenProvider = tokenProvider)
                val mediaRepo = LandlordMediaRepositoryImpl(mediaApi)
                val moderationRepo = ModerationRepositoryImpl(moderationApi)

                val evidenceIds = mutableListOf<String>()
                for ((bytes, fileName) in selectedEvidences) {
                    val contentType = when {
                        fileName.endsWith(".png", ignoreCase = true) -> "image/png"
                        fileName.endsWith(".webp", ignoreCase = true) -> "image/webp"
                        else -> "image/jpeg"
                    }
                    when (val upload = mediaRepo.uploadMedia(
                        ownerType = "user",
                        ownerId = currentUserId!!,
                        purpose = "report_evidence",
                        fileBytes = bytes,
                        fileName = fileName,
                        contentType = contentType
                    )) {
                        is NetworkResult.Success -> evidenceIds.add(upload.data.id)
                        is NetworkResult.ApiError -> {
                            sheetBinding.btnSubmitReport.isEnabled = true
                            onError(upload.error?.message ?: "Tải ảnh bằng chứng thất bại")
                            return@launch
                        }
                        is NetworkResult.NetworkError -> {
                            sheetBinding.btnSubmitReport.isEnabled = true
                            onError("Lỗi kết nối mạng khi tải ảnh")
                            return@launch
                        }
                        is NetworkResult.UnknownError -> {
                            sheetBinding.btnSubmitReport.isEnabled = true
                            onError("Không thể tải ảnh bằng chứng")
                            return@launch
                        }
                    }
                }

                val hasContext = !contextType.isNullOrBlank() && !contextId.isNullOrBlank()
                val request = ReportSubmitRequestDto(
                    reportedUserId = reportedUserId,
                    category = selectedCategory,
                    description = description,
                    evidenceMediaIds = evidenceIds.takeIf { it.isNotEmpty() },
                    contextType = if (hasContext) contextType else null,
                    contextId = if (hasContext) contextId else null
                )
                when (val result = moderationRepo.submitReport(request)) {
                    is NetworkResult.Success -> {
                        dialog.dismiss()
                        onSuccess("Đã gửi báo cáo vi phạm")
                    }
                    is NetworkResult.ApiError -> {
                        sheetBinding.btnSubmitReport.isEnabled = true
                        onError(result.error?.message ?: "Không thể gửi báo cáo vi phạm")
                    }
                    is NetworkResult.NetworkError -> {
                        sheetBinding.btnSubmitReport.isEnabled = true
                        onError("Lỗi kết nối mạng")
                    }
                    is NetworkResult.UnknownError -> {
                        sheetBinding.btnSubmitReport.isEnabled = true
                        onError("Không thể gửi báo cáo vi phạm")
                    }
                }
            }
        }

        dialog.show()
    }
}
