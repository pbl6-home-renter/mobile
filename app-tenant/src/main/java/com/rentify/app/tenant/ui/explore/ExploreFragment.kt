package com.rentify.app.tenant.ui.explore

import android.Manifest
import android.animation.ValueAnimator
import android.content.Context
import android.view.View
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.viewModels
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.viewpager2.widget.MarginPageTransformer
import androidx.viewpager2.widget.ViewPager2
import coil.load
import com.rentify.app.core.network.dto.room.RoomPublicListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseFragment
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showIf
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.core.ui.extension.toVnd
import com.rentify.app.core.ui.permission.PermissionPromptPresets
import com.rentify.app.core.ui.permission.PermissionPromptState
import com.rentify.app.core.ui.permission.RentifyPermissionBottomSheet
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.tenant.R
import com.rentify.app.tenant.databinding.FragmentExploreBinding
import com.rentify.app.tenant.databinding.ViewMyRoomCardBinding
import com.rentify.app.tenant.ui.building.BuildingCardAdapter
import com.rentify.app.tenant.ui.building.BuildingDetailActivity
import com.rentify.app.tenant.ui.building.BuildingListActivity
import com.rentify.app.tenant.ui.dialog.LoginFeature
import com.rentify.app.tenant.ui.dialog.showLoginRequiredSheet
import com.rentify.app.tenant.ui.invoice.detail.InvoiceDetailActivity
import com.rentify.app.tenant.ui.issue.create.CreateIssueActivity
import com.rentify.app.tenant.ui.room.detail.RoomDetailActivity
import com.rentify.app.tenant.ui.search.RoomFilter
import com.rentify.app.tenant.ui.search.SearchResultActivity

class ExploreFragment : BaseFragment<FragmentExploreBinding>(FragmentExploreBinding::inflate) {

    interface ExploreListener {
        fun onNavigateToLoginRequested()
        fun onNavigateToLoginForTabRequested(targetTabId: Int)
        fun onNavigateToChatRequested()
        fun onNavigateToMatchingRequested()
        fun onNavigateToMyRoomRequested()
    }

    private var listener: ExploreListener? = null

    private val viewModel: ExploreViewModel by viewModels {
        ExploreViewModelFactory(requireContext())
    }

    private lateinit var roomAdapter: RoomForYouAdapter
    private lateinit var popularAreaAdapter: PopularAreaAdapter
    private lateinit var buildingAdapter: BuildingCardAdapter
    private var myRoomCardsAdapter: MyRoomCardsAdapter? = null
    private var myRoomBinding: ViewMyRoomCardBinding? = null

