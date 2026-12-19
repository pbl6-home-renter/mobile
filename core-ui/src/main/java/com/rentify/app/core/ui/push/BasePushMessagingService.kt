package com.rentify.app.core.ui.push

import android.app.Activity
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

abstract class BasePushMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    protected abstract val launchActivity: Class<out Activity>

    protected abstract fun resolveText(payload: FcmPayload): PushText

    override fun onNewToken(token: String) {
        serviceScope.launch {
            PushRegistration(applicationContext).registerToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val payload = FcmPayload.from(
            raw = message.data,
            fallbackTitle = message.notification?.title,
            fallbackBody = message.notification?.body
        ) ?: return
        if (payload.isChat && AppForegroundTracker.isForeground) return
        PushNotificationPresenter.show(applicationContext, payload, message.data, launchActivity, resolveText(payload))
    }
}
