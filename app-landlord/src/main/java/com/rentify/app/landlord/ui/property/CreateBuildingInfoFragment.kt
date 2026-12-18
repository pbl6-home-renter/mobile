package com.rentify.app.landlord.ui.property

import android.content.res.ColorStateList
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.activityViewModels
import com.google.android.material.card.MaterialCardView
import com.rentify.app.core.network.dto.administrative.AdministrativeProvinceDto
import com.rentify.app.core.network.dto.administrative.AdministrativeWardDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseFragment
import com.rentify.app.core.ui.util.RentifyDropdownHelper
import com.rentify.app.landlord.databinding.FragmentCreateBuildingInfoBinding

class CreateBuildingInfoFragment : BaseFragment<FragmentCreateBuildingInfoBinding>(
    FragmentCreateBuildingInfoBinding::inflate
) {
    private val viewModel: BuildingViewModel by activityViewModels()

    private var provincesList: List<AdministrativeProvinceDto> = emptyList()
    private var wardsList: List<AdministrativeWardDto> = emptyList()
    private var selectedProvince: AdministrativeProvinceDto? = null
    private var selectedWard: AdministrativeWardDto? = null
    private var isRestoringDraft = false

    override fun initView() {
        val draft = viewModel.createDraft.value
        isRestoringDraft = true
        binding.etBuildingName.setText(draft.name)
        binding.etAddress.setText(draft.address)
        selectedProvince = draft.province
        selectedWard = draft.ward
        if (draft.province != null) {
            binding.actvProvince.setText(RentifyDropdownHelper.formatProvinceName(draft.province.name), false)
            binding.actvWard.isEnabled = true
            binding.cardWard.alpha = 1f
            if (draft.ward != null) {
                binding.actvWard.setText(draft.ward.name, false)
            }
            viewModel.loadWards(draft.province.code)
        } else {
            binding.cardWard.alpha = DISABLED_ALPHA
        }
        isRestoringDraft = false

        if (!draft.step1ServerError.isNullOrBlank()) {
            binding.tvFormError.text = draft.step1ServerError
            binding.cardFormError.visibility = View.VISIBLE
            setNextButtonEnabled(false)
        }

        binding.cardProvince.setOnClickListener { binding.actvProvince.showDropDown() }
        binding.actvProvince.setOnClickListener { binding.actvProvince.showDropDown() }
        binding.cardWard.setOnClickListener {
            if (binding.actvWard.isEnabled) binding.actvWard.showDropDown()
        }
        binding.actvWard.setOnClickListener {
            if (binding.actvWard.isEnabled) binding.actvWard.showDropDown()
        }

        binding.actvProvince.setOnItemClickListener { _, _, position, _ ->
            val province = provincesList.getOrNull(position) ?: return@setOnItemClickListener
            selectedProvince = province
            selectedWard = null
            binding.actvWard.setText("", false)
            binding.actvWard.isEnabled = true
            binding.cardWard.alpha = 1f
            clearFieldError(binding.cardProvince, binding.tvProvinceError)
            clearServerErrorAndEnableNext()
            viewModel.loadWards(province.code)
        }

        binding.actvWard.setOnItemClickListener { _, _, position, _ ->
            selectedWard = wardsList.getOrNull(position)
            clearFieldError(binding.cardWard, binding.tvWardError)
            clearServerErrorAndEnableNext()
        }

        binding.etBuildingName.doAfterTextChanged {
            if (!isRestoringDraft) {
                clearFieldError(binding.cardBuildingName, binding.tvBuildingNameError)
                clearServerErrorAndEnableNext()
            }
        }
        binding.etAddress.doAfterTextChanged {
            if (!isRestoringDraft) {
                clearFieldError(binding.cardAddress, binding.tvAddressError)
                clearServerErrorAndEnableNext()
            }
        }

        binding.btnNextStep.setOnClickListener {
            validateAndProceed()
        }
    }

    override fun observeData() {
        viewModel.provincesState.collectWhenStarted { provinces ->
            provincesList = RentifyDropdownHelper.sortProvinces(provinces)
            RentifyDropdownHelper.attachStyledDropdown(
                binding.actvProvince,
                provincesList.map { RentifyDropdownHelper.formatProvinceName(it.name) }
            )
        }

        viewModel.wardsState.collectWhenStarted { wards ->
            wardsList = RentifyDropdownHelper.sortWards(wards)
            RentifyDropdownHelper.attachStyledDropdown(
                binding.actvWard,
                wardsList.map { it.name }
            )
        }

        viewModel.validateAddressState.collectWhenStarted { state ->
            when (state) {
                is BuildingActionUiState.Loading -> {
                    binding.btnNextStep.isEnabled = false
                    binding.btnNextStep.text = "Đang kiểm tra..."
                }
                is BuildingActionUiState.Success -> {
                    binding.btnNextStep.text = "Tiếp tục"
                    binding.btnNextStep.isEnabled = true
                    viewModel.resetValidateAddressState()
                    (activity as? CreateBuildingActivity)?.goToProofStep()
                }
                is BuildingActionUiState.Error -> {
                    binding.btnNextStep.text = "Tiếp tục"
                    binding.btnNextStep.isEnabled = false
                    binding.tvFormError.text = state.message
                    binding.cardFormError.visibility = View.VISIBLE
                    viewModel.resetValidateAddressState()
                }
                is BuildingActionUiState.Idle -> {
                    binding.btnNextStep.text = "Tiếp tục"
                }
            }
        }
    }

    private fun clearServerErrorAndEnableNext() {
        if (binding.cardFormError.visibility == View.VISIBLE) {
            binding.cardFormError.visibility = View.GONE
            viewModel.updateCreateDraft { it.copy(step1ServerError = null) }
        }
        if (!binding.btnNextStep.isEnabled) {
            setNextButtonEnabled(true)
        }
    }

    private fun setNextButtonEnabled(enabled: Boolean) {
        binding.btnNextStep.isEnabled = enabled
    }

    private fun validateAndProceed() {
        val name = binding.etBuildingName.text?.toString()?.trim().orEmpty()
        val province = selectedProvince
        val ward = selectedWard
        val address = binding.etAddress.text?.toString()?.trim().orEmpty()

        if (name.isEmpty()) {
            showFieldError(binding.cardBuildingName, binding.tvBuildingNameError, "Nhập tên tòa nhà")
        } else {
            clearFieldError(binding.cardBuildingName, binding.tvBuildingNameError)
        }

        if (province == null) {
            showFieldError(binding.cardProvince, binding.tvProvinceError, "Chọn Tỉnh/Thành phố")
        } else {
            clearFieldError(binding.cardProvince, binding.tvProvinceError)
        }

        if (ward == null) {
            showFieldError(binding.cardWard, binding.tvWardError, "Chọn Phường/Xã")
        } else {
            clearFieldError(binding.cardWard, binding.tvWardError)
        }

        if (address.isEmpty()) {
            showFieldError(binding.cardAddress, binding.tvAddressError, "Nhập địa chỉ chi tiết")
        } else {
            clearFieldError(binding.cardAddress, binding.tvAddressError)
        }

        if (name.isEmpty() || province == null || ward == null || address.isEmpty()) return

        viewModel.updateCreateDraft {
            it.copy(
                name = name,
                province = province,
                ward = ward,
                address = address,
                step1ServerError = null
            )
        }
        viewModel.validateBuildingAddress(
            province = province.name,
            ward = ward.name,
            address = address
        )
    }

    private fun showFieldError(card: MaterialCardView, errorView: TextView, message: String) {
        card.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), CoreUiR.color.rentify_error)))
        errorView.text = message
        errorView.visibility = View.VISIBLE
    }

    private fun clearFieldError(card: MaterialCardView, errorView: TextView) {
        card.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), CoreUiR.color.rentify_border)))
        errorView.visibility = View.GONE
    }

    companion object {
        private const val DISABLED_ALPHA = 0.55f
    }
}
