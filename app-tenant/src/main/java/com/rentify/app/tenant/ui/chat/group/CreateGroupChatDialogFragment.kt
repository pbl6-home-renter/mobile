package com.rentify.app.tenant.ui.chat.group

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.api.ChatApiService
import com.rentify.app.core.network.api.UserApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.core.network.dto.user.UserDirectoryResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseListAdapter
import com.rentify.app.core.ui.base.simpleDiff
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.tenant.R
import com.rentify.app.tenant.data.repository.TenantChatRepository
import com.rentify.app.tenant.data.repository.TenantChatRepositoryImpl
import com.rentify.app.tenant.databinding.BottomSheetCreateGroupChatBinding
import com.rentify.app.tenant.databinding.ItemDirectoryUserSelectBinding
import com.rentify.app.tenant.databinding.ItemSelectedGroupMemberBinding
import com.rentify.app.tenant.ui.chat.detail.ChatDetailActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class CreateGroupChatDialogFragment : BottomSheetDialogFragment() {

    var onGroupCreated: (() -> Unit)? = null

    private var _binding: BottomSheetCreateGroupChatBinding? = null
    private val binding get() = _binding!!

    private val chatRepository: TenantChatRepository by lazy {
        val tokenDataStore = TokenDataStore(requireContext().applicationContext)
        val tokenProvider: () -> String? = {
            runBlocking { tokenDataStore.accessToken.first() }
        }
        val chatApiService = NetworkClient.createService<ChatApiService>(tokenProvider = tokenProvider)
        val userApiService = NetworkClient.createService<UserApiService>(tokenProvider = tokenProvider)
        TenantChatRepositoryImpl(chatApiService, userApiService)
    }

    private val selectedUsers = linkedMapOf<String, UserDirectoryResponseDto>()
    private var loadedUsers: MutableList<UserDirectoryResponseDto> = mutableListOf()
    private var currentQuery: String? = null
    private var currentPage = 1
    private var hasNextPage = false
    private var isLoadingUsers = false
    private var isLoadingMore = false
    private var searchDebounceJob: Job? = null
    private var loadUsersJob: Job? = null

    private val usersAdapter by lazy {
        DirectoryUserSelectAdapter(
            isUserSelected = { userId -> selectedUsers.containsKey(userId) },
            onUserToggle = { user -> toggleUserSelection(user) }
        )
    }

    override fun onCreateDialog(savedInstanceState: Bundle?) =
        (super.onCreateDialog(savedInstanceState) as BottomSheetDialog).apply {
            setOnShowListener {
                enableClearFocusOnTouchOutside()
                val bottomSheet = findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                bottomSheet?.let { sheet ->
                    val radiusPx = 24f * resources.displayMetrics.density
                    sheet.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        setColor(Color.WHITE)
                        cornerRadii = floatArrayOf(radiusPx, radiusPx, radiusPx, radiusPx, 0f, 0f, 0f, 0f)
                    }
                    BottomSheetBehavior.from(sheet).apply {
                        state = BottomSheetBehavior.STATE_EXPANDED
                        skipCollapsed = true
                    }
                }
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetCreateGroupChatBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        setupSearchInput()
        setupActionButtons()
        updateSelectionUi()
        loadContactsFirstPage(query = null)
    }

    private fun setupRecyclerView() {
        binding.rvUsers.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = usersAdapter
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    if (dy <= 0) return
                    val lm = recyclerView.layoutManager as? LinearLayoutManager ?: return
                    val visibleCount = lm.childCount
                    val totalCount = lm.itemCount
                    val firstVisible = lm.findFirstVisibleItemPosition()
                    if (firstVisible >= 0 && (visibleCount + firstVisible) >= totalCount - 3) {
                        loadMoreContacts()
                    }
                }
            })
        }
    }

    private fun setupSearchInput() {
        binding.edtSearchMember.doAfterTextChanged { editable ->
            val raw = editable?.toString().orEmpty()
            binding.btnClearMemberSearch.isVisible = raw.isNotEmpty()
            searchDebounceJob?.cancel()
            searchDebounceJob = viewLifecycleOwner.lifecycleScope.launch {
                delay(300L)
                val normalized = raw.trim().takeIf { it.isNotEmpty() }
                if (normalized != currentQuery) {
                    loadContactsFirstPage(normalized)
                }
            }
        }

        binding.btnClearMemberSearch.setOnClickListener {
            binding.edtSearchMember.setText("")
        }
    }

    private fun setupActionButtons() {
        binding.btnCancel.setOnClickListener {
            dismiss()
        }

        binding.btnCreate.setOnClickListener {
            if (selectedUsers.size < MIN_GROUP_MEMBERS) return@setOnClickListener
            val title = binding.edtGroupName.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            performCreateGroup(title, selectedUsers.keys.toList())
        }

        binding.layoutErrorState.btnRetry.setOnClickListener {
            loadContactsFirstPage(currentQuery)
        }
    }

    private fun loadContactsFirstPage(query: String?) {
        loadUsersJob?.cancel()
        currentQuery = query
        currentPage = 1
        hasNextPage = false
        isLoadingUsers = true
        isLoadingMore = false

        binding.pbLoadingUsers.isVisible = true
        binding.tvEmptyUsers.isVisible = false
        binding.layoutErrorState.root.isVisible = false
        binding.tvSectionLabel.isVisible = false
        binding.rvUsers.isVisible = false

        loadUsersJob = viewLifecycleOwner.lifecycleScope.launch {
            val result = chatRepository.getChatContacts(query = query, pageNo = 1, pageSize = PAGE_SIZE)
            if (_binding == null) return@launch
            isLoadingUsers = false
            binding.pbLoadingUsers.isVisible = false

            when (result) {
                is NetworkResult.Success -> {
                    val items = result.data.data
                    hasNextPage = result.data.pagination?.hasNextPage ?: (items.size >= PAGE_SIZE)
                    loadedUsers = items.toMutableList()
                    usersAdapter.submitList(loadedUsers.toList())
                    binding.rvUsers.isVisible = items.isNotEmpty()
                    binding.tvSectionLabel.isVisible = items.isNotEmpty()
                    binding.tvSectionLabel.text = if (query.isNullOrBlank()) {
                        "Người bạn đã từng trò chuyện"
                    } else {
                        "Kết quả tìm kiếm"
                    }
                    updateEmptyState(items.isEmpty(), query)
                }
                is NetworkResult.ApiError -> {
                    loadedUsers.clear()
                    usersAdapter.submitList(emptyList())
                    if (result.code == 404 && query.isNullOrBlank()) {
                        binding.tvEmptyUsers.text = "Nhập tên hoặc email để tìm thành viên thêm vào nhóm."
                        binding.tvEmptyUsers.isVisible = true
                    } else {
                        showListErrorState(result.error?.message ?: "Kiểm tra kết nối mạng rồi thử lại.")
                    }
                }
                is NetworkResult.NetworkError -> {
                    loadedUsers.clear()
                    usersAdapter.submitList(emptyList())
                    showListErrorState("Kiểm tra kết nối mạng rồi thử lại.")
                }
                is NetworkResult.UnknownError -> {
                    loadedUsers.clear()
                    usersAdapter.submitList(emptyList())
                    showListErrorState("Đã xảy ra lỗi không xác định. Vui lòng thử lại.")
                }
            }
        }
    }

    private fun showListErrorState(message: String) {
        binding.rvUsers.isVisible = false
        binding.tvSectionLabel.isVisible = false
        binding.tvEmptyUsers.isVisible = false
        binding.layoutErrorState.tvErrorTitle.text = "Không tải được danh sách"
        binding.layoutErrorState.tvErrorMessage.text = message
        binding.layoutErrorState.root.isVisible = true
    }

    private fun loadMoreContacts() {
        if (isLoadingUsers || isLoadingMore || !hasNextPage) return
        isLoadingMore = true
        val nextPage = currentPage + 1
        val querySnapshot = currentQuery

        viewLifecycleOwner.lifecycleScope.launch {
            val result = chatRepository.getChatContacts(query = querySnapshot, pageNo = nextPage, pageSize = PAGE_SIZE)
            if (_binding == null) return@launch
            isLoadingMore = false

            if (result is NetworkResult.Success && querySnapshot == currentQuery) {
                val newItems = result.data.data
                currentPage = nextPage
                hasNextPage = result.data.pagination?.hasNextPage ?: (newItems.size >= PAGE_SIZE)
                val existingIds = loadedUsers.map { it.id }.toSet()
                loadedUsers.addAll(newItems.filterNot { it.id in existingIds })
                usersAdapter.submitList(loadedUsers.toList())
            }
        }
    }

    private fun updateEmptyState(isEmpty: Boolean, query: String?) {
        binding.tvEmptyUsers.isVisible = isEmpty
        if (isEmpty) {
            binding.tvEmptyUsers.text = if (query.isNullOrBlank()) {
                "Chưa có người liên quan. Nhập tên hoặc email để tìm thành viên."
            } else {
                "Không tìm thấy người dùng phù hợp với \"$query\"."
            }
        }
    }

    private fun toggleUserSelection(user: UserDirectoryResponseDto) {
        if (selectedUsers.containsKey(user.id)) {
            selectedUsers.remove(user.id)
        } else {
            selectedUsers[user.id] = user
        }
        val position = loadedUsers.indexOfFirst { it.id == user.id }
        if (position >= 0) {
            usersAdapter.notifyItemChanged(position)
        }
        updateSelectionUi()
    }

    private fun updateSelectionUi() {
        val count = selectedUsers.size
        binding.btnCreate.isEnabled = count >= MIN_GROUP_MEMBERS

        binding.tvSelectedCount.text = if (count >= MIN_GROUP_MEMBERS) {
            "Đã chọn $count"
        } else {
            "Chọn ít nhất $MIN_GROUP_MEMBERS người"
        }
        binding.tvSelectedCount.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (count >= MIN_GROUP_MEMBERS) CoreUiR.color.rentify_primary else CoreUiR.color.rentify_text_muted
            )
        )

        binding.scrollSelectedUsers.isVisible = count > 0
        binding.layoutSelectedUsers.removeAllViews()

        val inflater = LayoutInflater.from(requireContext())
        selectedUsers.values.forEach { user ->
            val itemBinding = ItemSelectedGroupMemberBinding.inflate(inflater, binding.layoutSelectedUsers, false)
            itemBinding.avatarSelectedUser.bindPersonal(
                userId = user.id,
                displayName = user.name,
                avatarUrl = user.avatarUrl
            )
            itemBinding.tvSelectedShortName.text = extractShortName(user.name)
            itemBinding.root.setOnClickListener {
                toggleUserSelection(user)
            }
            binding.layoutSelectedUsers.addView(itemBinding.root)
        }
    }

    private fun extractShortName(fullName: String): String {
        val trimmed = fullName.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed.split(Regex("\\s+")).lastOrNull() ?: trimmed
    }

    private fun performCreateGroup(title: String?, memberIds: List<String>) {
        binding.btnCreate.isEnabled = false
        binding.btnCreate.text = "Đang tạo..."

        viewLifecycleOwner.lifecycleScope.launch {
            val result = chatRepository.createGroupConversation(
                title = title,
                memberUserIds = memberIds
            )
            if (_binding == null) return@launch

            binding.btnCreate.isEnabled = selectedUsers.size >= MIN_GROUP_MEMBERS
            binding.btnCreate.text = "Tạo nhóm"

            when (result) {
                is NetworkResult.Success -> {
                    showSuccess("Tạo nhóm thành công!")
                    val conversation = result.data.data
                    val conversationId = conversation?.id
                    val displayTitle = conversation?.displayName
                        ?: conversation?.title
                        ?: title
                        ?: "Nhóm trò chuyện"
                    onGroupCreated?.invoke()
                    if (!conversationId.isNullOrBlank()) {
                        startActivity(
                            ChatDetailActivity.createIntent(
                                context = requireContext(),
                                conversationId = conversationId,
                                recipientName = displayTitle,
                                isGroup = true
                            )
                        )
                    }
                    dismiss()
                }
                is NetworkResult.ApiError -> {
                    showError(result.error?.message ?: "Lỗi khi tạo nhóm")
                }
                is NetworkResult.NetworkError -> {
                    showError("Lỗi kết nối mạng")
                }
                is NetworkResult.UnknownError -> {
                    showError("Không thể tạo nhóm trò chuyện")
                }
            }
        }
    }

    override fun onDestroyView() {
        searchDebounceJob?.cancel()
        loadUsersJob?.cancel()
        _binding = null
        super.onDestroyView()
    }

    private class DirectoryUserSelectAdapter(
        private val isUserSelected: (String) -> Boolean,
        private val onUserToggle: (UserDirectoryResponseDto) -> Unit
    ) : BaseListAdapter<UserDirectoryResponseDto, ItemDirectoryUserSelectBinding>(
        inflate = ItemDirectoryUserSelectBinding::inflate,
        diffCallback = simpleDiff { old, new -> old.id == new.id }
    ) {
        override fun bind(binding: ItemDirectoryUserSelectBinding, item: UserDirectoryResponseDto, position: Int) {
            binding.avatarUser.bindPersonal(
                userId = item.id,
                displayName = item.name,
                avatarUrl = item.avatarUrl
            )
            binding.tvUserName.text = item.name

            val selected = isUserSelected(item.id)
            binding.ivSelectedCheck.setImageResource(
                if (selected) R.drawable.ic_member_checked else R.drawable.bg_member_check_unchecked
            )

            binding.root.setOnClickListener {
                onUserToggle(item)
            }
        }
    }

    companion object {
        private const val MIN_GROUP_MEMBERS = 2
        private const val PAGE_SIZE = 20

        fun newInstance(): CreateGroupChatDialogFragment = CreateGroupChatDialogFragment()
    }
}
