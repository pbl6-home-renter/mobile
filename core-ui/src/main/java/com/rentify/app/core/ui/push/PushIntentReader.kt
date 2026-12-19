package com.rentify.app.core.ui.push

import android.content.Intent
import android.os.Bundle

object PushIntentReader {

    private const val SYSTEM_PUSH_PREFIX = "google."
    private const val SYSTEM_PUSH_MESSAGE_ID = "google.message_id"

    fun read(source: Intent?): FcmPayload? {
        val extras = source?.extras ?: return null
        val isPush = extras.getBoolean(PushNotificationPresenter.EXTRA_FROM_PUSH, false) ||
            extras.containsKey(SYSTEM_PUSH_MESSAGE_ID)
        if (!isPush) return null
        val raw = extras.keySet()
            .filterNot { it.startsWith(SYSTEM_PUSH_PREFIX) || it == PushNotificationPresenter.EXTRA_FROM_PUSH }
            .mapNotNull { key -> extras.getString(key)?.let { key to it } }
            .toMap()
        source.replaceExtras(Bundle())
        return FcmPayload.from(raw)
    }
}
