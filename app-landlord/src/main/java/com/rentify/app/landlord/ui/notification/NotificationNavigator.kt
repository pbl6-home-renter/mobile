package com.rentify.app.landlord.ui.notification

import android.content.Context
import android.content.Intent
import com.rentify.app.landlord.ui.billing.LandlordInvoiceDetailActivity
import com.rentify.app.landlord.ui.billing.LandlordInvoicesActivity
import com.rentify.app.landlord.ui.chat.LandlordChatDetailActivity
import com.rentify.app.landlord.ui.contract.LandlordContractDetailActivity
import com.rentify.app.landlord.ui.contract.LandlordContractsActivity
import com.rentify.app.landlord.ui.moderation.AccountLockedActivity
import com.rentify.app.landlord.ui.operations.LandlordIssueDetailActivity
import com.rentify.app.landlord.ui.operations.LandlordIssuesActivity
import com.rentify.app.landlord.ui.property.BuildingDetailActivity

object NotificationNavigator {

    fun resolveIntent(
        context: Context,
        type: String,
        deepLink: String?,
        data: Map<String, Any?>
    ): Intent? {
        resolveFromData(context, data)?.let { return it }
        resolveFromDeepLink(context, deepLink, data)?.let { return it }
        return when (type.lowercase()) {
            TYPE_INVOICE -> Intent(context, LandlordInvoicesActivity::class.java)
            TYPE_ISSUE -> Intent(context, LandlordIssuesActivity::class.java)
            TYPE_CONTRACT -> Intent(context, LandlordContractsActivity::class.java)
            TYPE_BUILDING, TYPE_SYSTEM -> Intent(context, LandlordNotificationsActivity::class.java)
            else -> null
        }
    }

    private fun resolveFromData(context: Context, data: Map<String, Any?>): Intent? {
        val messageKey = data["messageKey"] as? String
        if (messageKey == "appeal.rejected" || messageKey == "user.locked") {
            return AccountLockedActivity.newIntent(context)
        }
        idOf(data, KEY_ISSUE_ID)?.let {
            return Intent(context, LandlordIssueDetailActivity::class.java)
                .putExtra(LandlordIssueDetailActivity.EXTRA_ISSUE_ID, it)
        }
        idOf(data, KEY_INVOICE_ID)?.let {
            return Intent(context, LandlordInvoiceDetailActivity::class.java)
                .putExtra(LandlordInvoiceDetailActivity.EXTRA_INVOICE_ID, it)
        }
        idOf(data, KEY_BUILDING_ID)?.let { return BuildingDetailActivity.newIntent(context, it) }
        idOf(data, KEY_CONTRACT_ID)?.let { return LandlordContractDetailActivity.newIntent(context, it, "") }
        idOf(data, KEY_CONVERSATION_ID)?.let {
            return chatDetailIntent(context, it, data)
        }
        val contractIds = (data[KEY_CONTRACT_IDS] as? List<*>)?.filterIsInstance<String>().orEmpty()
        return when (contractIds.size) {
            0 -> null
            1 -> LandlordContractDetailActivity.newIntent(context, contractIds.first(), "")
            else -> Intent(context, LandlordContractsActivity::class.java)
        }
    }

    private fun resolveFromDeepLink(
        context: Context,
        deepLink: String?,
        data: Map<String, Any?>
    ): Intent? {
        val segments = deepLink
            ?.substringBefore('?')
            ?.split('/')
            ?.filter { it.isNotBlank() }
            ?: return null
        val id = segments.getOrNull(1) ?: return null
        return when (segments.first()) {
            SEGMENT_INVOICES -> Intent(context, LandlordInvoiceDetailActivity::class.java)
                .putExtra(LandlordInvoiceDetailActivity.EXTRA_INVOICE_ID, id)
            SEGMENT_ISSUES -> Intent(context, LandlordIssueDetailActivity::class.java)
                .putExtra(LandlordIssueDetailActivity.EXTRA_ISSUE_ID, id)
            SEGMENT_BUILDINGS -> BuildingDetailActivity.newIntent(context, id)
            SEGMENT_CONTRACTS -> LandlordContractDetailActivity.newIntent(context, id, "")
            SEGMENT_CONVERSATIONS -> chatDetailIntent(context, id, data)
            else -> null
        }
    }

    private fun chatDetailIntent(
        context: Context,
        conversationId: String,
        data: Map<String, Any?>
    ): Intent {
        val chatTitle = (data["senderName"] as? String)?.takeIf { it.isNotBlank() }
            ?: (data["title"] as? String)?.takeIf { it.isNotBlank() }
        return Intent(context, LandlordChatDetailActivity::class.java).apply {
            putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_ID, conversationId)
            if (chatTitle != null) {
                putExtra(LandlordChatDetailActivity.EXTRA_CONVERSATION_TITLE, chatTitle)
            }
        }
    }

    private fun idOf(data: Map<String, Any?>, key: String): String? =
        (data[key] as? String)?.takeIf { it.isNotBlank() }

    private const val KEY_ISSUE_ID = "issueId"
    private const val KEY_INVOICE_ID = "invoiceId"
    private const val KEY_BUILDING_ID = "buildingId"
    private const val KEY_CONTRACT_ID = "contractId"
    private const val KEY_CONTRACT_IDS = "contractIds"
    private const val KEY_CONVERSATION_ID = "conversationId"
    private const val SEGMENT_INVOICES = "invoices"
    private const val SEGMENT_ISSUES = "issues"
    private const val SEGMENT_BUILDINGS = "buildings"
    private const val SEGMENT_CONTRACTS = "contracts"
    private const val SEGMENT_CONVERSATIONS = "conversations"
    private const val TYPE_INVOICE = "invoice"
    private const val TYPE_ISSUE = "issue"
    private const val TYPE_CONTRACT = "contract"
    private const val TYPE_BUILDING = "building"
    private const val TYPE_SYSTEM = "system"
}
