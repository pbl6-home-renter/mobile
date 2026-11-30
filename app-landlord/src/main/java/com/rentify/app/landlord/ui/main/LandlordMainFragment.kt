package com.rentify.app.landlord.ui.main

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.rentify.app.core.data.local.datastore.AppDataStore
import com.rentify.app.core.ui.permission.PermissionPromptPresets
import com.rentify.app.core.ui.permission.RentifyPermissionBottomSheet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.fragment.app.Fragment
import com.rentify.app.core.ui.base.BaseFragment
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.R as CoreR
import com.rentify.app.core.ui.view.RentifyFloatingBottomBar
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.FragmentLandlordMainBinding
import com.rentify.app.landlord.ui.chat.LandlordChatFragment
import com.rentify.app.landlord.ui.dashboard.DashboardFragment
import com.rentify.app.landlord.ui.operations.OperationsHubFragment
import com.rentify.app.landlord.ui.profile.LandlordProfileFragment
import com.rentify.app.landlord.ui.property.PropertiesFragment

class LandlordMainFragment : BaseFragment<FragmentLandlordMainBinding>(FragmentLandlordMainBinding::inflate),
    DashboardFragment.DashboardListener,
    LandlordProfileFragment.LandlordProfileListener {

    interface LandlordMainListener {
        fun onLandlordLogoutRequested()
    }

    private var listener: LandlordMainListener? = null
    private var activeFragment: Fragment? = null

    private val dashboardFragment by lazy { DashboardFragment.newInstance() }
    private val propertiesFragment by lazy { PropertiesFragment.newInstance() }
    private val operationsFragment by lazy { OperationsHubFragment.newInstance() }
    private val chatFragment by lazy { LandlordChatFragment.newInstance() }
    private val profileFragment by lazy { LandlordProfileFragment.newInstance() }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        listener = context as? LandlordMainListener
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun initView() {
        binding.root.applySystemBarsPadding(top = false, bottom = true)
        setupBottomNavigation()
        askNotificationPermissionOnce()
    }

    private fun askNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return
        val appDataStore = AppDataStore(requireContext().applicationContext)
        viewLifecycleOwner.lifecycleScope.launch {
            if (appDataStore.isNotificationPermissionPrompted.first()) return@launch
            if (!isAdded || childFragmentManager.isStateSaved) return@launch
            RentifyPermissionBottomSheet.show(
                fragmentManager = childFragmentManager,
                config = PermissionPromptPresets.notifications(),
                onShown = {
                    viewLifecycleOwner.lifecycleScope.launch { appDataStore.setNotificationPermissionPrompted() }
                },
                onPrimaryClick = {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            )
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNav.setTabs(
            listOf(
                RentifyFloatingBottomBar.TabItem(R.id.nav_dashboard, R.string.nav_landlord_dashboard, CoreR.drawable.ic_nav_dashboard),
                RentifyFloatingBottomBar.TabItem(R.id.nav_properties, R.string.nav_landlord_properties, CoreR.drawable.ic_nav_properties),
                RentifyFloatingBottomBar.TabItem(R.id.nav_operations, R.string.nav_landlord_operations, CoreR.drawable.ic_nav_operations),
                RentifyFloatingBottomBar.TabItem(R.id.nav_chat, R.string.nav_landlord_chat, CoreR.drawable.ic_nav_chat),
                RentifyFloatingBottomBar.TabItem(R.id.nav_profile, R.string.nav_landlord_profile, CoreR.drawable.ic_nav_profile)
            )
        )

        switchTab(dashboardFragment, TAG_DASHBOARD)

        binding.bottomNav.setOnTabSelectedListener { tabId ->
            when (tabId) {
                R.id.nav_dashboard -> {
                    switchTab(dashboardFragment, TAG_DASHBOARD)
                    true
                }
                R.id.nav_properties -> {
                    switchTab(propertiesFragment, TAG_PROPERTIES)
                    true
                }
                R.id.nav_operations -> {
                    switchTab(operationsFragment, TAG_OPERATIONS)
                    true
                }
                R.id.nav_chat -> {
                    switchTab(chatFragment, TAG_CHAT)
                    true
                }
                R.id.nav_profile -> {
                    switchTab(profileFragment, TAG_PROFILE)
                    true
                }
                else -> false
            }
        }
    }

    private fun switchTab(targetFragment: Fragment, tag: String) {
        if (activeFragment === targetFragment) return

        val transaction = childFragmentManager.beginTransaction()

        activeFragment?.let {
            transaction.hide(it)
        }

        val existing = childFragmentManager.findFragmentByTag(tag)
        if (existing == null) {
            transaction.add(R.id.childNavContainer, targetFragment, tag)
        } else {
            transaction.show(existing)
        }

        transaction.commit()
        activeFragment = targetFragment
    }

    override fun onNavigateToProperties() {
        switchTab(propertiesFragment, TAG_PROPERTIES)
        binding.bottomNav.setSelectedTab(R.id.nav_properties)
    }

    override fun onNavigateToOperations(tabIndex: Int) {
        switchTab(operationsFragment, TAG_OPERATIONS)
        binding.bottomNav.setSelectedTab(R.id.nav_operations)
    }

    override fun onLandlordLogoutRequested() {
        listener?.onLandlordLogoutRequested()
    }

    companion object {
        private const val TAG_DASHBOARD = "tag_dashboard"
        private const val TAG_PROPERTIES = "tag_properties"
        private const val TAG_OPERATIONS = "tag_operations"
        private const val TAG_CHAT = "tag_chat"
        private const val TAG_PROFILE = "tag_profile"

        fun newInstance(): LandlordMainFragment = LandlordMainFragment()
    }
}

