package com.rentify.app.tenant.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.tenantAppDataStore: DataStore<Preferences> by preferencesDataStore(name = "rentify_tenant_app_prefs")

class TenantAppPreferences(private val context: Context) {

    suspend fun hasPromptedLocationPermission(): Boolean {
        return context.tenantAppDataStore.data
            .map { it[KEY_LOCATION_PERMISSION_PROMPTED] ?: false }
            .first()
    }

    suspend fun setLocationPermissionPrompted(prompted: Boolean = true) {
        context.tenantAppDataStore.edit { preferences ->
            preferences[KEY_LOCATION_PERMISSION_PROMPTED] = prompted
        }
    }

    companion object {
        private val KEY_LOCATION_PERMISSION_PROMPTED = booleanPreferencesKey("location_permission_prompted")
    }
}
