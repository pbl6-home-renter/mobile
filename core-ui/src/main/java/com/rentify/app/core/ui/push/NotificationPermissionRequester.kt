package com.rentify.app.core.ui.push

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.rentify.app.core.data.local.datastore.AppDataStore
import com.rentify.app.core.ui.permission.PermissionPromptPresets
import com.rentify.app.core.ui.permission.RentifyPermissionBottomSheet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NotificationPermissionRequester(private val fragment: Fragment) {

    private val launcher = fragment.registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    fun askOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val context = fragment.requireContext()
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return
        val appDataStore = AppDataStore(context.applicationContext)
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            if (appDataStore.isNotificationPermissionPrompted.first()) return@launch
            if (!fragment.isAdded || fragment.childFragmentManager.isStateSaved) return@launch
            RentifyPermissionBottomSheet.show(
                fragmentManager = fragment.childFragmentManager,
                config = PermissionPromptPresets.notifications(),
                onShown = {
                    fragment.viewLifecycleOwner.lifecycleScope.launch { appDataStore.setNotificationPermissionPrompted() }
                },
                onPrimaryClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            )
        }
    }
}
