package com.rentify.app.landlord.ui.profile

import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import android.content.Context
import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.rentify.app.core.network.dto.user.PayoutAccountDto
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
import com.rentify.app.landlord.databinding.DialogChangePasswordBinding
import com.rentify.app.landlord.databinding.FragmentLandlordProfileBinding
import com.rentify.app.landlord.ui.notification.LandlordNotificationsActivity
import kotlinx.coroutines.launch

class LandlordProfileFragment : BaseFragment<FragmentLandlordProfileBinding>(FragmentLandlordProfileBinding::inflate) {

    interface LandlordProfileListener {
        fun onLandlordLogoutRequested()
    }

    private var listener: LandlordProfileListener? = null
    private var editProfileDialog: BottomSheetDialog? = null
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
        binding.cardPayoutAccount.setOnSingleClickListener { showEditProfileBottomSheet() }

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
                    viewModel.profileState.collect { state ->
                        if (state is UiState.Success) {
                            bindUserToUi(state.data)
                        }
                    }
                }
                launch {
                    viewModel.events.collect { event -> handleEvent(event) }
                }
            }
        }
    }

    private fun handleEvent(event: LandlordProfileEvent) {
        val activeDialog = changePasswordDialog ?: editProfileDialog
        when (event) {
            is LandlordProfileEvent.ShowMessage -> showMessage(event.message)
            is LandlordProfileEvent.ShowSuccess -> showSuccess(event.message)
            is LandlordProfileEvent.ShowError -> activeDialog?.showError(event.message) ?: showError(event.message)
            is LandlordProfileEvent.ProfileUpdated -> {
                editProfileDialog?.dismiss()
                editProfileDialog = null
            }
            is LandlordProfileEvent.PasswordChanged -> {
                changePasswordDialog?.dismiss()
                changePasswordDialog = null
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

        val payout = user.payoutAccount
        binding.tvPayoutSummary.text = if (payout != null && payout.bankCode.isNotBlank() && payout.accountNumber.isNotBlank()) {
            getString(R.string.profile_payout_format, payout.bankCode, payout.accountNumber, payout.accountName)
        } else {
            getString(R.string.profile_payout_empty)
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
        sheetBinding.etEditName.setText(user?.name.orEmpty())
        sheetBinding.etEditPhone.setText(user?.phone.orEmpty())
        sheetBinding.etEditEmail.setText(user?.email.orEmpty())
        sheetBinding.etBankCode.setText(user?.payoutAccount?.bankCode.orEmpty())
        sheetBinding.etAccountNumber.setText(user?.payoutAccount?.accountNumber.orEmpty())
        sheetBinding.etAccountName.setText(user?.payoutAccount?.accountName.orEmpty())

        sheetBinding.btnSaveProfile.setOnSingleClickListener {
            val name = sheetBinding.etEditName.text?.toString()?.trim().orEmpty()
            val phone = sheetBinding.etEditPhone.text?.toString()?.trim().orEmpty()
            val bankCode = sheetBinding.etBankCode.text?.toString()?.trim()?.uppercase().orEmpty()
            val accountNumber = sheetBinding.etAccountNumber.text?.toString()?.trim().orEmpty()
            val accountName = sheetBinding.etAccountName.text?.toString()?.trim()?.uppercase().orEmpty()

            if (name.isBlank() || phone.isBlank()) {
                dialog.showMessage(getString(R.string.profile_name_phone_required))
                return@setOnSingleClickListener
            }

            val hasAnyBankField = bankCode.isNotBlank() || accountNumber.isNotBlank() || accountName.isNotBlank()
            val payoutDto = if (hasAnyBankField) {
                if (bankCode.isBlank() || accountNumber.isBlank() || accountName.isBlank()) {
                    dialog.showMessage(getString(R.string.profile_payout_incomplete))
                    return@setOnSingleClickListener
                }
                PayoutAccountDto(
                    bankCode = bankCode,
                    accountNumber = accountNumber,
                    accountName = accountName
                )
            } else {
                null
            }

            viewModel.updateProfile(name, phone, payoutDto)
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
            viewModel.changePassword(
                currentPassword = dialogBinding.etCurrentPassword.text?.toString().orEmpty(),
                newPassword = dialogBinding.etNewPassword.text?.toString().orEmpty(),
                confirmPassword = dialogBinding.etConfirmPassword.text?.toString().orEmpty()
            )
        }
    }

    companion object {
        fun newInstance(): LandlordProfileFragment = LandlordProfileFragment()
    }
}
