package com.rentify.app.core.data.repository.push

import com.rentify.app.core.data.local.datastore.AppDataStore
import com.rentify.app.core.network.adapter.NetworkResult
import kotlinx.coroutines.flow.first

class PushDeviceRegistrar(
    private val repository: PushDeviceRepository,
    private val appDataStore: AppDataStore
) {

    suspend fun register(token: String): Boolean {
        return when (val result = repository.registerDevice(token)) {
            is NetworkResult.Success -> {
                result.data.data?.id?.let { appDataStore.setPushDeviceId(it) }
                true
            }
            else -> false
        }
    }

    suspend fun unregister() {
        val deviceId = appDataStore.pushDeviceId.first() ?: return
        repository.unregisterDevice(deviceId)
        appDataStore.clearPushDeviceId()
    }
}
