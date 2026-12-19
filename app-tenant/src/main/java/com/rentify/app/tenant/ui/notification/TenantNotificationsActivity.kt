package com.rentify.app.tenant.ui.notification

import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.materialswitch.MaterialSwitch
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.api.NotificationApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.core.network.dto.notification.NotificationListResponseDto
import com.rentify.app.core.network.dto.notification.NotificationPreferenceItemRequestDto
import com.rentify.app.core.network.dto.notification.NotificationPreferenceUpdateRequestDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.core.ui.push.FcmPayload
import com.rentify.app.tenant.R
import com.rentify.app.tenant.databinding.ActivityTenantNotificationsBinding
import com.rentify.app.tenant.databinding.BottomSheetTenantNotificationSettingsBinding
import com.rentify.app.tenant.push.TenantNotificationNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class TenantNotificationsActivity : BaseActivity<ActivityTenantNotificationsBinding>(
    ActivityTenantNotificationsBinding::inflate
) {
    private val notificationApi: NotificationApiService by lazy {
        val tokenDataStore = TokenDataStore(applicationContext)
        NetworkClient.createService<NotificationApiService>(
            tokenProvider = { runBlocking { tokenDataStore.accessToken.first() } }
        )
    }

    private lateinit var adapter: TenantNotificationAdapter
    private var unreadOnly = false
    private var hasLoadedOnce = false

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        adapter = TenantNotificationAdapter { item ->
            handleNotificationClick(item)
        }
        binding.rvNotifications.layoutManager = LinearLayoutManager(this)
        binding.rvNotifications.adapter = adapter

        binding.btnBack.setOnClickListener { finish() }
        binding.btnMarkAllRead.setOnClickListener { markAllRead() }
        binding.btnNotificationSettings.setOnClickListener { openPreferencesSheet() }
        binding.swipeRefresh.setOnRefreshListener { loadNotifications() }
        binding.layoutErrorState.btnRetry.setOnClickListener { loadNotifications() }

        setupFilterChips()
        loadNotifications()
    }

    private fun setupFilterChips() {
        val chips = listOf(binding.chipAll, binding.chipUnread)
        val regularFont = ResourcesCompat.getFont(this, CoreUiR.font.be_vietnam_pro)
        val mediumFont = ResourcesCompat.getFont(this, CoreUiR.font.be_vietnam_pro_medium)
        val selectedColor = ContextCompat.getColor(this, CoreUiR.color.rentify_text)
        val normalColor = ContextCompat.getColor(this, CoreUiR.color.rentify_text_secondary)

        fun updateSelection(selected: TextView) {
            for (chip in chips) {
                val isSelected = chip == selected
                chip.setBackgroundResource(
                    if (isSelected) R.drawable.bg_chat_filter_chip_selected else R.drawable.bg_chat_filter_chip_normal
                )
                chip.setTextColor(if (isSelected) selectedColor else normalColor)
                chip.typeface = if (isSelected) mediumFont else regularFont
            }
        }

        binding.chipAll.setOnClickListener {
            updateSelection(binding.chipAll)
            if (unreadOnly) {
                unreadOnly = false
                loadNotifications()
            }
        }

        binding.chipUnread.setOnClickListener {
            updateSelection(binding.chipUnread)
            if (!unreadOnly) {
                unreadOnly = true
                loadNotifications()
            }
        }
    }

    private fun loadNotifications() {
        if (!hasLoadedOnce && !binding.swipeRefresh.isRefreshing) {
            binding.progressBar.visibility = View.VISIBLE
        }
        binding.layoutErrorState.root.visibility = View.GONE

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    notificationApi.getNotifications(
                        unreadOnly = if (unreadOnly) true else null,
                        pageSize = 40
                    )
                }
            }
            binding.progressBar.visibility = View.GONE
            binding.swipeRefresh.isRefreshing = false

            val response = result.getOrNull()
            if (response != null && response.isSuccessful) {
                hasLoadedOnce = true
                val items = response.body()?.data.orEmpty()
                adapter.submitList(items) {
                    binding.rvNotifications.scrollToPosition(0)
                }
                if (items.isEmpty()) {
                    binding.layoutEmptyState.ivEmptyIcon.setImageResource(CoreUiR.drawable.ic_notification)
                    binding.layoutEmptyState.tvEmptyTitle.text = if (unreadOnly) "Không có thông báo chưa đọc" else "Chưa có thông báo"
                    binding.layoutEmptyState.tvEmptyMessage.text = "Các cập nhật về hợp đồng, hóa đơn và sự cố sẽ hiển thị tại đây."
                    binding.layoutEmptyState.root.visibility = View.VISIBLE
                } else {
                    binding.layoutEmptyState.root.visibility = View.GONE
                }
            } else {
                if (adapter.itemCount == 0) {
                    binding.layoutEmptyState.root.visibility = View.GONE
                    binding.layoutErrorState.tvErrorMessage.text = "Không thể tải danh sách thông báo"
                    binding.layoutErrorState.root.visibility = View.VISIBLE
                } else {
                    showError("Không thể tải danh sách thông báo")
                }
            }
        }
    }

    private fun handleNotificationClick(item: NotificationListResponseDto) {
        if (item.readAt.isNullOrBlank()) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { notificationApi.markNotificationRead(item.id) }
            }
            val updated = adapter.currentList.map {
                if (it.id == item.id) it.copy(readAt = "read") else it
            }
            adapter.submitList(if (unreadOnly) updated.filter { it.readAt.isNullOrBlank() } else updated)
        }

        val payload = FcmPayload(
            isChat = false,
            type = item.type,
            title = item.title,
            body = item.body,
            deepLink = item.deepLink,
            data = item.data.orEmpty(),
            notificationId = item.id,
            messageId = null
        )
        TenantNotificationNavigator.open(this, payload)
    }

    private fun markAllRead() {
        lifecycleScope.launch {
            val resp = withContext(Dispatchers.IO) {
                runCatching { notificationApi.markAllNotificationsRead() }.getOrNull()
            }
            if (resp != null && resp.isSuccessful) {
                showSuccess("Đã đánh dấu tất cả thông báo đã đọc")
                loadNotifications()
            } else {
                showError("Không thể đánh dấu đã đọc")
            }
        }
    }

    private fun openPreferencesSheet() {
        lifecycleScope.launch {
            val resp = withContext(Dispatchers.IO) {
                runCatching { notificationApi.getNotificationPreferences() }.getOrNull()
            }
            if (resp == null || !resp.isSuccessful) {
                showError("Không thể tải cài đặt thông báo")
                return@launch
            }
            val prefs = resp.body()?.data.orEmpty()
            val sheetBinding = BottomSheetTenantNotificationSettingsBinding.inflate(layoutInflater)
            val dialog = BottomSheetDialog(this@TenantNotificationsActivity)
            dialog.setContentView(sheetBinding.root)

            val density = resources.displayMetrics.density
            val switches = LinkedHashMap<String, MaterialSwitch>()
            val fontMedium = ResourcesCompat.getFont(this@TenantNotificationsActivity, CoreUiR.font.be_vietnam_pro_medium)
            val textColor = ContextCompat.getColor(this@TenantNotificationsActivity, CoreUiR.color.rentify_text)

            val itemsToShow = if (prefs.isNotEmpty()) prefs else listOf(
                com.rentify.app.core.network.dto.notification.NotificationPreferenceDetailResponseDto("invoice", true),
                com.rentify.app.core.network.dto.notification.NotificationPreferenceDetailResponseDto("issue", true),
                com.rentify.app.core.network.dto.notification.NotificationPreferenceDetailResponseDto("contract", true),
                com.rentify.app.core.network.dto.notification.NotificationPreferenceDetailResponseDto("system", true)
            )

            for (pref in itemsToShow) {
                val row = LinearLayout(this@TenantNotificationsActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, (8f * density).roundToInt(), 0, (8f * density).roundToInt())
                }
                val tvLabel = TextView(this@TenantNotificationsActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    text = preferenceLabel(pref.type)
                    setTextColor(textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = fontMedium
                }
                val sw = MaterialSwitch(this@TenantNotificationsActivity).apply {
                    isChecked = pref.pushEnabled
                }
                switches[pref.type] = sw
                row.addView(tvLabel)
                row.addView(sw)
                sheetBinding.layoutPreferencesContainer.addView(row)
            }

            sheetBinding.btnSavePreferences.setOnClickListener {
                sheetBinding.btnSavePreferences.isEnabled = false
                val req = NotificationPreferenceUpdateRequestDto(
                    preferences = switches.map { (type, sw) ->
                        NotificationPreferenceItemRequestDto(type = type, pushEnabled = sw.isChecked)
                    }
                )
                lifecycleScope.launch {
                    val saveResp = withContext(Dispatchers.IO) {
                        runCatching { notificationApi.updateNotificationPreferences(req) }.getOrNull()
                    }
                    sheetBinding.btnSavePreferences.isEnabled = true
                    if (saveResp != null && saveResp.isSuccessful) {
                        showSuccess("Đã lưu cài đặt thông báo")
                        dialog.dismiss()
                    } else {
                        showError("Lưu cài đặt thất bại")
                    }
                }
            }

            dialog.show()
        }
    }

    private fun preferenceLabel(type: String): String = when (type.lowercase()) {
        "invoice" -> "Hóa đơn & Thanh toán"
        "issue" -> "Báo cáo sự cố"
        "contract" -> "Hợp đồng thuê phòng"
        "match_request" -> "Tìm bạn ở ghép"
        "chat" -> "Tin nhắn mới"
        "system" -> "Thông báo hệ thống"
        else -> type
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, TenantNotificationsActivity::class.java))
        }
    }
}
