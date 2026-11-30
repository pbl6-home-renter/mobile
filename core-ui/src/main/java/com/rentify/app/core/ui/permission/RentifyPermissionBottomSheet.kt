package com.rentify.app.core.ui.permission

import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.LayoutRes
import androidx.fragment.app.FragmentManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.rentify.app.core.ui.R
import com.rentify.app.core.ui.databinding.BottomSheetPermissionBinding
import java.io.Serializable

enum class PermissionPromptState {
    INITIAL,
    DENIED_ONCE,
    PERMANENTLY_DENIED
}

data class PermissionStateContent(
    val title: String,
    val description: String,
    val primaryButtonText: String,
    val secondaryButtonText: String = "Để sau",
    @param:DrawableRes val illustrationRes: Int = 0,
    @param:LayoutRes val illustrationLayoutRes: Int = 0
) : Serializable

data class PermissionPromptConfig(
    val initial: PermissionStateContent,
    val deniedOnce: PermissionStateContent = initial,
    val permanentlyDenied: PermissionStateContent = initial
) : Serializable {
    fun contentFor(state: PermissionPromptState): PermissionStateContent = when (state) {
        PermissionPromptState.INITIAL -> initial
        PermissionPromptState.DENIED_ONCE -> deniedOnce
        PermissionPromptState.PERMANENTLY_DENIED -> permanentlyDenied
    }
}

object PermissionPromptPresets {
    fun notifications(): PermissionPromptConfig = PermissionPromptConfig(
        initial = PermissionStateContent(
            title = "Bật thông báo",
            description = "Nhận thông báo khi có sự cố, hóa đơn hoặc tin nhắn mới, kể cả khi bạn không mở ứng dụng.",
            primaryButtonText = "Cho phép",
            secondaryButtonText = "Để sau",
            illustrationRes = R.drawable.ic_notification
        )
    )

    fun location(): PermissionPromptConfig = PermissionPromptConfig(
        initial = PermissionStateContent(
            title = "Tìm phòng quanh bạn",
            description = "Cho phép truy cập vị trí để xem khu vực và phòng trọ gần nơi bạn đang ở.",
            primaryButtonText = "Cho phép",
            secondaryButtonText = "Để sau",
            illustrationLayoutRes = R.layout.view_location_illus_allow
        ),
        deniedOnce = PermissionStateContent(
            title = "Chưa biết bạn ở đâu",
            description = "Không có vị trí, Rentify chưa thể gợi ý khu vực quanh bạn. Bạn vẫn tìm được theo thành phố lớn.",
            primaryButtonText = "Thử lại",
            secondaryButtonText = "Để sau",
            illustrationLayoutRes = R.layout.view_location_illus_denied
        ),
        permanentlyDenied = PermissionStateContent(
            title = "Quyền vị trí đang tắt",
            description = "Bật lại trong Cài đặt của máy để tìm khu vực và phòng trọ quanh bạn.",
            primaryButtonText = "Mở cài đặt",
            secondaryButtonText = "Để sau",
            illustrationLayoutRes = R.layout.view_location_illus_blocked
        )
    )
}

class RentifyPermissionBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetPermissionBinding? = null
    private val binding get() = _binding!!

    var onShown: (() -> Unit)? = null
    var onPrimaryClick: ((PermissionPromptState) -> Unit)? = null
    var onSecondaryClick: ((PermissionPromptState) -> Unit)? = null
    var onSheetDismiss: (() -> Unit)? = null

    private var hasNotifiedShown = false
    private var isActionHandled = false

    private val promptConfig: PermissionPromptConfig by lazy {
        @Suppress("DEPRECATION")
        arguments?.getSerializable(ARG_CONFIG) as? PermissionPromptConfig
            ?: PermissionPromptPresets.location()
    }

    private val currentState: PermissionPromptState by lazy {
        val stateName = arguments?.getString(ARG_STATE) ?: PermissionPromptState.INITIAL.name
        runCatching { PermissionPromptState.valueOf(stateName) }.getOrDefault(PermissionPromptState.INITIAL)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?) =
        (super.onCreateDialog(savedInstanceState) as BottomSheetDialog).apply {
            setOnShowListener {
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
        _binding = BottomSheetPermissionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val content = promptConfig.contentFor(currentState)

        if (content.illustrationLayoutRes != 0) {
            binding.ivIllustration.visibility = View.GONE
            LayoutInflater.from(requireContext())
                .inflate(content.illustrationLayoutRes, binding.containerIllustration, true)
        } else if (content.illustrationRes != 0) {
            binding.ivIllustration.visibility = View.VISIBLE
            binding.ivIllustration.setImageResource(content.illustrationRes)
        } else {
            binding.containerIllustration.visibility = View.GONE
        }

        binding.tvTitle.text = content.title
        binding.tvDescription.text = content.description
        binding.btnPrimary.text = content.primaryButtonText
        binding.btnSecondary.text = content.secondaryButtonText

        binding.btnPrimary.setOnClickListener {
            isActionHandled = true
            val state = currentState
            dismiss()
            if (state == PermissionPromptState.PERMANENTLY_DENIED && onPrimaryClick == null) {
                openAppSettings(requireContext())
            } else {
                onPrimaryClick?.invoke(state)
            }
        }

        binding.btnSecondary.setOnClickListener {
            isActionHandled = true
            val state = currentState
            dismiss()
            onSecondaryClick?.invoke(state)
        }
    }

    override fun onStart() {
        super.onStart()
        if (!hasNotifiedShown) {
            hasNotifiedShown = true
            onShown?.invoke()
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (!isActionHandled) {
            onSheetDismiss?.invoke()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "RentifyPermissionBottomSheet"
        private const val ARG_CONFIG = "arg_config"
        private const val ARG_STATE = "arg_state"

        fun newInstance(
            config: PermissionPromptConfig,
            state: PermissionPromptState = PermissionPromptState.INITIAL
        ): RentifyPermissionBottomSheet {
            return RentifyPermissionBottomSheet().apply {
                arguments = Bundle().apply {
                    putSerializable(ARG_CONFIG, config)
                    putString(ARG_STATE, state.name)
                }
            }
        }

        fun show(
            fragmentManager: FragmentManager,
            config: PermissionPromptConfig,
            state: PermissionPromptState = PermissionPromptState.INITIAL,
            onShown: (() -> Unit)? = null,
            onPrimaryClick: ((PermissionPromptState) -> Unit)? = null,
            onSecondaryClick: ((PermissionPromptState) -> Unit)? = null,
            onDismiss: (() -> Unit)? = null
        ): RentifyPermissionBottomSheet {
            (fragmentManager.findFragmentByTag(TAG) as? RentifyPermissionBottomSheet)?.dismissAllowingStateLoss()
            return newInstance(config, state).apply {
                this.onShown = onShown
                this.onPrimaryClick = onPrimaryClick
                this.onSecondaryClick = onSecondaryClick
                this.onSheetDismiss = onDismiss
                show(fragmentManager, TAG)
            }
        }

        fun openAppSettings(context: Context) {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
