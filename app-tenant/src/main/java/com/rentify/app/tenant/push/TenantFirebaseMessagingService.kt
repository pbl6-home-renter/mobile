package com.rentify.app.tenant.push

import android.app.Activity
import com.rentify.app.core.ui.push.BasePushMessagingService
import com.rentify.app.core.ui.push.FcmPayload
import com.rentify.app.core.ui.push.PushText
import com.rentify.app.tenant.MainActivity

class TenantFirebaseMessagingService : BasePushMessagingService() {

    override val launchActivity: Class<out Activity> = MainActivity::class.java

    override fun resolveText(payload: FcmPayload): PushText =
        TenantNotificationTextResolver.resolve(this, payload.title, payload.body, payload.data)
}
