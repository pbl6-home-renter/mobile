package com.rentify.app.tenant.ui.moderation

import android.content.Context
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.data.repository.moderation.ModerationRepositoryImpl
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.ModerationApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.core.network.dto.moderation.ReportSubmitRequestDto
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.tenant.databinding.BottomSheetTenantReportUserBinding
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

object TenantReportUserBottomSheetHelper {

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
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val sheetBinding = BottomSheetTenantReportUserBinding.inflate(LayoutInflater.from(context))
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

        sheetBinding.btnCancelReport.setOnSingleClickListener { dialog.dismiss() }
        sheetBinding.btnSubmitReport.setOnSingleClickListener {
            val description = sheetBinding.etReportDescription.text.trim()
            if (description.length < 10 || description.length > 1000) {
                onError("Mô tả vi phạm phải từ 10 đến 1000 ký tự")
                return@setOnSingleClickListener
            }

            sheetBinding.btnSubmitReport.isEnabled = false
            lifecycleOwner.lifecycleScope.launch {
                val tokenDataStore = TokenDataStore(context.applicationContext)
                val api = NetworkClient.createService<ModerationApiService>(
                    tokenProvider = { runBlocking { tokenDataStore.accessToken.first() } }
                )
                val repo = ModerationRepositoryImpl(api)
                val res = repo.submitReport(
                    ReportSubmitRequestDto(
                        reportedUserId = reportedUserId,
                        category = selectedCategory,
                        description = description,
                        contextType = contextType,
                        contextId = contextId
                    )
                )
                sheetBinding.btnSubmitReport.isEnabled = true
                when (res) {
                    is NetworkResult.Success -> {
                        dialog.dismiss()
                        onSuccess("Đã gửi báo cáo vi phạm")
                    }
                    is NetworkResult.ApiError -> {
                        onError(res.error?.message ?: "Không thể gửi báo cáo")
                    }
                    else -> onError("Lỗi kết nối mạng")
                }
            }
        }

        dialog.show()
    }
}
