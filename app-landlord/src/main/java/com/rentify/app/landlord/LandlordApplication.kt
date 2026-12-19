package com.rentify.app.landlord

import android.app.Application
import com.rentify.app.core.data.local.datastore.DataStoreTokenRefresher
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.core.ui.push.PushSetup
import com.rentify.app.landlord.ui.property.BuildingSetupPrefs

class LandlordApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        NetworkClient.tokenRefresher = DataStoreTokenRefresher(this)
        PushSetup.init(this)
        BuildingSetupPrefs.init(this)
    }
}
