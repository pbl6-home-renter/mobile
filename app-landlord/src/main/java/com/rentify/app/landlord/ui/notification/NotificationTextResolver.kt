package com.rentify.app.landlord.ui.notification

import android.content.Context
import androidx.annotation.StringRes
import com.rentify.app.core.ui.push.PushText
import com.rentify.app.landlord.R

object NotificationTextResolver {

    fun resolve(context: Context, title: String, body: String, data: Map<String, Any?>): PushText {
        keyedText(context, data["messageKey"] as? String, data)?.let { return it }
        return PushText(
            title = codeText(context, title) ?: title.ifBlank { context.getString(R.string.notification_title_default) },
            body = codeText(context, body) ?: body
        )
    }

    private fun keyedText(context: Context, messageKey: String?, data: Map<String, Any?>): PushText? {
        val buildingName = (data["buildingName"] as? String)?.takeIf { it.isNotBlank() }
        return when (messageKey) {
            "issue.created" -> text(context, R.string.notification_msg_issue_created_title, R.string.notification_msg_issue_created_body)
            "issue.updated" -> text(context, R.string.notification_msg_issue_updated_title, R.string.notification_msg_issue_updated_body)
            "issue.cancelled" -> text(context, R.string.notification_msg_issue_cancelled_title, R.string.notification_msg_issue_cancelled_body)
            "building.approved" -> PushText(
                context.getString(R.string.notification_msg_building_approved_title),
                buildingName?.let { context.getString(R.string.notification_msg_building_approved_body_named, it) }
                    ?: context.getString(R.string.notification_msg_building_approved_body)
            )
            "building.rejected" -> PushText(
                context.getString(R.string.notification_msg_building_rejected_title),
                buildingName?.let { context.getString(R.string.notification_msg_building_rejected_body_named, it) }
                    ?: context.getString(R.string.notification_msg_building_rejected_body)
            )
            "user.locked" -> text(context, R.string.notification_USER_ACCOUNT_LOCKED_TITLE, R.string.notification_USER_ACCOUNT_LOCKED_BODY)
            "user.unlocked" -> text(context, R.string.notification_USER_ACCOUNT_UNLOCKED_TITLE, R.string.notification_USER_ACCOUNT_UNLOCKED_BODY)
            "contract.activated" -> text(context, R.string.notification_msg_contract_activated_title, R.string.notification_msg_contract_activated_body)
            "contract.checked_out" -> text(context, R.string.notification_msg_contract_checked_out_title, R.string.notification_msg_contract_checked_out_body)
            "contract.member_added" -> text(context, R.string.notification_msg_contract_member_added_title, R.string.notification_msg_contract_member_added_body)
            "contract.member_linked" -> text(context, R.string.notification_msg_contract_member_linked_title, R.string.notification_msg_contract_member_linked_body)
            "contract.member_left" -> text(context, R.string.notification_msg_contract_member_left_title, R.string.notification_msg_contract_member_left_body)
            "contract.suspended" -> text(context, R.string.notification_CONTRACT_SUSPENDED_TITLE, R.string.notification_CONTRACT_SUSPENDED_BODY)
            "contract.lock_decision_required" -> text(context, R.string.notification_CONTRACT_LOCK_DECISION_REQUIRED_TITLE, R.string.notification_CONTRACT_LOCK_DECISION_REQUIRED_BODY)
            "contract.restored" -> text(context, R.string.notification_CONTRACT_RESTORED_TITLE, R.string.notification_CONTRACT_RESTORED_BODY)
            "contract.terminated_by_lock" -> text(context, R.string.notification_CONTRACT_TERMINATED_TITLE, R.string.notification_CONTRACT_TERMINATED_BODY)
            else -> null
        }
    }

    private fun text(context: Context, @StringRes title: Int, @StringRes body: Int) =
        PushText(context.getString(title), context.getString(body))

    private fun codeText(context: Context, raw: String): String? {
        val resId = when (raw) {
            "USER_ACCOUNT_LOCKED_TITLE" -> R.string.notification_USER_ACCOUNT_LOCKED_TITLE
            "USER_ACCOUNT_LOCKED_BODY" -> R.string.notification_USER_ACCOUNT_LOCKED_BODY
            "USER_ACCOUNT_UNLOCKED_TITLE" -> R.string.notification_USER_ACCOUNT_UNLOCKED_TITLE
            "USER_ACCOUNT_UNLOCKED_BODY" -> R.string.notification_USER_ACCOUNT_UNLOCKED_BODY
            "CONTRACT_SUSPENDED_TITLE" -> R.string.notification_CONTRACT_SUSPENDED_TITLE
            "CONTRACT_SUSPENDED_BODY" -> R.string.notification_CONTRACT_SUSPENDED_BODY
            "CONTRACT_LOCK_DECISION_REQUIRED_TITLE" -> R.string.notification_CONTRACT_LOCK_DECISION_REQUIRED_TITLE
            "CONTRACT_LOCK_DECISION_REQUIRED_BODY" -> R.string.notification_CONTRACT_LOCK_DECISION_REQUIRED_BODY
            "CONTRACT_RESTORED_TITLE" -> R.string.notification_CONTRACT_RESTORED_TITLE
            "CONTRACT_RESTORED_BODY" -> R.string.notification_CONTRACT_RESTORED_BODY
            "CONTRACT_TERMINATED_TITLE" -> R.string.notification_CONTRACT_TERMINATED_TITLE
            "CONTRACT_TERMINATED_BODY" -> R.string.notification_CONTRACT_TERMINATED_BODY
            else -> return null
        }
        return context.getString(resId)
    }
}