    private val skeletonPulseAnimation by lazy {
        AlphaAnimation(0.45f, 1.0f).apply {
            duration = 750L
            repeatMode = Animation.REVERSE
            repeatCount = Animation.INFINITE
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (granted) {
            viewModel.loadPopularAreas()
        }
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        listener = parentFragment as? ExploreListener ?: context as? ExploreListener
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    override fun initView() {
        updateStatusBarIcons()
        setupStatusBarInsets()
        setupRecyclerViews()
        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        updateStatusBarIcons()
        viewModel.refreshPopularAreasIfAccessChanged()
    }

    private fun updateStatusBarIcons() {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        }
    }

    private fun setupStatusBarInsets() {
        val initialPaddingTop = binding.layoutHeaderContent.paddingTop
        val initialPaddingStart = binding.layoutHeaderContent.paddingStart
        val initialPaddingEnd = binding.layoutHeaderContent.paddingEnd
        val initialPaddingBottom = binding.layoutHeaderContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val statusBarTop = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top
            binding.layoutHeaderContent.setPaddingRelative(
                initialPaddingStart,
                initialPaddingTop + statusBarTop,
                initialPaddingEnd,
                initialPaddingBottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)
    }

    override fun observeData() {
        viewModel.isLoggedIn.collectWhenStarted { loggedIn ->
            binding.layoutGuestHeader.showIf(!loggedIn)
            binding.layoutUserHeader.showIf(loggedIn)
        }

        viewModel.currentUser.collectWhenStarted { user ->
            if (user != null) {
                binding.tvUserName.text = extractCallingName(user.name)
            } else {
                binding.tvUserName.text = "bạn"
            }
        }

        viewModel.hasRoomVisible.collectWhenStarted { hasRoom ->
            binding.containerMyRoom.showIf(hasRoom)
        }

        viewModel.myRoomsList.collectWhenStarted { roomsList ->
            if (roomsList.isEmpty()) {
                binding.containerMyRoom.visibility = View.GONE
            } else if (roomsList.size == 1) {
                val myRoom = ensureMyRoomBinding()
                binding.containerMyRoom.visibility = View.VISIBLE
                myRoom.containerSingleRoom.visibility = View.VISIBLE
                myRoom.containerMultiRooms.visibility = View.GONE
                myRoom.containerIndicator.visibility = View.GONE

                MyRoomCardBinder.bind(
                    binding = myRoom.layoutSingleCard,
                    hub = roomsList[0],
                    onCardClick = { listener?.onNavigateToMyRoomRequested() },
                    onPayInvoice = { _, invoice ->
                        InvoiceDetailActivity.start(requireContext(), invoice.id)
                    },
                    onContactLandlord = {
                        if (viewModel.isLoggedIn.value) {
                            listener?.onNavigateToChatRequested()
                        } else {
                            showLoginRequiredSheet(LoginFeature.MESSAGES) {
                                listener?.onNavigateToLoginForTabRequested(R.id.nav_chat)
                            }
                        }
                    },
                    onReportIssue = { hub ->
                        if (viewModel.isLoggedIn.value) {
                            CreateIssueActivity.start(requireContext(), hub.room.id, hub.room.name)
                        } else {
                            showLoginRequiredSheet(LoginFeature.MY_ROOM) {
                                listener?.onNavigateToLoginForTabRequested(R.id.nav_my_room)
                            }
                        }
                    }
                )
            } else {
                val myRoom = ensureMyRoomBinding()
                binding.containerMyRoom.visibility = View.VISIBLE
                myRoom.containerSingleRoom.visibility = View.GONE
                myRoom.containerMultiRooms.visibility = View.VISIBLE
                myRoom.containerIndicator.visibility = View.VISIBLE

                myRoomCardsAdapter?.submitList(roomsList) {
                    val targetPage = viewModel.savedRoomPageIndex.coerceIn(0, roomsList.size - 1)
                    myRoom.pagerMyRooms.setCurrentItem(targetPage, false)
                    updateRoomDots(targetPage, roomsList.size)
                }
            }
        }

        viewModel.hasUnpaidInvoice.collectWhenStarted { hasUnpaid ->
            binding.viewInvoiceBadge.showIf(hasUnpaid)
        }

        viewModel.roomsState.collectWhenStarted { state ->
            binding.swipeRefreshLayout.isRefreshing = false

            when (state) {
                is UiState.Loading -> {
                    if (roomAdapter.currentList.isEmpty()) {
                        startRoomsSkeleton()
                        binding.layoutEmptyState.root.visibility = View.GONE
                        binding.layoutErrorState.root.visibility = View.GONE
                    }
                }
                is UiState.Success<List<RoomPublicListResponseDto>> -> {
                    stopRoomsSkeleton()
                    roomAdapter.submitList(state.data) {
                        updateLoadingMoreVisibility()
                    }
                    binding.layoutEmptyState.root.showIf(state.data.isEmpty())
                    binding.layoutErrorState.root.visibility = View.GONE
                }
                is UiState.Error -> {
                    stopRoomsSkeleton()
                    if (roomAdapter.currentList.isEmpty()) {
                        binding.layoutErrorState.root.visibility = View.VISIBLE
                        binding.layoutEmptyState.root.visibility = View.GONE
                    } else {
                        showError(state.message)
                    }
                }
                else -> Unit
            }
        }

        viewModel.favoriteError.collectWhenStarted { message ->
            showError(message)
        }

        viewModel.buildings.collectWhenStarted { buildings ->
            buildingAdapter.submitList(buildings)
            binding.layoutBuildings.showIf(buildings.isNotEmpty())
        }

        viewModel.isLoadingMore.collectWhenStarted {
            updateLoadingMoreVisibility()
        }

        viewModel.hasMorePages.collectWhenStarted {
            updateLoadingMoreVisibility()
        }

        viewModel.popularAreas.collectWhenStarted { areas ->
            popularAreaAdapter.submitList(areas)
        }

        viewModel.shouldPromptLocationPermission.collectWhenStarted {
            showLocationPermissionSheet(PermissionPromptState.INITIAL)
        }
    }

    private fun setupRecyclerViews() {
        roomAdapter = RoomForYouAdapter(
            onRoomClick = { room ->
                val fullAddress = listOf(room.address, room.ward, room.province)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(", ")
                RoomDetailActivity.start(
                    context = requireContext(),
                    roomId = room.id,
                    isFavorited = room.isFavorited,
                    fallbackAddress = fullAddress
                )
            },
            onFavoriteClick = { room ->
                if (viewModel.isLoggedIn.value) {
                    viewModel.toggleFavorite(room)
                } else {
                    showLoginRequiredSheet(LoginFeature.PROFILE) {
                        listener?.onNavigateToLoginRequested()
                    }
                }
            }
        )
        binding.rvRooms.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = roomAdapter
        }

        buildingAdapter = BuildingCardAdapter { building ->
            BuildingDetailActivity.start(requireContext(), building.id)
        }
        binding.rvBuildings.apply {
            layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
            adapter = buildingAdapter
        }

        popularAreaAdapter = PopularAreaAdapter { area ->
            val filter = RoomFilter(
                province = area.provinceName,
                ward = area.wardName
            )
            SearchResultActivity.start(requireContext(), filter)
        }
        binding.rvPopularAreas.apply {
            layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
            adapter = popularAreaAdapter
        }
    }

