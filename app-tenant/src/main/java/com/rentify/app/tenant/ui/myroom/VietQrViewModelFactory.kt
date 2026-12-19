package com.rentify.app.tenant.ui.myroom

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.api.PaymentApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.tenant.data.repository.TenantPaymentRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class VietQrViewModelFactory(
    private val context: Context
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val tokenDataStore = TokenDataStore(context.applicationContext)
        val tokenProvider: () -> String? = { runBlocking { tokenDataStore.accessToken.first() } }
        val repository = TenantPaymentRepositoryImpl(
            NetworkClient.createService<PaymentApiService>(tokenProvider = tokenProvider)
        )
        return VietQrViewModel(repository) as T
    }
}
