package com.rentify.app.landlord.push

import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import com.rentify.app.core.data.local.datastore.AppDataStore
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.data.repository.push.PushDeviceRegistrar
import com.rentify.app.core.data.repository.push.PushDeviceRepositoryImpl
import com.rentify.app.core.network.api.NotificationApiService
import com.rentify.app.core.network.client.NetworkClient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class PushRegistration(context: Context) {

    private val tokenDataStore = TokenDataStore(context.applicationContext)
    private val registrar: PushDeviceRegistrar

    init {
        val tokenProvider: () -> String? = { runBlocking { tokenDataStore.accessToken.first() } }
        val repository = PushDeviceRepositoryImpl(
            NetworkClient.createService<NotificationApiService>(tokenProvider = tokenProvider)
        )
        registrar = PushDeviceRegistrar(repository, AppDataStore(context.applicationContext))
    }

    suspend fun registerCurrentToken() {
        if (tokenDataStore.accessToken.first().isNullOrBlank()) return
        val token = fetchToken() ?: return
        registrar.register(token)
    }

    suspend fun registerToken(token: String) {
        if (tokenDataStore.accessToken.first().isNullOrBlank()) return
        registrar.register(token)
    }

    suspend fun unregister() {
        registrar.unregister()
    }

    private suspend fun fetchToken(): String? = suspendCancellableCoroutine { continuation ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            continuation.resume(if (task.isSuccessful) task.result else null)
        }
    }
}