    private fun setupListeners() {
        binding.swipeRefreshLayout.setOnRefreshListener {
            viewModel.loadRooms(isRefresh = true)
            viewModel.checkAuthAndLoadData()
            viewModel.loadPopularAreas()
        }

        binding.layoutErrorState.btnRetry.setOnClickListener {
            viewModel.loadRooms(isRefresh = true)
            viewModel.checkAuthAndLoadData()
        }

        binding.nestedScrollView.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { v, _, scrollY, _, oldScrollY ->
                if (scrollY > oldScrollY && scrollY >= (v.getChildAt(0).measuredHeight - v.measuredHeight - 400)) {
                    viewModel.loadNextPage()
                }
            }
        )

        binding.btnGuestLogin.setOnClickListener {
            listener?.onNavigateToLoginRequested()
        }

        val openTweaksAction = View.OnLongClickListener {
            openDevTweaksDialog()
            true
        }
        binding.viewHeaderContainer.setOnLongClickListener(openTweaksAction)

        binding.btnNotification.setOnClickListener {
            com.rentify.app.tenant.ui.notification.TenantNotificationsActivity.start(requireContext())
        }

        binding.btnExploreFilter.setOnClickListener {
            val dialog = com.rentify.app.tenant.ui.search.FilterBottomSheetDialogFragment.newInstance(
                com.rentify.app.tenant.ui.search.RoomFilter.default()
            )
            dialog.onFilterApplied = { filter ->
                com.rentify.app.tenant.ui.search.SearchResultActivity.start(requireContext(), filter)
            }
            dialog.show(childFragmentManager, com.rentify.app.tenant.ui.search.FilterBottomSheetDialogFragment.TAG)
        }

        binding.layoutSearchBar.setOnClickListener {
            com.rentify.app.tenant.ui.search.SearchResultActivity.start(
                context = requireContext(),
                autoFocusSearch = true
            )
        }

        binding.btnUtilNearMe.setOnClickListener {
            showMessage("Tìm phòng trọ gần vị trí của bạn...")
        }

        binding.btnUtilSavedRooms.setOnClickListener {
            if (viewModel.isLoggedIn.value) {
                val intent = android.content.Intent(requireContext(), com.rentify.app.tenant.ui.favoriteroom.FavoriteRoomsActivity::class.java)
                startActivity(intent)
            } else {
                showLoginRequiredSheet(LoginFeature.PROFILE) {
                    listener?.onNavigateToLoginForTabRequested(R.id.nav_profile)
                }
            }
        }

