package com.rentify.app.landlord.ui.property

import android.content.res.ColorStateList
import android.view.View
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.card.MaterialCardView
import androidx.activity.viewModels
import com.rentify.app.core.network.dto.administrative.AdministrativeProvinceDto
import com.rentify.app.core.network.dto.administrative.AdministrativeWardDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.landlord.databinding.ActivityCreateBuildingBinding

class CreateBuildingActivity : BaseActivity<ActivityCreateBuildingBinding>(
    ActivityCreateBuildingBinding::inflate
) {
    private val viewModel: BuildingViewModel by viewModels {
        BuildingViewModelFactory(this)
    }

    private var provincesList: List<AdministrativeProvinceDto> = emptyList()
    private var wardsList: List<AdministrativeWardDto> = emptyList()

    private var selectedProvince: AdministrativeProvinceDto? = null
    private var selectedWard: AdministrativeWardDto? = null

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        binding.cardProvince.setOnClickListener { binding.actvProvince.showDropDown() }
        binding.actvProvince.setOnClickListener { binding.actvProvince.showDropDown() }
        binding.cardWard.setOnClickListener {
            if (binding.actvWard.isEnabled) binding.actvWard.showDropDown()
        }
        binding.actvWard.setOnClickListener {
            if (binding.actvWard.isEnabled) binding.actvWard.showDropDown()
        }
        binding.cardWard.alpha = DISABLED_ALPHA

        binding.actvProvince.setOnItemClickListener { _, _, position, _ ->
            val province = provincesList.getOrNull(position) ?: return@setOnItemClickListener
            selectedProvince = province
            selectedWard = null
            binding.actvWard.setText("", false)
            binding.actvWard.isEnabled = true
            binding.cardWard.alpha = 1f
            clearDropdownError(binding.cardProvince, binding.tvProvinceError)
            viewModel.loadWards(province.code)
        }

        binding.actvWard.setOnItemClickListener { _, _, position, _ ->
            selectedWard = wardsList.getOrNull(position)
            clearDropdownError(binding.cardWard, binding.tvWardError)
        }

        binding.btnSubmit.setOnClickListener {
            submitBuilding()
        }

        viewModel.loadProvinces()
    }

    override fun observeData() {
        viewModel.provincesState.collectWhenStarted { provinces ->
            provincesList = provinces
            val adapter = ArrayAdapter(
                this,
                android.R.layout.simple_dropdown_item_1line,
                provinces.map { it.name }
            )
            binding.actvProvince.setAdapter(adapter)
        }

        viewModel.wardsState.collectWhenStarted { wards ->
            wardsList = wards
            val adapter = ArrayAdapter(
                this,
                android.R.layout.simple_dropdown_item_1line,
                wards.map { it.name }
            )
            binding.actvWard.setAdapter(adapter)
        }

        viewModel.actionState.collectWhenStarted { state ->
            when (state) {
                is BuildingActionUiState.Loading -> {
                    binding.btnSubmit.isEnabled = false
                    binding.progressBar.visibility = View.VISIBLE
                }
                is BuildingActionUiState.Success -> {
                    binding.btnSubmit.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                    showSuccess(state.message)
                    viewModel.resetActionState()
                    setResult(RESULT_OK)
                    finish()
                }
                is BuildingActionUiState.Error -> {
                    binding.btnSubmit.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                    showError(state.message)
                    viewModel.resetActionState()
                }
                is BuildingActionUiState.Idle -> {
                    binding.btnSubmit.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                }
            }
        }
    }

    private fun submitBuilding() {
        val name = binding.etBuildingName.text.trim()
        val province = selectedProvince?.name ?: ""
        val ward = selectedWard?.name ?: ""
        val address = binding.etAddress.text.trim()

        binding.etBuildingName.setError(if (name.isEmpty()) "Vui lòng nhập tên tòa nhà" else null)
        binding.etAddress.setError(if (address.isEmpty()) "Vui lòng nhập địa chỉ cụ thể" else null)
        if (province.isEmpty()) {
            showDropdownError(binding.cardProvince, binding.tvProvinceError, "Vui lòng chọn Tỉnh/Thành phố")
        } else {
            clearDropdownError(binding.cardProvince, binding.tvProvinceError)
        }
        if (ward.isEmpty()) {
            showDropdownError(binding.cardWard, binding.tvWardError, "Vui lòng chọn Phường/Xã")
        } else {
            clearDropdownError(binding.cardWard, binding.tvWardError)
        }

        if (name.isEmpty() || province.isEmpty() || ward.isEmpty() || address.isEmpty()) return

        viewModel.createBuilding(
            name = name,
            province = province,
            ward = ward,
            address = address
        )
    }

    private fun showDropdownError(card: MaterialCardView, errorView: TextView, message: String) {
        card.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(this, CoreUiR.color.rentify_error)))
        errorView.text = message
        errorView.visibility = View.VISIBLE
    }

    private fun clearDropdownError(card: MaterialCardView, errorView: TextView) {
        card.setStrokeColor(ContextCompat.getColorStateList(this, CoreUiR.color.sl_textfield_card_stroke))
        errorView.visibility = View.GONE
    }

    private companion object {
        const val DISABLED_ALPHA = 0.5f
    }
}
