package com.rentify.app.core.ui.push

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rentify.app.core.ui.R

data class PushText(val title: String, val body: String)

object PushNotificationPresenter {

    const val EXTRA_FROM_PUSH = "rentify_from_push"
    private const val MAX_DEDUP_IDS = 200
    private val recentIds = LinkedHashSet<String>()

    private fun isDuplicate(payload: FcmPayload): Boolean {
        val dedupKey = payload.notificationId?.let { "n:$it" }
            ?: payload.messageId?.let { "m:$it" }
            ?: return false
        synchronized(recentIds) {
            if (recentIds.contains(dedupKey)) return true
            if (recentIds.size >= MAX_DEDUP_IDS) {
                val oldest = recentIds.iterator().next()
                recentIds.remove(oldest)
            }
            recentIds.add(dedupKey)
            return false
        }
    }

    fun show(
        context: Context,
        payload: FcmPayload,
        raw: Map<String, String>,
        launchActivity: Class<out Activity>,
        text: PushText
    ) {
        if (!canPost(context)) return
        if (isDuplicate(payload)) return
        val notificationId = (payload.notificationId ?: payload.messageId ?: System.nanoTime().toString()).hashCode()

        val tapIntent = Intent(context, launchActivity).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_FROM_PUSH, true)
            raw.forEach { (key, value) -> putExtra(key, value) }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NotificationChannels.forType(payload.type))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    private fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}
