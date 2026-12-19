package com.rentify.app.landlord.ui.tenant

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.api.ContractApiService
import com.rentify.app.core.network.api.RoomApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.landlord.data.repository.LandlordContractRepositoryImpl
import com.rentify.app.landlord.data.repository.LandlordRoomRepositoryImpl
import com.rentify.app.landlord.data.repository.LandlordTenantRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class TenantViewModelFactory(private val context: Context) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val tokenDataStore = TokenDataStore(context.applicationContext)
        val tokenProvider = { runBlocking { tokenDataStore.accessToken.first() } }
        val tenantRepository = LandlordTenantRepositoryImpl(
            NetworkClient.createService<ContractApiService>(tokenProvider = tokenProvider)
        )
        return when {
            modelClass.isAssignableFrom(TenantListViewModel::class.java) ->
                TenantListViewModel(tenantRepository) as T
            modelClass.isAssignableFrom(TenantDetailViewModel::class.java) -> {
                val contractApi = NetworkClient.createService<ContractApiService>(tokenProvider = tokenProvider)
                val roomRepository = LandlordRoomRepositoryImpl(
                    NetworkClient.createService<RoomApiService>(tokenProvider = tokenProvider)
                )
                TenantDetailViewModel(
                    tenantRepository = tenantRepository,
                    roomRepository = roomRepository,
                    contractRepository = LandlordContractRepositoryImpl(contractApi)
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