        binding.btnUtilMatchFriends.setOnClickListener {
            if (viewModel.isLoggedIn.value) {
                listener?.onNavigateToMatchingRequested()
            } else {
                showLoginRequiredSheet(LoginFeature.ROOMMATE) {
                    listener?.onNavigateToLoginForTabRequested(R.id.nav_matching)
                }
            }
        }

        binding.btnUtilInvoices.setOnClickListener {
            if (viewModel.isLoggedIn.value) {
                showMessage("Mở hóa đơn tháng")
            } else {
                showLoginRequiredSheet(LoginFeature.MY_ROOM) {
                    listener?.onNavigateToLoginForTabRequested(R.id.nav_my_room)
                }
            }
        }

        binding.btnViewAllBuildings.setOnClickListener {
            BuildingListActivity.start(requireContext())
        }

        binding.btnViewAllAreas.setOnClickListener {
            val filter = viewModel.detectedProvince.value?.let { RoomFilter(province = it) }
                ?: RoomFilter.default()
            SearchResultActivity.start(requireContext(), filter)
        }
    }

    private fun showLocationPermissionSheet(state: PermissionPromptState) {
        if (!isAdded || childFragmentManager.isStateSaved) return
        RentifyPermissionBottomSheet.show(
            fragmentManager = childFragmentManager,
            config = PermissionPromptPresets.location(),
            state = state,
            onShown = {
                if (state == PermissionPromptState.INITIAL) {
                    viewModel.markLocationPermissionPrompted()
                }
            },
            onPrimaryClick = { clickedState ->
                when (clickedState) {
                    PermissionPromptState.INITIAL,
                    PermissionPromptState.DENIED_ONCE -> {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            )
                        )
                    }
                    PermissionPromptState.PERMANENTLY_DENIED -> {
                        RentifyPermissionBottomSheet.openAppSettings(requireContext())
                    }
                }
            }
        )
    }

    private fun ensureMyRoomBinding(): ViewMyRoomCardBinding {
        myRoomBinding?.let { return it }
        val inflated = binding.stubMyRoom.inflate()
        val cardBinding = ViewMyRoomCardBinding.bind(inflated)
        val adapter = MyRoomCardsAdapter(
            onCardClick = { _ ->
                listener?.onNavigateToMyRoomRequested()
            },
            onPayInvoice = { _, invoice ->
                InvoiceDetailActivity.start(requireContext(), invoice.id)
            },
            onContactLandlord = { _ ->
                if (viewModel.isLoggedIn.value) {
                    listener?.onNavigateToChatRequested()
                } else {
                    showLoginRequiredSheet(LoginFeature.MESSAGES) {
                        listener?.onNavigateToLoginForTabRequested(R.id.nav_chat)
                    }
                }
            },
            onReportIssue = { hub ->
                if (viewModel.isLoggedIn.value) {
                    CreateIssueActivity.start(requireContext(), hub.room.id, hub.room.name)
                } else {
                    showLoginRequiredSheet(LoginFeature.MY_ROOM) {
                        listener?.onNavigateToLoginForTabRequested(R.id.nav_my_room)
                    }
                }
            }
        )
        myRoomCardsAdapter = adapter
        cardBinding.pagerMyRooms.apply {
            this.adapter = adapter
            offscreenPageLimit = 1
            clipToPadding = false
            clipChildren = false
            setPageTransformer(MarginPageTransformer(dpToPx(12f)))
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    viewModel.savedRoomPageIndex = position
                    updateRoomDots(position, adapter.itemCount)
                }
            })
        }
        myRoomBinding = cardBinding
        return cardBinding
    }

    private fun updateRoomDots(selectedIndex: Int, totalCount: Int) {
        val myRoom = myRoomBinding ?: return
        if (totalCount <= 1) {
            myRoom.containerIndicator.visibility = View.GONE
            return
        }

        myRoom.containerIndicator.visibility = View.VISIBLE
        myRoom.pagerMyRooms.contentDescription = "Phòng ${selectedIndex + 1} trên $totalCount"

        if (totalCount > 5) {
            myRoom.layoutDotsIndicator.visibility = View.GONE
            myRoom.tvRoomPageCounter.visibility = View.VISIBLE
            myRoom.tvRoomPageCounter.text = "${selectedIndex + 1}/$totalCount"
        } else {
            myRoom.layoutDotsIndicator.visibility = View.VISIBLE
            myRoom.tvRoomPageCounter.visibility = View.GONE

            val dotsContainer = myRoom.layoutDotsIndicator
            if (dotsContainer.childCount != totalCount) {
                dotsContainer.removeAllViews()
                for (i in 0 until totalCount) {
                    val dot = View(requireContext()).apply {
                        val isCurrent = i == selectedIndex
                        background = ContextCompat.getDrawable(
                            requireContext(),
                            if (isCurrent) R.drawable.bg_dot_active else R.drawable.bg_dot_inactive
                        )
                        val w = if (isCurrent) dpToPx(18f) else dpToPx(6f)
                        val h = dpToPx(6f)
                        val lp = LinearLayout.LayoutParams(w, h).apply {
                            marginEnd = if (i < totalCount - 1) dpToPx(6f) else 0
                        }
                        layoutParams = lp
                    }
                    dotsContainer.addView(dot)
                }
            } else {
                for (i in 0 until totalCount) {
                    val dot = dotsContainer.getChildAt(i)
                    val isCurrent = i == selectedIndex
                    val targetWidth = if (isCurrent) dpToPx(18f) else dpToPx(6f)
                    val targetBg = if (isCurrent) R.drawable.bg_dot_active else R.drawable.bg_dot_inactive

                    dot.background = ContextCompat.getDrawable(requireContext(), targetBg)

                    if (dot.layoutParams.width != targetWidth) {
                        val anim = ValueAnimator.ofInt(dot.layoutParams.width, targetWidth).apply {
                            duration = 200L
                            interpolator = FastOutSlowInInterpolator()
                            addUpdateListener { animator ->
                                dot.layoutParams.width = animator.animatedValue as Int
                                dot.requestLayout()
                            }
                        }
                        anim.start()
                    }
                }
            }
        }
    }

    private fun dpToPx(dp: Float): Int {
        return (dp * resources.displayMetrics.density + 0.5f).toInt()
    }

    private fun updateLoadingMoreVisibility() {
        val isLoadingMore = viewModel.isLoadingMore.value
        val hasMorePages = viewModel.hasMorePages.value
        binding.pbLoadingMore.visibility = when {
            isLoadingMore -> View.VISIBLE
            hasMorePages && roomAdapter.currentList.isNotEmpty() -> View.INVISIBLE
            else -> View.GONE
        }
    }

    private fun openDevTweaksDialog() {
        DevTweaksDialogFragment.newInstance(
            currentTweak = viewModel.devTweakHasRoom.value,
            onTweakChanged = { isChecked ->
                viewModel.setDevTweakHasRoom(isChecked)
                showSuccess("Đã cập nhật tweak hasRoom = $isChecked")
            }
        ).show(childFragmentManager, DevTweaksDialogFragment.TAG)
    }

    private fun extractCallingName(fullName: String?): String {
        if (fullName.isNullOrBlank()) return "bạn"
        val words = fullName.trim().split("\\s+".toRegex())
        return words.lastOrNull()?.takeIf { it.isNotBlank() } ?: "bạn"
    }

    private fun startRoomsSkeleton() {
        if (!binding.layoutRoomsSkeleton.isVisible) {
            binding.layoutRoomsSkeleton.isVisible = true
            binding.layoutRoomsSkeleton.startAnimation(skeletonPulseAnimation)
        }
    }

    private fun stopRoomsSkeleton() {
        if (binding.layoutRoomsSkeleton.isVisible) {
            binding.layoutRoomsSkeleton.clearAnimation()
            binding.layoutRoomsSkeleton.isVisible = false
        }
    }

    override fun onDestroyView() {
        binding.layoutRoomsSkeleton.clearAnimation()
        myRoomBinding = null
        myRoomCardsAdapter = null
        super.onDestroyView()
    }

    companion object {
        fun newInstance(): ExploreFragment = ExploreFragment()
    }
}
