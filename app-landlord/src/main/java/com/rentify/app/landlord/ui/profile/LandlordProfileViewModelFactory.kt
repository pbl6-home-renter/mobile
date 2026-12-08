package com.rentify.app.landlord.ui.profile

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.data.repository.user.UserRepositoryImpl
import com.rentify.app.core.network.api.MediaApiService
import com.rentify.app.core.network.api.PaymentApiService
import com.rentify.app.core.network.api.UserApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.landlord.data.repository.LandlordMediaRepositoryImpl
import com.rentify.app.landlord.data.repository.LandlordPaymentRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class LandlordProfileViewModelFactory(private val context: Context) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LandlordProfileViewModel::class.java)) {
            val tokenDataStore = TokenDataStore(context.applicationContext)
            val tokenProvider: () -> String? = { runBlocking { tokenDataStore.accessToken.first() } }
            val userRepository = UserRepositoryImpl(
                NetworkClient.createService<UserApiService>(tokenProvider = tokenProvider)
            )
            val mediaRepository = LandlordMediaRepositoryImpl(
                NetworkClient.createService<MediaApiService>(tokenProvider = tokenProvider),
                NetworkClient.createService<MediaApiService>(tokenProvider = { null })
            )
            val paymentRepository = LandlordPaymentRepositoryImpl(
                NetworkClient.createService<PaymentApiService>(tokenProvider = tokenProvider)
            )
            return LandlordProfileViewModel(userRepository, mediaRepository, paymentRepository, tokenDataStore) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
