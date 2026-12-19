package com.rentify.app.tenant.ui.chat

import android.content.Context
import android.content.Intent
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.rentify.app.core.network.dto.chat.ConversationListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseFragment
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.tenant.R
import com.rentify.app.tenant.databinding.FragmentChatBinding
import com.rentify.app.tenant.ui.chat.detail.ChatDetailActivity
import com.rentify.app.tenant.ui.chat.group.CreateGroupChatDialogFragment
import com.rentify.app.tenant.ui.dialog.LoginFeature
import com.rentify.app.tenant.ui.dialog.showLoginRequiredSheet
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ChatFragment : BaseFragment<FragmentChatBinding>(FragmentChatBinding::inflate) {

    interface ChatListener {
        fun onNavigateToLoginRequested()
    }

    private enum class ConversationFilter {
        ALL,
        UNREAD,
        GROUP
    }

    private var listener: ChatListener? = null

    private val viewModel: ChatViewModel by viewModels {
        ChatViewModelFactory(requireContext())
    }

    private val conversationAdapter by lazy {
        ConversationAdapter { conversation ->
            openChatDetail(conversation)
        }
    }

    private var allConversations: List<ConversationListResponseDto> = emptyList()
    private var selectedFilter: ConversationFilter = ConversationFilter.ALL
    private var searchDebounceJob: Job? = null

    private val skeletonPulseAnimation by lazy {
        AlphaAnimation(0.45f, 1.0f).apply {
            duration = 750L
            repeatMode = Animation.REVERSE
            repeatCount = Animation.INFINITE
        }
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        listener = context as? ChatListener
            ?: (parentFragment as? ChatListener)
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = false)
        setupRecyclerView()
        setupSwipeRefresh()
        setupSearchBox()
        binding.edtSearch.enableClearFocusOnTouchOutside()
        setupFilterChips()
        setupErrorState()
        setupCreateGroupButton()
    }

    override fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.currentUserId.collect { userId ->
                        conversationAdapter.currentUserId = userId
                    }
                }

                launch {
                    viewModel.isRefreshing.collect { isRefreshing ->
                        binding.swipeRefreshLayout.isRefreshing = isRefreshing
                    }
                }

                launch {
                    viewModel.conversationsState.collect { state ->
                        handleConversationsState(state)
                    }
                }

                launch {
                    viewModel.unreadConversationsCount.collect { unreadConvCount ->
                        binding.chipFilterUnread.text = if (unreadConvCount > 0) {
                            "Chưa đọc $unreadConvCount"
                        } else {
                            "Chưa đọc"
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkAuthAndLoad(isRefresh = false)
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) {
            viewModel.checkAuthAndLoad(isRefresh = false)
        }
    }

    private fun setupRecyclerView() {
        binding.rvConversations.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = conversationAdapter
            if (itemDecorationCount == 0) {
                addItemDecoration(ConversationDividerItemDecoration(requireContext()))
            }
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    if (dy <= 0) return
                    val lm = recyclerView.layoutManager as? LinearLayoutManager ?: return
                    val visibleCount = lm.childCount
                    val totalCount = lm.itemCount
                    val firstVisible = lm.findFirstVisibleItemPosition()
                    if (firstVisible >= 0 && (visibleCount + firstVisible) >= totalCount - 3) {
                        viewModel.loadNextPage()
                    }
                }
            })
        }
    }

    private fun setupSwipeRefresh() {
        binding.swipeRefreshLayout.setOnRefreshListener {
            viewModel.checkAuthAndLoad(isRefresh = true)
        }
    }

    private fun setupSearchBox() {
        binding.edtSearch.doAfterTextChanged { editable ->
            val raw = editable?.toString().orEmpty()
            searchDebounceJob?.cancel()
            searchDebounceJob = viewLifecycleOwner.lifecycleScope.launch {
                delay(300L)
                viewModel.updateSearchQuery(raw)
            }
        }
    }

    private fun setupFilterChips() {
        binding.chipFilterAll.setOnClickListener {
            selectFilter(ConversationFilter.ALL)
        }
        binding.chipFilterUnread.setOnClickListener {
            selectFilter(ConversationFilter.UNREAD)
        }
        binding.chipFilterGroup.setOnClickListener {
            selectFilter(ConversationFilter.GROUP)
        }
        updateFilterChipsAppearance()
    }

    private fun selectFilter(filter: ConversationFilter) {
        if (selectedFilter == filter) return
        val previousKind = if (selectedFilter == ConversationFilter.GROUP) "group" else null
        selectedFilter = filter
        updateFilterChipsAppearance()

        val nextKind = if (filter == ConversationFilter.GROUP) "group" else null
        if (previousKind != nextKind) {
            viewModel.updateKindFilter(nextKind)
        } else if (viewModel.conversationsState.value is UiState.Success) {
            applyFiltersAndRender()
        }
    }

    private fun updateFilterChipsAppearance() {
        val context = requireContext()
        val fontRegular = ResourcesCompat.getFont(context, CoreUiR.font.be_vietnam_pro)
        val fontMedium = ResourcesCompat.getFont(context, CoreUiR.font.be_vietnam_pro_medium)
        val colorSelectedText = ContextCompat.getColor(context, CoreUiR.color.rentify_text)
        val colorNormalText = ContextCompat.getColor(context, CoreUiR.color.rentify_text_secondary)

        fun styleChip(chip: TextView, isSelected: Boolean) {
            chip.setBackgroundResource(
                if (isSelected) R.drawable.bg_chat_filter_chip_selected
                else R.drawable.bg_chat_filter_chip_normal
            )
            chip.setTextColor(if (isSelected) colorSelectedText else colorNormalText)
            chip.typeface = if (isSelected) fontMedium else fontRegular
        }

        styleChip(binding.chipFilterAll, selectedFilter == ConversationFilter.ALL)
        styleChip(binding.chipFilterUnread, selectedFilter == ConversationFilter.UNREAD)
        styleChip(binding.chipFilterGroup, selectedFilter == ConversationFilter.GROUP)
    }

    private fun setupErrorState() {
        binding.layoutErrorState.btnRetry.setOnClickListener {
            viewModel.checkAuthAndLoad(isRefresh = false)
        }
    }

    private fun setupCreateGroupButton() {
        binding.btnCreateGroup.setOnClickListener {
            if (viewModel.isLoggedIn.value) {
                CreateGroupChatDialogFragment.newInstance().apply {
                    onGroupCreated = {
                        viewModel.checkAuthAndLoad(isRefresh = true)
                    }
                }.show(childFragmentManager, "CreateGroupChatDialog")
            } else {
                showMessage("Vui lòng đăng nhập để tạo nhóm trò chuyện")
            }
        }
    }

    private fun handleConversationsState(state: UiState<List<ConversationListResponseDto>>) {
        when (state) {
            is UiState.Loading -> {
                startSkeletonLoading()
                binding.rvConversations.isVisible = false
                binding.layoutEmptyState.root.isVisible = false
                binding.layoutErrorState.root.isVisible = false
            }
            is UiState.Success -> {
                stopSkeletonLoading()
                binding.layoutErrorState.root.isVisible = false
                allConversations = state.data
                applyFiltersAndRender()
            }
            is UiState.Error -> {
                stopSkeletonLoading()
                binding.rvConversations.isVisible = false
                binding.layoutEmptyState.root.isVisible = false
                binding.layoutErrorState.root.isVisible = true
                binding.layoutErrorState.tvErrorMessage.text = state.message
            }
            is UiState.Idle -> {
                stopSkeletonLoading()
                binding.rvConversations.isVisible = false
                binding.layoutEmptyState.root.isVisible = false
                binding.layoutErrorState.root.isVisible = false
            }
        }
    }

    private fun applyFiltersAndRender() {
        val hasActiveFilterOrQuery = selectedFilter != ConversationFilter.ALL || viewModel.hasActiveServerFilterOrQuery()

        val filtered = if (selectedFilter == ConversationFilter.UNREAD) {
            allConversations.filter { it.unreadCount > 0 }
        } else {
            allConversations
        }

        conversationAdapter.submitList(filtered)

        if (filtered.isEmpty()) {
            binding.rvConversations.isVisible = false
            binding.layoutEmptyState.root.isVisible = true
            if (allConversations.isEmpty() && !hasActiveFilterOrQuery) {
                binding.layoutEmptyState.ivEmptyIcon.setImageResource(CoreUiR.drawable.ic_nav_chat)
                binding.layoutEmptyState.tvEmptyTitle.text = "Chưa có tin nhắn nào"
                binding.layoutEmptyState.tvEmptyMessage.isVisible = false
            } else {
                binding.layoutEmptyState.ivEmptyIcon.setImageResource(CoreUiR.drawable.ic_search)
                binding.layoutEmptyState.tvEmptyTitle.text = "Không tìm thấy hội thoại phù hợp"
                binding.layoutEmptyState.tvEmptyMessage.isVisible = false
            }
        } else {
            binding.rvConversations.isVisible = true
            binding.layoutEmptyState.root.isVisible = false
        }
    }

    private fun startSkeletonLoading() {
        if (!binding.layoutSkeletonLoading.isVisible) {
            binding.layoutSkeletonLoading.isVisible = true
            binding.layoutSkeletonLoading.startAnimation(skeletonPulseAnimation)
        }
    }

    private fun stopSkeletonLoading() {
        if (binding.layoutSkeletonLoading.isVisible) {
            binding.layoutSkeletonLoading.clearAnimation()
            binding.layoutSkeletonLoading.isVisible = false
        }
    }

    private fun openChatDetail(conversation: ConversationListResponseDto) {
        val intent = Intent(requireContext(), ChatDetailActivity::class.java).apply {
            putExtra(ChatDetailActivity.EXTRA_CONVERSATION_ID, conversation.id)
            putExtra(ChatDetailActivity.EXTRA_CONVERSATION_TITLE, conversation.displayName ?: conversation.title)
            putExtra(ChatDetailActivity.EXTRA_IS_GROUP, conversation.kind.equals("group", ignoreCase = true))
        }
        startActivity(intent)
    }

    override fun onDestroyView() {
        searchDebounceJob?.cancel()
        binding.layoutSkeletonLoading.clearAnimation()
        super.onDestroyView()
    }

    companion object {
        fun newInstance(): ChatFragment = ChatFragment()
    }
}
