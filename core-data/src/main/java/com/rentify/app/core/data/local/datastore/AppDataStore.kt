package com.rentify.app.core.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "rentify_app_prefs")

class AppDataStore(private val context: Context) {

    val isOnboardingCompleted: Flow<Boolean> = context.appPreferencesDataStore.data.map { preferences ->
        preferences[KEY_ONBOARDING_COMPLETED] ?: false
    }

    suspend fun setOnboardingCompleted(completed: Boolean = true) {
        context.appPreferencesDataStore.edit { preferences ->
            preferences[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    val isNotificationPermissionPrompted: Flow<Boolean> = context.appPreferencesDataStore.data.map { preferences ->
        preferences[KEY_NOTIFICATION_PERMISSION_PROMPTED] ?: false
    }

    suspend fun setNotificationPermissionPrompted() {
        context.appPreferencesDataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_PERMISSION_PROMPTED] = true
        }
    }

    val pushDeviceId: Flow<String?> = context.appPreferencesDataStore.data.map { preferences ->
        preferences[KEY_PUSH_DEVICE_ID]
    }

    suspend fun setPushDeviceId(deviceId: String) {
        context.appPreferencesDataStore.edit { preferences ->
            preferences[KEY_PUSH_DEVICE_ID] = deviceId
        }
    }

    suspend fun clearPushDeviceId() {
        context.appPreferencesDataStore.edit { preferences ->
            preferences.remove(KEY_PUSH_DEVICE_ID)
        }
    }

    companion object {
        private val KEY_NOTIFICATION_PERMISSION_PROMPTED = booleanPreferencesKey("notification_permission_prompted")
        private val KEY_PUSH_DEVICE_ID = stringPreferencesKey("push_device_id")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}
