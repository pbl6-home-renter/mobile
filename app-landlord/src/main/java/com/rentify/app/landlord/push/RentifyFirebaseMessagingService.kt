package com.rentify.app.landlord.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RentifyFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        PushNotificationPresenter.show(applicationContext, payload, message.data)
    }
}
