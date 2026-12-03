package com.rentify.app.landlord.ui.tenant

import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import com.rentify.app.core.network.dto.contract.ContractTenantListItemDto
import com.rentify.app.landlord.R
import com.rentify.app.core.ui.R as CoreUiR

object TenantUiHelper {

    fun bindBadge(
        view: TextView,
        @StringRes textRes: Int,
        @ColorRes textColorRes: Int,
        @ColorRes backgroundColorRes: Int
    ) {
        view.setText(textRes)
        view.setTextColor(ContextCompat.getColor(view.context, textColorRes))
        ViewCompat.setBackgroundTintList(
            view,
            ContextCompat.getColorStateList(view.context, backgroundColorRes)
        )
    }

    fun bindScopeBadge(view: TextView, scope: String) {
        if (scope == TenantListViewModel.SCOPE_CURRENT) {
            bindBadge(
                view,
                R.string.tenant_status_current,
                CoreUiR.color.rentify_success,
                CoreUiR.color.rentify_card_invoice_bg
            )
        } else {
            bindBadge(
                view,
                R.string.tenant_status_history,
                CoreUiR.color.rentify_text_muted,
                CoreUiR.color.rentify_field_bg
            )
        }
    }

    fun bindLinkBadge(view: TextView, isLinked: Boolean) {
        if (isLinked) {
            bindBadge(
                view,
                R.string.tenant_linked,
                CoreUiR.color.rentify_primary,
                CoreUiR.color.rentify_card_near_bg
            )
        } else {
            bindBadge(
                view,
                R.string.tenant_unlinked,
                CoreUiR.color.rentify_warning_text,
                CoreUiR.color.rentify_warning_surface
            )
        }
    }

    fun displayName(view: TextView, item: ContractTenantListItemDto): String {
        return item.tenantName?.takeIf { it.isNotBlank() } ?: view.context.getString(R.string.tenant_unknown_name)
    }

    @StringRes
    fun contractStatusLabel(status: String): Int? = when (status.lowercase()) {
        "active" -> R.string.contract_status_active
        "signed" -> R.string.contract_status_signed
        "draft" -> R.string.contract_status_draft
        "suspended" -> R.string.contract_status_suspended
        "expired" -> R.string.contract_status_expired
        "terminated" -> R.string.contract_status_terminated
        else -> null
    }
}
