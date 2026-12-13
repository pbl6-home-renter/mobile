package com.rentify.app.landlord.ui.profile

import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import android.content.Context
import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.rentify.app.core.network.dto.payment.PaymentReceivingAccountDto
import com.rentify.app.core.network.dto.user.UserCurrentResponseDto
import com.rentify.app.core.ui.base.BaseFragment
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.core.ui.state.UiState
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.BottomSheetEditLandlordProfileBinding
import com.rentify.app.landlord.databinding.BottomSheetReceivingAccountBinding
import com.rentify.app.landlord.databinding.DialogChangePasswordBinding
import com.rentify.app.landlord.databinding.FragmentLandlordProfileBinding
import com.rentify.app.landlord.ui.common.LandlordAccountLockState
import com.rentify.app.landlord.ui.moderation.LockedAccountBannerHelper
import com.rentify.app.landlord.ui.notification.LandlordNotificationsActivity
import kotlinx.coroutines.launch

class LandlordProfileFragment : BaseFragment<FragmentLandlordProfileBinding>(FragmentLandlordProfileBinding::inflate) {

    interface LandlordProfileListener {
        fun onLandlordLogoutRequested()
    }

    private var listener: LandlordProfileListener? = null
    private var editProfileDialog: BottomSheetDialog? = null
    private var receivingAccountDialog: BottomSheetDialog? = null
    private var changePasswordDialog: AlertDialog? = null

    private val viewModel: LandlordProfileViewModel by viewModels {
        LandlordProfileViewModelFactory(requireContext())
    }

    private val currentUser: UserCurrentResponseDto?
        get() = (viewModel.profileState.value as? UiState.Success)?.data

