package com.rentify.app.tenant.push

import android.content.Context
import com.rentify.app.core.ui.push.PushText
import com.rentify.app.tenant.R
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

object TenantNotificationTextResolver {

    fun resolve(context: Context, title: String, body: String, data: Map<String, Any?>): PushText {
        keyedText(context, data["messageKey"] as? String, data)?.let { return it }
        botReminderText(title, data)?.let { return it }
        return PushText(
            title = codeText(context, title) ?: title.ifBlank { context.getString(R.string.push_title_default) },
            body = codeText(context, body) ?: body
        )
    }

    private fun botReminderText(title: String, data: Map<String, Any?>): PushText? {
        val code = (data["messageCode"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val params = parseParams(data["messageParameters"]) ?: return null
        val resolvedTitle = title.ifBlank { (data["senderName"] as? String).orEmpty().ifBlank { "Nhắc nhở tự động" } }

        val resolvedBody = when (code) {
            "BOT_REMINDER_INVOICE_ISSUED" -> {
                val invoiceCode = params.optString("invoiceCode", "").ifBlank { "---" }
                val period = params.optString("period", "")
                val amountRaw = params.opt("amount")?.toString()?.toLongOrNull()
                val amountStr = amountRaw?.let {
                    NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(it)
                } ?: params.optString("amount", "0")
                val periodPart = if (period.isNotBlank()) " kỳ $period" else ""
                "Thông báo: Hóa đơn $invoiceCode$periodPart có tổng tiền $amountStr đồng."
            }
            "BOT_REMINDER_CONTRACT_END_DATE" -> {
                val endDate = params.optString("endDate", "").ifBlank { "---" }
                "Thông báo: Ngày kết thúc hợp đồng thuê là $endDate."
            }
            else -> return null
        }
        return PushText(resolvedTitle, resolvedBody)
    }

    private fun parseParams(raw: Any?): JSONObject? = when (raw) {
        is JSONObject -> raw
        is Map<*, *> -> runCatching { JSONObject(raw) }.getOrNull()
        is String -> if (raw.trimStart().startsWith("{")) runCatching { JSONObject(raw) }.getOrNull() else null
        else -> null
    }

    private fun keyedText(context: Context, messageKey: String?, data: Map<String, Any?>): PushText? {
        val period = (data["period"] as? String)?.takeIf { it.isNotBlank() }
        val actorName = (data["actorDisplayName"] as? String)?.takeIf { it.isNotBlank() }
        return when (messageKey) {
            "issue.created" -> text(context, R.string.push_issue_created_title, R.string.push_issue_created_body)
            "issue.updated" -> text(context, R.string.push_issue_updated_title, R.string.push_issue_updated_body)
            "issue.cancelled" -> text(context, R.string.push_issue_cancelled_title, R.string.push_issue_cancelled_body)
            "invoice.issued" -> PushText(
                context.getString(R.string.push_invoice_issued_title),
                period?.let { context.getString(R.string.push_invoice_issued_body_period, it) }
                    ?: context.getString(R.string.push_invoice_issued_body)
            )
            "invoice.voided" -> PushText(
                context.getString(R.string.push_invoice_voided_title),
                period?.let { context.getString(R.string.push_invoice_voided_body_period, it) }
                    ?: context.getString(R.string.push_invoice_voided_body)
            )
            "match_request.created" -> PushText(
                context.getString(R.string.push_match_created_title),
                actorName?.let { context.getString(R.string.push_match_created_body_named, it) }
                    ?: context.getString(R.string.push_match_created_body)
            )
            "match_request.accepted" -> text(context, R.string.push_match_accepted_title, R.string.push_match_accepted_body)
            "match_request.rejected" -> text(context, R.string.push_match_rejected_title, R.string.push_match_rejected_body)
            "match_request.withdrawn" -> text(context, R.string.push_match_withdrawn_title, R.string.push_match_withdrawn_body)
            "contract.activated" -> text(context, R.string.push_contract_activated_title, R.string.push_contract_activated_body)
            "contract.checked_out" -> text(context, R.string.push_contract_checked_out_title, R.string.push_contract_checked_out_body)
            "contract.member_added" -> text(context, R.string.push_contract_member_added_title, R.string.push_contract_member_added_body)
            "contract.member_linked" -> text(context, R.string.push_contract_member_linked_title, R.string.push_contract_member_linked_body)
            "contract.member_left" -> text(context, R.string.push_contract_member_left_title, R.string.push_contract_member_left_body)
            "user.locked" -> text(context, R.string.push_user_locked_title, R.string.push_user_locked_body)
            "user.unlocked" -> text(context, R.string.push_user_unlocked_title, R.string.push_user_unlocked_body)
            else -> null
        }
    }

    private fun text(context: Context, title: Int, body: Int) =
        PushText(context.getString(title), context.getString(body))

    private fun codeText(context: Context, raw: String): String? {
        val resId = when (raw) {
            "INVOICE_ISSUED_TITLE" -> R.string.push_invoice_issued_title
            "INVOICE_ISSUED_BODY" -> R.string.push_invoice_issued_body
            "ISSUE_CREATED_TITLE" -> R.string.push_issue_created_title
            "ISSUE_CREATED_BODY" -> R.string.push_issue_created_body
            "USER_ACCOUNT_LOCKED_TITLE" -> R.string.push_user_locked_title
            "USER_ACCOUNT_LOCKED_BODY" -> R.string.push_user_locked_body
            "USER_ACCOUNT_UNLOCKED_TITLE" -> R.string.push_user_unlocked_title
            "USER_ACCOUNT_UNLOCKED_BODY" -> R.string.push_user_unlocked_body
            else -> return null
        }
        return context.getString(resId)
    }
}
