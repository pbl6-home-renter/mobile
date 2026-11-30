package com.rentify.app.core.ui.push

import android.app.Application

object PushSetup {

    fun init(application: Application) {
        NotificationChannels.create(application)
        AppForegroundTracker.register(application)
    }
}