    private val pickAvatarLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            uploadAvatar(uri)
        }
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        listener = parentFragment as? LandlordProfileListener ?: context as? LandlordProfileListener
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = false)

        binding.btnEditProfileTop.setOnSingleClickListener { showEditProfileBottomSheet() }
        binding.btnEditProfile.setOnSingleClickListener { showEditProfileBottomSheet() }
        binding.cardPayoutAccount.setOnSingleClickListener {
            if (LandlordAccountLockState.isLocked) {
                showError("Tài khoản đang bị khóa, không thể thay đổi tài khoản nhận tiền")
                return@setOnSingleClickListener
            }
            if (viewModel.receivingAccountState.value is UiState.Error) {
                viewModel.loadReceivingAccount()
            } else {
                showReceivingAccountBottomSheet()
            }
        }

        binding.btnChangeAvatar.setOnSingleClickListener {
            pickAvatarLauncher.launch("image/*")
        }

        binding.rowNotifications.setOnSingleClickListener {
            startActivity(LandlordNotificationsActivity.newIntent(requireContext()))
        }

        binding.rowChangePassword.setOnSingleClickListener { showChangePasswordDialog() }

        binding.rowLogout.setOnSingleClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.profile_logout_title)
                .setMessage(R.string.profile_logout_message)
                .setPositiveButton(R.string.profile_logout_title) { _, _ ->
                    listener?.onLandlordLogoutRequested()
                }
                .setNegativeButton(R.string.profile_cancel, null)
                .show()
        }
    }

    override fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    LandlordAccountLockState.state.collect { snapshot ->
                        LockedAccountBannerHelper.bind(binding.layoutLockedBanner, snapshot, requireContext())
                    }
                }
                launch {
                    viewModel.profileState.collect { state ->
                        if (state is UiState.Success) {
                            bindUserToUi(state.data)
                        }
                    }
                }
                launch {
                    viewModel.receivingAccountState.collect { state -> bindReceivingAccount(state) }
                }
                launch {
                    viewModel.events.collect { event -> handleEvent(event) }
                }
            }
        }
    }

    private fun handleEvent(event: LandlordProfileEvent) {
        val activeDialog = changePasswordDialog ?: editProfileDialog ?: receivingAccountDialog
        when (event) {
            is LandlordProfileEvent.ShowMessage -> showMessage(event.message)
            is LandlordProfileEvent.ShowSuccess -> showSuccess(event.message)
            is LandlordProfileEvent.ShowError -> activeDialog?.showError(event.message) ?: showError(event.message)
            is LandlordProfileEvent.ProfileUpdated -> {
                editProfileDialog?.dismiss()
                editProfileDialog = null
            }
            is LandlordProfileEvent.ReceivingAccountSaved -> {
                receivingAccountDialog?.dismiss()
                receivingAccountDialog = null
            }
            is LandlordProfileEvent.PasswordChanged -> {
                changePasswordDialog?.dismiss()
                changePasswordDialog = null
                listener?.onLandlordLogoutRequested()
            }
        }
    }

    private fun bindUserToUi(user: UserCurrentResponseDto) {
        val displayName = user.name.ifBlank { getString(R.string.profile_default_name) }
        binding.tvLandlordName.text = displayName
        binding.tvLandlordEmail.text = user.email
        binding.tvLandlordPhone.text = if (user.phone.isNotBlank()) {
            getString(R.string.profile_phone_format, user.phone)
        } else {
            getString(R.string.profile_phone_empty)
        }

        binding.avatarView.bindPersonal(
            userId = user.id.ifBlank { user.email },
            displayName = displayName,
            avatarUrl = user.avatarUrl
        )
    }

    private fun bindReceivingAccount(state: UiState<PaymentReceivingAccountDto?>) {
        binding.tvPayoutSummary.text = when (state) {
            is UiState.Success -> state.data?.let {
                getString(R.string.profile_payout_format, it.bankCode, it.accountNumber, it.accountName)
            } ?: getString(R.string.profile_payout_empty)
            is UiState.Error -> getString(R.string.profile_payout_load_error)
            else -> getString(R.string.profile_payout_loading)
        }
    }

    private fun uploadAvatar(uri: Uri) {
        val resolver = requireContext().contentResolver
        val bytes = try {
            resolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
        if (bytes == null || bytes.isEmpty()) {
            showError(getString(R.string.profile_avatar_read_error))
            return
        }
        viewModel.uploadAvatar(bytes, resolver.getType(uri) ?: "image/jpeg")
    }

    private fun showEditProfileBottomSheet() {
        val sheetBinding = BottomSheetEditLandlordProfileBinding.inflate(LayoutInflater.from(requireContext()))
        val dialog = BottomSheetDialog(requireContext())
        dialog.setContentView(sheetBinding.root)
        dialog.setOnDismissListener { if (editProfileDialog === dialog) editProfileDialog = null }
        editProfileDialog = dialog

        val user = currentUser
        sheetBinding.etEditName.text = user?.name.orEmpty()
        sheetBinding.etEditPhone.text = user?.phone.orEmpty()
        sheetBinding.etEditEmail.text = user?.email.orEmpty()
        sheetBinding.btnSaveProfile.setOnSingleClickListener {
            val name = sheetBinding.etEditName.text.trim()
            val phone = sheetBinding.etEditPhone.text.trim()

            if (name.isBlank() || phone.isBlank()) {
                dialog.showMessage(getString(R.string.profile_name_phone_required))
                return@setOnSingleClickListener
            }

            viewModel.updateProfile(name, phone)
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
    }

    private fun showReceivingAccountBottomSheet() {
        val sheetBinding = BottomSheetReceivingAccountBinding.inflate(LayoutInflater.from(requireContext()))
        val dialog = BottomSheetDialog(requireContext())
        dialog.setContentView(sheetBinding.root)
        dialog.setOnDismissListener { if (receivingAccountDialog === dialog) receivingAccountDialog = null }
        receivingAccountDialog = dialog

        val account = (viewModel.receivingAccountState.value as? UiState.Success)?.data
        sheetBinding.etReceivingBankCode.text = account?.bankCode.orEmpty()
        sheetBinding.etReceivingAccountNumber.text = account?.accountNumber.orEmpty()
        sheetBinding.tvReceivingAccountName.isVisible = account != null
        sheetBinding.tvReceivingAccountName.text = account?.let {
            getString(R.string.profile_receiving_account_name, it.accountName)
        }

        sheetBinding.btnSaveReceivingAccount.setOnSingleClickListener {
            val bankCode = sheetBinding.etReceivingBankCode.text.trim().uppercase()
            val accountNumber = sheetBinding.etReceivingAccountNumber.text.trim()
            val bankCodeError = when {
                bankCode.isBlank() -> getString(R.string.profile_receiving_bank_required)
                bankCode.length !in 2..20 -> "Mã ngân hàng phải từ 2 đến 20 ký tự"
                else -> null
            }
            sheetBinding.etReceivingBankCode.setError(bankCodeError)
            sheetBinding.etReceivingAccountNumber.setError(
                if (!ACCOUNT_NUMBER_REGEX.matches(accountNumber)) getString(R.string.profile_receiving_number_invalid) else null
            )
            if (bankCodeError != null || !ACCOUNT_NUMBER_REGEX.matches(accountNumber)) {
                return@setOnSingleClickListener
            }
            viewModel.saveReceivingAccount(bankCode, accountNumber)
        }

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
    }

    private fun showChangePasswordDialog() {
        val dialogBinding = DialogChangePasswordBinding.inflate(LayoutInflater.from(requireContext()))

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.profile_change_password_action, null)
            .setNegativeButton(R.string.profile_cancel, null)
            .create()
        dialog.setOnDismissListener { if (changePasswordDialog === dialog) changePasswordDialog = null }
        changePasswordDialog = dialog

        dialog.show()
        dialog.enableClearFocusOnTouchOutside()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val newPwd = dialogBinding.etNewPassword.text
            if (newPwd.length < 8 ||
                !newPwd.any { it.isUpperCase() } ||
                !newPwd.any { it.isLowerCase() } ||
                !newPwd.any { it.isDigit() }
            ) {
                showError("Mật khẩu mới phải có ít nhất 8 ký tự, gồm chữ hoa, chữ thường và chữ số")
                return@setOnClickListener
            }
            viewModel.changePassword(
                currentPassword = dialogBinding.etCurrentPassword.text,
                newPassword = newPwd,
                confirmPassword = dialogBinding.etConfirmPassword.text
            )
        }
    }

    companion object {
        private val ACCOUNT_NUMBER_REGEX = Regex("^[0-9]{6,20}$")

        fun newInstance(): LandlordProfileFragment = LandlordProfileFragment()
    }
}
