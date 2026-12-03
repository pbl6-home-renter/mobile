package com.rentify.app.tenant.ui.explore

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.data.repository.administrative.AdministrativeUnitsRepositoryImpl
import com.rentify.app.core.data.repository.user.UserRepositoryImpl
import com.rentify.app.core.network.api.AdministrativeUnitsApiService
import com.rentify.app.core.network.api.BuildingApiService
import com.rentify.app.core.network.api.RoomApiService
import com.rentify.app.core.network.api.UserApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.tenant.data.local.TenantAppPreferences
import com.rentify.app.tenant.data.local.TenantDevPreferences
import com.rentify.app.tenant.data.location.TenantLocationResolver
import com.rentify.app.tenant.data.repository.BuildingWardResolver
import com.rentify.app.tenant.data.repository.MyRoomHubLoader
import com.rentify.app.tenant.data.repository.PopularAreasProvider
import com.rentify.app.tenant.data.repository.TenantBuildingRepositoryImpl
import com.rentify.app.tenant.data.repository.TenantRoomRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class ExploreViewModelFactory(
    private val context: Context
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ExploreViewModel::class.java)) {
            val appContext = context.applicationContext
            val tokenDataStore = TokenDataStore(appContext)
            val tenantDevPreferences = TenantDevPreferences(appContext)
            val tenantAppPreferences = TenantAppPreferences(appContext)
            val locationResolver = TenantLocationResolver(appContext)

            val tokenProvider: () -> String? = {
                runBlocking { tokenDataStore.accessToken.first() }
            }

            val authRetrofit = NetworkClient.createRetrofit(
                okHttpClient = NetworkClient.createOkHttpClient(tokenProvider = tokenProvider)
            )
            val roomApiService = authRetrofit.create(RoomApiService::class.java)
            val userApiService = authRetrofit.create(UserApiService::class.java)
            val adminApiService = authRetrofit.create(AdministrativeUnitsApiService::class.java)

            val buildingWardResolver = BuildingWardResolver(NetworkClient.createService<BuildingApiService>())
            val roomRepository = TenantRoomRepositoryImpl(roomApiService, buildingWardResolver)
            val buildingRepository = TenantBuildingRepositoryImpl(roomRepository, buildingWardResolver)
            val hubLoader = MyRoomHubLoader.create(tokenDataStore, tokenProvider, roomRepository)
            val userRepository = UserRepositoryImpl(userApiService)
            val administrativeUnitsRepository = AdministrativeUnitsRepositoryImpl(adminApiService)
            val popularAreasProvider = PopularAreasProvider(administrativeUnitsRepository, locationResolver)

            return ExploreViewModel(
                roomRepository = roomRepository,
                buildingRepository = buildingRepository,
                hubLoader = hubLoader,
                userRepository = userRepository,
                popularAreasProvider = popularAreasProvider,
                locationResolver = locationResolver,
                tokenDataStore = tokenDataStore,
                tenantDevPreferences = tenantDevPreferences,
                tenantAppPreferences = tenantAppPreferences
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
