package com.rentify.app.landlord.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.rentify.app.landlord.R

object NotificationChannels {

    const val SYSTEM = "rentify_system"
    const val ISSUE = "rentify_issue"
    const val INVOICE = "rentify_invoice"
    const val CHAT = "rentify_chat"

    fun create(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(SYSTEM, context.getString(R.string.push_channel_system), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(ISSUE, context.getString(R.string.push_channel_issue), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(INVOICE, context.getString(R.string.push_channel_invoice), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CHAT, context.getString(R.string.push_channel_chat), NotificationManager.IMPORTANCE_HIGH)
        )
        manager.createNotificationChannels(channels)
    }

    fun forType(type: String): String = when (type.lowercase()) {
        "issue" -> ISSUE
        "invoice" -> INVOICE
        "chat" -> CHAT
        else -> SYSTEM
    }
}
