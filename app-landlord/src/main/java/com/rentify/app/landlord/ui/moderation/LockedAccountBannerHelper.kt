package com.rentify.app.landlord.ui.moderation

import android.content.Context
import androidx.core.view.isVisible
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.landlord.databinding.ViewLockedAccountBannerBinding
import com.rentify.app.landlord.ui.common.AccountLockSnapshot

object LockedAccountBannerHelper {
    fun bind(
        bannerBinding: ViewLockedAccountBannerBinding,
        snapshot: AccountLockSnapshot,
        context: Context
    ) {
        bannerBinding.root.isVisible = snapshot.isLocked
        if (!snapshot.isLocked) return

        bannerBinding.tvLockedBannerReason.text = if (!snapshot.lockReason.isNullOrBlank()) {
            "Lý do: ${snapshot.lockReason}. Tài khoản đang ở chế độ chỉ xem."
        } else {
            "Tài khoản đang bị hạn chế thao tác ghi. Bạn vẫn có thể xem dữ liệu hiện có hoặc gửi khiếu nại."
        }
        bannerBinding.btnOpenAccountAppeal.setOnSingleClickListener {
            context.startActivity(AccountLockedActivity.newIntent(context))
        }
    }
}
