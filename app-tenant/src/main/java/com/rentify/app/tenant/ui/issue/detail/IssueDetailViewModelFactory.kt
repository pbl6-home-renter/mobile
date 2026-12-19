package com.rentify.app.tenant.ui.issue.detail

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.api.IssueApiService
import com.rentify.app.core.network.api.MediaApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.tenant.data.repository.TenantIssueRepositoryImpl
import com.rentify.app.tenant.data.repository.TenantMediaRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class IssueDetailViewModelFactory(
    private val context: Context,
    private val issueId: String
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(IssueDetailViewModel::class.java)) {
            val tokenDataStore = TokenDataStore(context.applicationContext)
            val tokenProvider: () -> String? = {
                runBlocking { tokenDataStore.accessToken.first() }
            }

            val issueApiService = NetworkClient.createService<IssueApiService>(tokenProvider = tokenProvider)
            val mediaApiService = NetworkClient.createService<MediaApiService>(tokenProvider = tokenProvider)
            val issueRepository = TenantIssueRepositoryImpl(issueApiService)
            val mediaRepository = TenantMediaRepositoryImpl(mediaApiService)

            return IssueDetailViewModel(
                issueId = issueId,
                issueRepository = issueRepository,
                mediaRepository = mediaRepository,
                tokenProvider = tokenProvider
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

