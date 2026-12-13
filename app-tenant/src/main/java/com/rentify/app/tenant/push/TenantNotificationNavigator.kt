package com.rentify.app.tenant.push

import android.content.Context
import android.content.Intent
import com.rentify.app.core.ui.push.FcmPayload
import com.rentify.app.tenant.MainActivity
import com.rentify.app.tenant.R
import com.rentify.app.tenant.ui.chat.detail.ChatDetailActivity
import com.rentify.app.tenant.ui.contract.detail.ContractDetailActivity
import com.rentify.app.tenant.ui.invoice.detail.InvoiceDetailActivity
import com.rentify.app.tenant.ui.issue.detail.IssueDetailActivity
import com.rentify.app.tenant.ui.moderation.TenantAccountLockedActivity
import com.rentify.app.tenant.ui.notification.TenantNotificationsActivity

object TenantNotificationNavigator {

    fun open(context: Context, payload: FcmPayload): Boolean {
        val data = payload.data
        val segments = payload.deepLink
            ?.substringBefore('?')
            ?.split('/')
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val deepLinkId = segments.getOrNull(1)

        val messageKey = data["messageKey"] as? String
        if (messageKey == "user.locked" || messageKey == "appeal.rejected") {
            context.startActivity(TenantAccountLockedActivity.newIntent(context))
            return true
        }

        val issueId = idOf(data, KEY_ISSUE_ID) ?: deepLinkId.takeIf { segments.firstOrNull() == SEGMENT_ISSUES }
        val invoiceId = idOf(data, KEY_INVOICE_ID) ?: deepLinkId.takeIf { segments.firstOrNull() == SEGMENT_INVOICES }
        val contractId = idOf(data, KEY_CONTRACT_ID) ?: deepLinkId.takeIf { segments.firstOrNull() == SEGMENT_CONTRACTS }
        val conversationId = idOf(data, KEY_CONVERSATION_ID) ?: deepLinkId.takeIf { segments.firstOrNull() == SEGMENT_CONVERSATIONS }

        when {
            issueId != null -> IssueDetailActivity.start(context, issueId)
            invoiceId != null -> InvoiceDetailActivity.start(context, invoiceId)
            contractId != null -> ContractDetailActivity.start(context, contractId)
            conversationId != null -> context.startActivity(
                ChatDetailActivity.createIntent(context, conversationId, recipientName = payload.title.takeIf { it.isNotBlank() })
            )
            idOf(data, KEY_MATCH_REQUEST_ID) != null -> context.startActivity(
                Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TARGET_TAB_ID, R.id.nav_matching)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            payload.type.equals("system", ignoreCase = true) || segments.firstOrNull() == "notifications" -> {
                TenantNotificationsActivity.start(context)
            }
            else -> return false
        }
        return true
    }

    private fun idOf(data: Map<String, Any?>, key: String): String? =
        (data[key] as? String)?.takeIf { it.isNotBlank() }

    private const val KEY_ISSUE_ID = "issueId"
    private const val KEY_INVOICE_ID = "invoiceId"
    private const val KEY_CONTRACT_ID = "contractId"
    private const val KEY_CONVERSATION_ID = "conversationId"
    private const val KEY_MATCH_REQUEST_ID = "matchRequestId"
    private const val SEGMENT_ISSUES = "issues"
    private const val SEGMENT_INVOICES = "invoices"
    private const val SEGMENT_CONTRACTS = "contracts"
    private const val SEGMENT_CONVERSATIONS = "conversations"
}
