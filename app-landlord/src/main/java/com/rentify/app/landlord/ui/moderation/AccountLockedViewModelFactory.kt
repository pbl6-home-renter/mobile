package com.rentify.app.landlord.ui.moderation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.data.repository.moderation.ModerationRepositoryImpl
import com.rentify.app.core.data.repository.user.UserRepositoryImpl
import com.rentify.app.core.network.api.MediaApiService
import com.rentify.app.core.network.api.ModerationApiService
import com.rentify.app.core.network.api.UserApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.landlord.data.repository.LandlordMediaRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class AccountLockedViewModelFactory(
    private val context: Context
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val tokenDataStore = TokenDataStore(context.applicationContext)
        val tokenProvider: () -> String? = { runBlocking { tokenDataStore.accessToken.first() } }
        val moderationApi = NetworkClient.createService<ModerationApiService>(tokenProvider = tokenProvider)
        val userApi = NetworkClient.createService<UserApiService>(tokenProvider = tokenProvider)
        val mediaApi = NetworkClient.createService<MediaApiService>(tokenProvider = tokenProvider)
        return AccountLockedViewModel(
            moderationRepository = ModerationRepositoryImpl(moderationApi),
            userRepository = UserRepositoryImpl(userApi),
            mediaRepository = LandlordMediaRepositoryImpl(mediaApi)
        ) as T
    }
}
