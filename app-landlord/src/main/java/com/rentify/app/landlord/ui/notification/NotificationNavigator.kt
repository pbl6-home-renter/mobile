package com.rentify.app.landlord.ui.notification

import android.content.Context
import android.content.Intent
import com.rentify.app.core.network.dto.notification.NotificationListResponseDto
import com.rentify.app.landlord.ui.billing.LandlordInvoiceDetailActivity
import com.rentify.app.landlord.ui.billing.LandlordInvoicesActivity
import com.rentify.app.landlord.ui.contract.LandlordContractDetailActivity
import com.rentify.app.landlord.ui.contract.LandlordContractsActivity
import com.rentify.app.landlord.ui.operations.LandlordIssueDetailActivity
import com.rentify.app.landlord.ui.operations.LandlordIssuesActivity

object NotificationNavigator {

    fun resolveIntent(context: Context, item: NotificationListResponseDto): Intent? {
        val (segment, id) = parseDeepLink(item.deepLink)
        return when {
            segment == SEGMENT_INVOICES && id != null ->
                Intent(context, LandlordInvoiceDetailActivity::class.java)
                    .putExtra(LandlordInvoiceDetailActivity.EXTRA_INVOICE_ID, id)
            segment == SEGMENT_ISSUES && id != null ->
                Intent(context, LandlordIssueDetailActivity::class.java)
                    .putExtra(LandlordIssueDetailActivity.EXTRA_ISSUE_ID, id)
            segment == SEGMENT_CONTRACTS && id != null ->
                LandlordContractDetailActivity.newIntent(context, id, "")
            item.type.equals(TYPE_INVOICE, ignoreCase = true) ->
                Intent(context, LandlordInvoicesActivity::class.java)
            item.type.equals(TYPE_ISSUE, ignoreCase = true) ->
                Intent(context, LandlordIssuesActivity::class.java)
            else -> resolveContractIntent(context, item)
        }
    }

    private fun resolveContractIntent(context: Context, item: NotificationListResponseDto): Intent? {
        val contractIds = (item.data?.get(KEY_CONTRACT_IDS) as? List<*>)
            ?.filterIsInstance<String>()
            ?: return null
        return when (contractIds.size) {
            0 -> null
            1 -> LandlordContractDetailActivity.newIntent(context, contractIds.first(), "")
            else -> Intent(context, LandlordContractsActivity::class.java)
        }
    }

    private fun parseDeepLink(deepLink: String?): Pair<String?, String?> {
        val segments = deepLink
            ?.substringBefore('?')
            ?.split('/')
            ?.filter { it.isNotBlank() }
            ?: return null to null
        return segments.getOrNull(0) to segments.getOrNull(1)
    }

    private const val SEGMENT_INVOICES = "invoices"
    private const val SEGMENT_ISSUES = "issues"
    private const val SEGMENT_CONTRACTS = "contracts"
    private const val TYPE_INVOICE = "invoice"
    private const val TYPE_ISSUE = "issue"
    private const val KEY_CONTRACT_IDS = "contractIds"
}
