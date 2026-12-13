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
        val roomName = (data["roomName"] as? String)?.takeIf { it.isNotBlank() }
        val memberName = (data["memberName"] as? String)?.takeIf { it.isNotBlank() }
        val contractCode = (data["contractCode"] as? String)?.takeIf { it.isNotBlank() }
        val leftOn = (data["leftOn"] as? String)?.takeIf { it.isNotBlank() }
        val roomLocation = listOfNotNull(roomName, buildingName).joinToString(" • ").takeIf { it.isNotBlank() }

        return when (messageKey) {
            "issue.created" -> text(context, R.string.notification_msg_issue_created_title, R.string.notification_msg_issue_created_body)
            "issue.updated" -> text(context, R.string.notification_msg_issue_updated_title, R.string.notification_msg_issue_updated_body)
            "issue.cancelled" -> text(context, R.string.notification_msg_issue_cancelled_title, R.string.notification_msg_issue_cancelled_body)
            "invoice.issued" -> PushText(
                "Hóa đơn mới",
                roomLocation?.let { "Hóa đơn kỳ mới cho $it đã được phát hành." } ?: "Bạn có hóa đơn mới được phát hành."
            )
            "invoice.voided" -> PushText(
                "Hóa đơn đã bị hủy",
                roomLocation?.let { "Hóa đơn của $it đã được hủy." } ?: "Một hóa đơn đã bị hủy."
            )
            "building.pending_review" -> PushText(
                "Tòa nhà chờ duyệt",
                buildingName?.let { "Tòa nhà $it đang chờ ban quản trị phê duyệt." } ?: "Có tòa nhà đang chờ phê duyệt."
            )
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
            "appeal.rejected" -> PushText(
                "Khiếu nại bị từ chối",
                "Đơn khiếu nại mở khóa tài khoản của bạn chưa được chấp nhận. Nhấn để xem chi tiết."
            )
            "contract.activated" -> PushText(
                context.getString(R.string.notification_msg_contract_activated_title),
                if (contractCode != null || roomLocation != null) {
                    "Hợp đồng ${contractCode ?: ""} ${roomLocation?.let { "($it)" } ?: ""} đã chính thức có hiệu lực.".trim()
                } else {
                    context.getString(R.string.notification_msg_contract_activated_body)
                }
            )
            "contract.checked_out" -> PushText(
                context.getString(R.string.notification_msg_contract_checked_out_title),
                if (contractCode != null || roomLocation != null) {
                    "Hợp đồng ${contractCode ?: ""} ${roomLocation?.let { "($it)" } ?: ""} đã hoàn tất trả phòng.".trim()
                } else {
                    context.getString(R.string.notification_msg_contract_checked_out_body)
                }
            )
            "contract.member_added" -> PushText(
                context.getString(R.string.notification_msg_contract_member_added_title),
                if (memberName != null || roomLocation != null) {
                    "${memberName ?: "Thành viên mới"} vừa được thêm vào hợp đồng${roomLocation?.let { " tại $it" } ?: ""}."
                } else {
                    context.getString(R.string.notification_msg_contract_member_added_body)
                }
            )
            "contract.member_linked" -> PushText(
                context.getString(R.string.notification_msg_contract_member_linked_title),
                if (memberName != null || roomLocation != null) {
                    "${memberName ?: "Khách thuê"} đã liên kết tài khoản với hợp đồng${roomLocation?.let { " tại $it" } ?: ""}."
                } else {
                    context.getString(R.string.notification_msg_contract_member_linked_body)
                }
            )
            "contract.member_left" -> PushText(
                context.getString(R.string.notification_msg_contract_member_left_title),
                if (memberName != null || roomLocation != null || leftOn != null) {
                    "${memberName ?: "Một thành viên"} đã rời hợp đồng${roomLocation?.let { " tại $it" } ?: ""}${leftOn?.let { " ngày $it" } ?: ""}."
                } else {
                    context.getString(R.string.notification_msg_contract_member_left_body)
                }
            )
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
