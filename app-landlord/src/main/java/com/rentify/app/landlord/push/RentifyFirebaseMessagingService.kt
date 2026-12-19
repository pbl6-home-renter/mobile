package com.rentify.app.landlord.push

import android.app.Activity
import com.rentify.app.core.ui.push.BasePushMessagingService
import com.rentify.app.core.ui.push.FcmPayload
import com.rentify.app.core.ui.push.PushText
import com.rentify.app.landlord.MainActivity
import com.rentify.app.landlord.ui.notification.NotificationTextResolver

class RentifyFirebaseMessagingService : BasePushMessagingService() {

    override val launchActivity: Class<out Activity> = MainActivity::class.java

    override fun resolveText(payload: FcmPayload): PushText =
        NotificationTextResolver.resolve(this, payload.title, payload.body, payload.data)
}
